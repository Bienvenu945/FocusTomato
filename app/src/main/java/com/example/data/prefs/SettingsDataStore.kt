/**
 * Stockage DataStore Preferences pour les réglages utilisateur et le snapshot
 * de restauration du minuteur après kill du processus ou redémarrage.
 */
package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.PomodoroConfig
import com.example.core.TimerPhase
import com.example.core.TimerSnapshot
import com.example.core.TimerStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.focusDataStore: DataStore<Preferences> by preferencesDataStore(name = "focustomato_prefs")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    PAPER
}

enum class AccentPreset {
    TERRACOTTA,
    OBSIDIAN,
    SAGE,
    INK
}

enum class AmbientSoundType {
    NONE,
    BROWN_NOISE,
    RAIN,
    CLOCK_TICK
}

data class UserSettings(
    val workMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val cyclesBeforeLongBreak: Int = 4,
    val longBreakEnabled: Boolean = true,
    val autoStartBreak: Boolean = false,
    val autoStartWork: Boolean = false,
    val keepScreenOn: Boolean = true,
    val dailyGoalMinutes: Int = 120,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val ambientSound: AmbientSoundType = AmbientSoundType.NONE,
    val ambientVolume: Float = 0.55f,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPreset: AccentPreset = AccentPreset.TERRACOTTA
) {
    fun toPomodoroConfig(): PomodoroConfig = PomodoroConfig(
        workMinutes = workMinutes,
        shortBreakMinutes = shortBreakMinutes,
        longBreakMinutes = longBreakMinutes,
        cyclesBeforeLongBreak = cyclesBeforeLongBreak,
        longBreakEnabled = longBreakEnabled,
        autoStartBreak = autoStartBreak,
        autoStartWork = autoStartWork
    ).clamped()
}

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val WORK_MINUTES = intPreferencesKey("work_minutes")
        val SHORT_BREAK_MINUTES = intPreferencesKey("short_break_minutes")
        val LONG_BREAK_MINUTES = intPreferencesKey("long_break_minutes")
        val CYCLES_COUNT = intPreferencesKey("cycles_count")
        val LONG_BREAK_ENABLED = booleanPreferencesKey("long_break_enabled")
        val AUTO_START_BREAK = booleanPreferencesKey("auto_start_break")
        val AUTO_START_WORK = booleanPreferencesKey("auto_start_work")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val AMBIENT_SOUND = stringPreferencesKey("ambient_sound")
        val AMBIENT_VOLUME = floatPreferencesKey("ambient_volume")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")

        // Clés du snapshot minuteur pour survie au kill/reboot
        val SNAP_PRESENT = booleanPreferencesKey("snap_present")
        val SNAP_PHASE = stringPreferencesKey("snap_phase")
        val SNAP_STATUS = stringPreferencesKey("snap_status")
        val SNAP_TARGET_END_MS = longPreferencesKey("snap_target_end_ms")
        val SNAP_REMAINING_PAUSE_MS = longPreferencesKey("snap_remaining_pause_ms")
        val SNAP_PHASE_START_MS = longPreferencesKey("snap_phase_start_ms")
        val SNAP_FREE_SEG_START_MS = longPreferencesKey("snap_free_seg_start_ms")
        val SNAP_FREE_ACCUM_PAUSE_MS = longPreferencesKey("snap_free_accum_pause_ms")
        val SNAP_COMPLETED_CYCLES = intPreferencesKey("snap_completed_cycles")
        val SNAP_IS_FREE_MODE = booleanPreferencesKey("snap_is_free_mode")
        val SNAP_ACTIVE_TASK_ID = longPreferencesKey("snap_active_task_id")
        val SNAP_ACTIVE_TASK_TITLE = stringPreferencesKey("snap_active_task_title")
        val SNAP_OVERRIDE_TOTAL_MS = longPreferencesKey("snap_override_total_ms")
    }

    private fun readSettings(prefs: Preferences): UserSettings = UserSettings(
        workMinutes = prefs[Keys.WORK_MINUTES] ?: 25,
        shortBreakMinutes = prefs[Keys.SHORT_BREAK_MINUTES] ?: 5,
        longBreakMinutes = prefs[Keys.LONG_BREAK_MINUTES] ?: 15,
        cyclesBeforeLongBreak = prefs[Keys.CYCLES_COUNT] ?: 4,
        longBreakEnabled = prefs[Keys.LONG_BREAK_ENABLED] ?: true,
        autoStartBreak = prefs[Keys.AUTO_START_BREAK] ?: false,
        autoStartWork = prefs[Keys.AUTO_START_WORK] ?: false,
        keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
        dailyGoalMinutes = (prefs[Keys.DAILY_GOAL_MINUTES] ?: 120).coerceIn(15, 720),
        soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
        vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
        ambientSound = prefs[Keys.AMBIENT_SOUND]?.let {
            runCatching { AmbientSoundType.valueOf(it) }.getOrNull()
        } ?: AmbientSoundType.NONE,
        ambientVolume = (prefs[Keys.AMBIENT_VOLUME] ?: 0.55f).coerceIn(0.05f, 1.0f),
        themeMode = prefs[Keys.THEME_MODE]?.let {
            runCatching { ThemeMode.valueOf(it) }.getOrNull()
        } ?: ThemeMode.SYSTEM,
        accentPreset = prefs[Keys.ACCENT_PRESET]?.let {
            runCatching { AccentPreset.valueOf(it) }.getOrNull()
        } ?: AccentPreset.TERRACOTTA
    )

    val settingsFlow: Flow<UserSettings> = context.focusDataStore.data.map(::readSettings)

    suspend fun getSettingsOnce(): UserSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        context.focusDataStore.edit { prefs ->
            val current = readSettings(prefs)
            val updated = transform(current)
            val clamped = updated.toPomodoroConfig()
            prefs[Keys.WORK_MINUTES] = clamped.workMinutes
            prefs[Keys.SHORT_BREAK_MINUTES] = clamped.shortBreakMinutes
            prefs[Keys.LONG_BREAK_MINUTES] = clamped.longBreakMinutes
            prefs[Keys.CYCLES_COUNT] = clamped.cyclesBeforeLongBreak
            prefs[Keys.LONG_BREAK_ENABLED] = clamped.longBreakEnabled
            prefs[Keys.AUTO_START_BREAK] = updated.autoStartBreak
            prefs[Keys.AUTO_START_WORK] = updated.autoStartWork
            prefs[Keys.KEEP_SCREEN_ON] = updated.keepScreenOn
            prefs[Keys.DAILY_GOAL_MINUTES] = updated.dailyGoalMinutes.coerceIn(15, 720)
            prefs[Keys.SOUND_ENABLED] = updated.soundEnabled
            prefs[Keys.VIBRATION_ENABLED] = updated.vibrationEnabled
            prefs[Keys.AMBIENT_SOUND] = updated.ambientSound.name
            prefs[Keys.AMBIENT_VOLUME] = updated.ambientVolume.coerceIn(0.05f, 1.0f)
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.ACCENT_PRESET] = updated.accentPreset.name
        }
    }

    suspend fun saveTimerSnapshot(snapshot: TimerSnapshot) {
        context.focusDataStore.edit { prefs ->
            prefs[Keys.SNAP_PRESENT] = true
            prefs[Keys.SNAP_PHASE] = snapshot.phase.name
            prefs[Keys.SNAP_STATUS] = snapshot.status.name
            prefs[Keys.SNAP_TARGET_END_MS] = snapshot.targetEndEpochMs
            prefs[Keys.SNAP_REMAINING_PAUSE_MS] = snapshot.remainingOnPauseMs
            prefs[Keys.SNAP_PHASE_START_MS] = snapshot.phaseStartEpochMs
            prefs[Keys.SNAP_FREE_SEG_START_MS] = snapshot.freeSegmentStartEpochMs
            prefs[Keys.SNAP_FREE_ACCUM_PAUSE_MS] = snapshot.freeAccumulatedOnPauseMs
            prefs[Keys.SNAP_COMPLETED_CYCLES] = snapshot.completedWorkCycles
            prefs[Keys.SNAP_IS_FREE_MODE] = snapshot.isFreeTimerMode
            if (snapshot.activeTaskId != null) {
                prefs[Keys.SNAP_ACTIVE_TASK_ID] = snapshot.activeTaskId
            } else {
                prefs.remove(Keys.SNAP_ACTIVE_TASK_ID)
            }
            if (snapshot.activeTaskTitle != null) {
                prefs[Keys.SNAP_ACTIVE_TASK_TITLE] = snapshot.activeTaskTitle
            } else {
                prefs.remove(Keys.SNAP_ACTIVE_TASK_TITLE)
            }
            if (snapshot.overrideTotalPhaseMs != null) {
                prefs[Keys.SNAP_OVERRIDE_TOTAL_MS] = snapshot.overrideTotalPhaseMs
            } else {
                prefs.remove(Keys.SNAP_OVERRIDE_TOTAL_MS)
            }
        }
    }

    suspend fun readTimerSnapshot(): TimerSnapshot? {
        val prefs = context.focusDataStore.data.first()
        if (prefs[Keys.SNAP_PRESENT] != true) return null
        val phase = prefs[Keys.SNAP_PHASE]?.let {
            runCatching { TimerPhase.valueOf(it) }.getOrNull()
        } ?: TimerPhase.WORK
        val status = prefs[Keys.SNAP_STATUS]?.let {
            runCatching { TimerStatus.valueOf(it) }.getOrNull()
        } ?: TimerStatus.IDLE

        return TimerSnapshot(
            phase = phase,
            status = status,
            targetEndEpochMs = prefs[Keys.SNAP_TARGET_END_MS] ?: 0L,
            remainingOnPauseMs = prefs[Keys.SNAP_REMAINING_PAUSE_MS] ?: (25 * 60_000L),
            phaseStartEpochMs = prefs[Keys.SNAP_PHASE_START_MS] ?: 0L,
            freeSegmentStartEpochMs = prefs[Keys.SNAP_FREE_SEG_START_MS] ?: 0L,
            freeAccumulatedOnPauseMs = prefs[Keys.SNAP_FREE_ACCUM_PAUSE_MS] ?: 0L,
            completedWorkCycles = prefs[Keys.SNAP_COMPLETED_CYCLES] ?: 0,
            isFreeTimerMode = prefs[Keys.SNAP_IS_FREE_MODE] ?: false,
            activeTaskId = prefs[Keys.SNAP_ACTIVE_TASK_ID],
            activeTaskTitle = prefs[Keys.SNAP_ACTIVE_TASK_TITLE],
            overrideTotalPhaseMs = prefs[Keys.SNAP_OVERRIDE_TOTAL_MS]
        )
    }
}
