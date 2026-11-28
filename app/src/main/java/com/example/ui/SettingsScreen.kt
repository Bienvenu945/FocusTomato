/**
 * Écran Réglages 100 % stylisé iOS : préréglages Pomodoro, steppers + curseurs Cupertino,
 * automatisation (auto-start, écran allumé), alerte alarme exacte Android 12+,
 * ambiance sonore locale, thème/accent et À propos.
 */
package com.example.ui

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.PomodoroConfig
import com.example.data.prefs.AccentPreset
import com.example.data.prefs.AmbientSoundType
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.UserSettings
import com.example.ui.components.CupertinoChip
import com.example.ui.components.CupertinoDivider
import com.example.ui.components.CupertinoGroupedSection
import com.example.ui.components.CupertinoSlider
import com.example.ui.components.CupertinoStepper
import com.example.ui.components.CupertinoSwitch
import com.example.ui.theme.accentColorFor
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: UserSettings,
    onWorkMinutesChange: (Int) -> Unit,
    onShortBreakMinutesChange: (Int) -> Unit,
    onLongBreakMinutesChange: (Int) -> Unit,
    onCyclesChange: (Int) -> Unit,
    onDailyGoalChange: (Int) -> Unit,
    onLongBreakEnabledChange: (Boolean) -> Unit,
    onAutoStartBreakChange: (Boolean) -> Unit,
    onAutoStartWorkChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onSoundEnabledChange: (Boolean) -> Unit,
    onVibrationEnabledChange: (Boolean) -> Unit,
    onAmbientSoundChange: (AmbientSoundType) -> Unit,
    onAmbientVolumeChange: (Float) -> Unit,
    onApplyPreset: (Int, Int, Int, Int) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAccentPresetChange: (AccentPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showMethodDialog by remember { mutableStateOf(false) }
    val exactAlarmMissing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        alarmManager != null && !alarmManager.canScheduleExactAlarms()
    } else {
        false
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium
            )

            if (exactAlarmMissing && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                CupertinoGroupedSection {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                    )
                                }
                            }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_exact_alarm_warning),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.settings_exact_alarm_action),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Préréglages rapides
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_section_presets).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    CupertinoChip(
                        label = stringResource(R.string.preset_sprint),
                        selected = settings.workMinutes == 15 && settings.shortBreakMinutes == 3,
                        onClick = { onApplyPreset(15, 3, 10, 4) }
                    )
                    CupertinoChip(
                        label = stringResource(R.string.preset_classic),
                        selected = settings.workMinutes == 25 && settings.shortBreakMinutes == 5,
                        onClick = { onApplyPreset(25, 5, 15, 4) }
                    )
                    CupertinoChip(
                        label = stringResource(R.string.preset_deep),
                        selected = settings.workMinutes == 50 && settings.shortBreakMinutes == 10,
                        onClick = { onApplyPreset(50, 10, 15, 4) }
                    )
                    CupertinoChip(
                        label = stringResource(R.string.preset_ultra),
                        selected = settings.workMinutes == 90 && settings.shortBreakMinutes == 15,
                        onClick = { onApplyPreset(90, 15, 15, 2) }
                    )
                }
            }

            CupertinoGroupedSection(header = stringResource(R.string.settings_section_durations)) {
                DurationStepperSliderRow(
                    label = stringResource(R.string.settings_work_duration, settings.workMinutes),
                    value = settings.workMinutes,
                    min = PomodoroConfig.MIN_WORK_MINUTES,
                    max = PomodoroConfig.MAX_WORK_MINUTES,
                    onValueChange = onWorkMinutesChange,
                    testTag = "slider_work_minutes"
                )
                CupertinoDivider()
                DurationStepperSliderRow(
                    label = stringResource(R.string.settings_short_break_duration, settings.shortBreakMinutes),
                    value = settings.shortBreakMinutes,
                    min = PomodoroConfig.MIN_SHORT_BREAK_MINUTES,
                    max = PomodoroConfig.MAX_SHORT_BREAK_MINUTES,
                    onValueChange = onShortBreakMinutesChange,
                    testTag = "slider_short_break"
                )
                CupertinoDivider()
                DurationStepperSliderRow(
                    label = stringResource(R.string.settings_long_break_duration, settings.longBreakMinutes),
                    value = settings.longBreakMinutes,
                    min = PomodoroConfig.MIN_LONG_BREAK_MINUTES,
                    max = PomodoroConfig.MAX_LONG_BREAK_MINUTES,
                    enabled = settings.longBreakEnabled,
                    onValueChange = onLongBreakMinutesChange,
                    testTag = "slider_long_break"
                )
                CupertinoDivider()
                DurationStepperSliderRow(
                    label = stringResource(R.string.settings_cycles_count, settings.cyclesBeforeLongBreak),
                    value = settings.cyclesBeforeLongBreak,
                    min = PomodoroConfig.MIN_CYCLES,
                    max = PomodoroConfig.MAX_CYCLES,
                    onValueChange = onCyclesChange,
                    testTag = "slider_cycles_count"
                )
                CupertinoDivider()
                DurationStepperSliderRow(
                    label = stringResource(R.string.settings_daily_goal, settings.dailyGoalMinutes),
                    value = settings.dailyGoalMinutes,
                    min = 15,
                    max = 480,
                    step = 15,
                    onValueChange = onDailyGoalChange,
                    testTag = "slider_daily_goal"
                )
                CupertinoDivider()
                ToggleRow(
                    label = stringResource(R.string.settings_long_break_enabled),
                    checked = settings.longBreakEnabled,
                    onCheckedChange = onLongBreakEnabledChange,
                    testTag = "switch_long_break_enabled"
                )
            }

            CupertinoGroupedSection(header = stringResource(R.string.settings_section_automation)) {
                ToggleRow(
                    label = stringResource(R.string.settings_auto_start_break),
                    checked = settings.autoStartBreak,
                    onCheckedChange = onAutoStartBreakChange,
                    testTag = "switch_auto_start_break"
                )
                CupertinoDivider()
                ToggleRow(
                    label = stringResource(R.string.settings_auto_start_work),
                    checked = settings.autoStartWork,
                    onCheckedChange = onAutoStartWorkChange,
                    testTag = "switch_auto_start_work"
                )
                CupertinoDivider()
                ToggleRow(
                    label = stringResource(R.string.settings_keep_screen_on),
                    checked = settings.keepScreenOn,
                    onCheckedChange = onKeepScreenOnChange,
                    testTag = "switch_keep_screen_on"
                )
            }

            CupertinoGroupedSection(header = stringResource(R.string.settings_section_feedback)) {
                ToggleRow(
                    label = stringResource(R.string.settings_sound_enabled),
                    checked = settings.soundEnabled,
                    onCheckedChange = onSoundEnabledChange,
                    testTag = "switch_sound_enabled"
                )
                CupertinoDivider()
                ToggleRow(
                    label = stringResource(R.string.settings_vibration_enabled),
                    checked = settings.vibrationEnabled,
                    onCheckedChange = onVibrationEnabledChange,
                    testTag = "switch_vibration_enabled"
                )
                AmbientSoundType.entries.forEach { type ->
                    CupertinoDivider()
                    val selected = settings.ambientSound == type
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAmbientSoundChange(type) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${stringResource(R.string.ambient_title)} · ${ambientSoundLabel(type)}",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                if (settings.ambientSound != AmbientSoundType.NONE) {
                    CupertinoDivider()
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(
                            text = stringResource(
                                R.string.ambient_volume_label,
                                (settings.ambientVolume * 100f).roundToInt()
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        CupertinoSlider(
                            value = settings.ambientVolume,
                            onValueChange = onAmbientVolumeChange,
                            valueRange = 0.05f..1.0f
                        )
                    }
                }
            }

            CupertinoGroupedSection(header = stringResource(R.string.settings_theme_label)) {
                ThemeMode.entries.forEachIndexed { idx, mode ->
                    if (idx > 0) CupertinoDivider()
                    val selected = settings.themeMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onThemeModeChange(mode) }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("theme_chip_${mode.name.lowercase()}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                when (mode) {
                                    ThemeMode.SYSTEM -> R.string.theme_system
                                    ThemeMode.LIGHT -> R.string.theme_light
                                    ThemeMode.DARK -> R.string.theme_dark
                                    ThemeMode.PAPER -> R.string.theme_paper
                                }
                            ),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        if (selected) {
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

            CupertinoGroupedSection(header = stringResource(R.string.settings_accent_label)) {
                AccentPreset.entries.forEachIndexed { idx, preset ->
                    if (idx > 0) CupertinoDivider()
                    val selected = settings.accentPreset == preset
                    val swatch = accentColorFor(preset, isDark = false)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAccentPresetChange(preset) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(0.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(
                                    when (preset) {
                                        AccentPreset.TERRACOTTA -> R.string.accent_terracotta
                                        AccentPreset.OBSIDIAN -> R.string.accent_obsidian
                                        AccentPreset.SAGE -> R.string.accent_sage
                                        AccentPreset.INK -> R.string.accent_ink
                                    }
                                ),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        if (selected) {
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

            CupertinoGroupedSection(
                header = stringResource(R.string.about_title),
                footer = stringResource(R.string.settings_offline_badge)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showMethodDialog = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_pomodoro_method_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lightbulb,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.pomodoro_why_row),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CupertinoDivider()
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "${stringResource(R.string.app_name)} · ${stringResource(R.string.about_version)}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.about_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    DeveloperContactRows()
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showMethodDialog) {
        PomodoroMethodDialog(onDismiss = { showMethodDialog = false })
    }
}

@Composable
private fun DurationStepperSliderRow(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    step: Int = 1,
    enabled: Boolean = true,
    onValueChange: (Int) -> Unit,
    testTag: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f)
            )
            CupertinoStepper(
                onDecrement = { onValueChange((value - step).coerceIn(min, max)) },
                onIncrement = { onValueChange((value + step).coerceIn(min, max)) },
                decrementEnabled = enabled && value > min,
                incrementEnabled = enabled && value < max
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        CupertinoSlider(
            value = value.toFloat().coerceIn(min.toFloat(), max.toFloat()),
            onValueChange = { raw ->
                val snapped = ((raw / step).roundToInt() * step).coerceIn(min, max)
                onValueChange(snapped)
            },
            valueRange = min.toFloat()..max.toFloat(),
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        CupertinoSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
