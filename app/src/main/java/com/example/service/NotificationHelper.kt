/**
 * Gestionnaire des canaux et notifications persistantes (Chronometer natif Android)
 * et notifications d'achèvement de phase.
 */
package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.PomodoroState
import com.example.core.TimerPhase
import com.example.core.TimerStatus

class NotificationHelper(private val context: Context) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        ensureChannels()
    }

    fun ensureChannels() {
        val timerChannel = NotificationChannel(
            CHANNEL_TIMER,
            context.getString(R.string.notif_channel_timer_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notif_channel_timer_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val alertChannel = NotificationChannel(
            CHANNEL_ALERT,
            context.getString(R.string.notif_channel_alert_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_alert_desc)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        notificationManager.createNotificationChannel(timerChannel)
        notificationManager.createNotificationChannel(alertChannel)
    }

    fun buildRunningNotification(state: PomodoroState): Notification {
        val phaseLabel = phaseTitle(state.phase)
        val taskSubtitle = state.activeTaskTitle?.takeIf { it.isNotBlank() }

        val contentIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_APP,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleActionIntent = servicePendingIntent(
            reqCode = REQ_TOGGLE_PAUSE,
            action = PomodoroService.ACTION_TOGGLE_PAUSE
        )
        val toggleLabel = if (state.status == TimerStatus.RUNNING) {
            context.getString(R.string.action_pause)
        } else {
            context.getString(R.string.action_resume)
        }

        val secondaryAction = if (state.isFreeTimerMode) {
            NotificationCompat.Action.Builder(
                R.drawable.ic_tile_timer,
                context.getString(R.string.action_finish_save),
                servicePendingIntent(REQ_FINISH_FREE, PomodoroService.ACTION_FINISH_FREE)
            ).build()
        } else {
            NotificationCompat.Action.Builder(
                R.drawable.ic_tile_timer,
                context.getString(R.string.action_skip),
                servicePendingIntent(REQ_SKIP, PomodoroService.ACTION_SKIP)
            ).build()
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_tile_timer)
            .setContentTitle(
                if (taskSubtitle != null) "$phaseLabel · $taskSubtitle" else phaseLabel
            )
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(R.drawable.ic_tile_timer, toggleLabel, toggleActionIntent)
            .addAction(secondaryAction)

        if (state.status == TimerStatus.RUNNING) {
            if (state.isFreeTimerMode) {
                builder
                    .setUsesChronometer(true)
                    .setChronometerCountDown(false)
                    .setWhen(System.currentTimeMillis() - state.elapsedMs)
                    .setContentText(context.getString(R.string.notif_free_timer_running))
            } else {
                builder
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setWhen(state.targetEndEpochMs)
                    .setContentText(
                        context.getString(
                            R.string.cycles_progress_cd,
                            state.completedWorkCycles,
                            state.cyclesBeforeLongBreak
                        )
                    )
            }
        } else {
            val formatted = formatDurationMs(
                if (state.isFreeTimerMode) state.elapsedMs else state.remainingMs
            )
            builder
                .setUsesChronometer(false)
                .setContentText("${context.getString(R.string.notif_paused_label)} · $formatted")
        }

        return builder.build()
    }

    fun showPhaseFinishedNotification(finishedPhase: TimerPhase, taskTitle: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val title = when (finishedPhase) {
            TimerPhase.WORK, TimerPhase.FREE_TIMER ->
                context.getString(R.string.notif_phase_finished_work)
            TimerPhase.SHORT_BREAK, TimerPhase.LONG_BREAK ->
                context.getString(R.string.notif_phase_finished_break)
        }
        val body = taskTitle?.takeIf { it.isNotBlank() } ?: context.getString(R.string.app_name)

        val contentIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_APP,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_tile_timer)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ALERT_ID, notification)
    }

    fun cancelAlertNotification() {
        notificationManager.cancel(NOTIFICATION_ALERT_ID)
    }

    private fun phaseTitle(phase: TimerPhase): String = when (phase) {
        TimerPhase.WORK -> context.getString(R.string.phase_work)
        TimerPhase.SHORT_BREAK -> context.getString(R.string.phase_short_break)
        TimerPhase.LONG_BREAK -> context.getString(R.string.phase_long_break)
        TimerPhase.FREE_TIMER -> context.getString(R.string.phase_free_timer)
    }

    private fun servicePendingIntent(reqCode: Int, action: String): PendingIntent {
        val intent = Intent(context, PomodoroService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val CHANNEL_TIMER = "focustomato_timer_channel"
        const val CHANNEL_ALERT = "focustomato_alert_channel"
        const val NOTIFICATION_TIMER_ID = 1001
        const val NOTIFICATION_ALERT_ID = 1002

        private const val REQ_OPEN_APP = 200
        private const val REQ_TOGGLE_PAUSE = 201
        private const val REQ_SKIP = 202
        private const val REQ_FINISH_FREE = 203

        fun formatDurationMs(ms: Long): String {
            val totalSec = (ms / 1000L).coerceAtLeast(0L)
            val hours = totalSec / 3600L
            val minutes = (totalSec % 3600L) / 60L
            val seconds = totalSec % 60L
            return if (hours > 0L) {
                String.format("%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format("%02d:%02d", minutes, seconds)
            }
        }
    }
}
