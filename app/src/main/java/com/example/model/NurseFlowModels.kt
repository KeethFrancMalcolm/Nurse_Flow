package com.example.model

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.ShiftColors
import com.example.ui.theme.contrastingForegroundFor
import com.example.ui.theme.parseHexColor
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONObject

enum class UserRole(val label: String) {
    ADMINISTRATOR("Administrator"),
    SUPERVISOR("Supervisor"),
    NURSE("Nurse")
}

enum class OperatingMode(val label: String) {
    PERSONAL("Personal Mode"),
    CONNECTED_HOSPITAL("Connected Hospital")
}

enum class RosterCycleType(val label: String) {
    CALENDAR_MONTH("Calendar Month (1st – Last)"),
    FIXED_START_DAY("Fixed Monthly Start Day"),
    CUSTOM_RANGE("Custom Date Range"),
    AUTO_DETECT("Auto-Detect from Roster")
}

enum class ActualDutyStatus(val label: String) {
    PLANNED("Planned"),
    COMPLETED("Completed"),
    PENDING_APPROVAL("Pending Approval")
}

enum class DayStatus(val label: String, val shortCode: String) {
    WORKING("Working", "W"),
    DAY_OFF("Day Off", "OFF"),
    PUBLIC_HOLIDAY("Public Holiday", "PH")
}

enum class SupportFeedbackCategory(val label: String) {
    FEATURE_REQUEST("Feature request"),
    BUG_REPORT("Bug report"),
    DESIGN_SUGGESTION("Design suggestion"),
    GENERAL_FEEDBACK("General feedback")
}

enum class ShiftType(
    val displayLabel: String,
    val shortCode: String,
    val defaultStart: String,
    val defaultEnd: String,
    val defaultHours: Double,
    val countsAsWorkingShift: Boolean
) {
    MORNING("Morning", "M", "07:00", "13:00", 6.0, true),
    EVENING("Evening", "E", "13:00", "19:00", 6.0, true),
    NIGHT("Night", "N", "19:00", "07:00", 12.0, true),
    FULL_DAY("Full Day", "FD", "07:00", "19:00", 12.0, true),
    PUBLIC_HOLIDAY("Public Holiday", "PH", "07:00", "13:00", 6.0, true),
    ANNUAL_LEAVE("Annual Leave", "AL", "00:00", "00:00", 0.0, false),
    CASUAL_LEAVE("Casual Leave", "CL", "00:00", "00:00", 0.0, false),
    SICK_LEAVE("Sick Leave", "SL", "00:00", "00:00", 0.0, false),
    LIEU_LEAVE("Lieu Leave", "LL", "00:00", "00:00", 0.0, false),
    OTHER_LEAVE("Other Leave", "OL", "00:00", "00:00", 0.0, false),
    DAY_OFF("Day Off", "OFF", "00:00", "00:00", 0.0, false),
    CHANGED_DUTY("Changed Duty", "CHG", "07:00", "13:00", 6.0, true);

    fun isLeaveType(): Boolean = this in setOf(
        ANNUAL_LEAVE, CASUAL_LEAVE, SICK_LEAVE, LIEU_LEAVE, OTHER_LEAVE
    )

    fun colors(darkTheme: Boolean, customConfig: CalendarColorConfig? = null): Pair<Color, Color> {
        val customHex = customConfig?.hexFor(this).orEmpty()
        if (customHex.isNotBlank()) {
            val defaultPair = defaultColors(darkTheme)
            val parsedBg = parseHexColor(customHex, defaultPair.first)
            val adjustedBg = if (darkTheme) parsedBg.copy(alpha = 0.85f) else parsedBg
            return adjustedBg to contrastingForegroundFor(adjustedBg)
        }
        return defaultColors(darkTheme)
    }

    fun defaultColors(darkTheme: Boolean): Pair<Color, Color> = when (this) {
        MORNING -> if (darkTheme) ShiftColors.MorningBgDark to ShiftColors.MorningFgDark else ShiftColors.MorningBgLight to ShiftColors.MorningFgLight
        EVENING -> if (darkTheme) ShiftColors.EveningBgDark to ShiftColors.EveningFgDark else ShiftColors.EveningBgLight to ShiftColors.EveningFgLight
        NIGHT -> if (darkTheme) ShiftColors.NightBgDark to ShiftColors.NightFgDark else ShiftColors.NightBgLight to ShiftColors.NightFgLight
        FULL_DAY -> if (darkTheme) ShiftColors.FullDayBgDark to ShiftColors.FullDayFgDark else ShiftColors.FullDayBgLight to ShiftColors.FullDayFgLight
        PUBLIC_HOLIDAY -> if (darkTheme) ShiftColors.HolidayBgDark to ShiftColors.HolidayFgDark else ShiftColors.HolidayBgLight to ShiftColors.HolidayFgLight
        ANNUAL_LEAVE -> if (darkTheme) ShiftColors.AnnualLeaveBgDark to ShiftColors.AnnualLeaveFgDark else ShiftColors.AnnualLeaveBgLight to ShiftColors.AnnualLeaveFgLight
        CASUAL_LEAVE -> if (darkTheme) ShiftColors.CasualLeaveBgDark to ShiftColors.CasualLeaveFgDark else ShiftColors.CasualLeaveBgLight to ShiftColors.CasualLeaveFgLight
        SICK_LEAVE -> if (darkTheme) ShiftColors.SickLeaveBgDark to ShiftColors.SickLeaveFgDark else ShiftColors.SickLeaveBgLight to ShiftColors.SickLeaveFgLight
        LIEU_LEAVE -> if (darkTheme) ShiftColors.LieuLeaveBgDark to ShiftColors.LieuLeaveFgDark else ShiftColors.LieuLeaveBgLight to ShiftColors.LieuLeaveFgLight
        OTHER_LEAVE -> if (darkTheme) ShiftColors.OtherLeaveBgDark to ShiftColors.OtherLeaveFgDark else ShiftColors.OtherLeaveBgLight to ShiftColors.OtherLeaveFgLight
        DAY_OFF -> if (darkTheme) ShiftColors.DayOffBgDark to ShiftColors.DayOffFgDark else ShiftColors.DayOffBgLight to ShiftColors.DayOffFgLight
        CHANGED_DUTY -> if (darkTheme) ShiftColors.ChangedBgDark to ShiftColors.ChangedFgDark else ShiftColors.ChangedBgLight to ShiftColors.ChangedFgLight
    }
}

