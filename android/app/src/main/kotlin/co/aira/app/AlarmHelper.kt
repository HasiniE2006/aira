package co.aira.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log

import androidx.work.*
import java.util.concurrent.TimeUnit
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.ExistingPeriodicWorkPolicy

/**
 * Minimal scheduling engine — preset-based timers only.
 */
object AlarmHelper {

    private const val TAG = "AlarmHelper"
    // v2 channels to force sound updates (switching from Alarm to Notification sounds)
    const val CHANNEL_ID = "aira_reminders_v2"
    const val ALARM_CHANNEL_ID = "aira_alarm_channel_v2"


    // ── Notification Channels ───────────────

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            
            val channel = NotificationChannel(
                CHANNEL_ID,
                "AIRA Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Reminder notifications with Done/Clear actions"
                // Changed from ALARM to NOTIFICATION sound as requested
                setSound(
                    android.provider.Settings.System.DEFAULT_NOTIFICATION_URI,
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                        .build()
                )
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 1000, 500, 1000)
            }
            nm.createNotificationChannel(channel)

            val alarmChannel = NotificationChannel(
                ALARM_CHANNEL_ID,
                "AIRA Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Escalated alarm notifications"
                setSound(
                    android.provider.Settings.System.DEFAULT_NOTIFICATION_URI,
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                        .build()
                )
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 1000, 500, 1000)
            }
            nm.createNotificationChannel(alarmChannel)
        }
    }

    // ── Timer ───────────────────────────────

    private fun makeIntentForReminder(context: Context, reminderId: Long): Intent {
        return Intent(context, ReminderReceiver::class.java).apply {
            putExtra("reminder_id", reminderId)
        }
    }

    private fun makePendingIntent(context: Context, reminderId: Long): PendingIntent {
        val code = (reminderId * 10).toInt()
        return PendingIntent.getBroadcast(
            context,
            code,
            makeIntentForReminder(context, reminderId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun cancelAlarm(context: Context, reminderId: Long) {
        val pi = PendingIntent.getBroadcast(
            context,
            (reminderId * 10).toInt(),
            makeIntentForReminder(context, reminderId),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(pi)
            pi.cancel()
            Log.d(TAG, "Alarm cancelled for reminder $reminderId")
        }
    }

    fun scheduleNotification(context: Context, reminderId: Long, triggerAtMillis: Long) {
        createNotificationChannel(context)
        cancelAlarm(context, reminderId)

        val safeTriggerAtMillis = maxOf(triggerAtMillis, System.currentTimeMillis() + 5000L)
        val pi = makePendingIntent(context, reminderId)
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTriggerAtMillis, pi)
            Log.d(TAG, "Notification scheduled for reminder $reminderId at $safeTriggerAtMillis")
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm permission revoked. Falling back to inexact alarm.", e)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTriggerAtMillis, pi)
        }
    }

    fun scheduleReminder(context: Context, reminderId: Long, triggerAtMillis: Long) {
        scheduleNotification(context, reminderId, triggerAtMillis)
    }

    fun scheduleWorkSync(context: Context) {
        val constraints = Constraints.Builder().setRequiresBatteryNotLow(true).build()
        val syncRequest = PeriodicWorkRequestBuilder<CalendarSyncWorker>(12, TimeUnit.HOURS)
            .setConstraints(constraints)
            .addTag("calendar_sync")
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "CalendarSync",
            ExistingPeriodicWorkPolicy.KEEP,
            syncRequest
        )
        Log.d(TAG, "WorkManager periodic sync scheduled (12h interval)")
    }
}
