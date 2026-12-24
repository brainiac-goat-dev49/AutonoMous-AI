package com.example.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import com.example.R

class HudQuickSettingsTileService : TileService() {

    companion object {
        private const val TAG = "HudQsTile"

        fun requestTileSync(context: Context) {
            try {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, HudQuickSettingsTileService::class.java)
                )
            } catch (e: Exception) {
                Log.w(TAG, "Tile sync failed: ${e.message}")
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        syncTileUi()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        syncTileUi()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pi = PendingIntent.getActivity(
                    this,
                    501,
                    permIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pi)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(permIntent)
            }
            return
        }

        val currentMode = OverlayHudStateCoordinator.displayMode.value
        if (currentMode == OverlayDisplayMode.HIDDEN) {
            AutonomousOverlayService.showBubble(this)
            OverlayHudStateCoordinator.setDisplayMode(OverlayDisplayMode.COLLAPSED_BUBBLE, this)
        } else {
            AutonomousOverlayService.hideCompletely(this)
            OverlayHudStateCoordinator.setDisplayMode(OverlayDisplayMode.HIDDEN, this)
        }
        syncTileUi()
    }

    private fun syncTileUi() {
        val tile = qsTile ?: return
        val isVisible = OverlayHudStateCoordinator.isVisibleToUser()
        tile.state = if (isVisible) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.qs_tile_hud_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_autonomous)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when (OverlayHudStateCoordinator.displayMode.value) {
                OverlayDisplayMode.EXPANDED_HUD -> "HUD Open"
                OverlayDisplayMode.COLLAPSED_BUBBLE -> "Bubble On"
                OverlayDisplayMode.HIDDEN -> "Hidden"
            }
        }
        try {
            tile.updateTile()
        } catch (e: Exception) {
            Log.w(TAG, "updateTile error: ${e.message}")
        }
    }
}
