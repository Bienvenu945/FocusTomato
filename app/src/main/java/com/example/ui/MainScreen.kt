/**
 * Écran principal du minuteur Pomodoro : cadran Canvas minimaliste avec gestes directs
 * (tap = play/pause, double-tap = plein écran, swipe = passer), objectif quotidien,
 * préréglages rapides, sélecteur d'ambiance sonore locale, bouton +5 min et note post-session.
 */
package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.PomodoroState
import com.example.core.TimerPhase
import com.example.core.TimerStatus
import com.example.data.db.TagEntity
import com.example.data.db.TaskEntity
import com.example.data.db.TaskWithSubTasks
import com.example.data.prefs.AmbientSoundType
import com.example.data.prefs.UserSettings
import com.example.service.NotificationHelper
import com.example.service.PostSessionPrompt
import com.example.ui.components.CupertinoChip
import com.example.ui.components.CupertinoDivider
import com.example.ui.components.CupertinoGroupedSection
import com.example.ui.components.CupertinoSegmentedControl
import com.example.ui.components.CupertinoSlider
import com.example.ui.components.CupertinoTextField
import com.example.ui.theme.TimerDigitsStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    timerState: PomodoroState,
    settings: UserSettings,
    todayFocusMinutes: Int,
    isImmersiveMode: Boolean,
    activeTasks: List<TaskWithSubTasks>,
    suggestedTags: List<TagEntity>,
    postSessionPrompt: PostSessionPrompt?,
    onToggleStartPause: () -> Unit,
    onSkipPhase: () -> Unit,
    onResetPhase: () -> Unit,
    onExtendFiveMinutes: () -> Unit,
    onFinishFreeTimer: () -> Unit,
    onSetFreeTimerMode: (Boolean) -> Unit,
    onApplyPreset: (Int, Int, Int, Int) -> Unit,
    onSelectAmbientSound: (AmbientSoundType) -> Unit,
    onAmbientVolumeChange: (Float) -> Unit,
    onSelectTask: (TaskEntity?) -> Unit,
    onToggleImmersive: () -> Unit,
    onExitImmersive: () -> Unit,
    onSavePostSession: (Long, String, String) -> Unit,
    onDismissPostSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (isImmersiveMode) {
        BackHandler(onBack = onExitImmersive)
    }

    val view = LocalView.current
    val shouldKeepAwake = settings.keepScreenOn &&
        (timerState.status == TimerStatus.RUNNING || isImmersiveMode)
    DisposableEffect(view, shouldKeepAwake) {
        val prev = view.keepScreenOn
        view.keepScreenOn = shouldKeepAwake
        onDispose {
            view.keepScreenOn = prev
        }
    }

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    var showTaskPicker by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showMethodDialog by remember { mutableStateOf(false) }
    var showAmbientSheet by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // En-tête épuré style iOS (masqué en mode focus immersif)
            AnimatedVisibility(
                visible = !isImmersiveMode,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CupertinoSegmentedControl(
                            options = listOf(
                                stringResource(R.string.mode_pomodoro),
                                stringResource(R.string.mode_free_timer)
                            ),
                            selectedIndex = if (timerState.isFreeTimerMode) 1 else 0,
                            enabled = timerState.status == TimerStatus.IDLE,
                            onSelect = { idx -> onSetFreeTimerMode(idx == 1) },
                            testTags = listOf("mode_pomodoro_button", "mode_free_timer_button"),
                            modifier = Modifier.weight(1f)
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        val ambientActive = settings.ambientSound != AmbientSoundType.NONE
                        Surface(
                            shape = CircleShape,
                            color = if (ambientActive) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("ambient_sound_button")
                        ) {
                            IconButton(onClick = { showAmbientSheet = true }) {
                                Icon(
                                    imageVector = if (ambientActive) {
                                        Icons.Outlined.GraphicEq
                                    } else {
                                        Icons.AutoMirrored.Outlined.VolumeOff
                                    },
                                    contentDescription = stringResource(R.string.ambient_title),
                                    tint = if (ambientActive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier
                                .size(38.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("about_info_button")
                        ) {
                            IconButton(onClick = { showAboutDialog = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = stringResource(R.string.about_title),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier
                                .size(38.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("immersive_enter_button")
                        ) {
                            IconButton(onClick = onToggleImmersive) {
                                Icon(
                                    imageVector = Icons.Outlined.Fullscreen,
                                    contentDescription = stringResource(R.string.action_immersive_enter),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Spacer(modifier = Modifier.height(10.dp))
                        NotificationRationaleBanner(
                            onAllowClick = {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        )
                    }
                }
            }

            if (isImmersiveMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(
                        onClick = onExitImmersive,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("immersive_exit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FullscreenExit,
                            contentDescription = stringResource(R.string.action_immersive_exit),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            // Bloc central : objectif du jour, tâche active, cadran tactile gestuel, préréglages rapides
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.weight(1f)
            ) {
                if (!isImmersiveMode) {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.daily_goal_pill,
                                todayFocusMinutes,
                                settings.dailyGoalMinutes
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (todayFocusMinutes >= settings.dailyGoalMinutes) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(
                                0.5.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .clickable { showMethodDialog = true }
                                .testTag("pomodoro_method_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lightbulb,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.pomodoro_why_action),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                ActiveTaskChip(
                    taskTitle = timerState.activeTaskTitle,
                    isImmersive = isImmersiveMode,
                    onClick = { if (!isImmersiveMode) showTaskPicker = true },
                    onClear = { onSelectTask(null) }
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Cadran central tactile (Tap: play/pause · Double-tap: immersif · Glisser gauche: passer)
                val displayMs = if (timerState.isFreeTimerMode) {
                    timerState.elapsedMs
                } else {
                    timerState.remainingMs
                }
                val timeString = NotificationHelper.formatDurationMs(displayMs)
                val phaseLabel = when (timerState.phase) {
                    TimerPhase.WORK -> stringResource(R.string.phase_work)
                    TimerPhase.SHORT_BREAK -> stringResource(R.string.phase_short_break)
                    TimerPhase.LONG_BREAK -> stringResource(R.string.phase_long_break)
                    TimerPhase.FREE_TIMER -> stringResource(R.string.phase_free_timer)
                }

                var dragDelta by remember { mutableFloatStateOf(0f) }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(276.dp)
                        .pointerInput(timerState.isFreeTimerMode, isImmersiveMode) {
                            detectTapGestures(
                                onTap = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleStartPause()
                                },
                                onDoubleTap = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleImmersive()
                                }
                            )
                        }
                        .pointerInput(timerState.isFreeTimerMode) {
                            if (timerState.isFreeTimerMode) return@pointerInput
                            detectHorizontalDragGestures(
                                onDragStart = { dragDelta = 0f },
                                onHorizontalDrag = { _, dragAmount -> dragDelta += dragAmount },
                                onDragEnd = {
                                    if (dragDelta < -120f) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSkipPhase()
                                    }
                                    dragDelta = 0f
                                }
                            )
                        }
                        .testTag("timer_dial_surface")
                ) {
                    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    val progressColor = MaterialTheme.colorScheme.primary
                    val progress = timerState.progress

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 3.dp.toPx()
                        val diameter = size.minDimension - strokeWidth * 3f
                        val radius = diameter / 2f
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val topLeft = Offset(center.x - radius, center.y - radius)
                        val arcSize = Size(diameter, diameter)

                        // Repères horlogers iOS discrets (60 graduations)
                        for (i in 0 until 60) {
                            val angleRad = (i * 6.0 - 90.0) * (PI / 180.0)
                            val isMajor = i % 5 == 0
                            val tickOuter = radius - 6.dp.toPx()
                            val tickInner = tickOuter - if (isMajor) 7.dp.toPx() else 3.5.dp.toPx()
                            drawLine(
                                color = trackColor.copy(alpha = if (isMajor) 0.7f else 0.35f),
                                start = Offset(
                                    center.x + (tickInner * cos(angleRad)).toFloat(),
                                    center.y + (tickInner * sin(angleRad)).toFloat()
                                ),
                                end = Offset(
                                    center.x + (tickOuter * cos(angleRad)).toFloat(),
                                    center.y + (tickOuter * sin(angleRad)).toFloat()
                                ),
                                strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }

                        drawArc(
                            color = trackColor.copy(alpha = 0.45f),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )

                        if (!timerState.isFreeTimerMode && progress > 0f) {
                            drawArc(
                                color = progressColor,
                                startAngle = -90f,
                                sweepAngle = 360f * progress,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = phaseLabel.uppercase(),
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.6.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = timeString,
                            style = TimerDigitsStyle,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.testTag("timer_digits_text")
                        )
                        if (!timerState.isFreeTimerMode) {
                            Spacer(modifier = Modifier.height(14.dp))
                            CycleDotsIndicator(
                                completedCycles = timerState.completedWorkCycles,
                                totalCycles = timerState.cyclesBeforeLongBreak
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Préréglages rapides au repos ou bouton +5 min en cours de phase
                if (!isImmersiveMode && !timerState.isFreeTimerMode) {
                    if (timerState.status == TimerStatus.IDLE) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            PresetPill("15/3", settings.workMinutes == 15) { onApplyPreset(15, 3, 10, 4) }
                            PresetPill("25/5", settings.workMinutes == 25) { onApplyPreset(25, 5, 15, 4) }
                            PresetPill("50/10", settings.workMinutes == 50) { onApplyPreset(50, 10, 15, 4) }
                            PresetPill("90/15", settings.workMinutes == 90) { onApplyPreset(90, 15, 15, 2) }
                        }
                    } else {
                        CupertinoChip(
                            label = stringResource(R.string.action_extend_5),
                            selected = false,
                            onClick = onExtendFiveMinutes,
                            modifier = Modifier.testTag("extend_5_button")
                        )
                    }
                }
            }

            // Contrôles discrets en bas
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                if (!isImmersiveMode && timerState.status == TimerStatus.IDLE) {
                    Text(
                        text = stringResource(R.string.dial_gesture_hint),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isImmersiveMode) {
                        FilledIconButton(
                            onClick = onResetPhase,
                            enabled = timerState.status != TimerStatus.IDLE,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("timer_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.action_reset)
                            )
                        }
                    }

                    FilledIconButton(
                        onClick = onToggleStartPause,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .size(76.dp)
                            .testTag("timer_play_pause_button")
                    ) {
                        val isRunning = timerState.status == TimerStatus.RUNNING
                        Icon(
                            imageVector = if (isRunning) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = stringResource(
                                if (isRunning) R.string.action_pause else R.string.action_start
                            ),
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    if (!isImmersiveMode) {
                        if (timerState.isFreeTimerMode) {
                            FilledIconButton(
                                onClick = onFinishFreeTimer,
                                enabled = timerState.elapsedMs >= 1000L,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier
                                    .size(54.dp)
                                    .testTag("free_timer_finish_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = stringResource(R.string.action_finish_save)
                                )
                            }
                        } else {
                            FilledIconButton(
                                onClick = onSkipPhase,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier
                                    .size(54.dp)
                                    .testTag("timer_skip_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SkipNext,
                                    contentDescription = stringResource(R.string.action_skip)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTaskPicker) {
        ModalBottomSheet(
            onDismissRequest = { showTaskPicker = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.select_task_prompt),
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (activeTasks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.tasks_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                    ) {
                        items(activeTasks, key = { it.task.id }) { item ->
                            val selected = item.task.id == timerState.activeTaskId
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                },
                                border = BorderStroke(
                                    0.5.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectTask(item.task)
                                        showTaskPicker = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.task.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${item.task.completedPomodoros}/${item.task.estimatedPomodoros}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showAmbientSheet) {
        AmbientSoundSheet(
            selected = settings.ambientSound,
            volume = settings.ambientVolume,
            onSelect = onSelectAmbientSound,
            onVolumeChange = onAmbientVolumeChange,
            onDismiss = { showAmbientSheet = false }
        )
    }

    if (postSessionPrompt != null) {
        PostSessionNoteSheet(
            prompt = postSessionPrompt,
            suggestedTags = suggestedTags,
            onSave = { note, tag -> onSavePostSession(postSessionPrompt.sessionId, note, tag) },
            onDismiss = onDismissPostSession
        )
    }

    if (showAboutDialog) {
        AboutDialog(
            onDismiss = { showAboutDialog = false },
            onOpenMethodGuide = {
                showAboutDialog = false
                showMethodDialog = true
            }
        )
    }

    if (showMethodDialog) {
        PomodoroMethodDialog(onDismiss = { showMethodDialog = false })
    }
}

@Composable
private fun PresetPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            0.5.dp,
            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        ),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AmbientSoundSheet(
    selected: AmbientSoundType,
    volume: Float,
    onSelect: (AmbientSoundType) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = stringResource(R.string.ambient_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.ambient_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            CupertinoGroupedSection {
                AmbientSoundType.entries.forEachIndexed { idx, type ->
                    if (idx > 0) CupertinoDivider()
                    val isSelected = selected == type
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(type) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = ambientSoundLabel(type),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            if (selected != AmbientSoundType.NONE) {
                CupertinoGroupedSection {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            text = stringResource(R.string.ambient_volume_label, (volume * 100f).roundToInt()),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        CupertinoSlider(
                            value = volume,
                            onValueChange = onVolumeChange,
                            valueRange = 0.05f..1.0f
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
fun ambientSoundLabel(type: AmbientSoundType): String = when (type) {
    AmbientSoundType.NONE -> stringResource(R.string.ambient_none)
    AmbientSoundType.BROWN_NOISE -> stringResource(R.string.ambient_brown)
    AmbientSoundType.RAIN -> stringResource(R.string.ambient_rain)
    AmbientSoundType.CLOCK_TICK -> stringResource(R.string.ambient_tick)
}

@Composable
private fun NotificationRationaleBanner(onAllowClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.NotificationsNone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.notif_permission_rationale),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onAllowClick) {
                Text(stringResource(R.string.notif_permission_allow))
            }
        }
    }
}

@Composable
private fun ActiveTaskChip(
    taskTitle: String?,
    isImmersive: Boolean,
    onClick: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = Modifier
            .clickable(enabled = !isImmersive, onClick = onClick)
            .testTag("active_task_selector")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                start = 14.dp,
                end = if (taskTitle != null && !isImmersive) 6.dp else 14.dp,
                top = 8.dp,
                bottom = 8.dp
            )
        ) {
            Icon(
                imageVector = Icons.Outlined.TaskAlt,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (taskTitle != null) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = taskTitle ?: stringResource(R.string.no_active_task),
                style = MaterialTheme.typography.bodyMedium,
                color = if (taskTitle != null) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 220.dp)
            )
            if (taskTitle != null && !isImmersive) {
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.clear_active_task),
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CycleDotsIndicator(
    completedCycles: Int,
    totalCycles: Int
) {
    val cd = stringResource(R.string.cycles_progress_cd, completedCycles, totalCycles)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics { contentDescription = cd }
    ) {
        val activeColor = MaterialTheme.colorScheme.primary
        val emptyColor = MaterialTheme.colorScheme.outline
        repeat(totalCycles) { index ->
            val filled = index < completedCycles
            Canvas(modifier = Modifier.size(9.dp)) {
                if (filled) {
                    drawCircle(color = activeColor)
                } else {
                    drawCircle(
                        color = emptyColor,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PostSessionNoteSheet(
    prompt: PostSessionPrompt,
    suggestedTags: List<TagEntity>,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var note by remember(prompt.sessionId) { mutableStateOf("") }
    var tag by remember(prompt.sessionId) { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.post_session_title),
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.post_session_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))

            CupertinoTextField(
                value = note,
                onValueChange = { if (it.length <= 200) note = it },
                placeholder = stringResource(R.string.post_session_note_hint),
                singleLine = false,
                maxLines = 3,
                modifier = Modifier.testTag("post_session_note_input")
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.chars_counter, note.length),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.End)
            )

            Spacer(modifier = Modifier.height(10.dp))

            CupertinoTextField(
                value = tag,
                onValueChange = { if (it.length <= 40) tag = it },
                placeholder = stringResource(R.string.post_session_tag_hint),
                singleLine = true,
                modifier = Modifier.testTag("post_session_tag_input")
            )

            if (suggestedTags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    suggestedTags.take(6).forEach { suggestion ->
                        CupertinoChip(
                            label = "#${suggestion.name}",
                            selected = tag.equals(suggestion.name, ignoreCase = true),
                            onClick = { tag = suggestion.name }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.action_ignore))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Button(
                    onClick = { onSave(note, tag) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("post_session_save_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
