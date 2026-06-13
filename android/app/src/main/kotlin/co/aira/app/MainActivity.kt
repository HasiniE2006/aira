package co.aira.app

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : FlutterActivity() {

    private val REMINDERS_CHANNEL = "co.aira.app/reminders"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Request POST_NOTIFICATIONS (Android 13+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                            android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
            }
        }

        // 2. We moved Quick Tile Add prompt to the onboarding screen (MethodChannel) to avoid spamming on every launch.
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, REMINDERS_CHANNEL)
                .setMethodCallHandler { call, result ->
                    val context = applicationContext
                    AnalyticsManager.initialize(context)
                    
                    // to prevent blocking the UI thread (Flutter Bridge)
                    lifecycleScope.launch {
                        try {
                            when (call.method) {
                                // ── Reminders ──
                                "getReminders" -> result.success(AiraRepository.getAllReminders(context))
                                "getRadarSuggestions" -> result.success(AiraRepository.getRadarSuggestions(context))
                                "acceptRadarSuggestion" -> {
                                    val id = (call.argument<Number>("id"))?.toLong() ?: -1L
                                    AiraRepository.acceptRadarSuggestion(context, id)
                                    result.success(true)
                                }
                                "ignoreRadarSuggestion" -> {
                                    val id = (call.argument<Number>("id"))?.toLong() ?: -1L
                                    AiraRepository.ignoreRadarSuggestion(context, id)
                                    result.success(true)
                                }
                                "getReminderCount" -> result.success(AiraRepository.getReminderCount(context))
                                "deleteReminder" -> {
                                    val id = (call.argument<Number>("id"))?.toLong() ?: -1L
                                    if (id > 0) {
                                        AiraRepository.deleteReminder(context, id)
                                        result.success(true)
                                    } else result.error("INVALID_ID", "Invalid reminder ID", null)
                                }
                                "updateReminder" -> {
                                    val id = (call.argument<Number>("id"))?.toLong() ?: -1L
                                    val text = call.argument<String>("text") ?: ""
                                    if (id > 0 && text.isNotEmpty()) {
                                        AiraRepository.updateReminder(context, id, text)
                                        result.success(true)
                                    } else result.error("INVALID_ARGS", "Missing id or text", null)
                                }
                                "markDone" -> {
                                    val id = (call.argument<Number>("id"))?.toLong() ?: -1L
                                    if (id > 0) {
                                        val rescheduled = AiraRepository.markDone(context, id)
                                        result.success(rescheduled)
                                    } else result.error("INVALID_ID", "Invalid reminder ID", null)
                                }
                                "clearCompleted" -> {
                                    result.success(AiraRepository.clearCompleted(context))
                                }
                                "getHistoryRetention" -> result.success(AiraRepository.getHistoryRetention(context))
                                "setHistoryRetention" -> {
                                    val days = call.argument<Int>("days") ?: 30
                                    AiraRepository.setHistoryRetention(context, days)
                                    result.success(true)
                                }
                                "getEarlyDeadlineWarnings" -> result.success(AiraRepository.getEarlyDeadlineWarnings(context))
                                "setEarlyDeadlineWarnings" -> {
                                    val enabled = call.argument<Boolean>("enabled") ?: true
                                    AiraRepository.setEarlyDeadlineWarnings(context, enabled)
                                    result.success(true)
                                }
                                "getCalendarIntelligence" -> result.success(AiraRepository.getCalendarIntelligence(context))
                                "setCalendarIntelligence" -> {
                                    val enabled = call.argument<Boolean>("enabled") ?: true
                                    AiraRepository.setCalendarIntelligence(context, enabled)
                                    result.success(true)
                                }
                                "getNotificationIntelligence" -> result.success(AiraRepository.getNotificationIntelligence(context))
                                "setNotificationIntelligence" -> {
                                    val enabled = call.argument<Boolean>("enabled") ?: true
                                    AiraRepository.setNotificationIntelligence(context, enabled)
                                    result.success(true)
                                }
                                "preDownloadModel" -> {
                                    ReminderTimingEngine.preDownloadModel()
                                    result.success(true)
                                }

                                // ── System & Permissions ──
                                "checkCalendarPermission" -> {
                                    val granted = context.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) ==
                                                    android.content.pm.PackageManager.PERMISSION_GRANTED
                                    result.success(granted)
                                }
                                "requestCalendarPermission" -> {
                                    requestPermissions(arrayOf(android.Manifest.permission.READ_CALENDAR), 1002)
                                    result.success(true)
                                }
                                "checkExactAlarmPermission" -> {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                                        result.success(am.canScheduleExactAlarms())
                                    } else result.success(true)
                                }
                                "requestExactAlarmPermission" -> {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                            data = Uri.parse("package:$packageName")
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                        }
                                        startActivity(intent)
                                    }
                                    result.success(true)
                                }
                                "checkBatteryOptimization" -> {
                                    val pm = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
                                    result.success(pm.isIgnoringBatteryOptimizations(packageName))
                                }
                                "requestBatteryOptimization" -> {
                                    try {
                                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                            data = Uri.parse("package:$packageName")
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                        }
                                        startActivity(intent)
                                    } catch (_: Exception) {}
                                    result.success(true)
                                }
                                "checkNotificationAccess" -> {
                                    val enabled = android.provider.Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true
                                    result.success(enabled)
                                }
                                "requestNotificationAccess" -> {
                                    try {
                                        val intent = Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
                                        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                        startActivity(intent)
                                    } catch (_: Exception) {}
                                    result.success(true)
                                }
                                "getBatteryPromptShown" -> {
                                    val prefs = context.getSharedPreferences(ReminderDatabaseHelper.PREF_NAME, Context.MODE_PRIVATE)
                                    result.success(prefs.getBoolean("battery_prompt_shown", false))
                                }
                                "setBatteryPromptShown" -> {
                                    context.getSharedPreferences(ReminderDatabaseHelper.PREF_NAME, Context.MODE_PRIVATE)
                                        .edit().putBoolean("battery_prompt_shown", true).apply()
                                    result.success(true)
                                }
                                "getPrivacySummary" -> {
                                    result.success(PrivacyStatusProvider.getPrivacySummary(context))
                                }

                                // ── Widget pinning ──
                                "requestPinWidget" -> {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        try {
                                            val provider = call.argument<String>("provider") ?: ""
                                            val cls = when (provider) {
                                                "glance" -> GlanceWidgetProvider::class.java
                                                "reminder" -> ReminderWidgetProvider::class.java
                                                "voice" -> AiraVoiceWidgetProvider::class.java
                                                "quick" -> QuickCaptureWidgetProvider::class.java
                                                else -> null
                                            }
                                            if (cls != null) {
                                                val awm = getSystemService(android.appwidget.AppWidgetManager::class.java)
                                                val cn = android.content.ComponentName(context, cls)
                                                if (awm?.isRequestPinAppWidgetSupported == true) {
                                                    awm.requestPinAppWidget(cn, null, null)
                                                    result.success(true)
                                                } else result.success(false)
                                            } else {
                                                result.error("INVALID_PROVIDER", "Unknown widget: $provider", null)
                                            }
                                        } catch (e: Exception) { result.success(false) }
                                    } else {
                                        result.success(false)
                                    }
                                }
                                "triggerHaptic" -> {
                                    val type = call.argument<String>("type") ?: "success"
                                    when (type) {
                                        "success" -> HapticManager.successFeedback(context)
                                        "completion" -> HapticManager.completionFeedback(context)
                                        "reschedule" -> HapticManager.rescheduleFeedback(context)
                                        else -> {}
                                    }
                                    result.success(true)
                                }
                                "checkPostNotifications" -> {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        val granted = context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                                                        android.content.pm.PackageManager.PERMISSION_GRANTED
                                        result.success(granted)
                                    } else result.success(true)
                                }
                                "requestPostNotifications" -> {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
                                    }
                                    result.success(true)
                                }
                                "requestQuickTile" -> {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        try {
                                            val statusBarManager = getSystemService(android.app.StatusBarManager::class.java)
                                            val componentName = android.content.ComponentName(context, ClipboardTileService::class.java)
                                            statusBarManager?.requestAddTileService(
                                                componentName,
                                                "AIRA",
                                                android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_qs_clipboard),
                                                java.util.concurrent.Executors.newSingleThreadExecutor()
                                            ) { _ -> }
                                            result.success(true)
                                        } catch (e: Exception) { result.success(false) }
                                    } else result.success(false)
                                }
                                else -> result.notImplemented()
                            }
                        } catch (e: Exception) {
                            Log.e("MainActivity", "Error in MethodChannel handler: ${call.method}", e)
                            result.error("INTERNAL_ERROR", e.localizedMessage ?: "Unknown Error", null)
                        }
                    }
                }

        io.flutter.plugin.common.EventChannel(
                        flutterEngine.dartExecutor.binaryMessenger,
                        "co.aira.app/share_event"
                )
                .setStreamHandler(
                        object : io.flutter.plugin.common.EventChannel.StreamHandler {
                            private var receiver: android.content.BroadcastReceiver? = null

                            override fun onListen(
                                    arguments: Any?,
                                    events: io.flutter.plugin.common.EventChannel.EventSink?
                            ) {
                                receiver =
                                        object : android.content.BroadcastReceiver() {
                                            override fun onReceive(
                                                    context: Context,
                                                    intent: Intent
                                            ) {
                                                if (intent.action == "co.aira.app.NEW_SHARE") {
                                                    events?.success("updated")
                                                }
                                            }
                                        }
                                val filter =
                                        android.content.IntentFilter("co.aira.app.NEW_SHARE")
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    registerReceiver(
                                            receiver,
                                            filter,
                                            Context.RECEIVER_NOT_EXPORTED
                                    )
                                } else {
                                    registerReceiver(receiver, filter)
                                }
                            }

                            override fun onCancel(arguments: Any?) {
                                receiver?.let { unregisterReceiver(it) }
                                receiver = null
                            }
                        }
                )

        // Kickstart the background sync loop (safe if already running)
        if (SettingsManager.getCalendarIntelligenceEnabled(applicationContext)) {
            AlarmHelper.scheduleWorkSync(applicationContext)
        }
    }
}
