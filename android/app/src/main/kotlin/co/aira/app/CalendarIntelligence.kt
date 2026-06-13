package co.aira.app

import android.content.Context
import android.provider.CalendarContract
import android.util.Log
import java.util.Locale
import java.util.Date
import java.text.SimpleDateFormat

/**
 * Aira Intelligence Radar (v18.19)
 * General Purpose - Maximum Coverage Refactor.
 * Scans all calendar events and presents them as nudges for the user to triage.
 */
object CalendarIntelligence {
    private const val TAG = "CalendarIntelligence"

    fun syncShadowReminders(context: Context) {
        try {
            if (!SettingsManager.getCalendarIntelligenceEnabled(context)) return

            if (context.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Log.e(TAG, "!! SYNC ERROR !! Permission denied (READ_CALENDAR)")
                return
            }

            val db = ReminderDatabaseHelper.getInstance(context)
            val now = System.currentTimeMillis()
            val windowEnd = now + (7 * 24 * 60 * 60 * 1000) // 7-day radar window

            val projection = arrayOf(
                CalendarContract.Events._ID,
                CalendarContract.Events.TITLE,
                CalendarContract.Events.DTSTART,
                CalendarContract.Events.EVENT_LOCATION,
                CalendarContract.Events.DESCRIPTION,
                CalendarContract.Events.ALL_DAY
            )

            val selection = "${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} <= ?"
            val selectionArgs = arrayOf((now - 12 * 60 * 60 * 1000).toString(), windowEnd.toString())

            Log.e(TAG, "!! RADAR SYNC !! Started: Window 7 days (including 12h past)")

            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${CalendarContract.Events.DTSTART} ASC"
            )?.use { cursor ->
                var scanned = 0
                var accepted = 0
                while (cursor.moveToNext()) {
                    scanned++
                    val title = cursor.getString(1) ?: ""
                    val startTime = cursor.getLong(2)
                    val location = cursor.getString(3) ?: ""
                    val description = cursor.getString(4) ?: ""
                    
                    Log.e(TAG, "!! SCAN !! Found event: '$title' at $startTime")

                    if (title.isBlank()) {
                        Log.d(TAG, "Skipped: Blank title")
                        continue
                    }
                    
                    val wasAccepted = processEventAsSuggestion(db, title, startTime, location, description)
                    if (wasAccepted) accepted++
                }
                Log.e(TAG, "!! RADAR SYNC !! Complete. Scanned: $scanned, Suggestions: $accepted")
                AnalyticsManager.logEvent("radar_sync_summary", android.os.Bundle().apply {
                    putInt("scanned_count", scanned)
                    putInt("accepted_count", accepted)
                })
            }
        } catch (e: Exception) {
            Log.e(TAG, "Radar sync failed", e)
            AnalyticsManager.recordException(e)
        }
    }

    private fun processEventAsSuggestion(
        db: ReminderDatabaseHelper, 
        title: String, 
        startTime: Long, 
        location: String, 
        description: String
    ): Boolean {
        val fullText = "$title $description $location".lowercase()
        val now = System.currentTimeMillis()

        // 1. Robust Intent Decoding (General Purpose - v18.19)
        val isVirtual = Regex("https?://\\S+|zoom|meet|teams").containsMatchIn(fullText)
        val isTravel = Regex("flight|trip|plane|travel|hotel|stay|london|paris|nyc|airport|gate|terminal").containsMatchIn(fullText)
        val isDeadline = Regex("due|deadline|submit|assignment|exam").containsMatchIn(title.lowercase())

        // 2. Selective Nudge Generation
        val intentType: String
        val bufferMinutes: Long

        when {
            isVirtual -> {
                intentType = "connect"
                bufferMinutes = 5L
            }
            isTravel || location.isNotBlank() -> {
                intentType = "travel"
                bufferMinutes = 45L
            }
            isDeadline -> {
                intentType = "prep"
                bufferMinutes = 120L
            }
            else -> {
                intentType = "meeting"
                bufferMinutes = 15L
            }
        }

        val nudgeTime = startTime - (bufferMinutes * 60 * 1000)
        
        Log.e(TAG, "!! NUDGE CHECK !! title='$title', nudgeTime=$nudgeTime, now=$now, diff=${nudgeTime - now} ms")

        // Phase 72: Permissive past-nudge (Show if nudge is up to 12h old AND event is still relevant)
        val isRecentNudge = now - nudgeTime < 12 * 60 * 60 * 1000L
        val isStillRelevant = now < startTime + 2 * 60 * 60 * 1000L

        if (nudgeTime > now || (isRecentNudge && isStillRelevant)) {
            val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
            val eventTimeFormatted = sdf.format(Date(startTime))

            val suggestionMessage = when (intentType) {
                "travel" -> if (location.isNotBlank()) "Travel to '$title' at $eventTimeFormatted ($location)" else "Travel to '$title' at $eventTimeFormatted"
                "connect" -> "Join '$title' at $eventTimeFormatted (Virtual)"
                "prep" -> "Finalize '$title' (Due at $eventTimeFormatted)"
                else -> "Prep for '$title' at $eventTimeFormatted"
            }

            val id = db.insertReminder(
                content = suggestionMessage,
                reminderTime = nudgeTime,
                deliveryMode = ReminderDatabaseHelper.MODE_NOTIFICATION,
                isShadow = false,
                isRadar = true,
                radarType = intentType
            )
            if (id > 0) {
                Log.e(TAG, "!! RADAR SUCCESS !! Created: $suggestionMessage (ID: $id)")
                return true
            } else {
                Log.e(TAG, "!! RADAR SKIP !! Result code: $id (Possibly duplicate or ignored)")
            }
        } else {
            Log.e(TAG, "!! RADAR REJECT !! Nudge time is in the past ($nudgeTime <= $now)")
        }
        return false
    }
}
