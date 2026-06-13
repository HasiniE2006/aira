package co.aira.app

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle

/**
 * Manages user preferences for AIRA intelligence features.
 */
object SettingsManager {
    private const val PREF_NAME = ReminderDatabaseHelper.PREF_NAME
    private const val KEY_HISTORY_RETENTION = "history_retention_days"
    private const val KEY_EARLY_DEADLINE_WARNINGS = "early_deadline_warnings"
    private const val KEY_CALENDAR_INTELLIGENCE = "calendar_intelligence"
    private const val KEY_NOTIFICATION_INTELLIGENCE = "notification_intelligence"

    // Default: 30 days
    private const val DEFAULT_RETENTION = 30

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }


    /** Returns the number of days to keep completed reminders (0 = Never). */
    fun getHistoryRetentionDays(context: Context): Int {
        return getPrefs(context).getInt(KEY_HISTORY_RETENTION, DEFAULT_RETENTION)
    }

    /** Sets the number of days to keep completed reminders (0 = Never). */
    fun setHistoryRetentionDays(context: Context, days: Int) {
        getPrefs(context).edit().putInt(KEY_HISTORY_RETENTION, days).apply()
        logSettingsSnapshot(context)
    }

    /** Returns whether early deadline warnings are enabled (Default: true). */
    fun getEarlyDeadlineWarningsEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_EARLY_DEADLINE_WARNINGS, true)
    }

    /** Sets whether early deadline warnings are enabled. */
    fun setEarlyDeadlineWarningsEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_EARLY_DEADLINE_WARNINGS, enabled).apply()
        logSettingsSnapshot(context)
    }

    /** Returns whether event-based intelligence (calendar scan) is enabled (Default: false). */
    fun getCalendarIntelligenceEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_CALENDAR_INTELLIGENCE, false)
    }

    /** Sets whether event-based intelligence (calendar scan) is enabled. */
    fun setCalendarIntelligenceEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_CALENDAR_INTELLIGENCE, enabled).apply()
        logSettingsSnapshot(context)
    }

    /** Returns whether notification intelligence is enabled (Default: false). */
    fun getNotificationIntelligenceEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_NOTIFICATION_INTELLIGENCE, false)
    }

    /** Sets whether notification intelligence is enabled. */
    fun setNotificationIntelligenceEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_NOTIFICATION_INTELLIGENCE, enabled).apply()
        logSettingsSnapshot(context)
    }

    private fun logSettingsSnapshot(context: Context) {
        AnalyticsManager.logEvent("settings_snapshot", android.os.Bundle().apply {
            putBoolean("calendar_enabled", getCalendarIntelligenceEnabled(context))
            putBoolean("notification_enabled", getNotificationIntelligenceEnabled(context))
            putBoolean("deadline_warnings", getEarlyDeadlineWarningsEnabled(context))
            putInt("retention_days", getHistoryRetentionDays(context))
        })
    }
}
