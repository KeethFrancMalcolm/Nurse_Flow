package com.example.ui

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.LoadedRosterDocument
import com.example.ai.RosterAiScannerService
import com.example.ai.deleteRetainedScannerFile
import com.example.data.NurseFlowRepository
import com.example.data.applyQuickDutyChange
import com.example.data.buildBackupEnvelopeJson
import com.example.data.buildPersonalDataJson
import com.example.data.completeOnboardingChoice
import com.example.data.createCloudBackupSnapshot
import com.example.data.createLocalNfBackupFile
import com.example.data.createQuickDuty
import com.example.data.deleteBackupSnapshot
import com.example.data.deleteCustomLeaveType
import com.example.data.deletePersonalShiftCode
import com.example.data.deletePlannedPersonalDuty
import com.example.data.eraseDateCell
import com.example.data.observeBackupManifests
import com.example.data.observeCustomDepartments
import com.example.data.observeCustomLeaves
import com.example.data.observeSupportConfig
import com.example.data.paintDateCell
import com.example.data.persistLastOvertimeDepartment
import com.example.data.redoQuickDutyAction
import com.example.data.requestAccountDeletion
import com.example.data.restoreCloudBackup
import com.example.data.restoreFromBackupJson
import com.example.data.runV1ToV2MigrationIfNeeded
import com.example.data.saveCustomDepartment
import com.example.data.saveCustomLeaveType
import com.example.data.savePersonalShiftCode
import com.example.data.saveSupportConfig
import com.example.data.submitSupportFeedback
import com.example.data.togglePinBackup
import com.example.data.undoQuickDutyAction
import com.example.data.updateDutyNoteOrStatus
import com.example.data.updateUserProfileSettings
import com.example.domain.ClinicalDepartments
import com.example.domain.ConflictDetector
import com.example.domain.RosterPeriodCalculator
import com.example.export.ReportExporter
import com.example.model.ActualDutyStatus
import com.example.model.AppNotification
import com.example.model.AuditLog
import com.example.model.BackupManifest
import com.example.model.BackupRestoreMode
import com.example.model.CalendarColorConfig
import com.example.model.ClinicalDepartmentOption
import com.example.model.ConflictWarning
import com.example.model.CustomDepartment
import com.example.model.CustomLeaveType
import com.example.model.Department
import com.example.model.DutyEntry
import com.example.model.DutyStatistics
import com.example.model.ExtractedRosterDraft
import com.example.model.ExtractedRosterEntry
import com.example.model.LeaveBalance
import com.example.model.LeaveCategory
import com.example.model.LeaveRequest
import com.example.model.MonthlyReconciliation
import com.example.model.MonthlyRoster
import com.example.model.OperatingMode
import com.example.model.OvertimeRecord
import com.example.model.OvertimeStatus
import com.example.model.QuickDutyOperation
import com.example.model.ReconciliationDiscrepancy
import com.example.model.RosterCycleType
import com.example.model.RosterPeriod
import com.example.model.ScannerStage
import com.example.model.ShiftDictionaryItem
import com.example.model.ShiftExchangeRequest
import com.example.model.ShiftType
import com.example.model.StaffDirectoryMember
import com.example.model.SupportConfig
import com.example.model.SupportFeedbackCategory
import com.example.model.UiState
import com.example.model.UndoableDutyAction
import com.example.model.UserProfile
import com.example.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ScannerUiState(
    val loadedDocument: LoadedRosterDocument? = null,
    val retainedSourceUri: String = "",
    val stage: ScannerStage = ScannerStage.IDLE,
    val isLoadingDoc: Boolean = false,
    val isAnalyzingAi: Boolean = false,
    val draft: ExtractedRosterDraft? = null,
    val selectedEntryId: String? = null,
    val error: String? = null,
    val adminConfirmedAccuracy: Boolean = false,
    val isSavingRoster: Boolean = false
)

