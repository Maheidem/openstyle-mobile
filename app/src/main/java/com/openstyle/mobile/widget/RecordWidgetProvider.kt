package com.openstyle.mobile.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import com.openstyle.mobile.R

/**
 * Home-screen widget that launches Openstyle's foreground live-recording flow on tap.
 */
class RecordWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (appWidgetId in appWidgetIds) {
            appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context))
        }
    }

    companion object {
        fun buildRemoteViews(context: Context): RemoteViews {
            return RemoteViews(context.packageName, R.layout.widget_record).apply {
                setOnClickPendingIntent(
                    R.id.widget_record_root,
                    RecordLaunchContract.buildPendingIntent(
                        context = context,
                        requestCode = RecordLaunchContract.REQUEST_CODE_WIDGET,
                    ),
                )
            }
        }
    }
}
