/**
 * Récepteur de démarrage restaurant automatiquement le minuteur et son service avant-plan
 * depuis le snapshot DataStore après redémarrage ou mise à jour de l'application.
 */
package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.FocusTomatoApp
import com.example.core.TimerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as? FocusTomatoApp ?: run {
            pendingResult.finish()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val restored = app.container.timerCoordinator.ensureRestored()
                if (restored.status != TimerStatus.IDLE) {
                    PomodoroService.dispatchAction(context, PomodoroService.ACTION_RESTORE)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