data class CalendarColorConfig(
    val morningHex: String = "",
    val eveningHex: String = "",
    val nightHex: String = "",
    val fullDayHex: String = "",
    val publicHolidayHex: String = "",
    val dayOffHex: String = "",
    val leaveHex: String = "",
    val changedDutyHex: String = ""
) {
    fun hexFor(shiftType: ShiftType): String = when (shiftType) {
        ShiftType.MORNING -> morningHex
        ShiftType.EVENING -> eveningHex
        ShiftType.NIGHT -> nightHex
        ShiftType.FULL_DAY -> fullDayHex
        ShiftType.PUBLIC_HOLIDAY -> publicHolidayHex
        ShiftType.DAY_OFF -> dayOffHex
        ShiftType.ANNUAL_LEAVE,
        ShiftType.CASUAL_LEAVE,
        ShiftType.SICK_LEAVE,
        ShiftType.LIEU_LEAVE,
        ShiftType.OTHER_LEAVE -> leaveHex
        ShiftType.CHANGED_DUTY -> changedDutyHex
    }

    fun toJsonString(): String {
        val obj = JSONObject()
        if (morningHex.isNotBlank()) obj.put("M", morningHex)
        if (eveningHex.isNotBlank()) obj.put("E", eveningHex)
        if (nightHex.isNotBlank()) obj.put("N", nightHex)
        if (fullDayHex.isNotBlank()) obj.put("FD", fullDayHex)
        if (publicHolidayHex.isNotBlank()) obj.put("PH", publicHolidayHex)
        if (dayOffHex.isNotBlank()) obj.put("OFF", dayOffHex)
        if (leaveHex.isNotBlank()) obj.put("LEAVE", leaveHex)
        if (changedDutyHex.isNotBlank()) obj.put("CHG", changedDutyHex)
        return obj.toString()
    }

    companion object {
        fun fromJsonString(raw: String): CalendarColorConfig {
            if (raw.isBlank()) return CalendarColorConfig()
            return try {
                val obj = JSONObject(raw)
                CalendarColorConfig(
                    morningHex = obj.optString("M", ""),
                    eveningHex = obj.optString("E", ""),
                    nightHex = obj.optString("N", ""),
                    fullDayHex = obj.optString("FD", ""),
                    publicHolidayHex = obj.optString("PH", ""),
                    dayOffHex = obj.optString("OFF", ""),
                    leaveHex = obj.optString("LEAVE", ""),
                    changedDutyHex = obj.optString("CHG", "")
                )
            } catch (_: Exception) {
                CalendarColorConfig()
            }
        }
    }
}

