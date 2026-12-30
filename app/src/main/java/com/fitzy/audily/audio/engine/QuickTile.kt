package com.fitzy.audily.audio.engine

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.fitzy.audily.QuickActivity

/** Opens the preset panel over whatever is playing. */
class QuickTile : TileService() {

    override fun onStartListening() {
        val tile = qsTile ?: return
        tile.state = if (EffectService.state.value.on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(SettingsStore.get(this).settings.value.preset.label)
        }
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated") // The replacement needs Android 14.
    override fun onClick() {
        val intent = Intent(this, QuickActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 2, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
