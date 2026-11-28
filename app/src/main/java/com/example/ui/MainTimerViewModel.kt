/**
 * ViewModel principal unique pilotant le minuteur Pomodoro, le chronomètre libre,
 * le mode focus immersif, la sélection rapide de tâche et la note post-session.
 */
package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.PomodoroState
import com.example.core.StatsCalculator
import com.example.core.TimerPhase
import com.example.core.TimerStatus
import com.example.data.db.TagEntity
import com.example.data.db.TaskEntity
import com.example.data.db.TaskWithSubTasks
import com.example.data.prefs.AmbientSoundType
import com.example.data.prefs.UserSettings
import com.example.data.repository.SessionRepository
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TaskRepository
import com.example.di.AppContainer
import com.example.service.PomodoroService
import com.example.service.PostSessionPrompt
import com.example.service.TimerCoordinator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class MainTimerViewModel(
    private val appContext: Context,
    private val coordinator: TimerCoordinator,
    private val settingsRepository: SettingsRepository,
    taskRepository: TaskRepository,
    sessionRepository: SessionRepository
) : ViewModel() {

    val timerState: StateFlow<PomodoroState> = coordinator.state

    val settings: StateFlow<UserSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val postSessionPrompt: StateFlow<PostSessionPrompt?> = coordinator.postSessionPrompt

    val activeTasks: StateFlow<List<TaskWithSubTasks>> = taskRepository.tasksWithSubTasks
        .map { list -> list.filter { !it.task.isCompleted } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val suggestedTags: StateFlow<List<TagEntity>> = sessionRepository.allTags
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val todayFocusMinutes: StateFlow<Int> = sessionRepository.allSessions
        .map { sessions ->
            val today = LocalDate.now()
            val zone = ZoneId.systemDefault()
            val secs = sessions
                .filter { StatsCalculator.isFocusPhase(it.phase) }
                .filter { Instant.ofEpochMilli(it.startEpochMs).atZone(zone).toLocalDate() == today }
                .sumOf { it.durationSeconds }
            (secs / 60L).toInt()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _isImmersiveMode = MutableStateFlow(false)
    val isImmersiveMode: StateFlow<Boolean> = _isImmersiveMode.asStateFlow()

    init {
        viewModelScope.launch {
            val restored = coordinator.ensureRestored()
            if (restored.status != TimerStatus.IDLE) {
                PomodoroService.dispatchAction(appContext, PomodoroService.ACTION_RESTORE)
            }
        }
        // Boucle de rafraîchissement UI tant que le minuteur tourne (aucune dérive : lit le timestamp)
        viewModelScope.launch {
            while (isActive) {
                if (timerState.value.status == TimerStatus.RUNNING) {
                    coordinator.tickNow()
                }
                delay(250L)
            }
        }
    }

    fun toggleStartPause() {
        val action = if (timerState.value.status == TimerStatus.RUNNING) {
            PomodoroService.ACTION_PAUSE
        } else {
            PomodoroService.ACTION_START
        }
        PomodoroService.dispatchAction(appContext, action)
    }

    fun skipPhase() {
        PomodoroService.dispatchAction(appContext, PomodoroService.ACTION_SKIP)
    }

    fun resetPhase() {
        PomodoroService.dispatchAction(appContext, PomodoroService.ACTION_RESET)
    }

    fun extendFiveMinutes() {
        PomodoroService.dispatchAction(appContext, PomodoroService.ACTION_EXTEND_5)
    }

    fun finishFreeTimer() {
        PomodoroService.dispatchAction(appContext, PomodoroService.ACTION_FINISH_FREE)
    }

    fun setFreeTimerMode(enabled: Boolean) {
        viewModelScope.launch {
            val updated = coordinator.setFreeTimerMode(enabled)
            if (updated.status == TimerStatus.IDLE) {
                PomodoroService.dispatchAction(appContext, PomodoroService.ACTION_RESET)
            }
        }
    }

    fun selectTask(task: TaskEntity?) {
        viewModelScope.launch {
            coordinator.setActiveTask(task?.id, task?.title)
        }
    }

    fun startFocusOnTask(task: TaskEntity) {
        viewModelScope.launch {
            coordinator.setActiveTask(task.id, task.title)
            coordinator.setFreeTimerMode(false)
            PomodoroService.dispatchAction(appContext, PomodoroService.ACTION_START)
        }
    }

    fun startQuickPreset(phase: TimerPhase, minutes: Int) {
        viewModelScope.launch {
            coordinator.startQuickPreset(phase, minutes)
            PomodoroService.dispatchAction(appContext, PomodoroService.ACTION_RESTORE)
        }
    }

    fun applyFocusPreset(work: Int, shortBreak: Int, longBreak: Int, cycles: Int) {
        viewModelScope.launch {
            settingsRepository.applyPreset(work, shortBreak, longBreak, cycles)
        }
    }

    fun setAmbientSound(type: AmbientSoundType) {
        viewModelScope.launch {
            settingsRepository.setAmbientSound(type)
        }
    }

    fun setAmbientVolume(volume: Float) {
        viewModelScope.launch {
            settingsRepository.setAmbientVolume(volume)
        }
    }

    fun toggleImmersiveMode() {
        _isImmersiveMode.value = !_isImmersiveMode.value
    }

    fun exitImmersiveMode() {
        _isImmersiveMode.value = false
    }

    fun savePostSession(sessionId: Long, note: String, tag: String) {
        viewModelScope.launch {
            coordinator.savePostSessionNoteAndTag(sessionId, note, tag)
        }
    }

    fun dismissPostSession() {
        coordinator.dismissPostSessionPrompt()
    }

    class Factory(
        private val appContext: Context,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainTimerViewModel(
                appContext = appContext,
                coordinator = container.timerCoordinator,
                settingsRepository = container.settingsRepository,
                taskRepository = container.taskRepository,
                sessionRepository = container.sessionRepository
            ) as T
        }
    }
}
