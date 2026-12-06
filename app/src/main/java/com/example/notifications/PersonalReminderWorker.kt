package com.example.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.local.InstallationGuestSession
import com.example.data.personal.PersonalDatabase
import com.example.data.personal.PersonalSettings
import com.example.data.personal.RoomPersonalRepository
import com.example.domain.personal.Duty
import com.example.domain.personal.intervals
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

internal class PersonalReminderWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val owner = InstallationGuestSession(context.noBackupFilesDir).ownerId()
        val settings = PersonalSettings.instance(context)
        val prefs = settings.observe(owner).first()
        if (!prefs.reminders || prefs.quietHours &&
            ReminderEngine.isCurrentlyInQuietHours(prefs.quietStart, prefs.quietEnd)
        ) return Result.success()

        val now = LocalDateTime.now()
        val due = RoomPersonalRepository(PersonalDatabase.instance(context), owner).records.first()
            .filterIsInstance<Duty>().flatMap(Duty::intervals)
            .map { it.start }.filter { it > now && it <= now.plusMinutes(prefs.reminderLead.toLong()) }
            .minOrNull() ?: return Result.success()
        if (prefs.lastReminder == due.toString()) return Result.success()

        ReminderEngine.ensureChannels(context)
        val target = PendingIntent.getActivity(context, 4901, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, ReminderReceiver.CHANNEL_DUTIES)
            .setSmallIcon(R.drawable.ic_nurseflow_mark)
            .setContentTitle("Upcoming duty")
            .setContentText("Open your personal roster to review your next duty.")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(target)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(4901, notification)
        settings.update(owner) { it.copy(lastReminder = due.toString()) }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context, enabled: Boolean) {
            val manager = WorkManager.getInstance(context)
            if (enabled) manager.enqueueUniquePeriodicWork("personal-duty-reminders", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<PersonalReminderWorker>(15, TimeUnit.MINUTES).build())
            else manager.cancelUniqueWork("personal-duty-reminders")
        }
    }
}
