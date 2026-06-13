package co.aira.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.service.notification.StatusBarNotification
import android.util.Log
import android.os.Bundle
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import java.util.*
import co.aira.app.R

object NotificationIntelligenceManager {
    private const val TAG = "NotificationIntellMgr"
    private const val CHANNEL_ID = "aira_suggestions"
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    
    // LRU Cache to prevent spamming the same suggestion for updating notifications
    private val recentSuggestions = Collections.synchronizedSet(LinkedHashSet<Int>())
    private const val MAX_CACHE_SIZE = 50

    fun processNotification(context: Context, sbn: StatusBarNotification, content: String) {
        scope.launch {
            try {
                if (content.length < 5 || isNoise(content)) return@launch

                // Prevent spam for same content
                val contentHash = content.hashCode()
                if (recentSuggestions.contains(contentHash)) return@launch
                
                // 🧠 Advanced Intelligence Layer (v19.5 - Robust Extraction)
                val result = ReminderTimingEngine.calculateWithResult(context, content)

                // 🛡️ High-Precision Filtration Strategy
                val isFuture = result.timeMs > System.currentTimeMillis() + 60_000
                
                // High-intent app prioritization (Magical Feel)
                val highIntentPackages = setOf("com.android.calendar", "com.google.android.calendar", "com.whatsapp", "com.slack", "com.microsoft.teams")
                val isHighIntentApp = highIntentPackages.contains(sbn.packageName)
                
                // Final Verdict Logic:
                // - High Intent App: Needs verified future time + 0.75 confidence
                // - Normal App: Needs verified future time + 0.88 confidence (Ultra strict)
                val threshold = if (isHighIntentApp) 0.75f else 0.88f
                val isRemindWorthy = isFuture && result.confidence >= threshold && !result.isCancellation
                
                if (!isRemindWorthy) {
                    if (result.confidence >= 0.40f) {
                        Log.v(TAG, "Suppressed notification ($content): Conf=${result.confidence}, Future=$isFuture, App=${sbn.packageName}")
                    }
                    return@launch
                }
                
                val targetTime = result.timeMs

            // Formatting
            val extras = sbn.notification.extras
            var displayTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            if (displayTitle.isBlank()) {
                try {
                    val pm = context.packageManager
                    displayTitle = pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString()
                } catch (e: Exception) { displayTitle = "Task detected" }
            }

            // High-intent app prioritization (Magical Feel)
            if (isHighIntentApp) {
                Log.d(TAG, "High-intent app detected: ${sbn.packageName}")
            }

            // Cache it
            synchronized(recentSuggestions) {
                if (recentSuggestions.size >= MAX_CACHE_SIZE) {
                    recentSuggestions.remove(recentSuggestions.first())
                }
                recentSuggestions.add(contentHash)
            }

            // Use cleanedTask for the actual suggestion for a "Magical" result
            val suggestionContent = result.cleanedTask.ifBlank { displayTitle }
            scheduleSuggestion(context, suggestionContent, targetTime, contentHash)
            } catch (e: Exception) {
                Log.e(TAG, "Error processing notification intelligence", e)
            }
        }
    }

    private fun isNoise(text: String): Boolean {
        val lower = text.lowercase()
        // 🛡️ Verification & Security (OTP) Noise
        val otpRegex = Regex("""\b(code|otp|verify|verification|password|login)\b""", RegexOption.IGNORE_CASE)
        if (otpRegex.containsMatchIn(lower) && lower.any { it.isDigit() }) return true

        // 🛡️ Ephemeral & Engagement Noise
        val noisePatterns = listOf(
            "reacted to your", "sent a photo", "sent a video", "sent a sticker",
            "missed call", "typing...", "weather update", "current temperature",
            "is now on", "joined", "new post in", "trending now", "live now"
        )
        return noisePatterns.any { lower.contains(it) }
    }

    private fun scheduleSuggestion(context: Context, originalTitle: String, targetTime: Long, contentId: Int) {
        scope.launch {
            try {
                // Non-intrusive delay
                delay(90_000)
                showSuggestionNotification(context, originalTitle, targetTime, contentId)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fire scheduled suggestion", e)
            }
        }
    }

    private fun showSuggestionNotification(context: Context, originalTitle: String, targetTime: Long, contentId: Int) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "AIRA Suggestions", NotificationManager.IMPORTANCE_DEFAULT)
            channel.description = "Proactive task suggestions from notifications"
            nm.createNotificationChannel(channel)
        }

        val dateStr = java.time.Instant.ofEpochMilli(targetTime)
            .atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("MMM dd, h:mm a", java.util.Locale.getDefault()))
        val suggestionMsg = "Schedule: '$originalTitle' for $dateStr?"

        val addIntent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = "co.aira.app.ADD_SUGGESTION"
            putExtra("content", "Follow up: $originalTitle")
            putExtra("time", targetTime)
            putExtra("content_id", contentId)
        }
        val addPending = PendingIntent.getBroadcast(context, contentId, addIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val ignoreIntent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = "co.aira.app.IGNORE_SUGGESTION"
            putExtra("content_id", contentId)
        }
        val ignorePending = PendingIntent.getBroadcast(context, contentId + 1, ignoreIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("AIRA Intelligence")
            .setContentText(suggestionMsg)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .addAction(0, "ADD", addPending)
            .addAction(0, "IGNORE", ignorePending)

        // Use contentId to allow multiple suggestions
        nm.notify(contentId, builder.build())
        Log.d(TAG, "Proactive suggestion fired for: $originalTitle (ID: $contentId)")
        AnalyticsManager.logEvent("notification_suggestion_fired", android.os.Bundle().apply {
            putInt("content_id", contentId)
        })
    }
}
