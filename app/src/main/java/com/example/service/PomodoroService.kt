/**
 * Service de premier plan (foregroundServiceType="specialUse") maintenant le minuteur actif
 * en arrière-plan et sur l'écran de verrouillage grâce au Chronometer natif et aux alarmes exactes.
 */
package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.FocusTomatoApp
import com.example.core.PomodoroState
import com.example.core.TimerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PomodoroService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null

    private val appContainer by lazy { (application as FocusTomatoApp).container }
    private val coordinator by lazy { appContainer.timerCoordinator }
    private val notificationHelper by lazy { appContainer.notificationHelper }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Appel immédiat à startForeground pour respecter le délai strict Android 12+/14+
        promoteForeground(coordinator.state.value)

        val action = intent?.action ?: ACTION_RESTORE
        serviceScope.launch {
            val updatedState = when (action) {
                ACTION_START, ACTION_RESUME -> coordinator.startOrResume()
                ACTION_PAUSE -> coordinator.pause()
                ACTION_TOGGLE_PAUSE -> coordinator.togglePause()
                ACTION_SKIP -> coordinator.skip()
                ACTION_RESET -> coordinator.reset()
                ACTION_EXTEND_5 -> coordinator.extendPhase(5)
                ACTION_FINISH_FREE -> coordinator.finishFreeTimer()
                ACTION_ALARM_FIRED, ACTION_RESTORE -> coordinator.ensureRestored()
                else -> coordinator.ensureRestored()
            }
            syncServiceLifecycle(updatedState)
        }
        return START_STICKY
    }

    private fun syncServiceLifecycle(state: PomodoroState) {
        if (state.status == TimerStatus.IDLE) {
            tickJob?.cancel()
            tickJob = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else {
            promoteForeground(state)
            ensureTickerRunning()
        }
    }

    private fun ensureTickerRunning() {
        if (tickJob?.isActive == true) return
        tickJob = serviceScope.launch {
            while (isActive) {
                delay(1000L)
                val prevPhase = coordinator.state.value.phase
                val prevTarget = coordinator.state.value.targetEndEpochMs
                val updated = coordinator.tickNow()
                if (updated.status == TimerStatus.IDLE) {
                    syncServiceLifecycle(updated)
                    break
                } else if (updated.phase != prevPhase || updated.targetEndEpochMs != prevTarget) {
                    promoteForeground(updated)
                }
            }
        }
    }

    private fun promoteForeground(state: PomodoroState) {
        val notification = notificationHelper.buildRunningNotification(state)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationHelper.NOTIFICATION_TIMER_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NotificationHelper.NOTIFICATION_TIMER_ID, notification)
        }
    }

    override fun onDestroy() {
        tickJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.service.ACTION_START"
        const val ACTION_PAUSE = "com.example.service.ACTION_PAUSE"
        const val ACTION_RESUME = "com.example.service.ACTION_RESUME"
        const val ACTION_TOGGLE_PAUSE = "com.example.service.ACTION_TOGGLE_PAUSE"
        const val ACTION_SKIP = "com.example.service.ACTION_SKIP"
        const val ACTION_RESET = "com.example.service.ACTION_RESET"
        const val ACTION_EXTEND_5 = "com.example.service.ACTION_EXTEND_5"
        const val ACTION_FINISH_FREE = "com.example.service.ACTION_FINISH_FREE"
        const val ACTION_ALARM_FIRED = "com.example.service.ACTION_ALARM_FIRED"
        const val ACTION_RESTORE = "com.example.service.ACTION_RESTORE"

        fun dispatchAction(context: Context, action: String) {
            val intent = Intent(context, PomodoroService::class.java).apply {
                this.action = action
            }
            if (action == ACTION_RESET || action == ACTION_SKIP || action == ACTION_FINISH_FREE) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }
}
