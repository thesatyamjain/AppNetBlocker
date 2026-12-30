package com.appnet.blocker

import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat

class FirewallTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val store = BlockedAppsStore(this)
        val blocked = store.getBlockedPackages()
        if (blocked.isEmpty() || VpnService.prepare(this) != null) {
            val openIntent = Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivityAndCollapse(openIntent)
            return
        }

        val nextPaused = !store.isPaused()
        store.setPaused(nextPaused)
        val serviceIntent = Intent(this, NetBlockerVpnService::class.java)
            .setAction(if (nextPaused) NetBlockerVpnService.ACTION_PAUSE else NetBlockerVpnService.ACTION_RELOAD)
        if (nextPaused) {
            startService(serviceIntent)
        } else {
            ContextCompat.startForegroundService(this, serviceIntent)
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val store = BlockedAppsStore(this)
        val count = store.getBlockedPackages().size
        val paused = store.isPaused()

        tile.state = when {
            count == 0 || paused -> Tile.STATE_INACTIVE
            else -> Tile.STATE_ACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                count == 0 -> getString(R.string.tile_idle)
                paused -> getString(R.string.tile_paused)
                else -> resources.getQuantityString(R.plurals.blocking_apps_count, count, count)
            }
        }
        tile.updateTile()
    }
}
