/**
 * Coordinateur central unique du minuteur liant PomodoroEngine, Room, DataStore,
 * les alarmes exactes, SoundPool, le service avant-plan, le widget Glance et la tuile QS.
 */
package com.example.service

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import androidx.glance.appwidget.updateAll
import com.example.core.CompletedPhaseEvent
import com.example.core.PomodoroEngine
import com.example.core.PomodoroState
import com.example.core.TimerPhase
import com.example.core.TimerStatus
import com.example.data.prefs.UserSettings
import com.example.data.repository.SessionRepository
import com.example.data.repository.SettingsRepository
import com.example.tile.PomodoroTileService
import com.example.widget.PomodoroWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PostSessionPrompt(
    val sessionId: Long,
    val phase: TimerPhase,
    val durationSeconds: Long,
    val taskTitle: String?
)

class TimerCoordinator(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val sessionRepository: SessionRepository,
    private val notificationHelper: NotificationHelper,
    private val soundPlayer: SoundPlayer,
    private val ambientNoisePlayer: AmbientNoisePlayer,
    private val exactAlarmScheduler: ExactAlarmScheduler
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()

    private val engine = PomodoroEngine()
    private var restored = false
    private var latestSettings = UserSettings()

    private val _state = MutableStateFlow(engine.currentState(System.currentTimeMillis()))
    val state: StateFlow<PomodoroState> = _state.asStateFlow()

    private val _postSessionPrompt = MutableStateFlow<PostSessionPrompt?>(null)
    val postSessionPrompt: StateFlow<PostSessionPrompt?> = _postSessionPrompt.asStateFlow()

    init {
        scope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                latestSettings = settings
                mutex.withLock {
                    if (!restored) {
                        restoreInternal()
                    }
                    val updated = engine.updateConfig(
                        settings.toPomodoroConfig(),
                        System.currentTimeMillis()
                    )
                    _state.value = updated
                    syncAmbientAudio(updated)
                }
                syncExternalSurfaces()
            }
        }
    }

    suspend fun ensureRestored(): PomodoroState = mutex.withLock {
        if (!restored) {
            restoreInternal()
        }
        val now = System.currentTimeMillis()
        val event = engine.tick(now)
        if (event != null) {
            handlePhaseCompleted(event)
        }
        val current = engine.currentState(now)
        _state.value = current
        current
    }

    private suspend fun restoreInternal() {
        restored = true
        latestSettings = settingsRepository.getSettingsOnce()
        engine.updateConfig(latestSettings.toPomodoroConfig(), System.currentTimeMillis())
        val snapshot = settingsRepository.readTimerSnapshot()
        if (snapshot != null) {
            val now = System.currentTimeMillis()
            engine.restoreFromSnapshot(snapshot, now)
            val overdueEvent = engine.tick(now)
            if (overdueEvent != null) {
                handlePhaseCompleted(overdueEvent)
            }
        }
        _state.value = engine.currentState(System.currentTimeMillis())
    }

    suspend fun startOrResume(): PomodoroState = mutex.withLock {
        if (!restored) restoreInternal()
        notificationHelper.cancelAlertNotification()
        val now = System.currentTimeMillis()
        val updated = engine.start(now)
        _state.value = updated
        persistAndSchedule(updated)
        updated
    }

    suspend fun pause(): PomodoroState = mutex.withLock {
        if (!restored) restoreInternal()
        val now = System.currentTimeMillis()
        val updated = engine.pause(now)
        _state.value = updated
        persistAndSchedule(updated)
        updated
    }

    suspend fun togglePause(): PomodoroState = mutex.withLock {
        if (!restored) restoreInternal()
        val now = System.currentTimeMillis()
        val current = engine.currentState(now)
        val updated = if (current.status == TimerStatus.RUNNING) {
            engine.pause(now)
        } else {
            notificationHelper.cancelAlertNotification()
            engine.start(now)
        }
        _state.value = updated
        persistAndSchedule(updated)
        updated
    }

    suspend fun skip(): PomodoroState = mutex.withLock {
        if (!restored) restoreInternal()
        val now = System.currentTimeMillis()
        val updated = engine.skip(now)
        _state.value = updated
        persistAndSchedule(updated)
        updated
    }

    suspend fun reset(): PomodoroState = mutex.withLock {
        if (!restored) restoreInternal()
        val now = System.currentTimeMillis()
        val updated = engine.reset(now)
        _state.value = updated
        persistAndSchedule(updated)
        updated
    }

    suspend fun extendPhase(additionalMinutes: Int = 5): PomodoroState = mutex.withLock {
        if (!restored) restoreInternal()
        val now = System.currentTimeMillis()
        val updated = engine.extendCurrentPhase(additionalMinutes, now)
        _state.value = updated
        persistAndSchedule(updated)
        updated
    }

    suspend fun finishFreeTimer(): PomodoroState = mutex.withLock {
        if (!restored) restoreInternal()
        val now = System.currentTimeMillis()
        val event = engine.finishFreeTimer(now)
        if (event != null) {
            handlePhaseCompleted(event)
        }
        val updated = engine.currentState(now)
        _state.value = updated
        persistAndSchedule(updated)
        updated
    }

    suspend fun startQuickPreset(phase: TimerPhase, minutes: Int): PomodoroState = mutex.withLock {
        if (!restored) restoreInternal()
        notificationHelper.cancelAlertNotification()
        val now = System.currentTimeMillis()
        val updated = engine.startQuickPreset(phase, minutes, now)
        _state.value = updated
        persistAndSchedule(updated)
        updated
    }

    suspend fun setFreeTimerMode(enabled: Boolean): PomodoroState = mutex.withLock {
        if (!restored) restoreInternal()
        val now = System.currentTimeMillis()
        val updated = engine.setFreeTimerMode(enabled, now)
        _state.value = updated
        persistAndSchedule(updated)
        updated
    }

    suspend fun setActiveTask(taskId: Long?, taskTitle: String?) = mutex.withLock {
        if (!restored) restoreInternal()
        engine.setActiveTask(taskId, taskTitle)
        val updated = engine.currentState(System.currentTimeMillis())
        _state.value = updated
        settingsRepository.saveTimerSnapshot(engine.toSnapshot())
        syncExternalSurfaces()
    }

    suspend fun tickNow(): PomodoroState = mutex.withLock {
        if (!restored) restoreInternal()
        val now = System.currentTimeMillis()
        val event = engine.tick(now)
        if (event != null) {
            handlePhaseCompleted(event)
            val after = engine.currentState(now)
            _state.value = after
            persistAndSchedule(after)
            return@withLock after
        }
        val current = engine.currentState(now)
        _state.value = current
        current
    }

    fun dismissPostSessionPrompt() {
        _postSessionPrompt.value = null
    }

    suspend fun savePostSessionNoteAndTag(sessionId: Long, note: String?, tag: String?) {
        sessionRepository.updatePostSessionNoteAndTag(sessionId, note, tag)
        _postSessionPrompt.value = null
    }

    private suspend fun handlePhaseCompleted(event: CompletedPhaseEvent) {
        val taskTitle = engine.currentState(event.endEpochMs).activeTaskTitle
        val insertedId = sessionRepository.recordCompletedPhase(event)

        if (latestSettings.soundEnabled) {
            soundPlayer.playPhaseEnd(event.phase)
        }
        if (latestSettings.vibrationEnabled) {
            soundPlayer.vibratePhaseEnd()
        }
        notificationHelper.showPhaseFinishedNotification(event.phase, taskTitle)

        if (event.phase == TimerPhase.WORK || event.phase == TimerPhase.FREE_TIMER) {
            _postSessionPrompt.value = PostSessionPrompt(
                sessionId = insertedId,
                phase = event.phase,
                durationSeconds = event.durationSeconds,
                taskTitle = taskTitle
            )
        }
    }

    private suspend fun persistAndSchedule(state: PomodoroState) {
        settingsRepository.saveTimerSnapshot(engine.toSnapshot())
        syncAmbientAudio(state)
        if (state.status == TimerStatus.RUNNING && !state.isFreeTimerMode && state.targetEndEpochMs > 0L) {
            exactAlarmScheduler.schedulePhaseEnd(state.targetEndEpochMs)
        } else {
            exactAlarmScheduler.cancelPhaseEnd()
        }
        syncExternalSurfaces()
    }

    private fun syncAmbientAudio(state: PomodoroState) {
        val shouldPlay = state.status == TimerStatus.RUNNING &&
            (state.phase == TimerPhase.WORK || state.phase == TimerPhase.FREE_TIMER)
        ambientNoisePlayer.updatePlayback(
            shouldPlay = shouldPlay,
            type = latestSettings.ambientSound,
            volume = latestSettings.ambientVolume
        )
    }

    private fun syncExternalSurfaces() {
        scope.launch {
            runCatching { PomodoroWidget().updateAll(context) }
            runCatching {
                TileService.requestListeningState(
                    context,
                    ComponentName(context, PomodoroTileService::class.java)
                )
            }
        }
    }
}
