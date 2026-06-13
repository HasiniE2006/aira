package co.aira.app

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import kotlinx.coroutines.*

/**
 * Handles Done / Clear / Important button taps from notification.
 * - Done → marks reminder as "done", cancels alarm, dismisses notification
 * - Clear → deletes reminder, cancels alarm, dismisses notification
 * - Important → escalates to ALARM mode, reschedules with same preset interval
 */
class ReminderActionReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "ReminderActionReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val reminderId = intent.getLongExtra("reminder_id", -1)
                val contentId = intent.getIntExtra("content_id", -1)
                
                // Allow suggestion actions that don't have a database ID yet
                if (reminderId < 0 && 
                    action != "co.aira.app.ADD_SUGGESTION" && 
                    action != "co.aira.app.IGNORE_SUGGESTION") return@launch

                val db = ReminderDatabaseHelper.getInstance(context)
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

                when (action) {
                    "co.aira.app.ADD_SUGGESTION" -> {
                        val content = intent.getStringExtra("content") ?: ""
                        val time = intent.getLongExtra("time", 0L)
                        if (content.isNotEmpty() && time > 0) {
                            val newId = db.insertReminder(
                                content = content,
                                reminderTime = time,
                                deliveryMode = ReminderDatabaseHelper.MODE_NOTIFICATION,
                                isShadow = false
                            )
                            AlarmHelper.scheduleReminder(context, newId, time)
                            HapticManager.completionFeedback(context)
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, "Added to AIRA", Toast.LENGTH_SHORT).show()
                            }
                        }
                        if (contentId != -1) nm.cancel(contentId)
                    }
                    "co.aira.app.IGNORE_SUGGESTION" -> {
                        if (contentId != -1) nm.cancel(contentId)
                    }
                    "ACTION_DONE" -> {
                        AiraRepository.markDone(context, reminderId)
                        nm.cancel(reminderId.toInt())
                        AiraWidgetProvider.sendUpdateBroadcast(context)
                        Log.d(TAG, "Reminder $reminderId marked done")
                    }
                    "ACTION_DISMISS" -> {
                        AlarmHelper.cancelAlarm(context, reminderId)
                        db.updateStatus(reminderId, ReminderDatabaseHelper.STATUS_DONE)
                        nm.cancel(reminderId.toInt())
                        Log.d(TAG, "Reminder $reminderId dismissed")
                    }
                    "ACTION_LATER" -> {
                        val reminder = db.getReminderById(reminderId) ?: return@launch
                        val snoozeCount = reminder["snooze_count"] as? Int ?: 0

                        AlarmHelper.cancelAlarm(context, reminderId)
                        nm.cancel(reminderId.toInt())

                        val addMinutes = if (snoozeCount == 0) 60 else 90
                        val cal = java.util.Calendar.getInstance().apply {
                            timeInMillis = System.currentTimeMillis()
                            add(java.util.Calendar.MINUTE, addMinutes)
                        }


                        val newTimeMs = cal.timeInMillis
                        db.updateSnoozeTime(reminderId, newTimeMs, snoozeCount + 1)
                        AlarmHelper.scheduleReminder(context, reminderId, newTimeMs)
                        HapticManager.rescheduleFeedback(context)
                        Log.d(TAG, "Reminder $reminderId snoozed to $newTimeMs")
                    }
                    ACTION_RESCHEDULE -> {
                        val remoteInput = androidx.core.app.RemoteInput.getResultsFromIntent(intent)
                        val text = remoteInput?.getCharSequence("key_reschedule_text")?.toString()?.trim()
                        
                        if (text.isNullOrBlank()) return@launch

                        val reminder = db.getReminderById(reminderId) ?: return@launch
                        val oldTime = (reminder["reminder_time"] as? Number)?.toLong() ?: System.currentTimeMillis()
                        val content = reminder["content"] as String? ?: ""

                        // --- Magic Context-Aware Parsing ---
                        // We use the OLD reminder time as the reference time (now) for ML Kit.
                        // This ensures "7:30pm" is interpreted as 7:30pm on the day of the original reminder.
                        val result = ReminderTimingEngine.calculateWithResult(context, text, now = oldTime)
                        
                        if (result.intent != ReminderTimingEngine.Intent.DEFAULT) {
                            val newTime = result.timeMs
                            db.updateReminderTime(reminderId, newTime)
                            AlarmHelper.scheduleReminder(context, reminderId, newTime)
                            HapticManager.rescheduleFeedback(context)
                            
                            // Success Feedback: Update the existing notification
                            val channelId = if (reminder["delivery_mode"] == ReminderDatabaseHelper.MODE_ALARM) 
                                AlarmHelper.ALARM_CHANNEL_ID else AlarmHelper.CHANNEL_ID
                                
                            val sdf = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
                            val timeStr = sdf.format(java.util.Date(newTime))
                            
                            val confirmedNotification = androidx.core.app.NotificationCompat.Builder(context, channelId)
                                .setSmallIcon(R.mipmap.ic_launcher)
                                .setContentTitle("Rescheduled ✓")
                                .setContentText("Moved to $timeStr: $content")
                                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_LOW)
                                .setAutoCancel(true)
                                .setGroup("aira_reminder_group")
                                .build()
                            
                            nm.notify(reminderId.toInt(), confirmedNotification)
                            
                            // Let the system dismiss it after a short delay for better UX
                            delay(2000)
                            nm.cancel(reminderId.toInt())
                        } else {
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, "Couldn't understand that time.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling action", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
