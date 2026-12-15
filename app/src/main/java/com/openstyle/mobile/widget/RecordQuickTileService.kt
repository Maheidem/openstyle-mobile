package com.openstyle.mobile.widget

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.openstyle.mobile.R

/**
 * Quick Settings tile that collapses the shade and launches [com.openstyle.mobile.MainActivity]
 * to start live recording via the existing foreground-service flow.
 */
class RecordQuickTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        tile.label = getString(R.string.quick_tile_record_label)
        tile.state = Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(R.string.quick_tile_record_subtitle)
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                RecordLaunchContract.buildPendingIntent(
                    context = this,
                    requestCode = RecordLaunchContract.REQUEST_CODE_QUICK_TILE,
                ),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(RecordLaunchContract.buildIntent(this))
        }
    }
}
