package com.example.service

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.annotation.RequiresApi

@RequiresApi(Build.VERSION_CODES.N)
class TahlilTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val enabled = AccessibilityStatusHelper.isServiceEnabled(this)
        qsTile?.apply {
            state = if (enabled) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE
            label = "Ekran Tahlil"
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val toggled = ScreenLensAccessibilityService.toggleInspectModeIfRunning()
        if (!toggled) {
            Toast.makeText(
                this,
                "Avval Ekran Tahlil xizmatini yoqing",
                Toast.LENGTH_SHORT
            ).show()
            AccessibilityStatusHelper.openAccessibilitySettings(this)
        }
    }
}
