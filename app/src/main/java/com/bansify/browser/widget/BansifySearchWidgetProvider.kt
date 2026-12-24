package com.bansify.browser.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.bansify.browser.MainActivity
import com.bansify.browser.R

/**
 * Zero-dependency Home Screen search bar widget with quick Search, Voice Search, and
 * New Incognito Tab shortcuts.
 */
class BansifySearchWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { appWidgetId ->
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_search_bar).apply {
            setOnClickPendingIntent(
                R.id.widget_root,
                createActionPendingIntent(context, ACTION_SEARCH, REQUEST_SEARCH)
            )
            setOnClickPendingIntent(
                R.id.widget_search_text,
                createActionPendingIntent(context, ACTION_SEARCH, REQUEST_SEARCH)
            )
            setOnClickPendingIntent(
                R.id.widget_voice_button,
                createActionPendingIntent(context, ACTION_VOICE, REQUEST_VOICE)
            )
            setOnClickPendingIntent(
                R.id.widget_incognito_button,
                createActionPendingIntent(context, ACTION_INCOGNITO, REQUEST_INCOGNITO)
            )
        }
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    private fun createActionPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_WIDGET_ACTION, action)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val EXTRA_WIDGET_ACTION = "com.bansify.browser.EXTRA_WIDGET_ACTION"
        const val ACTION_SEARCH = "search"
        const val ACTION_VOICE = "voice"
        const val ACTION_INCOGNITO = "incognito"

        private const val REQUEST_SEARCH = 4101
        private const val REQUEST_VOICE = 4102
        private const val REQUEST_INCOGNITO = 4103
    }
}
