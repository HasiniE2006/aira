package co.aira.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.util.Log
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReminderWidgetProvider : AppWidgetProvider() {

    companion object {
        /** Call from anywhere to refresh all placed widgets. */
        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids =
                    mgr.getAppWidgetIds(ComponentName(context, ReminderWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                val intent =
                        Intent(context, ReminderWidgetProvider::class.java).apply {
                            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                        }
                context.sendBroadcast(intent)
            }
        }
    }

    override fun onUpdate(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                val db = ReminderDatabaseHelper.getInstance(appContext)
                val count = db.getPendingCount()
                
                withContext(kotlinx.coroutines.Dispatchers.Main) {
                    for (id in appWidgetIds) {
                        updateWidget(appContext, appWidgetManager, id, count)
                    }
                }
            } catch (e: Exception) {
                Log.e("ReminderWidget", "Failed to update widget", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
            count: Int
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_reminder)

        // Set the count number
        views.setTextViewText(R.id.widget_count, count.toString())

        // Set the label text
        val label = if (count == 1) "reminder" else "reminders"
        views.setTextViewText(R.id.widget_label, label)

        // Tap opens app
        val launchIntent =
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
        val pendingIntent =
                PendingIntent.getActivity(
                        context,
                        0,
                        launchIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
        views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

        manager.updateAppWidget(widgetId, views)
    }

}
