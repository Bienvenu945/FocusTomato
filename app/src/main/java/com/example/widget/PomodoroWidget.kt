/**
 * Widget d'écran d'accueil Jetpack Glance affichant le temps restant, la phase active
 * et un bouton direct Démarrer / Pause synchronisé avec PomodoroService.
 */
package com.example.widget

import android.content.Context
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.FocusTomatoApp
import com.example.MainActivity
import com.example.R
import com.example.core.PomodoroState
import com.example.core.TimerPhase
import com.example.core.TimerStatus
import com.example.service.NotificationHelper
import com.example.service.PomodoroService
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class PomodoroWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as FocusTomatoApp
        val state = app.container.timerCoordinator.ensureRestored()

        provideContent {
            GlanceTheme {
                WidgetContent(context = context, state = state)
            }
        }
    }

    @Composable
    private fun WidgetContent(context: Context, state: PomodoroState) {
        val phaseLabel = when (state.phase) {
            TimerPhase.WORK -> context.getString(R.string.phase_work)
            TimerPhase.SHORT_BREAK -> context.getString(R.string.phase_short_break)
            TimerPhase.LONG_BREAK -> context.getString(R.string.phase_long_break)
            TimerPhase.FREE_TIMER -> context.getString(R.string.phase_free_timer)
        }

        val endTimeText = if (state.status == TimerStatus.RUNNING && !state.isFreeTimerMode && state.targetEndEpochMs > 0L) {
            Instant.ofEpochMilli(state.targetEndEpochMs)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm"))
        } else {
            null
        }

        val buttonLabel = if (state.status == TimerStatus.RUNNING) {
            context.getString(R.string.action_pause)
        } else {
            context.getString(R.string.action_start)
        }

        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(16.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = GlanceModifier.defaultWeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (endTimeText != null) "$phaseLabel · $endTimeText" else phaseLabel,
                    style = TextStyle(
                        color = GlanceTheme.colors.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
                if (state.status == TimerStatus.RUNNING) {
                    val base = if (state.isFreeTimerMode) {
                        SystemClock.elapsedRealtime() - state.elapsedMs
                    } else {
                        SystemClock.elapsedRealtime() + state.remainingMs
                    }
                    val remoteViews = RemoteViews(context.packageName, R.layout.widget_chronometer).apply {
                        setChronometerCountDown(R.id.widget_chronometer, !state.isFreeTimerMode)
                        setChronometer(R.id.widget_chronometer, base, null, true)
                    }
                    AndroidRemoteViews(remoteViews = remoteViews)
                } else {
                    val staticTime = NotificationHelper.formatDurationMs(
                        if (state.isFreeTimerMode) state.elapsedMs else state.remainingMs
                    )
                    Text(
                        text = staticTime,
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurface,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
                val subtext = state.activeTaskTitle?.takeIf { it.isNotBlank() }
                    ?: if (state.status == TimerStatus.IDLE) {
                        context.getString(R.string.widget_idle_status)
                    } else {
                        context.getString(
                            R.string.cycles_progress_cd,
                            state.completedWorkCycles,
                            state.cyclesBeforeLongBreak
                        )
                    }
                Text(
                    text = subtext,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 11.sp
                    ),
                    maxLines = 1
                )
            }
            Spacer(modifier = GlanceModifier.width(10.dp))
            Button(
                text = buttonLabel,
                onClick = actionRunCallback<ToggleTimerAction>(),
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = GlanceTheme.colors.primary,
                    contentColor = GlanceTheme.colors.onPrimary
                )
            )
        }
    }
}

class ToggleTimerAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        PomodoroService.dispatchAction(context, PomodoroService.ACTION_TOGGLE_PAUSE)
    }
}

class PomodoroWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PomodoroWidget()
}
