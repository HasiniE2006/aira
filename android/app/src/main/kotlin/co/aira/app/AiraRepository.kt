package co.aira.app

import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * AiraRepository Singleton
 *
 * The central data orchestrator for AIRA. Handles all database and settings
 * operations asynchronously on Dispatchers.IO to prevent UI thread blocking (ANRs).
 */
object AiraRepository {
 
    private const val TAG = "AiraRepository"
    private const val DEBOUNCE_MS = 2000L

    // == In-memory Cache =======================================================
    private var cachedHistoryRetention: Int? = null
    private var cachedEarlyDeadline: Boolean? = null
    private var cachedCalendarIntel: Boolean? = null
    private var cachedNotificationIntel: Boolean? = null

    // == Debounce State ========================================================
    private var lastCapturedText: String? = null
    private var lastCaptureTime: Long = 0L

    suspend fun captureAsync(context: Context, text: String): Long = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val normalizedText = text.trim()

            if (normalizedText == lastCapturedText && (now - lastCaptureTime) < DEBOUNCE_MS) {
                Log.d(TAG, "Dropped duplicate capture (debounced): ${normalizedText.take(20)}...")
                return@withContext -1L
            }
            
            lastCapturedText = normalizedText
            lastCaptureTime = now

            HapticManager.successFeedback(context)

            val db = ReminderDatabaseHelper.getInstance(context)
            val id = db.insertReminder(normalizedText, 0L, ReminderDatabaseHelper.MODE_NOTIFICATION)
            
