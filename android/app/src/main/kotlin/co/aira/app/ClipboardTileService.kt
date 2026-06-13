package co.aira.app

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class ClipboardTileService : TileService() {

    override fun onClick() {
        super.onClick()

        val qsTile = qsTile ?: return

        qsTile.state = Tile.STATE_ACTIVE
        qsTile.updateTile()

        try {
            val intent =
                    Intent(this, ClipboardReaderActivity::class.java).apply {
                        addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                        )
                    }

            if (Build.VERSION.SDK_INT >= 34) {
                val pendingIntent =
                        PendingIntent.getActivity(
                                this,
                                0,
                                intent,
                                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                        )
                startActivityAndCollapse(pendingIntent)
            } else {
                @Suppress("DEPRECATION") startActivityAndCollapse(intent)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        Handler(Looper.getMainLooper())
                .postDelayed(
                        {
                            val tile = this.qsTile
                            if (tile != null) {
                                tile.state = Tile.STATE_INACTIVE
                                tile.updateTile()
                            }
                        },
                        500
                )
    }

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile
        if (tile != null) {
            tile.state = Tile.STATE_INACTIVE
            tile.updateTile()
        }
    }
}
