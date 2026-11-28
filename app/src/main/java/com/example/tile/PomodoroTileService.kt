/**
 * Tuile Quick Settings (Android 8+) permettant de démarrer ou mettre en pause le minuteur
 * directement depuis le volet de raccourcis système.
 */
package com.example.tile

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.FocusTomatoApp
import com.example.R
import com.example.core.PomodoroState
import com.example.core.TimerStatus
import com.example.service.NotificationHelper
import com.example.service.PomodoroService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class PomodoroTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        scope.launch {
            val app = applicationContext as? FocusTomatoApp ?: return@launch
            val state = app.container.timerCoordinator.ensureRestored()
            updateTileUi(state)
        }
    }

    override fun onClick() {
        super.onClick()
        PomodoroService.dispatchAction(applicationContext, PomodoroService.ACTION_TOGGLE_PAUSE)
        scope.launch {
            val app = applicationContext as? FocusTomatoApp ?: return@launch
            val state = app.container.timerCoordinator.state.value
            updateTileUi(state)
        }
    }

    private fun updateTileUi(state: PomodoroState) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.tile_label)
        val formattedTime = NotificationHelper.formatDurationMs(
            if (state.isFreeTimerMode) state.elapsedMs else state.remainingMs
        )
        val subtitle = when (state.status) {
            TimerStatus.RUNNING -> formattedTime
            TimerStatus.PAUSED -> "${getString(R.string.tile_subtitle_paused)} · $formattedTime"
            TimerStatus.IDLE -> getString(R.string.tile_subtitle_idle)
        }
        tile.state = if (state.status == TimerStatus.RUNNING) {
            Tile.STATE_ACTIVE
        } else {
            Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitle
        }
        tile.updateTile()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
