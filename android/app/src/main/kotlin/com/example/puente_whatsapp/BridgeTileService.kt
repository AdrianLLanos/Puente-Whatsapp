package com.example.puente_whatsapp

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings tile so riders can toggle call redirection ON/OFF from the notification shade. */
class BridgeTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        syncTile(BridgePreferences.isBridgeEnabled(this))
    }

    override fun onClick() {
        super.onClick()
        val next = !BridgePreferences.isBridgeEnabled(this)
        BridgePreferences.setBridgeEnabled(this, next)
        syncTile(next)
    }

    private fun syncTile(enabled: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (enabled) "Activo" else "Pausado"
        }
        tile.updateTile()
    }

    companion object {
        fun requestRefresh(context: Context) {
            try {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, BridgeTileService::class.java)
                )
            } catch (_: Throwable) {
                // Ignore if tile has not been added or service cannot be bound.
            }
        }
    }
}
