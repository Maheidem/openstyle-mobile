package com.openstyle.mobile.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.openstyle.mobile.MainActivity

/**
 * Shared foreground launch contract for the home-screen widget and Quick Settings tile.
 *
 * Always launches [MainActivity] as a visible foreground activity which then triggers the
 * existing live-recording flow with its foreground-service notification — silent background
 * recording is never started directly from a receiver or tile service.
 */
object RecordLaunchContract {
    const val ACTION_RECORD_LIVE = "com.openstyle.mobile.action.RECORD_LIVE"
    const val EXTRA_AUTO_START_RECORDING = "openstyle.EXTRA_AUTO_START_RECORDING"

    const val REQUEST_CODE_WIDGET = 4101
    const val REQUEST_CODE_QUICK_TILE = 4102

    const val LAUNCH_FLAGS =
        Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_SINGLE_TOP or
            Intent.FLAG_ACTIVITY_CLEAR_TOP

    fun buildIntent(context: Context): Intent {
        return Intent(context, MainActivity::class.java).apply {
            action = ACTION_RECORD_LIVE
            putExtra(EXTRA_AUTO_START_RECORDING, true)
            addFlags(LAUNCH_FLAGS)
        }
    }

    fun buildPendingIntent(
        context: Context,
        requestCode: Int = REQUEST_CODE_WIDGET,
    ): PendingIntent {
        return PendingIntent.getActivity(
            context,
            requestCode,
            buildIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun isAutoStartRecordIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        return intent.action == ACTION_RECORD_LIVE ||
            intent.getBooleanExtra(EXTRA_AUTO_START_RECORDING, false)
    }
}
