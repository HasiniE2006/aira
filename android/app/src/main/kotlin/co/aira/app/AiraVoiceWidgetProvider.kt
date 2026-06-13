package co.aira.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class AiraVoiceWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId, false)
        }
    }

    companion object {
        fun updateWidgetState(context: Context, isListening: Boolean) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, AiraVoiceWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)

            for (appWidgetId in appWidgetIds) {
                updateWidget(context, appWidgetManager, appWidgetId, isListening)
            }
        }

        private fun updateWidget(
                context: Context,
                appWidgetManager: AppWidgetManager,
                appWidgetId: Int,
                isListening: Boolean
        ) {
            val pkgName = context.packageName
            val layoutId = context.resources.getIdentifier("widget_aira_voice", "layout", pkgName)
            val iconId = context.resources.getIdentifier("voice_widget_icon", "id", pkgName)
            val wavesId = context.resources.getIdentifier("voice_widget_waves", "id", pkgName)
            val containerId =
                    context.resources.getIdentifier("voice_widget_container", "id", pkgName)

            val views = RemoteViews(pkgName, layoutId)

            if (isListening) {
                views.setViewVisibility(iconId, android.view.View.GONE)
                views.setViewVisibility(wavesId, android.view.View.VISIBLE)
                views.setOnClickPendingIntent(containerId, null)
            } else {
                views.setViewVisibility(iconId, android.view.View.VISIBLE)
                views.setViewVisibility(wavesId, android.view.View.GONE)

                val intent = Intent(context, VoiceCaptureActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                val pendingIntent =
                        PendingIntent.getActivity(
                                context,
                                0,
                                intent,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                views.setOnClickPendingIntent(containerId, pendingIntent)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
