package co.aira.app

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.coroutines.*

/**
 * Native wrapper for Firebase Analytics and Crashlytics.
 * Ensures data is captured anonymously at the platform level.
 * ⚡ PERFORMANCE: Fully asynchronous to avoid blocking UI or startup.
 */
object AnalyticsManager {
    private var analytics: FirebaseAnalytics? = null
    private var crashlytics: FirebaseCrashlytics? = null
    
    // Dedicated scope for telemetry (Default for CPU-bound Bundle creation, offloads IO)
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    /** Initializes Firebase SDKs asynchronously. */
    fun initialize(context: Context) {
        scope.launch {
            try {
                // Firebase.getInstance is fast, but we move it here for $0$ UI impact
                analytics = FirebaseAnalytics.getInstance(context)
                crashlytics = FirebaseCrashlytics.getInstance()

                // 🛡️ Anonymous & Privacy Focused
                analytics?.setAnalyticsCollectionEnabled(true)
                analytics?.setUserId(null) 
                
                logEvent("app_native_start")
            } catch (e: Exception) {
                android.util.Log.e("AnalyticsManager", "Async Init Failed: ${e.message}")
            }
        }
    }

    /** Logs an event asynchronously. */
    fun logEvent(name: String, params: Bundle? = null) {
        scope.launch {
            analytics?.logEvent(name, params)
        }
    }

    /** Logs a screen view asynchronously. */
    fun logScreen(screenName: String) {
        scope.launch {
            val bundle = Bundle().apply {
                putString(FirebaseAnalytics.Param.SCREEN_NAME, screenName)
                putString(FirebaseAnalytics.Param.SCREEN_CLASS, "MainActivity")
            }
            analytics?.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, bundle)
        }
    }

    /** Records a non-fatal exception asynchronously. */
    fun recordException(t: Throwable) {
        scope.launch {
            crashlytics?.recordException(t)
        }
    }

    /** Logs diagnostic messages asynchronously. */
    fun log(message: String) {
        scope.launch {
            crashlytics?.log(message)
            android.util.Log.d("AIRA_TELEMETRY", message)
        }
    }
}