class NurseFlowViewModel(
    private val repository: NurseFlowRepository,
    private val aiScanner: RosterAiScannerService,
    private val currentUserId: String
) : ViewModel() {

    private val _previewRoleOverride = MutableStateFlow<UserRole?>(null)
    val previewRoleOverride: StateFlow<UserRole?> = _previewRoleOverride.asStateFlow()

    private val _darkThemeOverride = MutableStateFlow<Boolean?>(null)
    val darkThemeOverride: StateFlow<Boolean?> = _darkThemeOverride.asStateFlow()

    private val _selectedMonthKey = MutableStateFlow(YearMonth.now().toString())
    val selectedMonthKey: StateFlow<String> = _selectedMonthKey.asStateFlow()

    private val _periodAnchorDate = MutableStateFlow(LocalDate.now())
    private val _usePeriodCycleView = MutableStateFlow(true)
    val usePeriodCycleView: StateFlow<Boolean> = _usePeriodCycleView.asStateFlow()

    private val _undoStack = MutableStateFlow<List<UndoableDutyAction>>(emptyList())
    val undoStack: StateFlow<List<UndoableDutyAction>> = _undoStack.asStateFlow()

    private val _redoStack = MutableStateFlow<List<UndoableDutyAction>>(emptyList())
    val redoStack: StateFlow<List<UndoableDutyAction>> = _redoStack.asStateFlow()

    private val _monthlySummaryUnitMode = MutableStateFlow(false)
    val monthlySummaryUnitMode: StateFlow<Boolean> = _monthlySummaryUnitMode.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _scannerState = MutableStateFlow(ScannerUiState())
    val scannerState: StateFlow<ScannerUiState> = _scannerState.asStateFlow()

    private var migrationChecked = false

    private fun <T> Flow<T>.toUiStateFlow(tagLabel: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $tagLabel", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to observe $tagLabel"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeMyProfile(currentUserId).toUiStateFlow("profile")

    val effectiveRole: StateFlow<UserRole> = combine(profileState, _previewRoleOverride) { pState, override ->
        val actual = (pState as? UiState.Success)?.data?.roleEnum ?: UserRole.NURSE
        if (actual == UserRole.ADMINISTRATOR && override != null) override else actual
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserRole.NURSE)

    val departmentsState: StateFlow<UiState<List<Department>>> =
        repository.observeDepartments().toUiStateFlow("departments")

    val customDepartmentsState: StateFlow<UiState<List<CustomDepartment>>> =
        repository.observeCustomDepartments(currentUserId).toUiStateFlow("custom_departments")

    val clinicalDepartmentsState: StateFlow<List<ClinicalDepartmentOption>> = combine(
        departmentsState,
        customDepartmentsState
    ) { orgSt, customSt ->
        val orgDepts = (orgSt as? UiState.Success)?.data.orEmpty()
        val customDepts = (customSt as? UiState.Success)?.data.orEmpty()
        ClinicalDepartments.mergeDepartments(orgDepts, customDepts)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ClinicalDepartments.standardDepartments
    )

    val customLeavesState: StateFlow<UiState<List<CustomLeaveType>>> =
        repository.observeCustomLeaves(currentUserId).toUiStateFlow("custom_leaves")

    val backupManifestsState: StateFlow<UiState<List<BackupManifest>>> =
        repository.observeBackupManifests(currentUserId).toUiStateFlow("backup_manifests")

    val activePeriod: StateFlow<RosterPeriod> = combine(
        profileState,
        departmentsState,
        _periodAnchorDate,
        _usePeriodCycleView
    ) { pState, deptState, anchor, useCycle ->
        val profile = (pState as? UiState.Success)?.data ?: UserProfile(userId = currentUserId)
        val depts = (deptState as? UiState.Success)?.data.orEmpty()
        val dept = depts.firstOrNull { it.id == profile.departmentId }
        if (!useCycle) {
            RosterPeriodCalculator.computePeriodForAnchor(anchor, RosterCycleType.CALENDAR_MONTH, 1)
        } else {
            val (cycle, startDay) = RosterPeriodCalculator.resolveEffectiveCycle(profile, dept)
            RosterPeriodCalculator.computePeriodForAnchor(
                anchorDate = anchor,
                cycleType = cycle,
                fixedStartDay = startDay,
                customStart = profile.customPeriodStart,
                customEnd = profile.customPeriodEnd
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = RosterPeriodCalculator.computePeriodForAnchor(
            LocalDate.now(),
            RosterCycleType.CALENDAR_MONTH,
            1
        )
    )

    val supportConfigState: StateFlow<UiState<SupportConfig>> =
        repository.observeSupportConfig().toUiStateFlow("support_config")

    val staffState: StateFlow<UiState<List<StaffDirectoryMember>>> =
        repository.observeStaffDirectory().toUiStateFlow("staff_directory")

    val shiftDictionaryState: StateFlow<UiState<List<ShiftDictionaryItem>>> =
        repository.observeShiftDictionary()
            .map { list -> list.filter { it.ownerUid.isBlank() || it.ownerUid == currentUserId } }
            .toUiStateFlow("shift_dictionaries")

    val leaveCategoriesState: StateFlow<UiState<List<LeaveCategory>>> =
        repository.observeLeaveCategories().toUiStateFlow("leave_categories")

    val rostersState: StateFlow<UiState<List<MonthlyRoster>>> =
        repository.observeRosters(currentUserId).toUiStateFlow("rosters")

    val dutyEntriesState: StateFlow<UiState<List<DutyEntry>>> =
        repository.observeDutyEntries(currentUserId).toUiStateFlow("duty_entries")

    val shiftExchangesState: StateFlow<UiState<List<ShiftExchangeRequest>>> =
        repository.observeShiftExchanges(currentUserId).toUiStateFlow("shift_exchanges")

    val overtimeState: StateFlow<UiState<List<OvertimeRecord>>> =
        repository.observeOvertimeRecords(currentUserId).toUiStateFlow("overtime_records")

    val leaveBalancesState: StateFlow<UiState<List<LeaveBalance>>> =
        repository.observeLeaveBalances(currentUserId).toUiStateFlow("leave_balances")

    val leaveRequestsState: StateFlow<UiState<List<LeaveRequest>>> =
        repository.observeLeaveRequests(currentUserId).toUiStateFlow("leave_requests")

    val reconciliationsState: StateFlow<UiState<List<MonthlyReconciliation>>> =
        repository.observeReconciliations(currentUserId).toUiStateFlow("reconciliations")

    val notificationsState: StateFlow<UiState<List<AppNotification>>> =
        repository.observeNotifications(currentUserId).toUiStateFlow("notifications")

    @OptIn(ExperimentalCoroutinesApi::class)
    val auditLogsState: StateFlow<UiState<List<AuditLog>>> = profileState
        .flatMapLatest { state ->
            val isAdmin = (state as? UiState.Success)?.data?.roleEnum == UserRole.ADMINISTRATOR
            repository.observeAuditLogs(currentUserId, isAdmin)
        }
        .toUiStateFlow("audit_logs")

    val conflictsState: StateFlow<List<ConflictWarning>> = combine(
        dutyEntriesState,
        departmentsState,
        leaveRequestsState,
        overtimeState,
        shiftExchangesState
    ) { dutiesSt, deptSt, leaveSt, otSt, exSt ->
        val duties = (dutiesSt as? UiState.Success)?.data.orEmpty().filter { !it.deleted }
        val depts = (deptSt as? UiState.Success)?.data.orEmpty()
        val leaves = (leaveSt as? UiState.Success)?.data.orEmpty()
        val ots = (otSt as? UiState.Success)?.data.orEmpty().filter { !it.deleted }
        val exs = (exSt as? UiState.Success)?.data.orEmpty()
        ConflictDetector.detectAll(duties, depts, leaves, ots, exs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        viewModelScope.launch {
            Firebase.auth.currentUser?.let { user ->
                repository.ensureSessionInitialized(user).onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to initialize session."
                }
            }
        }
        viewModelScope.launch {
            combine(
                profileState,
                dutyEntriesState,
                shiftDictionaryState,
                customLeavesState,
                customDepartmentsState
            ) { profSt, dutySt, shiftSt, leaveSt, deptSt ->
                val profile = (profSt as? UiState.Success)?.data
                val duties = (dutySt as? UiState.Success)?.data
                if (profile != null && duties != null && !migrationChecked && profile.schemaVersion < 2L) {
                    migrationChecked = true
                    repository.runV1ToV2MigrationIfNeeded(
                        profile = profile,
                        duties = duties,
                        customShifts = (shiftSt as? UiState.Success)?.data.orEmpty(),
                        customLeaves = (leaveSt as? UiState.Success)?.data.orEmpty(),
                        customDepts = (deptSt as? UiState.Success)?.data.orEmpty(),
                        overtime = (overtimeState.value as? UiState.Success)?.data.orEmpty(),
                        leaveRequests = (leaveRequestsState.value as? UiState.Success)?.data.orEmpty(),
                        reconciliations = (reconciliationsState.value as? UiState.Success)?.data.orEmpty()
                    ).onFailure { err ->
                        Log.w(TAG, "Non-destructive v1->v2 migration deferred", err)
                    }
                }
            }.collect { }
        }
    }

    fun computeStats(duties: List<DutyEntry>, overtime: List<OvertimeRecord>): DutyStatistics {
        val activeDuties = duties.filter { !it.deleted }
        val activeOt = overtime.filter { !it.deleted }
        return DutyStatistics(
            morningCount = activeDuties.count { it.shiftTypeEnum == ShiftType.MORNING },
            eveningCount = activeDuties.count { it.shiftTypeEnum == ShiftType.EVENING },
            nightCount = activeDuties.count { it.shiftTypeEnum == ShiftType.NIGHT },
            fullDayCount = activeDuties.count { it.shiftTypeEnum == ShiftType.FULL_DAY },
            publicHolidayCount = activeDuties.count { it.shiftTypeEnum == ShiftType.PUBLIC_HOLIDAY },
            dayOffCount = activeDuties.count { it.shiftTypeEnum == ShiftType.DAY_OFF },
            leaveCount = activeDuties.count {
                it.shiftTypeEnum.isLeaveType() || it.customLeaveCode.isNotBlank()
            },
            changedDutyCount = activeDuties.count {
                it.shiftTypeEnum == ShiftType.CHANGED_DUTY || it.changeHistoryCount > 0L
            },
            totalWorkingHours = activeDuties.filter { it.shiftTypeEnum.countsAsWorkingShift }.sumOf { it.durationHours },
            approvedOvertimeHours = activeOt.filter { it.statusEnum == OvertimeStatus.APPROVED }.sumOf { it.durationHours },
            pendingOvertimeHours = activeOt.filter {
                it.statusEnum == OvertimeStatus.PENDING || it.statusEnum == OvertimeStatus.VERIFIED_BY_SUPERVISOR
            }.sumOf { it.durationHours }
        )
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun setMonthKey(monthKey: String) {
        _selectedMonthKey.value = monthKey
        RosterPeriodCalculator.parseDate("$monthKey-01")?.let {
            _periodAnchorDate.value = it
        }
    }

    fun stepActivePeriod(deltaMonths: Long) {
        val current = activePeriod.value
        val profile = currentActor()
        val dept = (departmentsState.value as? UiState.Success)?.data.orEmpty()
            .firstOrNull { it.id == profile.departmentId }
        val (_, startDay) = RosterPeriodCalculator.resolveEffectiveCycle(profile, dept)
        val next = RosterPeriodCalculator.stepPeriod(current, deltaMonths, startDay)
        val anchor = RosterPeriodCalculator.parseDate(next.startDate) ?: _periodAnchorDate.value.plusMonths(deltaMonths)
        _periodAnchorDate.value = anchor
        _selectedMonthKey.value = next.startDate.take(7)
    }

    fun togglePeriodCycleView(useCycle: Boolean) {
        _usePeriodCycleView.value = useCycle
    }

    fun toggleMonthlySummaryUnitMode(unitMode: Boolean) {
        _monthlySummaryUnitMode.value = unitMode
    }

    fun setPreviewRole(role: UserRole?) {
        _previewRoleOverride.value = role
    }

    fun setDarkTheme(dark: Boolean?) {
        _darkThemeOverride.value = dark
    }

    private fun currentActor(): UserProfile {
        return (profileState.value as? UiState.Success)?.data ?: UserProfile(
            userId = currentUserId,
            displayName = Firebase.auth.currentUser?.displayName ?: "Staff",
            role = UserRole.NURSE.name,
            operatingMode = OperatingMode.PERSONAL.name
        )
    }

    fun completeOnboarding(
        mode: OperatingMode,
        hospitalName: String = "",
        departmentId: String = "",
        departmentName: String = ""
    ) {
        viewModelScope.launch {
            repository.completeOnboardingChoice(
                mode = mode,
                actor = currentActor(),
                hospitalName = hospitalName,
                departmentId = departmentId,
                departmentName = departmentName
            ).onSuccess {
                _snackbarMessage.value = if (mode == OperatingMode.PERSONAL) {
                    "Personal Mode ready. Welcome to NurseFlow!"
                } else {
                    "Organization-Managed Mode active."
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to save onboarding choice."
            }
        }
    }

    fun loadSampleHospitalData() {
        viewModelScope.launch {
            repository.seedRealisticSampleHospitalData(currentActor())
                .onSuccess { _snackbarMessage.value = "Loaded realistic hospital roster, staff, leave & overtime records." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to load sample data." }
        }
    }

    // --- AI ROSTER SCANNER ---

    fun loadRosterDocument(contentResolver: ContentResolver, uri: Uri) {
        val prevUri = _scannerState.value.retainedSourceUri
        viewModelScope.launch {
            _scannerState.value = ScannerUiState(
                isLoadingDoc = true,
                stage = ScannerStage.PREPARING_DOCUMENT,
                retainedSourceUri = uri.toString()
            )
            try {
                val doc = aiScanner.loadDocumentForPreview(contentResolver, uri) { st ->
                    _scannerState.value = _scannerState.value.copy(stage = st)
                }
                _scannerState.value = ScannerUiState(
                    loadedDocument = doc,
                    retainedSourceUri = uri.toString(),
                    stage = ScannerStage.IDLE
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _scannerState.value = ScannerUiState(
                    retainedSourceUri = prevUri.ifBlank { uri.toString() },
                    stage = ScannerStage.FAILED,
                    error = e.localizedMessage ?: "Unable to read document."
                )
            }
        }
    }

    fun analyzeLoadedDocumentWithGemini(department: Department?, monthKey: String) {
        val current = _scannerState.value
        val doc = current.loadedDocument ?: return
        val actor = currentActor()
        val dict = (shiftDictionaryState.value as? UiState.Success)?.data.orEmpty()
        val staff = if (actor.operatingModeEnum == OperatingMode.PERSONAL) {
            emptyList()
        } else {
            (staffState.value as? UiState.Success)?.data.orEmpty()
        }
        val deptLabel = when {
            actor.operatingModeEnum == OperatingMode.PERSONAL -> actor.departmentName.ifBlank { "Personal Roster" }
            department != null -> department.name
            else -> actor.departmentName.ifBlank { "Unit Roster" }
        }

        viewModelScope.launch {
            _scannerState.value = _scannerState.value.copy(
                isAnalyzingAi = true,
                stage = ScannerStage.SENDING_TO_GEMINI,
                error = null
            )
            try {
                val draft = aiScanner.extractRosterWithGemini(
                    document = doc,
                    departmentName = deptLabel,
                    targetMonthKey = monthKey,
                    dictionary = dict,
                    staffList = staff,
                    currentUserProfile = actor,
                    onStageChange = { st ->
                        _scannerState.value = _scannerState.value.copy(stage = st)
                    }
                ).copy(retainedSourceUri = current.retainedSourceUri)

                _scannerState.value = _scannerState.value.copy(
                    isAnalyzingAi = false,
                    stage = ScannerStage.READY_FOR_REVIEW,
                    draft = draft,
                    adminConfirmedAccuracy = draft.confirmedByUser,
                    selectedEntryId = draft.entries.firstOrNull()?.localId
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _scannerState.value = _scannerState.value.copy(
                    isAnalyzingAi = false,
                    stage = ScannerStage.FAILED,
                    error = e.localizedMessage ?: "Gemini AI scan failed."
                )
            }
        }
    }

    fun selectScannedEmployeeRow(rowIndex: Int) {
        val draft = _scannerState.value.draft ?: return
        val updatedDraft = draft.copy(
            selectedEmployeeRowIndex = rowIndex,
            confirmedByUser = true
        )
        _scannerState.value = _scannerState.value.copy(
            draft = updatedDraft,
            adminConfirmedAccuracy = true
        )
    }

    fun selectScannedEntry(localId: String) {
        _scannerState.value = _scannerState.value.copy(selectedEntryId = localId)
    }

    fun updateScannedEntry(updated: ExtractedRosterEntry) {
        val draft = _scannerState.value.draft ?: return
        val newList = draft.entries.map { if (it.localId == updated.localId) updated else it }
        _scannerState.value = _scannerState.value.copy(
            draft = draft.copy(
                entries = newList,
                detectedUncertainCount = newList.count { it.uncertain }
            )
        )
    }

    fun deleteScannedEntry(localId: String) {
        val draft = _scannerState.value.draft ?: return
        val newList = draft.entries.filterNot { it.localId == localId }
        _scannerState.value = _scannerState.value.copy(
            draft = draft.copy(
                entries = newList,
                detectedUncertainCount = newList.count { it.uncertain }
            )
        )
    }

    fun updateDraftPeriod(startDate: String, endDate: String) {
        val draft = _scannerState.value.draft ?: return
        _scannerState.value = _scannerState.value.copy(
            draft = draft.copy(
                periodStartDate = startDate.trim(),
                periodEndDate = endDate.trim(),
                monthKey = startDate.trim().take(7).ifBlank { draft.monthKey }
            )
        )
    }

    fun setAdminConfirmedScanner(confirmed: Boolean) {
        _scannerState.value = _scannerState.value.copy(
            adminConfirmedAccuracy = confirmed,
            draft = _scannerState.value.draft?.copy(confirmedByUser = confirmed)
        )
    }

    fun saveAndPublishScannedRoster(department: Department?, publishImmediately: Boolean) {
        val state = _scannerState.value
        val draft = state.draft ?: return
        val actor = currentActor()
        val isPersonalImport = actor.operatingModeEnum == OperatingMode.PERSONAL || effectiveRole.value != UserRole.ADMINISTRATOR

        val targetEntries = if (isPersonalImport && draft.detectedEmployees.size > 1) {
            val selectedRow = draft.selectedEmployeeRowIndex
            if (selectedRow == null) {
                _snackbarMessage.value = "Select your name row from 'Is this your roster?' before importing."
                return
            }
            val employee = draft.detectedEmployees.singleOrNull { it.rowIndex == selectedRow }
            if (employee == null) {
                _snackbarMessage.value = "The selected row is ambiguous. Scan a single employee row or enter duties manually."
                return
            }
            draft.entries.filter { it.sourceRowIndex == selectedRow && it.nurseName == employee.nurseName }
        } else {
            draft.entries
        }

        if (publishImmediately && !state.adminConfirmedAccuracy) {
            _snackbarMessage.value = "Please confirm the extracted schedule is accurate before importing."
            return
        }

        val effectiveDept = department ?: Department(
            id = actor.departmentId.ifBlank { "std_other" },
            name = actor.departmentName.ifBlank { "Personal Roster" },
            code = "PERS"
        )
        val scopedDraft = draft.copy(
            entries = targetEntries,
            detectedUncertainCount = targetEntries.count { it.uncertain }
        )

        viewModelScope.launch {
            _scannerState.value = state.copy(isSavingRoster = true)
            val tempDuties = scopedDraft.entries.map {
                DutyEntry(
                    id = it.localId,
                    nurseId = if (isPersonalImport) currentUserId else it.matchedNurseId.ifBlank { it.nurseName },
                    nurseName = it.nurseName,
                    departmentId = effectiveDept.id,
                    date = it.date,
                    monthKey = it.date.take(7).ifBlank { scopedDraft.monthKey },
                    shiftCode = it.shiftCode,
                    shiftType = it.shiftType.name,
                    startTime = it.startTime,
                    endTime = it.endTime,
                    durationHours = it.durationHours
                )
            }
            val draftWarnings = ConflictDetector.detectAll(
                duties = tempDuties,
                departments = listOf(effectiveDept),
                leaveRequests = (leaveRequestsState.value as? UiState.Success)?.data.orEmpty(),
                overtimeRecords = emptyList(),
                exchanges = emptyList()
            )
            repository.saveAndPublishRoster(
                draft = scopedDraft,
                department = effectiveDept,
                publishImmediately = publishImmediately,
                warningCount = draftWarnings.size,
                actor = actor,
                isPersonalRoster = isPersonalImport
            ).onSuccess {
                _scannerState.value = ScannerUiState(
                    retainedSourceUri = state.retainedSourceUri
                )
                _snackbarMessage.value = if (publishImmediately) {
                    if (isPersonalImport) "Imported ${scopedDraft.entries.size} personal duties (${scopedDraft.periodStartDate} – ${scopedDraft.periodEndDate})."
                    else "Roster published & individual nurse calendars updated."
                } else {
                    "Roster saved as draft."
                }
            }.onFailure { err ->
                _scannerState.value = _scannerState.value.copy(isSavingRoster = false)
                _snackbarMessage.value = err.localizedMessage ?: "Failed to save roster."
            }
        }
    }

    fun deleteRetainedScannerPhoto(context: Context) {
        val retained = _scannerState.value.retainedSourceUri
        deleteRetainedScannerFile(context, retained)
        _scannerState.value = ScannerUiState()
        _snackbarMessage.value = "Scanned photo / file removed from device cache."
    }

    fun clearScanner() {
        _scannerState.value = ScannerUiState()
    }

    fun publishDraftRoster(roster: MonthlyRoster) {
        viewModelScope.launch {
            repository.publishExistingDraftRoster(roster, currentActor())
                .onSuccess { _snackbarMessage.value = "Published ${roster.title}." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to publish roster." }
        }
    }

    // --- DUTY CONFIRMATION & SHIFT EXCHANGES ---

    fun confirmDuty(entryId: String, notes: String) {
        viewModelScope.launch {
            repository.confirmDutyEntry(entryId, notes)
                .onSuccess { _snackbarMessage.value = "Duty confirmed." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to confirm duty." }
        }
    }

    fun submitShiftExchange(
        duty: DutyEntry,
        targetNurse: StaffDirectoryMember?,
        proposedDate: String,
        proposedShiftType: ShiftType,
        reason: String
    ) {
        val depts = (departmentsState.value as? UiState.Success)?.data.orEmpty()
        val supUid = depts.firstOrNull { it.id == duty.departmentId }?.supervisorId.orEmpty()
        viewModelScope.launch {
            repository.submitShiftExchange(duty, targetNurse, proposedDate, proposedShiftType, reason, supUid, currentActor())
                .onSuccess { _snackbarMessage.value = "Shift exchange request submitted." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to submit exchange." }
        }
    }

    fun respondAsPeer(exchangeId: String, accept: Boolean, note: String) {
        viewModelScope.launch {
            repository.respondToShiftExchangeAsPeer(exchangeId, accept, note)
                .onSuccess { _snackbarMessage.value = if (accept) "Accepted swap request." else "Declined swap request." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Action failed." }
        }
    }

    fun reviewExchangeAsSupervisor(exchangeId: String, recommend: Boolean, note: String) {
        viewModelScope.launch {
            repository.reviewShiftExchangeAsSupervisor(exchangeId, recommend, note)
                .onSuccess { _snackbarMessage.value = if (recommend) "Recommended for admin approval." else "Exchange rejected." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Review failed." }
        }
    }

    fun decideExchangeAsAdmin(exchange: ShiftExchangeRequest, approve: Boolean, note: String) {
        viewModelScope.launch {
            repository.decideShiftExchangeAsAdmin(exchange, approve, note, currentActor())
                .onSuccess { _snackbarMessage.value = if (approve) "Exchange approved & calendar updated." else "Exchange rejected." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Decision failed." }
        }
    }

    fun cancelExchange(exchangeId: String) {
        viewModelScope.launch {
            repository.cancelShiftExchange(exchangeId)
                .onSuccess { _snackbarMessage.value = "Exchange request cancelled." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to cancel." }
        }
    }

    // --- OVERTIME & LEAVE ---

    fun persistOvertimeDepartmentSelection(context: Context, dept: ClinicalDepartmentOption) {
        context.getSharedPreferences("nurseflow_prefs_$currentUserId", Context.MODE_PRIVATE)
            .edit()
            .putString("last_ot_dept_id", dept.id)
            .putString("last_ot_dept_name", dept.name)
            .apply()
        viewModelScope.launch {
            repository.persistLastOvertimeDepartment(dept.id, dept.name)
        }
    }

    fun readCachedOvertimeDeptId(context: Context): String {
        val prefs = context.getSharedPreferences("nurseflow_prefs_$currentUserId", Context.MODE_PRIVATE)
        val local = prefs.getString("last_ot_dept_id", "").orEmpty()
        if (local.isNotBlank()) return local
        return currentActor().lastSelectedOvertimeDeptId
    }

    fun addCustomOvertimeDepartment(context: Context, name: String, code: String) {
        viewModelScope.launch {
            repository.saveCustomDepartment(name, code)
                .onSuccess { created ->
                    persistOvertimeDepartmentSelection(context, created)
                    _snackbarMessage.value = "Added department: ${created.name}"
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to add department." }
        }
    }

    fun submitOvertime(
        date: String,
        startTime: String,
        endTime: String,
        durationHours: Double,
        reason: String,
        supportingNotes: String,
        attachmentName: String,
        department: Department
    ) {
        val duties = (dutyEntriesState.value as? UiState.Success)?.data.orEmpty().filter { !it.deleted }
        val existingOt = (overtimeState.value as? UiState.Success)?.data.orEmpty().filter { !it.deleted }
        val warning = ConflictDetector.checkOvertimeOverlapHint(
            nurseId = currentUserId,
            date = date,
            startTime = startTime,
            endTime = endTime,
            duties = duties,
            existingOt = existingOt
        )
        if (warning.startsWith("Duplicate")) {
            _snackbarMessage.value = warning
            return
        }
        viewModelScope.launch {
            repository.submitOvertime(
                date = date,
                startTime = startTime,
                endTime = endTime,
                durationHours = durationHours,
                reason = reason,
                supportingNotes = supportingNotes,
                attachmentName = attachmentName,
                overlapWarning = warning,
                department = department,
                actor = currentActor()
            ).onSuccess {
                _snackbarMessage.value = if (warning.isNotBlank()) "Overtime submitted (Warning: $warning)" else "Overtime submitted."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to submit overtime."
            }
        }
    }

    fun verifyOvertimeAsSupervisor(overtimeId: String, verify: Boolean) {
        viewModelScope.launch {
            repository.verifyOvertimeAsSupervisor(overtimeId, verify, currentActor())
                .onSuccess { _snackbarMessage.value = if (verify) "Overtime verified." else "Overtime rejected." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Action failed." }
        }
    }

    fun decideOvertimeAsAdmin(overtime: OvertimeRecord, approve: Boolean, note: String) {
        viewModelScope.launch {
            repository.decideOvertimeAsAdmin(overtime, approve, note, currentActor())
                .onSuccess { _snackbarMessage.value = if (approve) "Overtime approved." else "Overtime rejected." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Decision failed." }
        }
    }

    fun submitLeaveRequest(
        category: LeaveCategory,
        startDate: String,
        endDate: String,
        daysRequested: Double,
        reason: String,
        department: Department
    ) {
        viewModelScope.launch {
            repository.submitLeaveRequest(category, startDate, endDate, daysRequested, reason, department, currentActor())
                .onSuccess { _snackbarMessage.value = "Leave request submitted." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to submit leave." }
        }
    }

    fun verifyLeaveAsSupervisor(requestId: String, verify: Boolean, note: String) {
        viewModelScope.launch {
            repository.verifyLeaveAsSupervisor(requestId, verify, note)
                .onSuccess { _snackbarMessage.value = if (verify) "Leave verified for admin." else "Leave declined." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Action failed." }
        }
    }

    fun decideLeaveAsAdmin(request: LeaveRequest, approve: Boolean, note: String) {
        viewModelScope.launch {
            repository.decideLeaveAsAdmin(request, approve, note, currentActor())
                .onSuccess { _snackbarMessage.value = if (approve) "Leave approved & balance updated." else "Leave rejected." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Decision failed." }
        }
    }

    // --- MONTH-END RECONCILIATION ---

    fun submitReconciliation(
        monthKey: String,
        discrepancies: List<ReconciliationDiscrepancy>,
        summaryNote: String,
        department: Department
    ) {
        viewModelScope.launch {
            repository.submitReconciliation(monthKey, discrepancies, summaryNote, department, currentActor())
                .onSuccess { _snackbarMessage.value = "Monthly reconciliation submitted." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to submit reconciliation." }
        }
    }

    fun reviewReconciliation(rec: MonthlyReconciliation, approve: Boolean, note: String) {
        viewModelScope.launch {
            repository.reviewReconciliationAsAdmin(rec, approve, note, currentActor())
                .onSuccess { _snackbarMessage.value = if (approve) "Monthly record approved." else "Returned for nurse correction." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to update reconciliation." }
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    // --- ADMIN CONFIG & CUSTOMIZATION ---

    fun saveStaffMember(
        existingId: String?,
        displayName: String,
        employeeCode: String,
        role: UserRole,
        department: Department,
        title: String
    ) {
        viewModelScope.launch {
            repository.saveStaffMember(existingId, displayName, employeeCode, role, department, title, currentActor())
                .onSuccess { _snackbarMessage.value = "Staff member saved." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save staff." }
        }
    }

    fun saveDepartment(
        existingId: String?,
        name: String,
        code: String,
        supervisorId: String,
        minRestHours: Long,
        maxWeeklyHours: Long,
        maxNights: Long,
        rosterCycleType: RosterCycleType = RosterCycleType.CALENDAR_MONTH,
        rosterCycleStartDay: Long = 1L
    ) {
        viewModelScope.launch {
            repository.saveDepartment(
                existingId = existingId,
                name = name,
                code = code,
                supervisorId = supervisorId,
                minRestHours = minRestHours,
                maxWeeklyHours = maxWeeklyHours,
                maxNights = maxNights,
                rosterCycleType = rosterCycleType,
                rosterCycleStartDay = rosterCycleStartDay,
                actor = currentActor()
            )
                .onSuccess { _snackbarMessage.value = "Department settings saved." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save department." }
        }
    }

    fun saveShiftCode(
        code: String,
        label: String,
        category: ShiftType,
        startTime: String,
        endTime: String,
        durationHours: Double
    ) {
        viewModelScope.launch {
            repository.saveShiftDictionaryItem(code, label, category, startTime, endTime, durationHours, currentActor())
                .onSuccess { _snackbarMessage.value = "Shift code $code saved." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save shift code." }
        }
    }

    fun savePersonalShiftCode(
        code: String,
        label: String,
        category: ShiftType,
        startTime: String,
        endTime: String,
        durationHours: Double,
        crossesMidnight: Boolean = false,
        allowMultiplePerDay: Boolean = true,
        colorHex: String = ""
    ) {
        viewModelScope.launch {
            repository.savePersonalShiftCode(
                code = code,
                label = label,
                category = category,
                startTime = startTime,
                endTime = endTime,
                durationHours = durationHours,
                actor = currentActor(),
                crossesMidnight = crossesMidnight,
                allowMultiplePerDay = allowMultiplePerDay,
                colorHex = colorHex
            )
                .onSuccess { _snackbarMessage.value = "Custom shift code $code saved." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save custom shift code." }
        }
    }

    fun deletePersonalShiftCode(codeId: String) {
        viewModelScope.launch {
            repository.deletePersonalShiftCode(codeId, currentActor())
                .onSuccess { _snackbarMessage.value = "Removed personal shift code." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to remove code." }
        }
    }

    fun saveCustomLeave(
        shortCode: String,
        name: String,
        colorHex: String,
        description: String,
        affectsLeaveBalance: Boolean,
        requiresOrgApproval: Boolean
    ) {
        viewModelScope.launch {
            repository.saveCustomLeaveType(
                shortCode = shortCode,
                name = name,
                colorHex = colorHex,
                description = description,
                affectsLeaveBalance = affectsLeaveBalance,
                requiresOrgApproval = requiresOrgApproval,
                actor = currentActor()
            )
                .onSuccess { _snackbarMessage.value = "Saved custom leave $shortCode." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save custom leave." }
        }
    }

    fun deleteCustomLeave(leaveId: String) {
        viewModelScope.launch {
            repository.deleteCustomLeaveType(leaveId)
                .onSuccess { _snackbarMessage.value = "Removed custom leave type." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to remove custom leave." }
        }
    }

    fun saveCustomColorConfig(config: CalendarColorConfig) {
        val actor = currentActor()
        updateProfileSettings(actor.copy(customColorPaletteJson = config.toJsonString()))
    }

    fun resetColorsToDefault() {
        val actor = currentActor()
        updateProfileSettings(actor.copy(customColorPaletteJson = ""))
    }

    // --- PAINT MODE, QUICK DUTY DRAG & DROP + UNDO/REDO ---

    private fun pushUndo(action: UndoableDutyAction) {
        _undoStack.value = (listOf(action) + _undoStack.value).take(20)
        _redoStack.value = emptyList()
    }

    fun paintDateCell(date: String, brushCode: String, existingDutiesOnDate: List<DutyEntry>) {
        val actor = currentActor()
        val ownDuties = existingDutiesOnDate.filter { it.nurseId == currentUserId && !it.deleted }
        val customShifts = (shiftDictionaryState.value as? UiState.Success)?.data.orEmpty()
            .filter { it.ownerUid == currentUserId }
        val customLeaves = (customLeavesState.value as? UiState.Success)?.data.orEmpty()

        viewModelScope.launch {
            if (brushCode.equals("ERASE", ignoreCase = true)) {
                val target = ownDuties.firstOrNull() ?: return@launch
                repository.eraseDateCell(target, actor)
                    .onSuccess { pushUndo(it) }
                    .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to clear date." }
            } else {
                repository.paintDateCell(
                    date = date,
                    brushCode = brushCode,
                    existingDutiesOnDate = ownDuties,
                    customShifts = customShifts,
                    customLeaves = customLeaves,
                    actor = actor
                )
                    .onSuccess { pushUndo(it) }
                    .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to paint $date." }
            }
        }
    }

    fun createQuickDuty(
        date: String,
        shiftCode: String,
        shiftType: ShiftType,
        startTime: String,
        endTime: String,
        durationHours: Double,
        isCompletedActual: Boolean = false,
        notes: String = "",
        sourceLabel: String = "Quick Edit Palette"
    ) {
        val actor = currentActor()
        val depts = (departmentsState.value as? UiState.Success)?.data.orEmpty()
        val dept = depts.firstOrNull { it.id == actor.departmentId } ?: Department(
            id = actor.departmentId.ifBlank { "std_other" },
            name = actor.departmentName.ifBlank {
                if (actor.operatingModeEnum == OperatingMode.PERSONAL) "Personal" else "Unit"
            },
            code = if (actor.operatingModeEnum == OperatingMode.PERSONAL) "PERS" else "UNIT"
        )
        viewModelScope.launch {
            repository.createQuickDuty(
                date = date,
                shiftCode = shiftCode,
                shiftType = shiftType,
                startTime = startTime,
                endTime = endTime,
                durationHours = durationHours,
                department = dept,
                actualStatus = if (isCompletedActual) ActualDutyStatus.COMPLETED else ActualDutyStatus.PLANNED,
                notes = notes,
                sourceLabel = sourceLabel,
                actor = actor
            ).onSuccess { created ->
                pushUndo(
                    UndoableDutyAction(
                        id = UUID.randomUUID().toString().take(8),
                        summary = "Added $date ${created.shiftCode}",
                        operation = QuickDutyOperation.ADD,
                        affectedDutyId = created.id,
                        previousDuty = null,
                        createdDutyId = created.id,
                        newDutyState = created
                    )
                )
                _snackbarMessage.value = "Added ${created.shiftTypeEnum.displayLabel} on $date."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to add duty."
            }
        }
    }

    fun duplicateDuty(duty: DutyEntry, targetDate: String, notes: String = "") {
        val actor = currentActor()
        val depts = (departmentsState.value as? UiState.Success)?.data.orEmpty()
        val dept = depts.firstOrNull { it.id == duty.departmentId } ?: Department(
            id = duty.departmentId.ifBlank { "std_other" },
            name = duty.departmentName.ifBlank { "Personal" }
        )
        viewModelScope.launch {
            repository.createQuickDuty(
                date = targetDate,
                shiftCode = duty.shiftCode,
                shiftType = duty.shiftTypeEnum,
                startTime = duty.startTime,
                endTime = duty.endTime,
                durationHours = duty.durationHours,
                department = dept,
                actualStatus = ActualDutyStatus.PLANNED,
                notes = notes.ifBlank { "Duplicated from ${duty.date}" },
                sourceLabel = "Duplicate Duty",
                actor = actor
            ).onSuccess { created ->
                pushUndo(
                    UndoableDutyAction(
                        id = UUID.randomUUID().toString().take(8),
                        summary = "Duplicated ${duty.shiftCode} to $targetDate",
                        operation = QuickDutyOperation.DUPLICATE,
                        affectedDutyId = created.id,
                        previousDuty = null,
                        createdDutyId = created.id,
                        newDutyState = created
                    )
                )
                _snackbarMessage.value = "Duplicated ${duty.shiftCode} to $targetDate."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to duplicate duty."
            }
        }
    }

    fun applyQuickDutyChange(
        duty: DutyEntry,
        newDate: String,
        newShiftCode: String,
        newShiftType: ShiftType,
        newStartTime: String,
        newEndTime: String,
        newDurationHours: Double,
        isCompletedActual: Boolean,
        reason: String
    ) {
        val actor = currentActor()
        val depts = (departmentsState.value as? UiState.Success)?.data.orEmpty()
        val supUid = depts.firstOrNull { it.id == duty.departmentId }?.supervisorId.orEmpty()
        viewModelScope.launch {
            repository.applyQuickDutyChange(
                duty = duty,
                newDate = newDate,
                newShiftCode = newShiftCode,
                newShiftType = newShiftType,
                newStartTime = newStartTime,
                newEndTime = newEndTime,
                newDurationHours = newDurationHours,
                isCompletedActual = isCompletedActual,
                reason = reason,
                supervisorUid = supUid,
                actor = actor
            ).onSuccess { undoAction ->
                if (undoAction != null) {
                    val updatedPreview = duty.copy(
                        date = newDate,
                        monthKey = newDate.take(7),
                        shiftCode = newShiftCode,
                        shiftType = newShiftType.name,
                        startTime = newStartTime,
                        endTime = newEndTime,
                        durationHours = newDurationHours,
                    )
                    pushUndo(undoAction.copy(newDutyState = updatedPreview))
                    _snackbarMessage.value = "Updated $newDate to ${newShiftType.displayLabel} (original preserved)."
                } else {
                    _snackbarMessage.value = "Change requested. The official assignment stays as scheduled until approval."
                }
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to update duty."
            }
        }
    }

    fun markDutyActualStatus(duty: DutyEntry, completed: Boolean, notes: String) {
        viewModelScope.launch {
            repository.updateDutyNoteOrStatus(
                duty = duty,
                notes = notes,
                actualStatus = if (completed) ActualDutyStatus.COMPLETED else ActualDutyStatus.PLANNED,
                actor = currentActor()
            ).onSuccess { undoAction ->
                pushUndo(undoAction)
                _snackbarMessage.value = if (completed) "Duty marked as completed." else "Duty note & status updated."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to update duty status."
            }
        }
    }

    fun removePlannedDuty(duty: DutyEntry) {
        viewModelScope.launch {
            repository.deletePlannedPersonalDuty(duty, currentActor())
                .onSuccess { undoAction ->
                    pushUndo(undoAction)
                    _snackbarMessage.value = "Removed planned duty on ${duty.date}."
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Only personal planned duties can be removed directly."
                }
        }
    }

    fun undoLastQuickDutyChange() {
        val top = _undoStack.value.firstOrNull() ?: return
        _undoStack.value = _undoStack.value.drop(1)
        viewModelScope.launch {
            repository.undoQuickDutyAction(top, currentActor())
                .onSuccess {
                    _redoStack.value = (listOf(top) + _redoStack.value).take(20)
                    _snackbarMessage.value = "Undid: ${top.summary}"
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Undo failed." }
        }
    }

    fun redoLastQuickDutyChange() {
        val top = _redoStack.value.firstOrNull() ?: return
        _redoStack.value = _redoStack.value.drop(1)
        viewModelScope.launch {
            repository.redoQuickDutyAction(top, currentActor())
                .onSuccess {
                    _undoStack.value = (listOf(top) + _undoStack.value).take(20)
                    _snackbarMessage.value = "Redid: ${top.summary}"
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Redo failed." }
        }
    }

    // --- CLOUD & LOCAL BACKUP / RESTORE ---

    fun createManualBackup(label: String, pinned: Boolean) {
        val actor = currentActor()
        val duties = (dutyEntriesState.value as? UiState.Success)?.data.orEmpty()
        val customShifts = (shiftDictionaryState.value as? UiState.Success)?.data.orEmpty()
            .filter { it.ownerUid == currentUserId }
        val customLeaves = (customLeavesState.value as? UiState.Success)?.data.orEmpty()
        val customDepts = (customDepartmentsState.value as? UiState.Success)?.data.orEmpty()
        val overtime = (overtimeState.value as? UiState.Success)?.data.orEmpty()
        val leaves = (leaveRequestsState.value as? UiState.Success)?.data.orEmpty()
        val recs = (reconciliationsState.value as? UiState.Success)?.data.orEmpty()

        viewModelScope.launch {
            repository.createCloudBackupSnapshot(
                label = label.ifBlank { "Manual Backup" },
                triggerType = "MANUAL",
                pinned = pinned,
                actor = actor,
                customShifts = customShifts,
                customLeaves = customLeaves,
                customDepts = customDepts,
                duties = duties,
                overtime = overtime,
                leaveRequests = leaves,
                reconciliations = recs
            ).onSuccess { manifest ->
                _snackbarMessage.value = "Cloud backup created: ${manifest.label}"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Cloud backup failed."
            }
        }
    }

    fun restoreBackup(snapshotId: String, mode: BackupRestoreMode) {
        val actor = currentActor()
        val currentDuties = (dutyEntriesState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            repository.restoreCloudBackup(
                snapshotId = snapshotId,
                mode = mode,
                actor = actor,
                currentDuties = currentDuties
            ).onSuccess { msg ->
                _snackbarMessage.value = msg
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Restore failed."
            }
        }
    }

    fun togglePinBackup(snapshotId: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.togglePinBackup(snapshotId, pinned)
                .onSuccess { _snackbarMessage.value = if (pinned) "Backup pinned." else "Backup unpinned." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to update backup pin." }
        }
    }

    fun deleteBackup(snapshotId: String) {
        viewModelScope.launch {
            repository.deleteBackupSnapshot(snapshotId)
                .onSuccess { _snackbarMessage.value = "Backup snapshot deleted." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to delete snapshot." }
        }
    }

    fun exportLocalNfBackup(context: Context) {
        val actor = currentActor()
        val json = buildBackupEnvelopeJson(
            actor = actor,
            customShifts = (shiftDictionaryState.value as? UiState.Success)?.data.orEmpty()
                .filter { it.ownerUid == currentUserId },
            customLeaves = (customLeavesState.value as? UiState.Success)?.data.orEmpty(),
            customDepts = (customDepartmentsState.value as? UiState.Success)?.data.orEmpty(),
            duties = (dutyEntriesState.value as? UiState.Success)?.data.orEmpty(),
            overtime = (overtimeState.value as? UiState.Success)?.data.orEmpty(),
            leaveRequests = (leaveRequestsState.value as? UiState.Success)?.data.orEmpty(),
            reconciliations = (reconciliationsState.value as? UiState.Success)?.data.orEmpty()
        )
        runCatching {
            val uri = createLocalNfBackupFile(context, json)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "NurseFlow Backup (.nfbackup)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Export NurseFlow Backup"))
        }.onFailure { err ->
            _snackbarMessage.value = err.localizedMessage ?: "Failed to export .nfbackup file."
        }
    }

    fun importLocalNfBackup(context: Context, uri: Uri, mode: BackupRestoreMode) {
        val actor = currentActor()
        val currentDuties = (dutyEntriesState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            val rawJson = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalStateException("Could not open backup file.")
            }.getOrElse {
                _snackbarMessage.value = it.localizedMessage ?: "Unable to read backup file."
                return@launch
            }
            repository.restoreFromBackupJson(
                rawJson = rawJson,
                mode = mode,
                actor = actor,
                currentDuties = currentDuties
            ).onSuccess { msg ->
                _snackbarMessage.value = msg
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Invalid NurseFlow backup file."
            }
        }
    }

    // --- PROFILE, ACCOUNT & SUPPORT ---

    fun updateProfileSettings(updated: UserProfile) {
        viewModelScope.launch {
            repository.updateUserProfileSettings(updated, currentActor())
                .onSuccess { _snackbarMessage.value = "Profile & settings saved." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save profile." }
        }
    }

    fun saveSupportConfig(config: SupportConfig) {
        viewModelScope.launch {
            repository.saveSupportConfig(config, currentActor())
                .onSuccess { _snackbarMessage.value = "Support contact settings saved." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save support settings." }
        }
    }

    fun submitSupportFeedback(
        category: SupportFeedbackCategory,
        message: String,
        screenshotHint: String,
        channel: String
    ) {
        viewModelScope.launch {
            repository.submitSupportFeedback(category, message, screenshotHint, channel, currentActor())
                .onSuccess { _snackbarMessage.value = "Feedback submitted to NurseFlow support." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to submit feedback." }
        }
    }

    fun sendPasswordResetEmail() {
        val email = Firebase.auth.currentUser?.email
        if (email.isNullOrBlank()) {
            _snackbarMessage.value = "No email address associated with this account."
            return
        }
        Firebase.auth.sendPasswordResetEmail(email)
            .addOnSuccessListener { _snackbarMessage.value = "Password reset link sent to $email." }
            .addOnFailureListener { _snackbarMessage.value = it.localizedMessage ?: "Reset email unavailable for Google-linked account." }
    }

    fun requestAccountDeletion() {
        viewModelScope.launch {
            repository.requestAccountDeletion(currentActor())
                .onSuccess { _snackbarMessage.value = "Account deletion request recorded for administrator review." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to record deletion request." }
        }
    }

    fun exportPersonalDataJson(context: Context) {
        val profile = currentActor()
        val json = buildPersonalDataJson(
            profile = profile,
            duties = (dutyEntriesState.value as? UiState.Success)?.data.orEmpty().filter { !it.deleted },
            overtime = (overtimeState.value as? UiState.Success)?.data.orEmpty().filter { !it.deleted },
            leaveRequests = (leaveRequestsState.value as? UiState.Success)?.data.orEmpty(),
            reconciliations = (reconciliationsState.value as? UiState.Success)?.data.orEmpty()
        )
        ReportExporter.exportJsonData(context, profile.displayName.ifBlank { "NurseFlow" }, json)
            .onSuccess { context.startActivity(it) }
            .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Export failed." }
    }

    fun saveLeaveCategory(code: String, name: String, allocation: Double, paid: Boolean) {
        viewModelScope.launch {
            repository.saveLeaveCategory(code, name, allocation, paid, currentActor())
                .onSuccess { _snackbarMessage.value = "Leave category $code saved." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save category." }
        }
    }

    fun adjustLeaveBalance(
        nurse: StaffDirectoryMember,
        category: LeaveCategory,
        opening: Double,
        earned: Double,
        used: Double,
        adjustments: Double
    ) {
        viewModelScope.launch {
            repository.upsertLeaveBalance(nurse, category, opening, earned, used, adjustments, currentActor())
                .onSuccess { _snackbarMessage.value = "Leave balance updated." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to update balance." }
        }
    }

    fun exportReport(
        context: Context,
        asPdf: Boolean,
        scopeTitle: String,
        duties: List<DutyEntry>,
        overtime: List<OvertimeRecord>,
        periodLabel: String = activePeriod.value.label
    ) {
        val activeDuties = duties.filter { !it.deleted }
        val activeOt = overtime.filter { !it.deleted }
        val stats = computeStats(activeDuties, activeOt)
        val result = if (asPdf) {
            ReportExporter.exportPdfReport(
                context = context,
                title = scopeTitle,
                subtitle = "Generated by NurseFlow • $periodLabel",
                stats = stats,
                duties = activeDuties,
                overtime = activeOt
            )
        } else {
            ReportExporter.exportExcelCsvReport(
                context = context,
                title = "$scopeTitle ($periodLabel)",
                duties = activeDuties,
                overtime = activeOt
            )
        }
        result.onSuccess { shareIntent ->
            context.startActivity(shareIntent)
        }.onFailure { err ->
            _snackbarMessage.value = err.localizedMessage ?: "Failed to export report."
        }
    }

    private companion object {
        const val TAG = "NurseFlowVM"
    }
}