enum class RosterStatus { DRAFT, EXTRACTED, PUBLISHED, ARCHIVED }
enum class ConfirmationStatus { PUBLISHED, CONFIRMED, PENDING_CHANGE, CHANGED }
enum class ExchangeStatus(val label: String) {
    PENDING_PEER("Awaiting Peer"),
    PENDING_SUPERVISOR("Supervisor Review"),
    PENDING_ADMIN("Admin Approval"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    CANCELLED("Cancelled")
}
enum class OvertimeStatus(val label: String) {
    PENDING("Pending Review"),
    VERIFIED_BY_SUPERVISOR("Supervisor Verified"),
    APPROVED("Approved"),
    REJECTED("Rejected")
}
enum class LeaveRequestStatus(val label: String) {
    PENDING("Pending"),
    SUPERVISOR_VERIFIED("Supervisor Verified"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    CANCELLED("Cancelled")
}
enum class ReconciliationStatus(val label: String) {
    OPEN("Open"),
    SUBMITTED("Submitted"),
    CHANGES_REQUESTED("Corrections Requested"),
    APPROVED("Approved")
}
enum class NotificationCategory(val label: String) {
    ROSTER_PUBLISHED("Roster"),
    UPCOMING_DUTY("Upcoming"),
    SHIFT_EXCHANGE("Exchange"),
    OVERTIME("Overtime"),
    LEAVE("Leave"),
    RECONCILIATION("Reconciliation")
}

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T {
    if (raw.isNullOrBlank()) return default
    return enumValues<T>().firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: default
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = UserRole.NURSE.name,
    val departmentId: String = "",
    val departmentName: String = "",
    val employeeCode: String = "",
    val title: String = "Registered Nurse",
    val operatingMode: String = OperatingMode.CONNECTED_HOSPITAL.name,
    val schemaVersion: Long = 1L,
    val onboardingCompleted: Boolean = false,
    val joinedOrgId: String = "",
    val orgMembershipRole: String = "",
    // Personal information
    val fullName: String = "",
    val preferredName: String = "",
    val photoUriOrUrl: String = "",
    val mobileNumber: String = "",
    val preferredLanguage: String = "English",
    val country: String = "",
    val timeZone: String = "",
    // Professional information
    val nursingRegNumber: String = "",
    val nursingGrade: String = "",
    val hospitalName: String = "",
    val additionalDepartments: String = "",
    val employmentType: String = "Full-Time",
    val joiningDate: String = "",
    val employmentStatus: String = "Active",
    // Emergency optional contact
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    // Work & duty preferences
    val preferredShiftTypes: List<String> = emptyList(),
    val rosterCycleType: String = RosterCycleType.CALENDAR_MONTH.name,
    val rosterCycleStartDay: Long = 1L,
    val customPeriodStart: String = "",
    val customPeriodEnd: String = "",
    val defaultStartTime: String = "07:00",
    val defaultEndTime: String = "13:00",
    val defaultBreakMinutes: Long = 30L,
    val preferredCalendarView: String = "MONTH",
    val firstDayOfWeek: String = "MONDAY",
    val timeFormat24h: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val customColorPaletteJson: String = "",
    val lastSelectedOvertimeDeptId: String = "",
    val lastSelectedOvertimeDeptName: String = "",
    // Reminder preferences
    val remindUpcomingDuties: Boolean = true,
    val remindUpcomingLeadMinutes: Long = 120L,
    val remindLeaveUpdates: Boolean = true,
    val remindShiftChanges: Boolean = true,
    val remindOvertimeUpdates: Boolean = true,
    val remindMonthEndReconciliation: Boolean = true,
    val quietHoursEnabled: Boolean = true,
    val quietHoursStart: String = "22:00",
    val quietHoursEnd: String = "07:00",
    // Cloud backup metadata
    val autoBackupEnabled: Boolean = false,
    val autoBackupFrequency: String = "WEEKLY",
    val lastBackupAtMillis: Long = 0L,
    val lastBackupStatus: String = "",
    // Account deletion flag
    val deletionRequested: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val roleEnum: UserRole get() = safeEnum(role, UserRole.NURSE)
    val operatingModeEnum: OperatingMode get() = safeEnum(operatingMode, OperatingMode.PERSONAL)
    val rosterCycleEnum: RosterCycleType get() = safeEnum(rosterCycleType, RosterCycleType.CALENDAR_MONTH)
    val colorConfig: CalendarColorConfig get() = CalendarColorConfig.fromJsonString(customColorPaletteJson)
}

@Keep
@IgnoreExtraProperties
data class StaffDirectoryMember(
    @DocumentId val id: String = "",
    val staffUid: String = "",
    val displayName: String = "",
    val employeeCode: String = "",
    val role: String = UserRole.NURSE.name,
    val departmentId: String = "",
    val departmentName: String = "",
    val title: String = "Registered Nurse",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val roleEnum: UserRole get() = safeEnum(role, UserRole.NURSE)
}

@Keep
@IgnoreExtraProperties
data class Department(
    @DocumentId val id: String = "",
    val name: String = "",
    val code: String = "",
    val supervisorId: String = "",
    val minRestHoursBetweenShifts: Long = 11L,
    val maxWeeklyHours: Long = 48L,
    val maxConsecutiveNightShifts: Long = 4L,
    val rosterCycleType: String = RosterCycleType.CALENDAR_MONTH.name,
    val rosterCycleStartDay: Long = 1L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val rosterCycleEnum: RosterCycleType get() = safeEnum(rosterCycleType, RosterCycleType.CALENDAR_MONTH)
}

@Keep
@IgnoreExtraProperties
data class CustomDepartment(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val code: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class ClinicalDepartmentOption(
    val id: String,
    val name: String,
    val code: String,
    val isOfficialCatalog: Boolean = true,
    val isCustomUserDept: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class ShiftDictionaryItem(
    @DocumentId val id: String = "",
    val code: String = "",
    val label: String = "",
    val category: String = ShiftType.MORNING.name,
    val startTime: String = "07:00",
    val endTime: String = "13:00",
    val durationHours: Double = 6.0,
    val crossesMidnight: Boolean = false,
    val allowMultiplePerDay: Boolean = true,
    val colorHex: String = "",
    val ownerUid: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val shiftCategory: ShiftType get() = safeEnum(category, ShiftType.MORNING)
}

@Keep
@IgnoreExtraProperties
data class CustomLeaveType(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val shortCode: String = "",
    val name: String = "",
    val colorHex: String = "#166534",
    val description: String = "",
    val affectsLeaveBalance: Boolean = false,
    val requiresOrgApproval: Boolean = false,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CalendarDayRecord(
    @DocumentId val id: String = "",
    val date: String = "",
    val monthKey: String = "",
    val dayStatus: String = DayStatus.WORKING.name,
    val shiftCodes: List<String> = emptyList(),
    val normalizedCode: String = "",
    val leaveCode: String = "",
    val leaveName: String = "",
    val totalHours: Double = 0.0,
    val originalSnapshotSummary: String = "",
    val notes: String = "",
    val personalEdit: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MonthlyRoster(
    @DocumentId val id: String = "",
    val departmentId: String = "",
    val departmentName: String = "",
    val monthKey: String = "",
    val periodStartDate: String = "",
    val periodEndDate: String = "",
    val periodDetectionReason: String = "",
    @get:PropertyName("isPersonalRoster")
    @PropertyName("isPersonalRoster")
    val isPersonalRoster: Boolean = false,
    val title: String = "",
    val status: String = RosterStatus.DRAFT.name,
    val sourceFileName: String = "",
    val sourceMimeType: String = "",
    val aiConfidenceAvg: Double = 1.0,
    val uploadedByUid: String = "",
    val publishedByUid: String = "",
    val entryCount: Long = 0L,
    val warningCount: Long = 0L,
    val reviewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: RosterStatus get() = safeEnum(status, RosterStatus.DRAFT)
}

@Keep
@IgnoreExtraProperties
data class DutyEntry(
    @DocumentId val id: String = "",
    val rosterId: String = "",
    val nurseId: String = "",
    val nurseName: String = "",
    val departmentId: String = "",
    val departmentName: String = "",
    val date: String = "",
    val monthKey: String = "",
    val shiftCode: String = "",
    val shiftType: String = ShiftType.MORNING.name,
    val combinedShiftCodes: List<String> = emptyList(),
    val dayStatus: String = DayStatus.WORKING.name,
    val customLeaveCode: String = "",
    val customColorHex: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val durationHours: Double = 0.0,
    val confirmationStatus: String = ConfirmationStatus.PUBLISHED.name,
    val actualDutyStatus: String = ActualDutyStatus.PLANNED.name,
    @get:PropertyName("isPersonalEdit")
    @PropertyName("isPersonalEdit")
    val isPersonalEdit: Boolean = false,
    val deleted: Boolean = false,
    val originalShiftCode: String = "",
    val originalShiftType: String = ShiftType.MORNING.name,
    val originalStartTime: String = "",
    val originalEndTime: String = "",
    val originalRosterRef: String = "",
    val extractionConfidence: Double = 1.0,
    val sourceCellHint: String = "",
    val notes: String = "",
    val changeHistoryCount: Long = 0L,
    val lastChangedSummary: String = "",
    val published: Boolean = false,
    val uploadedByUid: String = "",
    val reviewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val shiftTypeEnum: ShiftType get() = safeEnum(shiftType, ShiftType.MORNING)
    val originalShiftTypeEnum: ShiftType get() = safeEnum(originalShiftType, ShiftType.MORNING)
    val confirmationEnum: ConfirmationStatus get() = safeEnum(confirmationStatus, ConfirmationStatus.PUBLISHED)
    val actualStatusEnum: ActualDutyStatus get() = safeEnum(actualDutyStatus, ActualDutyStatus.PLANNED)
    val dayStatusEnum: DayStatus get() = safeEnum(dayStatus, DayStatus.WORKING)

    fun effectiveComponentCodes(): List<String> {
        if (combinedShiftCodes.isNotEmpty()) return combinedShiftCodes
        val clean = shiftCode.trim().uppercase()
        return when (clean) {
            "FD" -> listOf("M", "E")
            "FD+N", "M+E+N" -> listOf("M", "E", "N")
            "E+N" -> listOf("E", "N")
            "M+N" -> listOf("M", "N")
            "" -> listOf(shiftTypeEnum.shortCode)
            else -> clean.split("+").map { it.trim() }.filter { it.isNotEmpty() }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ShiftExchangeRequest(
    @DocumentId val id: String = "",
    val requesterId: String = "",
    val requesterName: String = "",
    val targetNurseId: String = "",
    val targetNurseName: String = "",
    val departmentId: String = "",
    val departmentName: String = "",
    val originalDutyId: String = "",
    val originalDate: String = "",
    val originalShiftType: String = ShiftType.MORNING.name,
    val originalShiftLabel: String = "",
    val proposedDate: String = "",
    val proposedShiftType: String = ShiftType.EVENING.name,
    val proposedShiftLabel: String = "",
    val reason: String = "",
    val status: String = ExchangeStatus.PENDING_SUPERVISOR.name,
    val peerDecisionNote: String = "",
    val supervisorNote: String = "",
    val supervisorUid: String = "",
    val adminNote: String = "",
    val adminUid: String = "",
    val participantUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: ExchangeStatus get() = safeEnum(status, ExchangeStatus.PENDING_SUPERVISOR)
    val originalShiftEnum: ShiftType get() = safeEnum(originalShiftType, ShiftType.MORNING)
    val proposedShiftEnum: ShiftType get() = safeEnum(proposedShiftType, ShiftType.EVENING)
}

@Keep
@IgnoreExtraProperties
data class OvertimeRecord(
    @DocumentId val id: String = "",
    val nurseId: String = "",
    val nurseName: String = "",
    val departmentId: String = "",
    val departmentName: String = "",
    val date: String = "",
    val monthKey: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val durationHours: Double = 0.0,
    val reason: String = "",
    val supportingNotes: String = "",
    val attachmentName: String = "",
    val status: String = OvertimeStatus.PENDING.name,
    val approvingSupervisorUid: String = "",
    val approvingSupervisorName: String = "",
    val adminDecisionNote: String = "",
    val overlapWarning: String = "",
    val deleted: Boolean = false,
    val participantUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: OvertimeStatus get() = safeEnum(status, OvertimeStatus.PENDING)
}

@Keep
@IgnoreExtraProperties
data class LeaveCategory(
    @DocumentId val id: String = "",
    val code: String = "",
    val name: String = "",
    val defaultAnnualAllocation: Double = 0.0,
    val requiresApproval: Boolean = true,
    val paidLeave: Boolean = true,
    val colorHex: String = "#166534",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaveBalance(
    @DocumentId val id: String = "",
    val nurseId: String = "",
    val nurseName: String = "",
    val departmentId: String = "",
    val categoryCode: String = "",
    val categoryName: String = "",
    val year: Long = 2026L,
    val openingBalance: Double = 0.0,
    val earned: Double = 0.0,
    val used: Double = 0.0,
    val adjustments: Double = 0.0,
    val remainingBalance: Double = 0.0,
    val reviewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaveRequest(
    @DocumentId val id: String = "",
    val nurseId: String = "",
    val nurseName: String = "",
    val departmentId: String = "",
    val departmentName: String = "",
    val categoryCode: String = "",
    val categoryName: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val daysRequested: Double = 1.0,
    val reason: String = "",
    val status: String = LeaveRequestStatus.PENDING.name,
    val supervisorNote: String = "",
    val adminNote: String = "",
    val participantUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: LeaveRequestStatus get() = safeEnum(status, LeaveRequestStatus.PENDING)
}

@Keep
@IgnoreExtraProperties
data class ReconciliationDiscrepancy(
    val date: String = "",
    val type: String = "",
    val publishedShift: String = "",
    val reportedActual: String = "",
    val notes: String = ""
)

@Keep
@IgnoreExtraProperties
data class MonthlyReconciliation(
    @DocumentId val id: String = "",
    val nurseId: String = "",
    val nurseName: String = "",
    val departmentId: String = "",
    val departmentName: String = "",
    val monthKey: String = "",
    val status: String = ReconciliationStatus.OPEN.name,
    val discrepancies: List<Map<String, Any>> = emptyList(),
    val nurseSummaryNote: String = "",
    val adminReviewNote: String = "",
    val participantUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: ReconciliationStatus get() = safeEnum(status, ReconciliationStatus.OPEN)

    fun parsedDiscrepancies(): List<ReconciliationDiscrepancy> = discrepancies.map { map ->
        ReconciliationDiscrepancy(
            date = map["date"] as? String ?: "",
            type = map["type"] as? String ?: "",
            publishedShift = map["publishedShift"] as? String ?: "",
            reportedActual = map["reportedActual"] as? String ?: "",
            notes = map["notes"] as? String ?: ""
        )
    }
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val recipientUid: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = NotificationCategory.ROSTER_PUBLISHED.name,
    val relatedEntityId: String = "",
    val readFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: NotificationCategory get() = safeEnum(category, NotificationCategory.ROSTER_PUBLISHED)
}

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val actorRole: String = UserRole.NURSE.name,
    val action: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val previousState: String = "",
    val newState: String = "",
    val summary: String = "",
    val adminUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportConfig(
    @DocumentId val id: String = "",
    val supportWhatsAppNumber: String = "",
    val supportEmail: String = "",
    val buyMeACoffeeUrl: String = "",
    val appWebsiteUrl: String = "",
    val privacyPolicyUrl: String = "",
    val termsUrl: String = "",
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportFeedback(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val category: String = SupportFeedbackCategory.FEATURE_REQUEST.name,
    val message: String = "",
    val screenshotHint: String = "",
    val channel: String = "IN_APP",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BackupManifest(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val label: String = "",
    val triggerType: String = "MANUAL", // MANUAL, AUTO, PRE_MIGRATION
    val pinned: Boolean = false,
    val schemaVersion: Long = 2L,
    val recordCountsJson: String = "",
    val checksumSha256: String = "",
    val byteSize: Long = 0L,
    val encrypted: Boolean = false,
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class BackupRestoreMode(val label: String) {
    MERGE("Merge with Current Data"),
    REPLACE("Restore Exact Point-in-Time Snapshot")
}

// --- AI ROSTER SCANNER DRAFT, PERIOD & CONFLICT MODELS ---

data class RosterPeriod(
    val startDate: String,
    val endDate: String,
    val label: String,
    val cycleType: RosterCycleType
)

enum class ScannerStage(val label: String, val progress: Float) {
    IDLE("Ready", 0f),
    PREPARING_DOCUMENT("Preparing document...", 0.16f),
    SENDING_TO_GEMINI("Sending to Gemini...", 0.36f),
    DETECTING_STRUCTURE("Detecting schedule period & structure...", 0.56f),
    IDENTIFYING_EMPLOYEES("Identifying employee rows...", 0.74f),
    MAPPING_SHIFT_CODES("Mapping shift codes & timings...", 0.90f),
    READY_FOR_REVIEW("Ready for review", 1.0f),
    FAILED("Extraction unavailable", 0f)
}

data class DetectedEmployeeRow(
    val nurseName: String,
    val employeeCode: String = "",
    val rowIndex: Int,
    val shiftCount: Int = 0,
    val matchedSelf: Boolean = false
)

data class ExtractedRosterEntry(
    val localId: String,
    val nurseName: String,
    val matchedNurseId: String,
    val employeeCode: String,
    val date: String,
    val shiftCode: String,
    val shiftType: ShiftType,
    val startTime: String,
    val endTime: String,
    val durationHours: Double,
    val confidence: Double,
    val uncertain: Boolean,
    val uncertaintyReason: String,
    val sourceCellHint: String,
    val sourceRowIndex: Int,
    val sourceColIndex: Int,
    val notes: String
)

data class ExtractedRosterDraft(
    val title: String,
    val monthKey: String,
    val periodStartDate: String,
    val periodEndDate: String,
    val periodConfidence: Double,
    val periodDetectionReason: String,
    val sourceFileName: String,
    val sourceMimeType: String,
    val summaryNotes: String,
    val entries: List<ExtractedRosterEntry>,
    val detectedUncertainCount: Int,
    val detectedEmployees: List<DetectedEmployeeRow> = emptyList(),
    val selectedEmployeeRowIndex: Int? = null,
    val confirmedByUser: Boolean = false,
    val gatewayUsed: String = "Firebase AI Logic (Gemini)",
    val retainedSourceUri: String = ""
)

enum class QuickDutyOperation { MOVE, CHANGE, DUPLICATE, ADD, REMOVE, COMPLETE, NOTE, PAINT, ERASE }

data class UndoableDutyAction(
    val id: String,
    val summary: String,
    val operation: QuickDutyOperation,
    val affectedDutyId: String,
    val previousDuty: DutyEntry?,
    val createdDutyId: String? = null,
    val newDutyState: DutyEntry? = null
)

enum class ConflictSeverity { HIGH, MEDIUM }

data class ConflictWarning(
    val id: String,
    val severity: ConflictSeverity,
    val category: String,
    val nurseName: String,
    val date: String,
    val message: String
)

data class DutyStatistics(
    val morningCount: Int = 0,
    val eveningCount: Int = 0,
    val nightCount: Int = 0,
    val fullDayCount: Int = 0,
    val publicHolidayCount: Int = 0,
    val dayOffCount: Int = 0,
    val leaveCount: Int = 0,
    val changedDutyCount: Int = 0,
    val totalWorkingHours: Double = 0.0,
    val approvedOvertimeHours: Double = 0.0,
    val pendingOvertimeHours: Double = 0.0
)

data class MonthlySummaryMetrics(
    val morningCount: Int = 0,
    val eveningCount: Int = 0,
    val nightCount: Int = 0,
    val fullDayCount: Int = 0,
    val fullDayNightCount: Int = 0,
    val morningNightCount: Int = 0,
    val eveningNightCount: Int = 0,
    val daysOffCount: Int = 0,
    val publicHolidayCount: Int = 0,
    val leaveDaysCount: Int = 0,
    val totalScheduledHours: Double = 0.0,
    val isUnitBreakdown: Boolean = false
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
