package com.lazybones.amewidget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Brings the home screen widget back to life after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (HomeWidget.hasWidgets(context) && AmeMedia.isReady(context)) {
            HomeWidgetService.start(context)
        }
    }
}
