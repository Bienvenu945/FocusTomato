/**
 * Planificateur et récepteur d'alarmes exactes (AlarmManager.setExactAndAllowWhileIdle)
 * garantissant le déclenchement de fin de phase même en mode Doze.
 */
package com.example.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class ExactAlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun schedulePhaseEnd(triggerAtEpochMs: Long) {
        val pending = alarmPendingIntent()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtEpochMs,
                    pending
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtEpochMs,
                    pending
                )
            }
        } else {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtEpochMs,
                pending
            )
        }
    }

    fun cancelPhaseEnd() {
        alarmManager.cancel(alarmPendingIntent())
    }

    private fun alarmPendingIntent(): PendingIntent {
        val intent = Intent(context, ExactAlarmReceiver::class.java).apply {
            action = ACTION_PHASE_ALARM
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_PHASE_ALARM = "com.example.action.PHASE_ALARM"
        private const val REQ_ALARM = 301
    }
}

class ExactAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ExactAlarmScheduler.ACTION_PHASE_ALARM || intent?.action == null) {
            PomodoroService.dispatchAction(context, PomodoroService.ACTION_ALARM_FIRED)
        }
    }
}
