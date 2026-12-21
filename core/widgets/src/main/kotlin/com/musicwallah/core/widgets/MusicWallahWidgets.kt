package com.musicwallah.core.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class TurntableWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, widgetIds: IntArray) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pi = launchIntent?.let {
            PendingIntent.getActivity(context, 3101, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        widgetIds.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_turntable)
            pi?.let { views.setOnClickPendingIntent(R.id.widget_root, it) }
            manager.updateAppWidget(id, views)
        }
    }

    companion object {
        fun updateNowPlaying(context: Context, title: String, artist: String, isPlaying: Boolean) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TurntableWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = RemoteViews(context.packageName, R.layout.widget_turntable).apply {
                setTextViewText(R.id.widget_title, title)
                setTextViewText(R.id.widget_artist, if (isPlaying) "♪ $artist" else artist)
                setTextViewText(R.id.widget_disc, if (isPlaying) "◉" else "♪")
            }
            ids.forEach { manager.updateAppWidget(it, views) }
        }
    }
}

class InsightWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, widgetIds: IntArray) {
        widgetIds.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_insight)
            manager.updateAppWidget(id, views)
        }
    }

    companion object {
        fun updateStats(context: Context, minutesToday: Long, topArtist: String) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, InsightWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = RemoteViews(context.packageName, R.layout.widget_insight).apply {
                setTextViewText(R.id.insight_headline, "$minutesToday min listened")
                setTextViewText(R.id.insight_subtitle, if (topArtist.isNotBlank()) "Top: $topArtist" else "On-device • Private")
            }
            ids.forEach { manager.updateAppWidget(it, views) }
        }
    }
}
