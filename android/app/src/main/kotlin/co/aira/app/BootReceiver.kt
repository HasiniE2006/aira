package co.aira.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.*

/**
 * Reschedules all pending reminders after device boot. Uses scheduleNotification for every
 * reminder; escalated alarms will fire the high‑priority alarm notification when due.
 */
class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "BootReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val pendingResult = goAsync()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                val db = ReminderDatabaseHelper.getInstance(context)
                db.runHistoryCleanup(context)
                val pending = db.getPendingReminders()
                var count = 0

                for (reminder in pending) {
                    try {
                        val id = reminder["id"] as Long
                        val reminderTime = reminder["reminder_time"] as Long

                        if (reminderTime == 0L) {
                            val nlpIntent = Intent(context, EngineBackgroundReceiver::class.java).apply {
                                action = EngineBackgroundReceiver.ACTION_PROCESS_NLP
                            }
                            context.sendBroadcast(nlpIntent)
                        } else {
                            AlarmHelper.scheduleReminder(context, id, reminderTime)
                            count++
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to reschedule individual reminder: ${reminder["id"]}", e)
                    }
                }

                Log.d(TAG, "Boot reschedule complete: $count notifications rescheduled")
                AlarmHelper.scheduleWorkSync(context)
                AiraWidgetProvider.sendUpdateBroadcast(context)
            } catch (e: Exception) {
                Log.e(TAG, "Boot reschedule failed", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
