package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.DutyEntry
import com.example.model.UserProfile
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object ReminderEngine {

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(NotificationManager::class.java) ?: return
            val dutyChannel = NotificationChannel(
                ReminderReceiver.CHANNEL_DUTIES,
                "Upcoming Shift Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Personal pre-shift and month-end reconciliation reminders"
            }
            val updatesChannel = NotificationChannel(
                ReminderReceiver.CHANNEL_UPDATES,
                "Approvals & Schedule Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shift exchange, leave, and overtime approval reminders"
            }
            mgr.createNotificationChannel(dutyChannel)
            mgr.createNotificationChannel(updatesChannel)
        }
    }

    fun isCurrentlyInQuietHours(
        startStr: String,
        endStr: String,
        now: LocalTime = LocalTime.now()
    ): Boolean {
        val start = parseTime(startStr) ?: return false
        val end = parseTime(endStr) ?: return false
        if (start == end) return false
        return if (start.isBefore(end)) {
            !now.isBefore(start) && now.isBefore(end)
        } else {
            // Overnight window e.g. 22:00 to 07:00
            !now.isBefore(start) || now.isBefore(end)
        }
    }

    fun scheduleUpcomingDutyReminders(
        context: Context,
        profile: UserProfile,
        duties: List<DutyEntry>
    ): Int {
        ensureChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return 0
        val nowMillis = System.currentTimeMillis()
        var scheduledCount = 0

        if (!profile.remindUpcomingDuties) return 0

        val leadMinutes = profile.remindUpcomingLeadMinutes.coerceIn(15L, 1440L)
        val zone = ZoneId.systemDefault()
        val upcoming = duties
            .filter { it.nurseId == profile.userId && it.shiftTypeEnum.countsAsWorkingShift }
            .sortedBy { it.date }
            .take(10)

        upcoming.forEachIndexed { idx, duty ->
            val date = try { LocalDate.parse(duty.date) } catch (_: Exception) { null } ?: return@forEachIndexed
            val start = parseTime(duty.startTime) ?: LocalTime.of(7, 0)
            val triggerLdt = LocalDateTime.of(date, start).minusMinutes(leadMinutes)
            val triggerMillis = triggerLdt.atZone(zone).toInstant().toEpochMilli()

            if (triggerMillis > nowMillis) {
                val intent = Intent(context, ReminderReceiver::class.java).apply {
                    putExtra(ReminderReceiver.EXTRA_TITLE, "Upcoming ${duty.shiftTypeEnum.displayLabel} Shift")
                    putExtra(
                        ReminderReceiver.EXTRA_BODY,
                        "${duty.date} • ${duty.startTime}–${duty.endTime} at ${duty.departmentName}"
                    )
                    putExtra(ReminderReceiver.EXTRA_CHANNEL_ID, ReminderReceiver.CHANNEL_DUTIES)
                    putExtra(ReminderReceiver.EXTRA_NOTIF_ID, 2000 + idx)
                    putExtra(ReminderReceiver.EXTRA_QUIET_ENABLED, profile.quietHoursEnabled)
                    putExtra(ReminderReceiver.EXTRA_QUIET_START, profile.quietHoursStart)
                    putExtra(ReminderReceiver.EXTRA_QUIET_END, profile.quietHoursEnd)
                }
                val pending = PendingIntent.getBroadcast(
                    context,
                    2000 + idx,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
                scheduledCount++
            }
        }
        return scheduledCount
    }

    fun sendImmediateTestReminder(context: Context, profile: UserProfile): Boolean {
        if (profile.quietHoursEnabled && isCurrentlyInQuietHours(profile.quietHoursStart, profile.quietHoursEnd)) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        ensureChannels(context)
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            9001,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, ReminderReceiver.CHANNEL_DUTIES)
            .setSmallIcon(R.drawable.ic_nurseflow_mark)
            .setContentTitle("NurseFlow Reminders Active")
            .setContentText("You will receive shift reminders ${profile.remindUpcomingLeadMinutes} mins prior, honoring Quiet Hours.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .build()
        NotificationManagerCompat.from(context).notify(9001, notification)
        return true
    }

    private fun parseTime(raw: String): LocalTime? = try {
        LocalTime.parse(raw.trim())
    } catch (_: Exception) {
        null
    }
}
