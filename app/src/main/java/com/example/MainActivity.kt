package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.RosterAiScannerService
import com.example.data.NurseFlowRepository
import com.example.data.ConnectedAccess
import com.example.data.observeConnectedAccess
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import com.example.data.local.InstallationGuestSession
import com.example.firebase.FirebaseBootstrapState
import com.example.firebase.initializeFirebaseSafely
import com.example.model.OperatingMode
import com.example.model.SupportConfig
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.notifications.ReminderEngine
import com.example.ui.NurseFlowViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.FirebaseConfigDiagnosticScreen
import com.example.ui.components.NurseFlowBrandMark
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.OvertimeAndLeaveScreen
import com.example.ui.screens.ProfileAndAdminScreen
import com.example.ui.screens.RosterScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.PersonalAppearanceTheme
import com.example.data.personal.PersonalSettings
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.example.ui.personal.SelfManagedWorkspace
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

enum class NurseFlowDestination(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    CALENDAR("Calendar", Icons.Rounded.CalendarMonth),
    ROSTER("Roster", Icons.Rounded.DocumentScanner),
    OVERTIME("Overtime", Icons.Rounded.Schedule),
    PROFILE("Profile", Icons.Rounded.Person)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val guestSession = InstallationGuestSession(applicationContext.noBackupFilesDir)
        setContent {
            var theme by rememberSaveable { mutableStateOf("System") }
            var dynamic by rememberSaveable { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            val updateTheme: (Boolean?) -> Unit = { dark ->
                theme = when (dark) { true -> "Dark"; false -> "Light"; null -> "System" }
                val choice = theme
                scope.launch {
                    try {
                        PersonalSettings.instance(applicationContext).update(guestSession.ownerId()) { it.copy(theme = choice) }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: java.io.IOException) {
                        android.widget.Toast.makeText(this@MainActivity, "Could not save appearance", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
            var cloudBootstrap by remember { mutableStateOf<FirebaseBootstrapState?>(null) }
            val openCloud = { cloudBootstrap = initializeFirebaseSafely(this, intent) }
            when (val current = cloudBootstrap) {
                null -> SelfManagedWorkspace(guestSession, theme, dynamic, onOpenCloud = openCloud) { appearance, wallpaper ->
                    theme = appearance
                    dynamic = wallpaper
                }
                else -> {
                    BackHandler { cloudBootstrap = null }
                    PersonalAppearanceTheme(theme, dynamic) { CloudRoot(current, openCloud, theme, updateTheme) { cloudBootstrap = null } }
                }
            }
        }
    }
}

@Composable
private fun CloudRoot(bootstrapState: FirebaseBootstrapState, onRetry: () -> Unit,
    theme: String, updateTheme: (Boolean?) -> Unit, onLeave: () -> Unit,
) {
    when (bootstrapState) {
        is FirebaseBootstrapState.ConfigurationMissing ->
            FirebaseConfigDiagnosticScreen(state = bootstrapState, onRetry = onRetry)
        is FirebaseBootstrapState.Ready -> CloudContent(theme, updateTheme, onLeave)
    }
}

private class CloudSession(val user: FirebaseUser) : ViewModelStoreOwner {
    val uid = user.uid
    val displayName = user.displayName
    val email = user.email
    override val viewModelStore = ViewModelStore()
}

@Composable
private fun CloudContent(theme: String, updateTheme: (Boolean?) -> Unit, onLeave: () -> Unit) {
    val auth = remember { Firebase.auth }
    var session by remember(auth) {
        mutableStateOf(auth.currentUser?.let(::CloudSession))
    }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { currentAuth ->
            val user = currentAuth.currentUser
            if (user?.uid != session?.uid) {
                session?.viewModelStore?.clear()
                session = user?.let(::CloudSession)
            }
        }
        auth.addAuthStateListener(listener)
        onDispose {
            auth.removeAuthStateListener(listener)
            session?.viewModelStore?.clear()
        }
    }

    val currentSession = session
    if (currentSession == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(currentSession) {
            ConnectedGate(currentSession, theme, updateTheme, onLeave)
        }
    }
}

@Composable
private fun ConnectedGate(session: CloudSession, theme: String, updateTheme: (Boolean?) -> Unit, onLeave: () -> Unit) {
    val context = LocalContext.current
    var attempt by remember { mutableStateOf(0) }
    val permission = remember(session, attempt, context) { NurseFlowRepository(context).observeConnectedAccess(session.user) }
    val status by permission.collectAsStateWithLifecycle(ConnectedAccess.CHECKING)
    if (status == ConnectedAccess.APPROVED) {
        NurseFlowAppRoot(session, theme, updateTheme)
    } else {
        LaunchedEffect(status) { session.viewModelStore.clear() }
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        ) {
            Text("Connected workspace", style = androidx.compose.material3.MaterialTheme.typography.headlineMedium)
            when (status) {
                ConnectedAccess.CHECKING -> CircularProgressIndicator()
                ConnectedAccess.NEEDS_APPROVAL -> Text("Ask your team administrator to authorize this account, then check again.")
                ConnectedAccess.UNAVAILABLE -> Text("Team access could not be verified. Check your connection or ask your team administrator.")
                ConnectedAccess.APPROVED -> Unit
            }
            if (status != ConnectedAccess.CHECKING) Button(onClick = { attempt++ }) { Text("Check again") }
            androidx.compose.material3.TextButton(onClick = onLeave) { Text("Return to Self-managed") }
        }
    }
}

@Composable
private fun NurseFlowAppRoot(session: CloudSession, theme: String, updateTheme: (Boolean?) -> Unit) {
    val currentUserId = session.uid
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val viewModel: NurseFlowViewModel = viewModel(
        viewModelStoreOwner = session,
        factory = viewModelFactory {
            initializer {
                val repo = NurseFlowRepository(context.applicationContext)
                val aiScanner = RosterAiScannerService()
                NurseFlowViewModel(repo, aiScanner, currentUserId)
            }
        }
    )

    val darkOverride = when (theme) { "Dark", "AMOLED" -> true; "Light" -> false; else -> null }

    CompositionLocalProvider {
        val profileState by viewModel.profileState.collectAsStateWithLifecycle()
        val effectiveRole by viewModel.effectiveRole.collectAsStateWithLifecycle()
        val previewRoleOverride by viewModel.previewRoleOverride.collectAsStateWithLifecycle()
        val selectedMonthKey by viewModel.selectedMonthKey.collectAsStateWithLifecycle()
        val activePeriod by viewModel.activePeriod.collectAsStateWithLifecycle()
        val usePeriodCycleView by viewModel.usePeriodCycleView.collectAsStateWithLifecycle()
        val undoStack by viewModel.undoStack.collectAsStateWithLifecycle()
        val redoStack by viewModel.redoStack.collectAsStateWithLifecycle()
        val monthlySummaryUnitMode by viewModel.monthlySummaryUnitMode.collectAsStateWithLifecycle()
        val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
        val scannerState by viewModel.scannerState.collectAsStateWithLifecycle()

        val departmentsState by viewModel.departmentsState.collectAsStateWithLifecycle()
        val clinicalDepartments by viewModel.clinicalDepartmentsState.collectAsStateWithLifecycle()
        val customLeavesState by viewModel.customLeavesState.collectAsStateWithLifecycle()
        val backupManifestsState by viewModel.backupManifestsState.collectAsStateWithLifecycle()
        val staffState by viewModel.staffState.collectAsStateWithLifecycle()
        val shiftDictState by viewModel.shiftDictionaryState.collectAsStateWithLifecycle()
        val leaveCatsState by viewModel.leaveCategoriesState.collectAsStateWithLifecycle()
        val rostersState by viewModel.rostersState.collectAsStateWithLifecycle()
        val dutiesState by viewModel.dutyEntriesState.collectAsStateWithLifecycle()
        val exchangesState by viewModel.shiftExchangesState.collectAsStateWithLifecycle()
        val overtimeState by viewModel.overtimeState.collectAsStateWithLifecycle()
        val leaveBalancesState by viewModel.leaveBalancesState.collectAsStateWithLifecycle()
        val leaveRequestsState by viewModel.leaveRequestsState.collectAsStateWithLifecycle()
        val reconciliationsState by viewModel.reconciliationsState.collectAsStateWithLifecycle()
        val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
        val auditLogsState by viewModel.auditLogsState.collectAsStateWithLifecycle()
        val supportConfigState by viewModel.supportConfigState.collectAsStateWithLifecycle()
        val conflicts by viewModel.conflictsState.collectAsStateWithLifecycle()

        val snackbarHostState = remember { SnackbarHostState() }
        LaunchedEffect(snackbarMessage) {
            snackbarMessage?.let { msg ->
                snackbarHostState.showSnackbar(msg)
                viewModel.clearSnackbar()
            }
        }

        var currentDestination by remember { mutableStateOf(NurseFlowDestination.HOME) }
        var showSettingsScreen by remember { mutableStateOf(false) }

        BackHandler(enabled = showSettingsScreen || currentDestination != NurseFlowDestination.HOME) {
            if (showSettingsScreen) {
                showSettingsScreen = false
            } else {
                currentDestination = NurseFlowDestination.HOME
            }
        }

        val loadedProfile = (profileState as? UiState.Success)?.data
        val profile = loadedProfile ?: UserProfile(
            id = currentUserId,
            userId = currentUserId,
            displayName = session.displayName ?: "Staff Member",
            email = session.email.orEmpty(),
            role = UserRole.NURSE.name,
            operatingMode = OperatingMode.PERSONAL.name,
            departmentName = "",
            employeeCode = ""
        )
        val departments = (departmentsState as? UiState.Success)?.data.orEmpty()
        val customLeaves = (customLeavesState as? UiState.Success)?.data.orEmpty()
        val backupManifests = (backupManifestsState as? UiState.Success)?.data.orEmpty()
        val staffList = (staffState as? UiState.Success)?.data.orEmpty()
        val shiftDict = (shiftDictState as? UiState.Success)?.data.orEmpty()
        val leaveCats = (leaveCatsState as? UiState.Success)?.data.orEmpty()
        val rosters = (rostersState as? UiState.Success)?.data.orEmpty()
        val rawDuties = (dutiesState as? UiState.Success)?.data.orEmpty()
        val activeDuties = remember(rawDuties) { rawDuties.filter { !it.deleted } }
        val exchanges = (exchangesState as? UiState.Success)?.data.orEmpty()
        val rawOvertime = (overtimeState as? UiState.Success)?.data.orEmpty()
        val activeOvertime = remember(rawOvertime) { rawOvertime.filter { !it.deleted } }
        val leaveBalances = (leaveBalancesState as? UiState.Success)?.data.orEmpty()
        val leaveRequests = (leaveRequestsState as? UiState.Success)?.data.orEmpty()
        val reconciliations = (reconciliationsState as? UiState.Success)?.data.orEmpty()
        val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
        val auditLogs = (auditLogsState as? UiState.Success)?.data.orEmpty()
        val supportConfig = (supportConfigState as? UiState.Success)?.data ?: SupportConfig()

        // Schedule Android local pre-shift reminders honoring quiet hours whenever duties or reminder settings change
        LaunchedEffect(
            profile.userId,
            profile.remindUpcomingDuties,
            profile.remindUpcomingLeadMinutes,
            profile.quietHoursEnabled,
            profile.quietHoursStart,
            profile.quietHoursEnd,
            activeDuties
        ) {
            if (profile.userId.isNotBlank() && profile.remindUpcomingDuties && activeDuties.isNotEmpty()) {
                ReminderEngine.scheduleUpcomingDutyReminders(context.applicationContext, profile, activeDuties)
            }
        }

        val periodDuties = remember(activeDuties, selectedMonthKey, activePeriod, usePeriodCycleView) {
            activeDuties.filter {
                if (usePeriodCycleView) {
                    it.date >= activePeriod.startDate && it.date <= activePeriod.endDate
                } else {
                    it.monthKey == selectedMonthKey || it.date.startsWith(selectedMonthKey)
                }
            }
        }
        val periodOt = remember(activeOvertime, selectedMonthKey, activePeriod, usePeriodCycleView) {
            activeOvertime.filter {
                if (usePeriodCycleView) {
                    it.date >= activePeriod.startDate && it.date <= activePeriod.endDate
                } else {
                    it.monthKey == selectedMonthKey || it.date.startsWith(selectedMonthKey)
                }
            }
        }
        val personalStats = remember(periodDuties, periodOt, currentUserId) {
            viewModel.computeStats(
                duties = periodDuties.filter { it.nurseId == currentUserId },
                overtime = periodOt.filter { it.nurseId == currentUserId }
            )
        }
        val departmentStats = remember(periodDuties, periodOt) {
            viewModel.computeStats(duties = periodDuties, overtime = periodOt)
        }

        val cachedOvertimeDeptId = remember(profile.lastSelectedOvertimeDeptId, currentUserId) {
            viewModel.readCachedOvertimeDeptId(context)
        }

        when {
            loadedProfile != null && !loadedProfile.onboardingCompleted -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    OnboardingScreen(
                        clinicalDepartments = clinicalDepartments,
                        onComplete = { mode, hospitalName, deptId, deptName ->
                            viewModel.completeOnboarding(mode, hospitalName, deptId, deptName)
                        }
                    )
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    )
                }
            }

            showSettingsScreen -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    SettingsScreen(
                        profile = profile,
                        activePeriod = activePeriod,
                        darkThemeOverride = darkOverride,
                        shiftDictionary = shiftDict,
                        customLeaves = customLeaves,
                        backupManifests = backupManifests,
                        supportConfig = supportConfig,
                        onBack = { showSettingsScreen = false },
                        onSetDarkTheme = updateTheme,
                        onUpdateProfileSettings = viewModel::updateProfileSettings,
                        onSavePersonalShiftCode = viewModel::savePersonalShiftCode,
                        onDeletePersonalShiftCode = viewModel::deletePersonalShiftCode,
                        onSaveCustomColorConfig = viewModel::saveCustomColorConfig,
                        onResetColorsToDefault = viewModel::resetColorsToDefault,
                        onSaveCustomLeave = viewModel::saveCustomLeave,
                        onDeleteCustomLeave = viewModel::deleteCustomLeave,
                        onCreateManualBackup = viewModel::createManualBackup,
                        onRestoreCloudBackup = viewModel::restoreBackup,
                        onTogglePinBackup = viewModel::togglePinBackup,
                        onDeleteBackup = viewModel::deleteBackup,
                        onExportLocalNfBackup = { viewModel.exportLocalNfBackup(context) },
                        onImportLocalNfBackup = { uri, mode -> viewModel.importLocalNfBackup(context, uri, mode) },
                        onExportPersonalDataJson = { viewModel.exportPersonalDataJson(context) },
                        onShowMessage = viewModel::showMessage
                    )
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    )
                }
            }

            else -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavigationRail = maxWidth >= 600.dp

                    Scaffold(
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (!useNavigationRail) {
                                NavigationBar {
                                    NurseFlowDestination.entries.forEach { dest ->
                                        NavigationBarItem(
                                            selected = currentDestination == dest,
                                            onClick = {
                                                if (profile.hapticsEnabled && currentDestination != dest) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                currentDestination = dest
                                            },
                                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                                            label = { Text(dest.label, maxLines = 1) },
                                            modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (useNavigationRail) {
                                NavigationRail(
                                    modifier = Modifier.fillMaxHeight(),
                                    header = {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
                                        ) {
                                            NurseFlowBrandMark(badgeSize = 38.dp, showWordmark = false)
                                            Spacer(Modifier.height(4.dp))
                                        }
                                    }
                                ) {
                                    NurseFlowDestination.entries.forEach { dest ->
                                        NavigationRailItem(
                                            selected = currentDestination == dest,
                                            onClick = {
                                                if (profile.hapticsEnabled && currentDestination != dest) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                currentDestination = dest
                                            },
                                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                                            label = { Text(dest.label, maxLines = 1) },
                                            modifier = Modifier.testTag("rail_${dest.name.lowercase()}")
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                if (profileState is UiState.Loading && departments.isEmpty() && activeDuties.isEmpty()) {
                                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                                } else {
                                    AnimatedContent(
                                        targetState = currentDestination,
                                        transitionSpec = {
                                            fadeIn(animationSpec = tween(180)) togetherWith
                                                fadeOut(animationSpec = tween(140))
                                        },
                                        label = "main_tab_transition"
                                    ) { destination ->
                                        when (destination) {
                                            NurseFlowDestination.HOME -> HomeScreen(
                                                profile = profile,
                                                effectiveRole = effectiveRole,
                                                currentUserId = currentUserId,
                                                duties = activeDuties,
                                                exchanges = exchanges,
                                                overtime = activeOvertime,
                                                leaveRequests = leaveRequests,
                                                conflicts = conflicts,
                                                notifications = notifications,
                                                personalStats = personalStats,
                                                departmentStats = departmentStats,
                                                onNavigateCalendar = { currentDestination = NurseFlowDestination.CALENDAR },
                                                onNavigateRosterScanner = { currentDestination = NurseFlowDestination.ROSTER },
                                                onNavigateOvertime = { currentDestination = NurseFlowDestination.OVERTIME },
                                                onNavigateAdminHub = { currentDestination = NurseFlowDestination.PROFILE },
                                                onOpenSettings = { showSettingsScreen = true },
                                                onLoadSampleData = viewModel::loadSampleHospitalData,
                                                onMarkNotificationRead = viewModel::markNotificationRead
                                            )

                                            NurseFlowDestination.CALENDAR -> CalendarScreen(
                                                currentUserId = currentUserId,
                                                profile = profile,
                                                effectiveRole = effectiveRole,
                                                duties = activeDuties,
                                                staffList = staffList,
                                                departments = departments,
                                                shiftDictionary = shiftDict,
                                                customLeaves = customLeaves,
                                                conflicts = conflicts,
                                                selectedMonthKey = selectedMonthKey,
                                                activePeriod = activePeriod,
                                                usePeriodCycleView = usePeriodCycleView,
                                                undoStack = undoStack,
                                                redoStack = redoStack,
                                                monthlySummaryUnitMode = monthlySummaryUnitMode,
                                                onMonthChanged = viewModel::setMonthKey,
                                                onStepPeriod = viewModel::stepActivePeriod,
                                                onTogglePeriodCycleView = viewModel::togglePeriodCycleView,
                                                onToggleSummaryUnitMode = viewModel::toggleMonthlySummaryUnitMode,
                                                onPaintDate = viewModel::paintDateCell,
                                                onConfirmDuty = viewModel::confirmDuty,
                                                onSubmitShiftExchange = viewModel::submitShiftExchange,
                                                onCreateQuickDuty = viewModel::createQuickDuty,
                                                onDuplicateDuty = viewModel::duplicateDuty,
                                                onApplyQuickDutyChange = viewModel::applyQuickDutyChange,
                                                onMarkDutyActualStatus = viewModel::markDutyActualStatus,
                                                onRemovePlannedDuty = viewModel::removePlannedDuty,
                                                onUndoQuickDutyChange = viewModel::undoLastQuickDutyChange,
                                                onRedoQuickDutyChange = viewModel::redoLastQuickDutyChange,
                                                onSubmitOvertimeFromDuty = { date, start, end, hrs, reason, dept ->
                                                    viewModel.submitOvertime(
                                                        date = date,
                                                        startTime = start,
                                                        endTime = end,
                                                        durationHours = hrs,
                                                        reason = reason,
                                                        supportingNotes = "Logged from Calendar Duty",
                                                        attachmentName = "",
                                                        department = dept
                                                    )
                                                }
                                            )

                                            NurseFlowDestination.ROSTER -> RosterScreen(
                                                currentUserId = currentUserId,
                                                effectiveRole = effectiveRole,
                                                operatingMode = profile.operatingModeEnum,
                                                activePeriod = activePeriod,
                                                scannerState = scannerState,
                                                rosters = rosters,
                                                duties = activeDuties,
                                                exchanges = exchanges,
                                                reconciliations = reconciliations,
                                                conflicts = conflicts,
                                                departments = departments,
                                                staffList = staffList,
                                                selectedMonthKey = selectedMonthKey,
                                                onLoadDocument = viewModel::loadRosterDocument,
                                                onAnalyzeWithGemini = viewModel::analyzeLoadedDocumentWithGemini,
                                                onSelectScannedEmployeeRow = viewModel::selectScannedEmployeeRow,
                                                onSelectScannedEntry = viewModel::selectScannedEntry,
                                                onUpdateScannedEntry = viewModel::updateScannedEntry,
                                                onDeleteScannedEntry = viewModel::deleteScannedEntry,
                                                onUpdateDraftPeriod = viewModel::updateDraftPeriod,
                                                onConfirmScannerToggle = viewModel::setAdminConfirmedScanner,
                                                onSaveAndPublishScanner = viewModel::saveAndPublishScannedRoster,
                                                onDeleteRetainedScannerFile = { viewModel.deleteRetainedScannerPhoto(context) },
                                                onClearScanner = viewModel::clearScanner,
                                                onNavigateToPaintCalendar = { currentDestination = NurseFlowDestination.CALENDAR },
                                                onPublishDraftRoster = viewModel::publishDraftRoster,
                                                onRespondAsPeer = viewModel::respondAsPeer,
                                                onReviewExchangeAsSupervisor = viewModel::reviewExchangeAsSupervisor,
                                                onDecideExchangeAsAdmin = viewModel::decideExchangeAsAdmin,
                                                onCancelExchange = viewModel::cancelExchange,
                                                onSubmitReconciliation = viewModel::submitReconciliation,
                                                onReviewReconciliation = viewModel::reviewReconciliation
                                            )

                                            NurseFlowDestination.OVERTIME -> OvertimeAndLeaveScreen(
                                                currentUserId = currentUserId,
                                                profile = profile,
                                                effectiveRole = effectiveRole,
                                                selectedMonthKey = selectedMonthKey,
                                                departments = departments,
                                                clinicalDepartments = clinicalDepartments,
                                                customLeaves = customLeaves,
                                                cachedOvertimeDeptId = cachedOvertimeDeptId,
                                                overtimeRecords = activeOvertime,
                                                leaveCategories = leaveCats,
                                                leaveBalances = leaveBalances,
                                                leaveRequests = leaveRequests,
                                                onSelectOvertimeDept = { opt ->
                                                    viewModel.persistOvertimeDepartmentSelection(context, opt)
                                                },
                                                onAddCustomDepartment = { name, code ->
                                                    viewModel.addCustomOvertimeDepartment(context, name, code)
                                                },
                                                onSubmitOvertime = viewModel::submitOvertime,
                                                onVerifyOvertimeAsSupervisor = viewModel::verifyOvertimeAsSupervisor,
                                                onDecideOvertimeAsAdmin = viewModel::decideOvertimeAsAdmin,
                                                onSubmitLeaveRequest = viewModel::submitLeaveRequest,
                                                onVerifyLeaveAsSupervisor = viewModel::verifyLeaveAsSupervisor,
                                                onDecideLeaveAsAdmin = viewModel::decideLeaveAsAdmin
                                            )

                                            NurseFlowDestination.PROFILE -> ProfileAndAdminScreen(
                                                profile = profile,
                                                effectiveRole = effectiveRole,
                                                previewRoleOverride = previewRoleOverride,
                                                darkThemeOverride = darkOverride,
                                                selectedMonthKey = selectedMonthKey,
                                                activePeriod = activePeriod,
                                                supportConfig = supportConfig,
                                                departments = departments,
                                                staffList = staffList,
                                                shiftDictionary = shiftDict,
                                                leaveCategories = leaveCats,
                                                duties = activeDuties,
                                                overtimeRecords = activeOvertime,
                                                auditLogs = auditLogs,
                                                personalStats = personalStats,
                                                onSetPreviewRole = viewModel::setPreviewRole,
                                                onSetDarkTheme = updateTheme,
                                                onLoadSampleHospitalData = viewModel::loadSampleHospitalData,
                                                onUpdateProfileSettings = viewModel::updateProfileSettings,
                                                onSavePersonalShiftCode = { c, l, cat, s, e, h ->
                                                    viewModel.savePersonalShiftCode(c, l, cat, s, e, h)
                                                },
                                                onDeletePersonalShiftCode = viewModel::deletePersonalShiftCode,
                                                onSaveStaffMember = viewModel::saveStaffMember,
                                                onSaveDepartment = viewModel::saveDepartment,
                                                onSaveShiftCode = viewModel::saveShiftCode,
                                                onSaveLeaveCategory = viewModel::saveLeaveCategory,
                                                onAdjustLeaveBalance = viewModel::adjustLeaveBalance,
                                                onSaveSupportConfig = viewModel::saveSupportConfig,
                                                onSubmitSupportFeedback = viewModel::submitSupportFeedback,
                                                onSendPasswordReset = viewModel::sendPasswordResetEmail,
                                                onRequestAccountDeletion = viewModel::requestAccountDeletion,
                                                onExportPersonalDataJson = { viewModel.exportPersonalDataJson(context) },
                                                onComputeStats = viewModel::computeStats,
                                                onExportReport = { asPdf, title, reportDuties, reportOt, periodLabel ->
                                                    viewModel.exportReport(context, asPdf, title, reportDuties, reportOt, periodLabel)
                                                },
                                                onOpenSettings = { showSettingsScreen = true },
                                                onShowMessage = viewModel::showMessage
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
