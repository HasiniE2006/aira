package co.aira.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object AiraWidgetProvider {
    fun sendUpdateBroadcast(context: Context) {
        val intent = Intent("co.aira.app.NEW_SHARE")
        context.sendBroadcast(intent)
        // Refresh home screen widgets
        ReminderWidgetProvider.refreshAll(context)
        GlanceWidgetProvider.refreshAll(context)
    }
}

/** Runs NLP scheduling calculations in the background so capture endpoints return instantly. */
class EngineBackgroundReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_PROCESS_NLP = "co.aira.app.RUN_ENGINE"
        private const val TAG = "EngineBackgroundReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_PROCESS_NLP) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.Default).launch {
            try {
                // 1. Sync calendar nudges
                CalendarIntelligence.syncShadowReminders(appContext)
                
                // 2. Process NLP
                processUnscheduledReminders(appContext)

            } catch (e: Exception) {
                Log.e(TAG, "Failed to process background NLP", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun processUnscheduledReminders(context: Context) {
        val db = ReminderDatabaseHelper.getInstance(context)
        val allPendings = db.getPendingReminders()

        for (reminder in allPendings) {
            val reminderTime = reminder["reminder_time"] as Long
            if (reminderTime == 0L) {
                // Requires NLP parsing
                val id = reminder["id"] as Long
                val text = reminder["content"] as String

                val now = System.currentTimeMillis()
                val result = ReminderTimingEngine.calculateWithResult(context, text, now)
                val parsedTime = result.timeMs
                val recurrenceStr = result.recurrenceInfo?.toDbString()

                // Update DB with the parsed time and recurrence rule
                db.updateReminderTimeAndRecurrence(id, parsedTime, recurrenceStr, result.cleanedTask)

                // Schedule the alarm
                AlarmHelper.scheduleReminder(context, id, parsedTime)
                HapticManager.successFeedback(context)
                Log.d(
                        TAG,
                        "Background scheduled $id: '${text.take(30)}' at $parsedTime with recurrence: $recurrenceStr"
                )

                // ── Anti-Deadline Buffer ────────────────────────────────
                val bufferResults = DeadlineBufferProcessor.process(context, result, text, now)
                
                // If there's more than 1 result, it means a warning was generated.
                // The main task is already updated above (using 'id'). 
                // We only need to insert the secondary warning tasks.
                bufferResults.filter { it.isBufferWarning }.forEach { br ->
                    val warningId = db.insertReminder(
                        content = br.content,
                        reminderTime = br.timeMs,
                        deliveryMode = ReminderDatabaseHelper.MODE_NOTIFICATION,
                        parentId = id,
                        cleanedContent = br.content
                    )
                    if (warningId > 0) {
                        AlarmHelper.scheduleReminder(context, warningId, br.timeMs)
                        Log.d(TAG, "Secondary buffer warning scheduled for parent ID $id: $warningId")
                    }
                }

                // Notify Flutter
                AiraWidgetProvider.sendUpdateBroadcast(context)
            }
        }
    }
}
