package io.github.stephenjoy98.toolkit.links

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * The "Clean link" Quick Settings tile: one tap cleans whatever link is on the clipboard. It works without the
 * accessibility service, by opening [CleanActivity] (which gets focus, so it may read the clipboard).
 */
class CleanTileService : TileService() {
    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = "Clean link"
            if (Build.VERSION.SDK_INT >= 29) subtitle = "Clean the clipboard"
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = CleanActivity.cleanClipboardIntent(this, fromTile = true)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
