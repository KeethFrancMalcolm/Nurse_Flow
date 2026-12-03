package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.domain.RosterPeriodCalculator
import com.example.domain.ShiftCombinationEngine
import com.example.model.ActualDutyStatus
import com.example.model.CalendarColorConfig
import com.example.model.ConflictWarning
import com.example.model.CustomLeaveType
import com.example.model.Department
import com.example.model.DutyEntry
import com.example.model.MonthlySummaryMetrics
import com.example.model.OperatingMode
import com.example.model.RosterCycleType
import com.example.model.RosterPeriod
import com.example.model.ShiftDictionaryItem
import com.example.model.ShiftType
import com.example.model.StaffDirectoryMember
import com.example.model.UndoableDutyAction
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ShiftPillBadge
import com.example.ui.components.SplitShiftTileBackground
import com.example.ui.components.resolveSplitColorsForCodes
import com.example.ui.components.splitTextForegroundColor
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

enum class CalendarViewMode(val label: String) {
    MONTH("Month"),
    WEEK("Week"),
    DAY("Daily"),
    LIST("List")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    currentUserId: String,
    profile: UserProfile,
    effectiveRole: UserRole,
    duties: List<DutyEntry>,
    staffList: List<StaffDirectoryMember>,
    departments: List<Department>,
    shiftDictionary: List<ShiftDictionaryItem>,
    customLeaves: List<CustomLeaveType>,
    conflicts: List<ConflictWarning>,
    selectedMonthKey: String,
    activePeriod: RosterPeriod,
    usePeriodCycleView: Boolean,
    undoStack: List<UndoableDutyAction>,
    redoStack: List<UndoableDutyAction>,
    monthlySummaryUnitMode: Boolean,
    onMonthChanged: (String) -> Unit,
    onStepPeriod: (Long) -> Unit,
    onTogglePeriodCycleView: (Boolean) -> Unit,
    onToggleSummaryUnitMode: (Boolean) -> Unit,
    onPaintDate: (String, String, List<DutyEntry>) -> Unit,
    onConfirmDuty: (String, String) -> Unit,
    onSubmitShiftExchange: (DutyEntry, StaffDirectoryMember?, String, ShiftType, String) -> Unit,
    onCreateQuickDuty: (String, String, ShiftType, String, String, Double, Boolean, String, String) -> Unit,
    onDuplicateDuty: (DutyEntry, String, String) -> Unit,
    onApplyQuickDutyChange: (DutyEntry, String, String, ShiftType, String, String, Double, Boolean, String) -> Unit,
    onMarkDutyActualStatus: (DutyEntry, Boolean, String) -> Unit,
    onRemovePlannedDuty: (DutyEntry) -> Unit,
    onUndoQuickDutyChange: () -> Unit,
    onRedoQuickDutyChange: () -> Unit,
    onSubmitOvertimeFromDuty: (String, String, String, Double, String, Department) -> Unit
) {
    val darkTheme = isSystemInDarkTheme()
    val haptics = LocalHapticFeedback.current
    val isPersonalMode = profile.operatingModeEnum == OperatingMode.PERSONAL

    val initialView = remember(profile.preferredCalendarView) {
        try {
            CalendarViewMode.valueOf(profile.preferredCalendarView)
        } catch (_: Exception) {
            CalendarViewMode.MONTH
        }
    }
    var viewMode by remember(initialView) { mutableStateOf(initialView) }
    var showTeamDuties by remember(effectiveRole, isPersonalMode) {
        mutableStateOf(!isPersonalMode && effectiveRole != UserRole.NURSE)
    }
    var selectedDeptFilter by remember { mutableStateOf<String?>(null) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }

    // Paint Mode & Drag-Drop state
    var paintModeEnabled by remember { mutableStateOf(false) }
    var duplicateDragMode by remember { mutableStateOf(false) }
    var selectedPaletteItem by remember { mutableStateOf<PaletteShiftItem?>(null) }
    var isDragPainting by remember { mutableStateOf(false) }
    var showConflictDetails by remember { mutableStateOf(false) }
    var activeDrag by remember { mutableStateOf<ActiveCalendarDrag?>(null) }
    var pendingDropAction by remember { mutableStateOf<PendingQuickDropAction?>(null) }
    var rootTopLeft by remember { mutableStateOf(Offset.Zero) }
    val cellBounds = remember { mutableStateMapOf<String, Rect>() }

    // Sheet & secondary dialog states
    var inspectedDuty by remember { mutableStateOf<DutyEntry?>(null) }
    var exchangeTargetDuty by remember { mutableStateOf<DutyEntry?>(null) }
    var overtimeTargetDuty by remember { mutableStateOf<DutyEntry?>(null) }

    val paletteItems = remember(shiftDictionary, customLeaves) {
        buildPaletteItems(shiftDictionary, customLeaves)
    }
    val currentYm = remember(selectedMonthKey) {
        try { YearMonth.parse(selectedMonthKey) } catch (_: Exception) { YearMonth.now() }
    }
    val hasCustomPeriodCycle = activePeriod.cycleType != RosterCycleType.CALENDAR_MONTH

    val activeDuties = remember(duties) { duties.filter { !it.deleted } }

    val filteredDuties = remember(
        activeDuties,
        currentUserId,
        showTeamDuties,
        selectedDeptFilter,
        currentYm,
        activePeriod,
        usePeriodCycleView,
        isPersonalMode
    ) {
        activeDuties.filter { d ->
            val ownerMatch = if (showTeamDuties && !isPersonalMode) true else d.nurseId == currentUserId
            val deptMatch = selectedDeptFilter == null || d.departmentId == selectedDeptFilter
            val dateMatch = if (usePeriodCycleView) {
                d.date >= activePeriod.startDate && d.date <= activePeriod.endDate
            } else {
                d.monthKey == currentYm.toString() || d.date.startsWith(currentYm.toString())
            }
            ownerMatch && deptMatch && dateMatch
        }.sortedBy { it.date }
    }
    val dutiesByDate = remember(filteredDuties) { filteredDuties.groupBy { it.date } }

    // Monthly summary always reflects user's own duties for the active period/month
    val ownPeriodDuties = remember(filteredDuties, currentUserId) {
        filteredDuties.filter { it.nurseId == currentUserId }
    }
    val monthlySummary = remember(ownPeriodDuties, monthlySummaryUnitMode) {
        ShiftCombinationEngine.computeMonthlySummary(ownPeriodDuties, monthlySummaryUnitMode)
    }

    val periodConflicts = remember(conflicts, currentYm, activePeriod, usePeriodCycleView) {
        conflicts.filter { c ->
            if (usePeriodCycleView) {
                c.date >= activePeriod.startDate && c.date <= activePeriod.endDate
            } else {
                c.date.startsWith(currentYm.toString())
            }
        }
    }

    val hoveredDropDate = remember(activeDrag, cellBounds.toMap()) {
        val pos = activeDrag?.pointerRootOffset ?: return@remember null
        cellBounds.entries.firstOrNull { (_, rect) -> rect.contains(pos) }?.key
    }

    fun finishActiveDrag() {
        val drag = activeDrag
        activeDrag = null
        if (drag == null) return
        val dropDate = cellBounds.entries.firstOrNull { (_, rect) ->
            rect.contains(drag.pointerRootOffset)
        }?.key ?: return

        val targetOwnDuty = dutiesByDate[dropDate].orEmpty().firstOrNull { it.nurseId == currentUserId }
        when (drag) {
            is ActiveCalendarDrag.FromPalette -> {
                if (paintModeEnabled && !drag.item.isEraser) {
                    if (profile.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPaintDate(dropDate, drag.item.code, dutiesByDate[dropDate].orEmpty())
                } else {
                    pendingDropAction = PendingQuickDropAction.PaletteOntoDate(
                        paletteItem = drag.item,
                        targetDate = dropDate,
                        existingDuty = targetOwnDuty
                    )
                }
            }
            is ActiveCalendarDrag.FromDuty -> {
                if (!drag.duplicateMode && drag.duty.date == dropDate) return
                pendingDropAction = PendingQuickDropAction.DutyOntoDate(
                    sourceDuty = drag.duty,
                    targetDate = dropDate,
                    targetExistingDuty = targetOwnDuty,
                    duplicate = drag.duplicateMode
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootTopLeft = it.boundsInRoot().topLeft },
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            userScrollEnabled = !isDragPainting && activeDrag == null,
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Period/Month Navigator
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Duty Calendar",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (usePeriodCycleView) {
                                activePeriod.label
                            } else {
                                "${currentYm.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${currentYm.year}"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (usePeriodCycleView) {
                                    onStepPeriod(-1L)
                                } else {
                                    val prev = currentYm.minusMonths(1)
                                    onMonthChanged(prev.toString())
                                    selectedDate = prev.atDay(1)
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("calendar_prev_month")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous period")
                        }
                        IconButton(
                            onClick = {
                                if (usePeriodCycleView) {
                                    onStepPeriod(1L)
                                } else {
                                    val next = currentYm.plusMonths(1)
                                    onMonthChanged(next.toString())
                                    selectedDate = next.atDay(1)
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("calendar_next_month")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next period")
                        }
                    }
                }
            }

            // View Mode Segmented Switcher
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CalendarViewMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = viewMode == mode,
                            onClick = { viewMode = mode },
                            shape = SegmentedButtonDefaults.itemShape(idx, CalendarViewMode.entries.size),
                            modifier = Modifier.testTag("calendar_mode_${mode.name.lowercase()}")
                        ) {
                            Text(mode.label, maxLines = 1)
                        }
                    }
                }
            }

            // Paint Mode Toolbar + Brush Palette + Undo/Redo + Done
            item {
                QuickEditToolbarAndPalette(
                    paintModeEnabled = paintModeEnabled,
                    duplicateDragMode = duplicateDragMode,
                    selectedPaletteItem = selectedPaletteItem,
                    paletteItems = paletteItems,
                    colorConfig = profile.colorConfig,
                    undoStack = undoStack,
                    redoStack = redoStack,
                    onTogglePaintMode = { enabled ->
                        paintModeEnabled = enabled
                        if (!enabled) {
                            selectedPaletteItem = null
                            isDragPainting = false
                        } else if (selectedPaletteItem == null) {
                            selectedPaletteItem = paletteItems.firstOrNull()
                        }
                    },
                    onToggleDuplicateDragMode = { duplicateDragMode = it },
                    onSelectPaletteItem = { selectedPaletteItem = it },
                    onStartPaletteDrag = { item, pos ->
                        activeDrag = ActiveCalendarDrag.FromPalette(item, pos)
                    },
                    onUpdateDragOffset = { pos ->
                        activeDrag = when (val cur = activeDrag) {
                            is ActiveCalendarDrag.FromPalette -> cur.copy(pointerRootOffset = pos)
                            is ActiveCalendarDrag.FromDuty -> cur.copy(pointerRootOffset = pos)
                            null -> null
                        }
                    },
                    onFinishDrag = { finishActiveDrag() },
                    onCancelDrag = { activeDrag = null },
                    onUndo = onUndoQuickDutyChange,
                    onRedo = onRedoQuickDutyChange
                )
            }

            // Non-blocking conflict warning banner
            if (periodConflicts.isNotEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showConflictDetails = !showConflictDetails }
                            .testTag("calendar_conflict_banner")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Rounded.WarningAmber,
                                        contentDescription = "Schedule notice",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "${periodConflicts.size} schedule warning(s) detected (tap to ${if (showConflictDetails) "hide" else "review"})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                            if (showConflictDetails) {
                                periodConflicts.take(4).forEach { w ->
                                    Text(
                                        text = "• ${w.date}: ${w.message}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Scope, Period Cycle Toggle & Department Filter Chips
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!isPersonalMode) {
                        FilterChip(
                            selected = !showTeamDuties,
                            onClick = { showTeamDuties = false },
                            label = { Text("My Shifts") },
                            modifier = Modifier.testTag("calendar_filter_mine")
                        )
                        FilterChip(
                            selected = showTeamDuties,
                            onClick = { showTeamDuties = true },
                            label = { Text("Department Team") },
                            modifier = Modifier.testTag("calendar_filter_team")
                        )
                    }
                    if (hasCustomPeriodCycle) {
                        FilterChip(
                            selected = usePeriodCycleView,
                            onClick = { onTogglePeriodCycleView(!usePeriodCycleView) },
                            label = { Text(if (usePeriodCycleView) "Roster Cycle" else "Calendar Month") },
                            modifier = Modifier.testTag("calendar_cycle_toggle")
                        )
                    }
                    if (!isPersonalMode && showTeamDuties) {
                        departments.forEach { dept ->
                            FilterChip(
                                selected = selectedDeptFilter == dept.id,
                                onClick = {
                                    selectedDeptFilter = if (selectedDeptFilter == dept.id) null else dept.id
                                },
                                label = { Text(dept.code) }
                            )
                        }
                    }
                }
            }

            // Main Calendar Surface based on View Mode
            when (viewMode) {
                CalendarViewMode.MONTH -> {
                    item {
                        PeriodOrMonthGridCard(
                            yearMonth = currentYm,
                            activePeriod = activePeriod,
                            usePeriodCycleView = usePeriodCycleView,
                            firstDayOfWeekPref = profile.firstDayOfWeek,
                            selectedDate = selectedDate,
                            hoveredDropDate = hoveredDropDate,
                            paintModeEnabled = paintModeEnabled,
                            selectedBrush = selectedPaletteItem,
                            duplicateDragMode = duplicateDragMode,
                            currentUserId = currentUserId,
                            colorConfig = profile.colorConfig,
                            dutiesByDate = dutiesByDate,
                            darkTheme = darkTheme,
                            cellBounds = cellBounds,
                            onCellBoundsChanged = { dateStr, rect -> cellBounds[dateStr] = rect },
                            onDragPaintingChanged = { painting -> isDragPainting = painting },
                            onPaintCell = { dateStr ->
                                val brush = selectedPaletteItem ?: return@PeriodOrMonthGridCard
                                if (profile.hapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onPaintDate(dateStr, brush.code, dutiesByDate[dateStr].orEmpty())
                            },
                            onSelectDate = { date ->
                                selectedDate = date
                                val dateStr = date.toString()
                                val brush = selectedPaletteItem
                                if (paintModeEnabled && brush != null) {
                                    if (profile.hapticsEnabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onPaintDate(dateStr, brush.code, dutiesByDate[dateStr].orEmpty())
                                } else {
                                    val dayList = dutiesByDate[dateStr].orEmpty()
                                    if (dayList.size == 1) inspectedDuty = dayList.first()
                                }
                            },
                            onStartDutyDrag = { duty, rootPos ->
                                activeDrag = ActiveCalendarDrag.FromDuty(duty, duplicateDragMode, rootPos)
                            },
                            onUpdateDutyDrag = { rootPos ->
                                val cur = activeDrag as? ActiveCalendarDrag.FromDuty
                                if (cur != null) activeDrag = cur.copy(pointerRootOffset = rootPos)
                            },
                            onFinishDutyDrag = { finishActiveDrag() },
                            onCancelDutyDrag = { activeDrag = null }
                        )
                    }
                    item {
                        DayDutiesHeaderAndList(
                            date = selectedDate,
                            dayDuties = dutiesByDate[selectedDate.toString()].orEmpty(),
                            timeFormat24h = profile.timeFormat24h,
                            colorConfig = profile.colorConfig,
                            paintModeEnabled = paintModeEnabled,
                            onAddQuickDuty = {
                                val fallback = selectedPaletteItem ?: paletteItems.first()
                                pendingDropAction = PendingQuickDropAction.PaletteOntoDate(
                                    paletteItem = fallback,
                                    targetDate = selectedDate.toString(),
                                    existingDuty = null
                                )
                            },
                            onInspect = { inspectedDuty = it }
                        )
                    }
                }

                CalendarViewMode.WEEK -> {
                    val weekStart = selectedDate.minusDays((selectedDate.dayOfWeek.value - 1).toLong())
                    val weekDays = (0L until 7L).map { weekStart.plusDays(it) }
                    item {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Week of ${weekDays.first()} – ${weekDays.last()}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Row {
                                TextButton(onClick = { selectedDate = selectedDate.minusWeeks(1) }) { Text("Prev") }
                                TextButton(onClick = { selectedDate = selectedDate.plusWeeks(1) }) { Text("Next") }
                            }
                        }
                    }
                    items(weekDays, key = { it.toString() }) { day ->
                        val dayDuties = dutiesByDate[day.toString()].orEmpty()
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = if (day == selectedDate) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                }
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "${day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} • $day",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Spacer(Modifier.height(6.dp))
                                if (dayDuties.isEmpty()) {
                                    Text(
                                        text = "No scheduled duties",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        dayDuties.forEach { d ->
                                            DutyListRowCard(
                                                duty = d,
                                                timeFormat24h = profile.timeFormat24h,
                                                colorConfig = profile.colorConfig,
                                                onClick = { inspectedDuty = d }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                CalendarViewMode.DAY -> {
                    item {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(onClick = { selectedDate = selectedDate.minusDays(1) }) { Text("Prev Day") }
                            Text(
                                text = "${selectedDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())}, $selectedDate",
                                style = MaterialTheme.typography.titleSmall
                            )
                            OutlinedButton(onClick = { selectedDate = selectedDate.plusDays(1) }) { Text("Next Day") }
                        }
                    }
                    val dayList = dutiesByDate[selectedDate.toString()].orEmpty()
                    if (dayList.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.CalendarMonth,
                                title = "No duties on $selectedDate",
                                subtitle = "Toggle Paint Mode to add shifts directly, or tap Add Duty below.",
                                actionLabel = "Add Duty",
                                onAction = {
                                    val fallback = selectedPaletteItem ?: paletteItems.first()
                                    pendingDropAction = PendingQuickDropAction.PaletteOntoDate(
                                        paletteItem = fallback,
                                        targetDate = selectedDate.toString(),
                                        existingDuty = null
                                    )
                                }
                            )
                        }
                    } else {
                        items(dayList, key = { it.id }) { d ->
                            DutyListRowCard(
                                duty = d,
                                timeFormat24h = profile.timeFormat24h,
                                colorConfig = profile.colorConfig,
                                onClick = { inspectedDuty = d }
                            )
                        }
                    }
                }

                CalendarViewMode.LIST -> {
                    if (filteredDuties.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.CalendarMonth,
                                title = "No duties for ${if (usePeriodCycleView) activePeriod.label else currentYm}",
                                subtitle = "Imported rosters or Paint Mode shifts will appear here."
                            )
                        }
                    } else {
                        items(filteredDuties, key = { it.id }) { d ->
                            DutyListRowCard(
                                duty = d,
                                timeFormat24h = profile.timeFormat24h,
                                colorConfig = profile.colorConfig,
                                onClick = { inspectedDuty = d }
                            )
                        }
                    }
                }
            }

            // Lower 9-Metric Monthly Summary Panel
            item {
                MonthlyCalendarSummaryCard(
                    summary = monthlySummary,
                    periodLabel = if (usePeriodCycleView) activePeriod.label else currentYm.toString(),
                    unitBreakdownMode = monthlySummaryUnitMode,
                    onToggleUnitMode = onToggleSummaryUnitMode
                )
            }

            // Semantic Shift Color Legend
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Duty & Leave Legend",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ShiftType.entries.forEach { st ->
                                ShiftPillBadge(
                                    shiftType = st,
                                    darkTheme = darkTheme,
                                    customConfig = profile.colorConfig
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating Drag Ghost Pill (for long-press palette or duty move/copy)
        activeDrag?.let { drag ->
            val (bg, fg) = drag.shiftType.colors(darkTheme, profile.colorConfig)
            val relOffset = drag.pointerRootOffset - rootTopLeft
            Surface(
                color = bg,
                shadowElevation = 10.dp,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .zIndex(50f)
                    .offset {
                        IntOffset(
                            x = (relOffset.x - 90f).roundToInt(),
                            y = (relOffset.y - 90f).roundToInt()
                        )
                    }
                    .border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium)
            ) {
                Text(
                    text = drag.label,
                    color = fg,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }

    pendingDropAction?.let { pending ->
        QuickDutyConfirmDialog(
            pendingAction = pending,
            operatingMode = profile.operatingModeEnum,
            onConfirmPaletteNew = { item, date, completed, reason ->
                onCreateQuickDuty(
                    date,
                    item.code,
                    item.shiftType,
                    item.startTime,
                    item.endTime,
                    item.durationHours,
                    completed,
                    reason,
                    "Paint Mode / Quick Edit"
                )
                pendingDropAction = null
            },
            onConfirmPaletteReplace = { existing, item, date, completed, reason ->
                onApplyQuickDutyChange(
                    existing,
                    date,
                    item.code,
                    item.shiftType,
                    item.startTime,
                    item.endTime,
                    item.durationHours,
                    completed,
                    reason
                )
                pendingDropAction = null
            },
            onConfirmMoveDuty = { src, targetDate, completed, reason ->
                onApplyQuickDutyChange(
                    src,
                    targetDate,
                    src.shiftCode,
                    src.shiftTypeEnum,
                    src.startTime,
                    src.endTime,
                    src.durationHours,
                    completed,
                    reason
                )
                pendingDropAction = null
            },
            onConfirmDuplicateDuty = { src, targetDate, reason ->
                onDuplicateDuty(src, targetDate, reason)
                pendingDropAction = null
            },
            onDismiss = { pendingDropAction = null }
        )
    }

    inspectedDuty?.let { duty ->
        QuickChangeBottomSheet(
            duty = duty,
            isOwnDuty = duty.nurseId == currentUserId,
            paletteItems = paletteItems.filterNot { it.isEraser },
            onMarkCompleted = { notes, completed ->
                onMarkDutyActualStatus(duty, completed, notes)
                inspectedDuty = null
            },
            onChangeShift = { paletteItem, targetDate, completed, reason ->
                onApplyQuickDutyChange(
                    duty,
                    targetDate,
                    paletteItem.code,
                    paletteItem.shiftType,
                    paletteItem.startTime,
                    paletteItem.endTime,
                    paletteItem.durationHours,
                    completed,
                    reason
                )
                inspectedDuty = null
            },
            onDuplicateToDate = { targetDate, reason ->
                onDuplicateDuty(duty, targetDate, reason)
                inspectedDuty = null
            },
            onRemovePlanned = {
                onRemovePlannedDuty(duty)
                inspectedDuty = null
            },
            onProposeExchange = {
                exchangeTargetDuty = duty
                inspectedDuty = null
            },
            onQuickRecordOvertime = {
                overtimeTargetDuty = duty
                inspectedDuty = null
            },
            onDismiss = { inspectedDuty = null }
        )
    }

    exchangeTargetDuty?.let { duty ->
        ProposeShiftExchangeDialog(
            duty = duty,
            colleagues = staffList.filter { it.staffUid != currentUserId && it.active },
            onSubmit = { targetNurse, proposedDate, proposedShift, reason ->
                onSubmitShiftExchange(duty, targetNurse, proposedDate, proposedShift, reason)
                exchangeTargetDuty = null
            },
            onDismiss = { exchangeTargetDuty = null }
        )
    }

    overtimeTargetDuty?.let { duty ->
        QuickOvertimeFromDutyDialog(
            duty = duty,
            onSubmit = { date, start, end, hrs, reason ->
                val dept = departments.firstOrNull { it.id == duty.departmentId }
                    ?: Department(
                        id = duty.departmentId.ifBlank { "std_other" },
                        name = duty.departmentName.ifBlank { if (isPersonalMode) "Other" else "Unit" }
                    )
                onSubmitOvertimeFromDuty(date, start, end, hrs, reason, dept)
                overtimeTargetDuty = null
            },
            onDismiss = { overtimeTargetDuty = null }
        )
    }
}

@Composable
private fun PeriodOrMonthGridCard(
    yearMonth: YearMonth,
    activePeriod: RosterPeriod,
    usePeriodCycleView: Boolean,
    firstDayOfWeekPref: String,
    selectedDate: LocalDate,
    hoveredDropDate: String?,
    paintModeEnabled: Boolean,
    selectedBrush: PaletteShiftItem?,
    duplicateDragMode: Boolean,
    currentUserId: String,
    colorConfig: CalendarColorConfig,
    dutiesByDate: Map<String, List<DutyEntry>>,
    darkTheme: Boolean,
    cellBounds: MutableMap<String, Rect>,
    onCellBoundsChanged: (String, Rect) -> Unit,
    onDragPaintingChanged: (Boolean) -> Unit,
    onPaintCell: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onStartDutyDrag: (DutyEntry, Offset) -> Unit,
    onUpdateDutyDrag: (Offset) -> Unit,
    onFinishDutyDrag: () -> Unit,
    onCancelDutyDrag: () -> Unit
) {
    val firstDow = when (firstDayOfWeekPref.uppercase()) {
        "SUNDAY" -> DayOfWeek.SUNDAY
        "SATURDAY" -> DayOfWeek.SATURDAY
        else -> DayOfWeek.MONDAY
    }
    val orderedDows = remember(firstDow) {
        (0L until 7L).map { firstDow.plus(it) }
    }
    val periodDates = remember(yearMonth, activePeriod, usePeriodCycleView) {
        if (usePeriodCycleView) {
            RosterPeriodCalculator.datesInRange(activePeriod.startDate, activePeriod.endDate)
        } else {
            (1..yearMonth.lengthOfMonth()).map { yearMonth.atDay(it) }
        }
    }
    val firstDate = periodDates.firstOrNull() ?: yearMonth.atDay(1)
    val startOffset = orderedDows.indexOf(firstDate.dayOfWeek).coerceAtLeast(0)
    val totalCells = ((startOffset + periodDates.size + 6) / 7) * 7

    var gridTopLeft by remember { mutableStateOf(Offset.Zero) }
    var lastDragPaintedDate by remember { mutableStateOf<String?>(null) }
    val latestOnPaintCell by rememberUpdatedState(onPaintCell)

    fun dateAtRootOffset(rootPos: Offset): String? {
        return cellBounds.entries.firstOrNull { (_, rect) -> rect.contains(rootPos) }?.key
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .padding(12.dp)
                .onGloballyPositioned { gridTopLeft = it.boundsInRoot().topLeft }
                .then(
                    if (paintModeEnabled && selectedBrush != null) {
                        Modifier.pointerInput(paintModeEnabled, selectedBrush.code, periodDates) {
                            detectDragGestures(
                                onDragStart = { localPos ->
                                    onDragPaintingChanged(true)
                                    lastDragPaintedDate = null
                                    val target = dateAtRootOffset(gridTopLeft + localPos)
                                    if (target != null) {
                                        lastDragPaintedDate = target
                                        latestOnPaintCell(target)
                                    }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val target = dateAtRootOffset(gridTopLeft + change.position)
                                    if (target != null && target != lastDragPaintedDate) {
                                        lastDragPaintedDate = target
                                        latestOnPaintCell(target)
                                    }
                                },
                                onDragEnd = {
                                    lastDragPaintedDate = null
                                    onDragPaintingChanged(false)
                                },
                                onDragCancel = {
                                    lastDragPaintedDate = null
                                    onDragPaintingChanged(false)
                                }
                            )
                        }
                    } else Modifier
                )
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                orderedDows.forEach { dow ->
                    Text(
                        text = dow.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            for (row in 0 until (totalCells / 7)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (col in 0 until 7) {
                        val slot = row * 7 + col - startOffset
                        if (slot in periodDates.indices) {
                            val date = periodDates[slot]
                            val dateStr = date.toString()
                            val dayDuties = dutiesByDate[dateStr].orEmpty()
                            val firstDuty = dayDuties.firstOrNull()
                            val ownDuty = dayDuties.firstOrNull { it.nurseId == currentUserId }
                            val isSelected = date == selectedDate
                            val isHoveredDrop = dateStr == hoveredDropDate
                            val isToday = date == LocalDate.now()

                            val splitColors = if (firstDuty != null) {
                                resolveSplitColorsForCodes(
                                    componentCodes = firstDuty.effectiveComponentCodes(),
                                    primaryShiftType = firstDuty.shiftTypeEnum,
                                    customColorHex = firstDuty.customColorHex,
                                    colorConfig = colorConfig,
                                    darkTheme = darkTheme
                                )
                            } else emptyList()

                            val fallbackCellBg = when {
                                isHoveredDrop -> MaterialTheme.colorScheme.primaryContainer
                                isSelected -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surface
                            }
                            val cellFg = if (splitColors.isNotEmpty()) {
                                splitTextForegroundColor(splitColors)
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }

                            var localCellBounds by remember(dateStr) { mutableStateOf(Rect.Zero) }
                            val showMonthBadge = usePeriodCycleView && (slot == 0 || date.dayOfMonth == 1)

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(0.86f)
                                    .padding(vertical = 2.dp)
                                    .onGloballyPositioned {
                                        val rect = it.boundsInRoot()
                                        localCellBounds = rect
                                        onCellBoundsChanged(dateStr, rect)
                                    }
                                    .clip(MaterialTheme.shapes.small)
                                    .background(fallbackCellBg)
                                    .then(
                                        when {
                                            isHoveredDrop -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                                            isSelected -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                                            isToday -> Modifier.border(1.dp, MaterialTheme.colorScheme.secondary, MaterialTheme.shapes.small)
                                            else -> Modifier
                                        }
                                    )
                                    .clickable { onSelectDate(date) }
                                    .then(
                                        if (paintModeEnabled && selectedBrush == null && ownDuty != null) {
                                            Modifier.pointerInput(ownDuty.id, duplicateDragMode) {
                                                detectDragGesturesAfterLongPress(
                                                    onDragStart = { localOffset ->
                                                        onStartDutyDrag(ownDuty, localCellBounds.topLeft + localOffset)
                                                    },
                                                    onDrag = { change, _ ->
                                                        change.consume()
                                                        onUpdateDutyDrag(localCellBounds.topLeft + change.position)
                                                    },
                                                    onDragEnd = { onFinishDutyDrag() },
                                                    onDragCancel = { onCancelDutyDrag() }
                                                )
                                            }
                                        } else Modifier
                                    )
                                    .testTag("calendar_cell_$dateStr")
                            ) {
                                if (splitColors.isNotEmpty() && !isHoveredDrop) {
                                    SplitShiftTileBackground(
                                        colors = splitColors,
                                        modifier = Modifier.matchParentSize()
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(3.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (showMonthBadge) {
                                            "${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}"
                                        } else {
                                            date.dayOfMonth.toString()
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = cellFg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Clip
                                    )
                                    if (firstDuty != null) {
                                        val codeLabel = if (dayDuties.size > 1) {
                                            "${firstDuty.shiftCode}+${dayDuties.size - 1}"
                                        } else {
                                            firstDuty.shiftCode
                                        }
                                        Text(
                                            text = if (firstDuty.actualStatusEnum == ActualDutyStatus.COMPLETED) "✓$codeLabel" else codeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = cellFg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyCalendarSummaryCard(
    summary: MonthlySummaryMetrics,
    periodLabel: String,
    unitBreakdownMode: Boolean,
    onToggleUnitMode: (Boolean) -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth().testTag("calendar_monthly_summary_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Monthly Duty Summary",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = periodLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !unitBreakdownMode,
                    onClick = { onToggleUnitMode(false) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("summary_mode_patterns")
                ) { Text("Daily Patterns", maxLines = 1) }
                SegmentedButton(
                    selected = unitBreakdownMode,
                    onClick = { onToggleUnitMode(true) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("summary_mode_units")
                ) { Text("Shift Units", maxLines = 1) }
            }

            val metrics = listOf(
                "Morning" to "${summary.morningCount}",
                "Evening" to "${summary.eveningCount}",
                "Night" to "${summary.nightCount}",
                "Full Day" to "${summary.fullDayCount}",
                "Full Day + Night" to "${summary.fullDayNightCount}",
                "Days Off" to "${summary.daysOffCount}",
                "Public Holidays" to "${summary.publicHolidayCount}",
                "Leave Days" to "${summary.leaveDaysCount}",
                "Total Hours" to "${"%.1f".format(summary.totalScheduledHours)}h"
            )

            metrics.chunked(3).forEach { rowItems ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    rowItems.forEach { (label, value) ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = value,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (summary.morningNightCount > 0 || summary.eveningNightCount > 0) {
                Text(
                    text = "Includes ${summary.morningNightCount} Morning+Night and ${summary.eveningNightCount} Evening+Night split days. Switch to Shift Units to count individual components.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DayDutiesHeaderAndList(
    date: LocalDate,
    dayDuties: List<DutyEntry>,
    timeFormat24h: Boolean,
    colorConfig: CalendarColorConfig,
    paintModeEnabled: Boolean,
    onAddQuickDuty: () -> Unit,
    onInspect: (DutyEntry) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Details for $date (${dayDuties.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (paintModeEnabled || dayDuties.isEmpty()) {
                TextButton(
                    onClick = onAddQuickDuty,
                    modifier = Modifier.testTag("add_duty_on_selected_date_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Duty")
                }
            }
        }
        if (dayDuties.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.CalendarMonth,
                title = "No duty assigned on $date",
                subtitle = "Enable Paint Mode to paint shifts with a tap or drag, or tap Add Duty above."
            )
        } else {
            dayDuties.forEach { d ->
                DutyListRowCard(
                    duty = d,
                    timeFormat24h = timeFormat24h,
                    colorConfig = colorConfig,
                    onClick = { onInspect(d) }
                )
            }
        }
    }
}

@Composable
fun DutyListRowCard(
    duty: DutyEntry,
    timeFormat24h: Boolean = true,
    colorConfig: CalendarColorConfig = CalendarColorConfig(),
    onClick: () -> Unit
) {
    val startDisp = formatTimeForDisplay(duty.startTime, timeFormat24h)
    val endDisp = formatTimeForDisplay(duty.endTime, timeFormat24h)
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("duty_card_${duty.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${duty.date} • ${duty.nurseName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${duty.departmentName.ifBlank { "Personal" }} • $startDisp–$endDisp (${duty.durationHours}h)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (duty.changeHistoryCount > 0L || duty.shiftCode != duty.originalShiftCode) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "Original: ${duty.originalShiftTypeEnum.displayLabel} (${duty.originalShiftCode})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ShiftPillBadge(shiftType = duty.shiftTypeEnum, customConfig = colorConfig)
                Text(
                    text = if (duty.actualStatusEnum == ActualDutyStatus.COMPLETED) "Completed" else duty.actualStatusEnum.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

fun formatTimeForDisplay(hhmm: String, use24Hour: Boolean): String {
    if (use24Hour || hhmm.isBlank()) return hhmm
    return try {
        LocalTime.parse(hhmm.trim()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
    } catch (_: Exception) {
        hhmm
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProposeShiftExchangeDialog(
    duty: DutyEntry,
    colleagues: List<StaffDirectoryMember>,
    onSubmit: (StaffDirectoryMember?, String, ShiftType, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedColleague by remember { mutableStateOf<StaffDirectoryMember?>(null) }
    var peerMenuExpanded by remember { mutableStateOf(false) }
    var proposedDate by remember { mutableStateOf(duty.date) }
    var proposedShift by remember { mutableStateOf(ShiftType.EVENING) }
    var shiftMenuExpanded by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Request Shift Change / Swap") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Existing: ${duty.date} • ${duty.shiftTypeEnum.displayLabel} (${duty.startTime}–${duty.endTime})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )

                ExposedDropdownMenuBox(
                    expanded = peerMenuExpanded,
                    onExpandedChange = { peerMenuExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedColleague?.displayName ?: "Self Date/Shift Change (No Peer)",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Exchange With Nurse (Optional)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(peerMenuExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = peerMenuExpanded,
                        onDismissRequest = { peerMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Self Date/Shift Change (No Peer)") },
                            onClick = { selectedColleague = null; peerMenuExpanded = false }
                        )
                        colleagues.forEach { member ->
                            DropdownMenuItem(
                                text = { Text("${member.displayName} (${member.departmentName})") },
                                onClick = { selectedColleague = member; peerMenuExpanded = false }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = proposedDate,
                    onValueChange = { proposedDate = it },
                    label = { Text("Proposed Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                ExposedDropdownMenuBox(
                    expanded = shiftMenuExpanded,
                    onExpandedChange = { shiftMenuExpanded = it }
                ) {
                    OutlinedTextField(
                        value = "${proposedShift.displayLabel} (${proposedShift.defaultStart}-${proposedShift.defaultEnd})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Proposed Shift") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(shiftMenuExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = shiftMenuExpanded,
                        onDismissRequest = { shiftMenuExpanded = false }
                    ) {
                        listOf(
                            ShiftType.MORNING, ShiftType.EVENING, ShiftType.NIGHT,
                            ShiftType.FULL_DAY, ShiftType.DAY_OFF
                        ).forEach { st ->
                            DropdownMenuItem(
                                text = { Text("${st.displayLabel} (${st.defaultStart}-${st.defaultEnd})") },
                                onClick = { proposedShift = st; shiftMenuExpanded = false }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason for Change") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("exchange_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedColleague, proposedDate.trim(), proposedShift, reason) },
                enabled = reason.trim().length >= 3 && proposedDate.trim().length >= 8,
                modifier = Modifier.testTag("submit_exchange_btn")
            ) {
                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Submit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