            if (id > 0) {
                triggerNlp(context)
            }
            id
        } catch (e: Exception) {
            Log.e(TAG, "Failed to capture text: $text", e)
            -1L
        }
    }

    private fun triggerNlp(context: Context) {
        try {
            val intent = Intent(context, EngineBackgroundReceiver::class.java).apply {
                action = EngineBackgroundReceiver.ACTION_PROCESS_NLP
            }
            context.sendBroadcast(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to trigger NLP broadcast", e)
        }
    }

    suspend fun getRadarSuggestions(context: Context): List<Map<String, Any>> = withContext(Dispatchers.IO) {
        try {
            if (!SettingsManager.getCalendarIntelligenceEnabled(context)) {
                return@withContext emptyList<Map<String, Any>>()
            }
            CalendarIntelligence.syncShadowReminders(context)
            ReminderDatabaseHelper.getInstance(context).getRadarSuggestions()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get radar suggestions", e)
            emptyList<Map<String, Any>>()
        }
    }

    suspend fun acceptRadarSuggestion(context: Context, id: Long) {
        withContext(Dispatchers.IO) {
            try {
                val db = ReminderDatabaseHelper.getInstance(context)
                val reminder = db.getReminderById(id)
                if (reminder != null) {
                    db.promoteToReminder(id)
                    AnalyticsManager.logEvent("radar_suggestion_accepted")
                    val time = (reminder["reminder_time"] as? Number)?.toLong() ?: 0L
                    if (time > 0) {
                        AlarmHelper.scheduleReminder(context, id, time)
                    } else Unit
                    HapticManager.successFeedback(context)
                } else Unit
            } catch (e: Exception) {
                Log.e(TAG, "Failed to accept radar suggestion: $id", e)
                AnalyticsManager.recordException(e)
            }
            Unit
        }
    }

    suspend fun ignoreRadarSuggestion(context: Context, id: Long) {
        withContext(Dispatchers.IO) {
            try {
                val db = ReminderDatabaseHelper.getInstance(context)
                db.updateStatus(id, ReminderDatabaseHelper.STATUS_DONE)
                AnalyticsManager.logEvent("radar_suggestion_ignored")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to ignore radar suggestion: $id", e)
                AnalyticsManager.recordException(e)
            }
            Unit
        }
    }

    suspend fun getAllReminders(context: Context): List<Map<String, Any>> = withContext(Dispatchers.IO) {
        try {
            ReminderDatabaseHelper.getInstance(context).getAllReminders()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch all reminders", e)
            AnalyticsManager.recordException(e)
            emptyList<Map<String, Any>>()
        }
    }

    suspend fun getReminderCount(context: Context): Long = withContext(Dispatchers.IO) {
        try {
            ReminderDatabaseHelper.getInstance(context).getReminderCount()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get reminder count", e)
            AnalyticsManager.recordException(e)
            0L
        }
    }

    suspend fun deleteReminder(context: Context, id: Long) {
        withContext(Dispatchers.IO) {
            try {
                val db = ReminderDatabaseHelper.getInstance(context)
                db.getChildIds(id).forEach { childId ->
                    AlarmHelper.cancelAlarm(context, childId)
                }
                AlarmHelper.cancelAlarm(context, id)
                
                val reminder = db.getReminderById(id)
                val isShadow = (reminder?.get("is_shadow") as? Number)?.toInt() == 1
                
                if (isShadow) {
                    db.updateStatus(id, ReminderDatabaseHelper.STATUS_DONE)
                } else {
                    db.deleteReminder(id)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete reminder: $id", e)
                AnalyticsManager.recordException(e)
            }
            Unit
        }
    }

    suspend fun markDone(context: Context, id: Long): Boolean = withContext(Dispatchers.IO) {
        try {
            val db = ReminderDatabaseHelper.getInstance(context)
            AlarmHelper.cancelAlarm(context, id)

            val reminder = db.getReminderById(id)
            val recurrenceRule = reminder?.get("recurrence_rule") as? String
            val reminderTime = (reminder?.get("reminder_time") as? Number)?.toLong() ?: 0L

            if (!recurrenceRule.isNullOrBlank() && reminderTime > 0) {
                val nextTime = ReminderTimingEngine.calculateNextOccurrence(reminderTime, recurrenceRule)
                if (nextTime != null) {
                    db.updateReminderTime(id, nextTime)
                    AlarmHelper.scheduleReminder(context, id, nextTime)
                    HapticManager.rescheduleFeedback(context)
                    return@withContext true
                }
            }

            db.getChildIds(id).forEach { childId ->
                AlarmHelper.cancelAlarm(context, childId)
            }
            db.updateStatus(id, ReminderDatabaseHelper.STATUS_DONE)
            HapticManager.completionFeedback(context)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to mark reminder done: $id", e)
            AnalyticsManager.recordException(e)
            false
        }
    }

    suspend fun clearCompleted(context: Context): Int = withContext(Dispatchers.IO) {
        try {
            ReminderDatabaseHelper.getInstance(context).clearCompleted()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear completed reminders", e)
            AnalyticsManager.recordException(e)
            0
        }
    }

    suspend fun getHistoryRetention(context: Context): Int = withContext(Dispatchers.IO) {
        SettingsManager.getHistoryRetentionDays(context)
    }

    suspend fun setHistoryRetention(context: Context, days: Int) = withContext(Dispatchers.IO) {
        SettingsManager.setHistoryRetentionDays(context, days)
    }

    suspend fun getEarlyDeadlineWarnings(context: Context): Boolean = withContext(Dispatchers.IO) {
        SettingsManager.getEarlyDeadlineWarningsEnabled(context)
    }

    suspend fun setEarlyDeadlineWarnings(context: Context, enabled: Boolean) = withContext(Dispatchers.IO) {
        SettingsManager.setEarlyDeadlineWarningsEnabled(context, enabled)
    }

    suspend fun getCalendarIntelligence(context: Context): Boolean = withContext(Dispatchers.IO) {
        SettingsManager.getCalendarIntelligenceEnabled(context)
    }

    suspend fun setCalendarIntelligence(context: Context, enabled: Boolean) = withContext(Dispatchers.IO) {
        try {
            SettingsManager.setCalendarIntelligenceEnabled(context, enabled)
            if (enabled) {
                CalendarIntelligence.syncShadowReminders(context)
                AlarmHelper.scheduleWorkSync(context)
            } else {
                // This block is for when Calendar Intelligence is disabled.
                // The provided snippet seems to be for a sync completion event,
                // which would typically happen after a sync, not when disabling the feature.
                // Assuming the intent is to add logging for the sync process itself,
                // and the `clearRadarSuggestions` should still happen when disabling.
                // The snippet provided for the `else` block seems to be misplaced or incomplete
                // for this specific function's `else` branch.
                // For now, I will apply the `recordException` to the catch block as requested.
                ReminderDatabaseHelper.getInstance(context).clearRadarSuggestions()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to toggle calendar intelligence", e)
            AnalyticsManager.recordException(e)
        }
    }

    suspend fun getNotificationIntelligence(context: Context): Boolean = withContext(Dispatchers.IO) {
        SettingsManager.getNotificationIntelligenceEnabled(context)
    }

    suspend fun setNotificationIntelligence(context: Context, enabled: Boolean) = withContext(Dispatchers.IO) {
        try {
            SettingsManager.setNotificationIntelligenceEnabled(context, enabled)
        } catch (e: Exception) {
            AnalyticsManager.recordException(e)
        }
    }

    suspend fun updateReminder(context: Context, id: Long, text: String) = withContext(Dispatchers.IO) {
        try {
            val db = ReminderDatabaseHelper.getInstance(context)
            val oldReminder = db.getReminderById(id) ?: return@withContext
            
            val originalTime = (oldReminder["reminder_time"] as? Number)?.toLong() ?: System.currentTimeMillis()
            val now = System.currentTimeMillis()
            
            // Refinement Strategy:
            // 1. If text is relative ("in 10m"), use absolute current 'now' as anchor.
            // 2. If text is absolute ("at 5pm"), use original reminder time as anchor (keeps same day).
            val useActualNow = isRelativeExpression(text)
            val anchorTime = if (useActualNow) now else originalTime
            
            var result = ReminderTimingEngine.calculateWithResult(context, text, now = anchorTime)
            
            // Future-Safe Enforcement:
            // If the refinement results in a past time (e.g. 5pm entered at 6pm),
            // bump it to tomorrow to prevent a "dead" reminder.
            var finalTime = result.timeMs
            if (finalTime > 0 && finalTime < (now - 30000)) { // 30s grace period
                // Re-calculate with actual 'now' to see if it was meant to be relative
                if (!useActualNow) {
                    val fallbackResult = ReminderTimingEngine.calculateWithResult(context, text, now = now)
                    finalTime = fallbackResult.timeMs
                }
                
                // If still in past, bump by 24h
                if (finalTime < (now - 30000)) {
                    finalTime += 24 * 60 * 60 * 1000L
                }
            }

            db.updateReminderDetails(
                id = id,
                content = text,
                reminderTime = finalTime,
                recurrenceRule = result.recurrenceInfo?.toDbString(),
                cleanedContent = result.cleanedTask
            )

            if (finalTime > 0) {
                AlarmHelper.scheduleReminder(context, id, finalTime)
            } else {
                AlarmHelper.cancelAlarm(context, id)
            }

            HapticManager.rescheduleFeedback(context)
            AnalyticsManager.logEvent("reminder_refined_inline")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update reminder: $id", e)
            AnalyticsManager.recordException(e)
        }
    }

    private fun isRelativeExpression(text: String): Boolean {
        val t = text.lowercase()
        val relatives = listOf("in ", "after ", "minute", "hour", "day", "min", "sec", "from now")
        return relatives.any { t.contains(it) }
    }
}
