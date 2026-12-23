package com.wallpure.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast
import com.wallpure.app.R
import com.wallpure.app.service.AutoWallpaperScheduler

class NextWallpaperWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val intent = Intent(context, NextWallpaperWidgetProvider::class.java).apply {
            action = ACTION_NEXT_WALLPAPER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        appWidgetIds.forEach { appWidgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_next_wallpaper).apply {
                setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_NEXT_WALLPAPER) {
            AutoWallpaperScheduler.runNow(context)
            Toast.makeText(context, "WallPure：正在更换壁纸…", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val ACTION_NEXT_WALLPAPER = "com.wallpure.app.action.WIDGET_NEXT_WALLPAPER"
    }
}
