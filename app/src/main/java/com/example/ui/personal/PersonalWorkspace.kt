package com.example.ui.personal

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.personal.PersonalDatabase
import com.example.data.personal.PersonalSettings
import com.example.data.personal.RoomPersonalRepository
import com.example.data.personal.monthlyReport
import com.example.data.personal.HolidayCalendar
import com.example.data.personal.loadHolidayCalendar
import com.example.data.personal.refreshHolidayCalendar
import com.example.data.personal.sriLankaHolidays
import com.example.domain.GuestSession
import com.example.domain.personal.*
import com.example.ui.theme.PersonalAppearanceTheme
import com.example.notifications.PersonalReminderWorker
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine

private enum class Destination(val title: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    CALENDAR("Calendar", Icons.Rounded.CalendarMonth),
    RECORDS("Records", Icons.AutoMirrored.Rounded.List),
    PROFILE("Profile", Icons.Rounded.Person),
}

@Composable
internal fun SelfManagedWorkspace(
    session: GuestSession, initialTheme: String, initialDynamic: Boolean,
    onOpenCloud: () -> Unit, onAppearance: (String, Boolean) -> Unit,
) {
    var attempt by remember { mutableIntStateOf(0) }
    val owner by produceState<Result<String>?>(null, session, attempt) {
        value = null
        value = try {
            Result.success(session.ownerId())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }
    val state = owner
    val id = state?.getOrNull()
    if (id == null) {
        var notice by rememberSaveable { mutableStateOf(false) }
        PersonalAppearanceTheme(initialTheme, initialDynamic) {
            if (notice) ConnectedNotice({ notice = false }, { notice = false; onOpenCloud() })
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.personal_nurseflow), style = MaterialTheme.typography.headlineLarge)
                    if (state == null) CircularProgressIndicator() else {
                        Text(stringResource(R.string.personal_this_workspace_could_not_be_opened))
                        TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.personal_try_again)) }
                    }
                    TextButton(onClick = { notice = true }) { Text(stringResource(R.string.personal_open_connected_workspace)) }
                }
            }
        }
        return
    }

    val context = LocalContext.current.applicationContext
    val repository = remember(id, context) { RoomPersonalRepository(PersonalDatabase.instance(context), id) }
    val settings = remember(context) { PersonalSettings.instance(context) }
    var dataAttempt by remember { mutableIntStateOf(0) }
    val storage by produceState<Result<Pair<PersonalPreferences, List<PersonalRecord>>>?>(null, id, dataAttempt) {
        value = null
        try {
            settings.observe(id).combine(repository.records, ::Pair).collect { value = Result.success(it) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            value = Result.failure(error)
        }
    }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val prefs = storage?.getOrNull()?.first
    val data = storage?.getOrNull()?.second
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(prefs?.reminders) {
        prefs?.let { PersonalReminderWorker.schedule(context, it.reminders) }
    }

    fun runAction(success: String? = null, onSuccess: () -> Unit = {}, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                action()
                onSuccess()
                if (success != null) {
                    if (prefs?.haptics != "Off") haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch { snackbar.showSnackbar(success) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                scope.launch { snackbar.showSnackbar("Could not complete the action. Check your input and try again.") }
            } finally {
                busy = false
            }
        }
    }

    var welcomeTheme by rememberSaveable { mutableStateOf<String?>(null) }
    val appearance = if (prefs?.onboarded != true) welcomeTheme ?: prefs?.theme ?: initialTheme else prefs.theme
    SideEffect { if (prefs != null) onAppearance(appearance, prefs.dynamic) }
    var connectedWarning by rememberSaveable { mutableStateOf(false) }
    val requestCloud = {
        if (prefs?.connectedNoticeAccepted == true) onOpenCloud() else connectedWarning = true
    }
    PersonalAppearanceTheme(appearance, prefs?.dynamic ?: initialDynamic) {
        if (connectedWarning) ConnectedNotice(
            onStay = { connectedWarning = false },
            onContinue = {
                if (prefs == null) {
                    connectedWarning = false
                    onOpenCloud()
                } else runAction(onSuccess = { connectedWarning = false; onOpenCloud() }) {
                    settings.update(id) { it.copy(connectedNoticeAccepted = true) }
                }
            },
        )
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            if (prefs == null || data == null) {
                if (storage?.isFailure == true) {
                    Page(Modifier.padding(padding), "Self-managed") {
                        Text(stringResource(R.string.personal_your_records_could_not_be_opened))
                        TextButton(onClick = { dataAttempt++ }) { Text(stringResource(R.string.personal_try_again)) }
                        TextButton(onClick = requestCloud) { Text(stringResource(R.string.personal_open_connected_workspace)) }
                    }
                } else {
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else if (!prefs.onboarded) {
                Welcome(Modifier.padding(padding), requestCloud, busy, appearance, { welcomeTheme = it }) { name, designation, theme ->
                    runAction {
                        settings.update(id) { it.copy(onboarded = true, name = name, designation = designation, theme = theme) }
                    }
                }
            } else {
                WorkspaceContent(
                    Modifier.padding(padding), id, data, prefs, repository, busy, requestCloud,
                    updateSettings = { change -> runAction { settings.update(id, change) } },
                    runAction = ::runAction,
                    persistSettings = { change -> settings.update(id, change) },
                    rememberDepartment = { department -> settings.update(id) { it.copy(department = department) } },
                )
            }
        }
    }
}

@Composable
private fun Welcome(
    modifier: Modifier, onOpenCloud: () -> Unit, busy: Boolean, theme: String, selectTheme: (String) -> Unit,
    start: (String, String, String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var designation by rememberSaveable { mutableStateOf("") }
    Page(modifier, "Self-managed") {
        ToneCard(MaterialTheme.colorScheme.primaryContainer) {
            IconTile(Icons.Rounded.CalendarMonth, MaterialTheme.colorScheme.surface, 64)
            Text(stringResource(R.string.personal_a_clearer_view_of_your_shifts), style = MaterialTheme.typography.displaySmall)
            Text(stringResource(R.string.personal_plan_duties_track_overtime_and_manage_leave_p))
        }
        Text(stringResource(R.string.personal_your_profile), style = MaterialTheme.typography.titleLarge)
        Field(name, { name = it }, "Preferred name (optional)")
        Field(designation, { designation = it }, "Designation (optional)")
        AppearanceChoices(theme, selectTheme)
        Button(
            onClick = { start(name.trim(), designation.trim(), theme) },
            enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
        ) { Text(stringResource(R.string.personal_continue)) }
        TextButton(onClick = onOpenCloud, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.personal_open_connected_workspace))
        }
    }
}

