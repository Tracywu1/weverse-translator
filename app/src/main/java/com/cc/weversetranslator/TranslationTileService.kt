package com.cc.weversetranslator

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class TranslationTileService : TileService() {
    companion object {
        fun requestUpdate(context: Context) {
            runCatching {
                requestListeningState(
                    context,
                    ComponentName(context, TranslationTileService::class.java)
                )
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val next = !AppPrefs.translationEnabled(this)
        AppPrefs.setTranslationEnabled(this, next)
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val enabled = AppPrefs.translationEnabled(this)
        tile.label = getString(R.string.tile_label)
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (enabled) "已开启" else "已暂停"
        }
        tile.updateTile()
    }
}
