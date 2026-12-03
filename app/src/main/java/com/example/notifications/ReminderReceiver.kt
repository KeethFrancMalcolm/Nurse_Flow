package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "NurseFlow Duty Reminder"
        val body = intent.getStringExtra(EXTRA_BODY) ?: "Check your upcoming nursing schedule."
        val channelId = intent.getStringExtra(EXTRA_CHANNEL_ID) ?: CHANNEL_DUTIES
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, 1001)
        val quietEnabled = intent.getBooleanExtra(EXTRA_QUIET_ENABLED, false)
        val quietStart = intent.getStringExtra(EXTRA_QUIET_START) ?: "22:00"
        val quietEnd = intent.getStringExtra(EXTRA_QUIET_END) ?: "07:00"

        if (quietEnabled && ReminderEngine.isCurrentlyInQuietHours(quietStart, quietEnd)) {
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ReminderEngine.ensureChannels(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            notifId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_nurseflow_mark)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .build()

        NotificationManagerCompat.from(context).notify(notifId, notification)
    }

    companion object {
        const val CHANNEL_DUTIES = "nurseflow_duties"
        const val CHANNEL_UPDATES = "nurseflow_updates"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_CHANNEL_ID = "extra_channel_id"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        const val EXTRA_QUIET_ENABLED = "extra_quiet_enabled"
        const val EXTRA_QUIET_START = "extra_quiet_start"
        const val EXTRA_QUIET_END = "extra_quiet_end"
    }
}