internal typealias PersonalAction = (String?, () -> Unit, suspend () -> Unit) -> Unit

@Composable
private fun WorkspaceContent(
    modifier: Modifier, owner: String, data: List<PersonalRecord>, prefs: PersonalPreferences,
    repository: PersonalRepository, busy: Boolean, onOpenCloud: () -> Unit,
    updateSettings: ((PersonalPreferences) -> PersonalPreferences) -> Unit,
    runAction: PersonalAction,
    rememberDepartment: suspend (String) -> Unit,
    persistSettings: suspend ((PersonalPreferences) -> PersonalPreferences) -> Unit,
) {
    var destination by rememberSaveable { mutableStateOf(Destination.HOME.name) }
    var panel by rememberSaveable { mutableStateOf("") }
    var editor by rememberSaveable { mutableStateOf("") }
    var editKey by rememberSaveable { mutableStateOf("") }
    var selectedDate by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val today = LocalDate.now()
    val initialPeriod = YearMonth.from(today).minusMonths(if (today.dayOfMonth < prefs.cycleDay) 1 else 0)
    var month by rememberSaveable { mutableStateOf(initialPeriod.toString()) }
    val period = rosterDays(YearMonth.parse(month), prefs.cycleDay)
    val calendar by rememberUpdatedState(period)
    val context = LocalContext.current.applicationContext
    var holidayCalendar by remember { mutableStateOf(HolidayCalendar(emptyList(), emptyMap())) }
    var holidayNotice by remember { mutableStateOf("") }
    LaunchedEffect(context) {
        holidayCalendar = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            loadHolidayCalendar(context, sriLankaHolidays)
        }
    }
    val regional = holidayCalendar.entries
    val stableData = data.filterNot { it is PaintDraft }
    val report = monthlyReport(stableData, period)
    val homeReport = monthlyReport(stableData, rosterDays(initialPeriod, prefs.cycleDay))
    val haptic = LocalHapticFeedback.current
    val saveable = rememberSaveableStateHolder()

    fun feedback() {
        when (prefs.haptics) {
            "Subtle" -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            "Expressive" -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    fun edit(kind: String, record: PersonalRecord? = null) {
        editor = kind
        editKey = record?.key.orEmpty()
        feedback()
    }
    fun switch(target: Destination) {
        destination = target.name
        panel = ""
        feedback()
    }

    BackHandler(enabled = panel.isNotEmpty() || destination != Destination.HOME.name) {
        if (panel.isNotEmpty()) panel = "" else switch(Destination.HOME)
    }

    Column(modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).fillMaxWidth().widthIn(max = 780.dp)) {
            when (panel) {
                "paint" -> PaintPage(
                    period = calendar, onStep = { month = YearMonth.parse(month).plusMonths(it).toString() },
                    data = data, regional = regional, motion = prefs.motion, busy = busy, close = { panel = "" }, feedback = ::feedback,
                    update = { transform -> runAction(null, {}, { repository.updateDraft(transform) }) },
                    save = { runAction("Roster saved on this device", { panel = "" }, { repository.commitDraft() }) },
                )
                "settings" -> SettingsPage(
                    prefs, stableData, { panel = "" }, updateSettings,
                    onEdit = { kind, record -> edit(kind, record) },
                    openScanner = { panel = "scan" }, openDocuments = { panel = "documents" },
                    openWorkspace = onOpenCloud, openHelp = { panel = "help" },
                    holidayCalendar = holidayCalendar, holidayNotice = holidayNotice, busy = busy,
                    onRefreshHolidays = { year ->
                        runAction(null, {}, {
                            holidayNotice = "Checking the Central Bank calendar…"
                            try {
                                holidayCalendar = refreshHolidayCalendar(context, sriLankaHolidays, year)
                                holidayNotice = "Official calendar for $year saved for offline use."
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                holidayNotice = "The official calendar could not be verified. Your last holiday data was kept."
                            }
                        })
                    },
                )
                "documents" -> DocumentsPage(
                    owner, stableData, report, { panel = "" }, runAction,
                    merge = repository::merge, openCalendar = { switch(Destination.CALENDAR) },
                )
                "scan" -> SmartScanPage(
                    stableData, busy, prefs.rosterTemplates, prefs.cycleDay, prefs.motion,
                    { panel = "" }, { panel = "documents" }, runAction, repository::merge,
                    saveTemplates = { transform -> persistSettings { it.copy(rosterTemplates = transform(it.rosterTemplates)) } },
                )
                "help" -> HelpPage(owner, runAction) { panel = "" }
                else -> saveable.SaveableStateProvider(destination) {
                    when (Destination.valueOf(destination)) {
                        Destination.HOME -> HomePage(
                            prefs, stableData, homeReport, data.any { it is PaintDraft && it.edits.isNotEmpty() },
                            onPaint = { panel = "paint" }, onOvertime = { selectedDate = today.toString(); edit("overtime") },
                            onLeave = { selectedDate = today.toString(); edit("leave") },
                            owner = owner, regional = regional, onProfile = { switch(Destination.PROFILE) },
                            onDate = { day ->
                                val localDate = LocalDate.parse(day)
                                selectedDate = day
                                month = YearMonth.from(localDate).minusMonths(if (localDate.dayOfMonth < prefs.cycleDay) 1 else 0).toString()
                                switch(Destination.CALENDAR)
                            },
                            onImport = { feedback(); panel = "scan" },
                        )
                        Destination.CALENDAR -> CalendarPage(
                            period, stableData, selectedDate, regional,
                            onDate = { selectedDate = it; feedback() },
                            onStep = {
                                val next = YearMonth.parse(month).plusMonths(it)
                                month = next.toString()
                                selectedDate = next.atDay(prefs.cycleDay).toString()
                            },
                            onPaint = { panel = "paint" }, onEdit = ::edit,
                        )
                        Destination.RECORDS -> RecordsPage(
                            data = stableData, period = period, report = report,
                            onStep = { month = YearMonth.parse(month).plusMonths(it).toString() },
                            onExport = { panel = "documents" },
                            onEdit = { kind, record ->
                                selectedDate = today.toString()
                                edit(kind, record)
                            },
                        )
                        Destination.PROFILE -> ProfilePage(
                            prefs, owner, runAction,
                            setPhotoVersion = { version -> persistSettings { it.copy(photoVersion = version) } },
                            onEdit = { edit("profile") }, onSettings = { panel = "settings" },
                            onDocuments = { panel = "documents" }, onHelp = { panel = "help" },
                            onCloud = { feedback(); onOpenCloud() },
                        )
                    }
                }
            }
        }
        if (panel.isEmpty()) NavigationPill(destination, prefs.motion, ::switch)
    }

    if (editor.isNotEmpty()) {
        val current = stableData.find { it.key == editKey } ?: when (editor) {
            "shift" -> stableData.shiftDefinitions().map(::ShiftDefinition).find { it.key == editKey }
            "category" -> stableData.leaveCategories().find { it.key == editKey }
            else -> null
        }
        if (editor == "profile") {
            ProfessionalEditor(prefs, { editor = "" }) { update ->
                runAction("Profile saved", { editor = "" }, {
                    persistSettings { it.copy(name = update.name, designation = update.designation,
                        details = update.details, professional = update.professional) }
                })
            }
        } else {
            RecordEditor(
                editor, selectedDate, current, stableData, prefs, busy, canDelete = stableData.any { it.key == editKey }, close = { editor = "" },
                save = { value ->
                    runAction("Saved on this device", { editor = "" }) {
                        repository.save(value)
                        if (value is Overtime) rememberDepartment(value.department)
                    }
                },
                delete = { key -> runAction("Record removed", { editor = "" }, { repository.remove(key) }) },
            )
        }
    }
}

