package co.aira.app

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.os.Bundle

class NotificationIntelligenceService : NotificationListenerService() {
    private var lastProcessTime = 0L
    private companion object {
        const val TAG = "NotificationIntellService"
        const val RATE_LIMIT_MS = 2000L // Min 2s between processing
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return

        // 🛡️ Rate Limiting: Avoid processing rapid fire notifications (e.g. from chat apps)
        val now = System.currentTimeMillis()
        if (now - lastProcessTime < RATE_LIMIT_MS) {
            Log.v(TAG, "Rate limited notification from ${sbn.packageName}")
            return
        }

        // Only process if intelligence is enabled
        if (!SettingsManager.getNotificationIntelligenceEnabled(applicationContext)) return

        // 🛡️ SECURITY: Never analyze AIRA's own notifications (prevents recursive loops)
        if (sbn.packageName == packageName) return

        // 🛡️ Data Extraction
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val fullContent = "$title $text".trim()

        // 🛡️ Quick Noise Filter
        if (fullContent.length < 5) return

        lastProcessTime = now
        NotificationIntelligenceManager.processNotification(applicationContext, sbn, fullContent)
        
        AnalyticsManager.logEvent("notification_analyzed", android.os.Bundle().apply {
            putString("package_name", sbn.packageName) // Anonymous app ID
            putInt("content_length", fullContent.length)
        })
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.d(TAG, "Notification Intelligence Service Connected")
    }
}
