package com.lazybones.amewidget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/**
 * Receives home screen widget events. The live behavior is in [HomeWidgetService];
 * when it can't run (Android refuses to start it from the background) the widget
 * is drawn here and goes live the next time you tap it or open the app.
 */
class AmeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val live = AmeMedia.isReady(context) &&
            HomeWidgetService.start(context, HomeWidgetService.ACTION_REFRESH)
        if (!live) runInBackground { HomeWidget.render(context, appWidgetIds) }
    }

    /** The user dragged the widget to a new size. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        if (!HomeWidgetService.redrawRunning()) {
            runInBackground { HomeWidget.render(context, intArrayOf(appWidgetId)) }
        }
    }

    override fun onDisabled(context: Context) {
        HomeWidgetService.stop(context)
    }

    private fun runInBackground(work: () -> Unit) {
        val pending = goAsync()
        Thread {
            try {
                work()
            } catch (e: Throwable) {
                // A failed redraw must never crash the launcher's broadcast.
            } finally {
                pending.finish()
            }
        }.start()
    }
}
