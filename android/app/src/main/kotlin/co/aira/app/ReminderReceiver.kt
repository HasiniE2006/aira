package co.aira.app

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.util.Patterns
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*

const val ACTION_RESCHEDULE = "co.aira.app.ACTION_RESCHEDULE"

/**
 * Fires when the AlarmManager alarm triggers.
 */
class ReminderReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "ReminderReceiver"
        private const val GROUP_KEY_REMINDERS = "aira_reminder_group"
        private const val SUMMARY_ID = 9999
    }

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                val reminderId = intent.getLongExtra("reminder_id", -1)
                if (reminderId < 0) return@launch

                val db = ReminderDatabaseHelper.getInstance(context)
                val reminder = db.getReminderById(reminderId) ?: return@launch
                
                // Reverted: Use raw content as requested ("dont clean text be as it is")
                val content = reminder["content"] as String
                val deliveryMode = reminder["delivery_mode"] as String
                val isAlarm = deliveryMode == ReminderDatabaseHelper.MODE_ALARM

                Log.d(TAG, "Alarm triggered for reminder $reminderId (mode=$deliveryMode)")
                
                withContext(kotlinx.coroutines.Dispatchers.Main) {
                    AlarmHelper.createNotificationChannel(context)
                }

                val donePi = makeActionPi(context, reminderId, "ACTION_DONE", 1)
                val laterPi = makeActionPi(context, reminderId, "ACTION_LATER", 2)
                val dismissPi = makeActionPi(context, reminderId, "ACTION_DISMISS", 6)

                val channelId = if (isAlarm) AlarmHelper.ALARM_CHANNEL_ID else AlarmHelper.CHANNEL_ID
                
                val builder = NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(if (isAlarm) "⚠️ AIRA — Alarm" else "AIRA Reminder")
                    .setContentText(content)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(content))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(if (isAlarm) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
                    .setAutoCancel(true)
                    .setDeleteIntent(dismissPi)
                    .setOngoing(isAlarm)
                    .setGroup(GROUP_KEY_REMINDERS)
                    .addAction(0, "Done", donePi)
                    .addAction(0, "Later", laterPi)
                    .addAction(makeRescheduleAction(context, reminderId))

                if (isAlarm && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                    builder.setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI)
                           .setVibrate(longArrayOf(0, 1000, 500, 1000))
                }
                
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                
                try {
                    nm.notify(reminderId.toInt(), builder.build())

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        val activeCount = nm.activeNotifications.count {
                            it.notification.group == GROUP_KEY_REMINDERS && it.id != SUMMARY_ID
                        }

                        if (activeCount > 1) {
                            val launchIntent = Intent(context, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            }
                            val contentPi = PendingIntent.getActivity(
                                context, 0, launchIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                            )

                            val summaryBuilder = NotificationCompat.Builder(context, channelId)
                                .setContentTitle("AIRA Reminders")
                                .setContentText("$activeCount reminders pending")
                                .setSmallIcon(R.mipmap.ic_launcher)
                                .setStyle(NotificationCompat.InboxStyle().setSummaryText("$activeCount pending"))
                                .setGroup(GROUP_KEY_REMINDERS)
                                .setGroupSummary(true)
                                .setAutoCancel(true)
                                .setContentIntent(contentPi)

                            nm.notify(SUMMARY_ID, summaryBuilder.build())
                        }
                    }
                } catch (e: SecurityException) {
                    Log.e(TAG, "Notification permission revoked.", e)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in ReminderReceiver", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun makeActionPi(
        context: Context, 
        reminderId: Long, 
        action: String, 
        code: Int, 
        isMutable: Boolean = false
    ): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra("reminder_id", reminderId)
        }
        val flags = if (isMutable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(
            context, (reminderId * 10 + code).toInt(), intent, flags
        )
    }

    private fun makeRescheduleAction(context: Context, reminderId: Long): NotificationCompat.Action {
        val remoteInput = androidx.core.app.RemoteInput.Builder("key_reschedule_text")
            .setLabel("e.g. 7:00pm, in 2 hours")
            .build()

        val reschedulePi = makeActionPi(context, reminderId, ACTION_RESCHEDULE, 7, isMutable = true)

        return NotificationCompat.Action.Builder(
            0, // No icon for now to avoid build issues
            "Edit",
            reschedulePi
        )
        .addRemoteInput(remoteInput)
        .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
        .setShowsUserInterface(false)
        .build()
    }

}