@Composable
private fun NavigationPill(current: String, motion: Boolean, onSelect: (Destination) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.padding(horizontal = 14.dp, vertical = 8.dp).widthIn(max = 530.dp),
        shape = CircleShape, color = colors.surfaceContainerHigh, tonalElevation = 2.dp,
    ) {
        Row(Modifier.fillMaxWidth().padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Destination.entries.forEach { item ->
                val selected = current == item.name
                val background by animateColorAsState(
                    if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                    if (motion) spring() else snap(), label = "Selected destination color",
                )
                val corner by animateDpAsState(if (selected) 30.dp else 18.dp, if (motion) spring() else snap(), label = "Selected destination shape")
                Surface(
                    Modifier.weight(1f), shape = RoundedCornerShape(corner), color = background,
                    contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                ) {
                    Column(
                        Modifier.selectable(selected, role = Role.Tab, onClick = { onSelect(item) }).padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(item.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text(item.title, style = MaterialTheme.typography.bodySmall, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Page(
    modifier: Modifier = Modifier, title: String, back: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (back != null) IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text(title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
        }
        content()
    }
}

@Composable
internal fun ToneCard(
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainer,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = MaterialTheme.colorScheme
    val foreground = when (color) {
        palette.primaryContainer -> palette.onPrimaryContainer
        palette.secondaryContainer -> palette.onSecondaryContainer
        palette.tertiaryContainer -> palette.onTertiaryContainer
        palette.errorContainer -> palette.onErrorContainer
        else -> palette.onSurface
    }
    Surface(modifier.fillMaxWidth(), color = color, contentColor = foreground, shape = RoundedCornerShape(28.dp, 28.dp, 22.dp, 28.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
internal fun IconTile(icon: ImageVector, color: androidx.compose.ui.graphics.Color, size: Int = 44) {
    Surface(color = color, shape = scallop(0.65f)) {
        Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null) }
    }
}

@Composable
internal fun Field(value: String, change: (String) -> Unit, label: String) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChoiceRow(options: List<String>, selected: String, change: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { value -> FilterChip(selected == value, { change(value) }, label = { Text(value) }) }
    }
}

internal fun Long.asHours() = "${this / 60}h ${this % 60}m"
