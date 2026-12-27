package app.sabr.system

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.sabr.R
import app.sabr.appContainer
import app.sabr.core.protection.Streak
import app.sabr.ui.MainActivity

class ProtectionTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        render()
    }

    override fun onClick() {
        super.onClick()
        val isOn = appContainer.protection.shouldProtect()
        val intent = MainActivity.launchIntent(
            this,
            if (isOn) MainActivity.ACTION_REQUEST_TURN_OFF else MainActivity.ACTION_TURN_ON,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            collapseAndStartLegacy(intent)
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun collapseAndStartLegacy(intent: Intent) = startActivityAndCollapse(intent)

    private fun render() {
        val tile = qsTile ?: return
        val settings = appContainer.protection.currentProtection().settings
        tile.state = if (settings.isOn) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        val texts = applicationContext
        tile.label = texts.getString(R.string.tile_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (settings.isOn) {
                texts.getString(R.string.tile_on_subtitle, Streak.dayNumber(settings.protectedSinceEpochMillis, System.currentTimeMillis()))
            } else {
                texts.getString(R.string.tile_off_subtitle)
            }
        }
        tile.updateTile()
    }

    companion object {
        fun requestRefresh(context: Context) {
            runCatching { requestListeningState(context, ComponentName(context, ProtectionTileService::class.java)) }
        }
    }
}
