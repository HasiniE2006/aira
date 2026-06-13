package co.aira.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * GlanceWidgetProvider (v22.3)
 * The provider for the "Glance" intelligent widget.
 * Fetches reminders using AiraRepository and delegates processing logic to GlanceIntelligence.
 */
class GlanceWidgetProvider : AppWidgetProvider() {

    companion object {
        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, GlanceWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                val intent = Intent(context, GlanceWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = ReminderDatabaseHelper.getInstance(appContext)
                val allPending = db.getPendingReminders()
                val now = System.currentTimeMillis()
                
                val layoutData = GlanceIntelligence.generate(now, allPending)

                withContext(Dispatchers.Main) {
                    for (id in appWidgetIds) {
                        updateWidget(appContext, appWidgetManager, id, layoutData)
                    }
                }
            } catch (e: Exception) {
                Log.e("GlanceWidget", "Failed to update widget", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun updateWidget(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        data: GlanceIntelligence.GlanceData
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_glance)

        views.setTextViewText(R.id.glance_greeting, data.greeting)
        views.setTextViewText(R.id.glance_main, data.mainLine)
        views.setTextViewText(R.id.glance_insight, data.insight)

        // Tap opens app
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            1, // Unique request code
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

        manager.updateAppWidget(widgetId, views)
    }
}
