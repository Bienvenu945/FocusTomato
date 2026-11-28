/**
 * ViewModels des écrans secondaires : TasksViewModel, StatsViewModel et SettingsViewModel.
 * Aucune logique métier dans les Composables : toute agrégation et persistance passe par ici.
 */
package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.StatsCalculator
import com.example.core.StatsPeriod
import com.example.core.StatsSummary
import com.example.data.db.SubTaskEntity
import com.example.data.db.TagEntity
import com.example.data.db.TaskCategory
import com.example.data.db.TaskEntity
import com.example.data.db.TaskPriority
import com.example.data.db.TaskRecurrence
import com.example.data.db.TaskWithSubTasks
import com.example.data.prefs.AccentPreset
import com.example.data.prefs.AmbientSoundType
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.UserSettings
import com.example.data.repository.BackupManager
import com.example.data.repository.PinToggleResult
import com.example.data.repository.SessionRepository
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TaskRepository
import com.example.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

data class GroupedTasksUiState(
    val pinned: List<TaskWithSubTasks> = emptyList(),
    val overdue: List<TaskWithSubTasks> = emptyList(),
    val today: List<TaskWithSubTasks> = emptyList(),
    val upcoming: List<TaskWithSubTasks> = emptyList(),
    val noDate: List<TaskWithSubTasks> = emptyList(),
    val completed: List<TaskWithSubTasks> = emptyList(),
    val hasAnyTasksInDb: Boolean = false
) {
    val isCompletelyEmpty: Boolean
        get() = pinned.isEmpty() && overdue.isEmpty() && today.isEmpty() &&
            upcoming.isEmpty() && noDate.isEmpty() && completed.isEmpty()
}

class TasksViewModel(
    private val taskRepository: TaskRepository,
    sessionRepository: SessionRepository
) : ViewModel() {

    private val _pinLimitAlert = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val pinLimitAlert: SharedFlow<Unit> = _pinLimitAlert.asSharedFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<TaskCategory?>(null)
    val selectedCategory: StateFlow<TaskCategory?> = _selectedCategory.asStateFlow()

    val availableTags: StateFlow<List<TagEntity>> = sessionRepository.allTags
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val groupedTasks: StateFlow<GroupedTasksUiState> = combine(
        taskRepository.tasksWithSubTasks,
        _searchQuery,
        _selectedCategory
    ) { all, query, category ->
        val q = query.trim().lowercase().removePrefix("#")
        val filtered = all.filter { item ->
            val matchCat = category == null || item.task.category == category
            val matchQuery = q.isEmpty() ||
                item.task.title.lowercase().contains(q) ||
                item.task.tagsCsv.lowercase().contains(q) ||
                item.subTasks.any { it.title.lowercase().contains(q) }
            matchCat && matchQuery
        }

        val todayEpoch = LocalDate.now().toEpochDay()
        val active = filtered.filter { !it.task.isCompleted }
        val completed = filtered.filter { it.task.isCompleted }
        val pinned = active.filter { it.task.isPinned }
        val unpinned = active.filter { !it.task.isPinned }

        val overdue = unpinned.filter { it.task.dueDateEpochDay != null && it.task.dueDateEpochDay < todayEpoch }
        val todayList = unpinned.filter { it.task.dueDateEpochDay == todayEpoch }
        val upcoming = unpinned.filter { it.task.dueDateEpochDay != null && it.task.dueDateEpochDay > todayEpoch }
        val noDate = unpinned.filter { it.task.dueDateEpochDay == null }

        GroupedTasksUiState(
            pinned = pinned,
            overdue = overdue,
            today = todayList,
            upcoming = upcoming,
            noDate = noDate,
            completed = completed,
            hasAnyTasksInDb = all.isNotEmpty()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GroupedTasksUiState())

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: TaskCategory?) {
        _selectedCategory.value = category
    }

    fun saveTask(
        existingId: Long,
        title: String,
        category: TaskCategory,
        priority: TaskPriority,
        tagsCsv: String,
        estimatedPomodoros: Int,
        dueDateEpochDay: Long?,
        recurrence: TaskRecurrence,
        subTaskTitles: List<String>
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            taskRepository.saveTask(
                existingId = existingId,
                title = title,
                category = category,
                priority = priority,
                tagsCsv = tagsCsv,
                estimatedPomodoros = estimatedPomodoros,
                dueDateEpochDay = dueDateEpochDay,
                recurrence = recurrence,
                subTaskTitles = subTaskTitles
            )
        }
    }

    fun togglePin(task: TaskEntity) {
        viewModelScope.launch {
            if (taskRepository.togglePin(task) == PinToggleResult.LimitReached) {
                _pinLimitAlert.tryEmit(Unit)
            }
        }
    }

    fun toggleTaskCompleted(item: TaskWithSubTasks) {
        viewModelScope.launch {
            taskRepository.toggleTaskCompleted(item)
        }
    }

    fun toggleSubTask(subTask: SubTaskEntity) {
        viewModelScope.launch {
            taskRepository.toggleSubTaskCompleted(subTask)
        }
    }

    fun deleteTask(task: TaskEntity) {
        viewModelScope.launch {
            taskRepository.deleteTask(task)
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TasksViewModel(container.taskRepository, container.sessionRepository) as T
        }
    }
}

class StatsViewModel(
    private val appContext: Context,
    private val sessionRepository: SessionRepository,
    settingsRepository: SettingsRepository,
    private val backupManager: BackupManager
) : ViewModel() {

    private val _period = MutableStateFlow(StatsPeriod.TODAY)
    val period: StateFlow<StatsPeriod> = _period.asStateFlow()

    private val _displayedMonth = MutableStateFlow(YearMonth.now())
    val displayedMonth: StateFlow<YearMonth> = _displayedMonth.asStateFlow()

    private val _selectedDate = MutableStateFlow<LocalDate?>(LocalDate.now())
    val selectedDate: StateFlow<LocalDate?> = _selectedDate.asStateFlow()

    private val _exportResult = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    val exportResult: SharedFlow<Boolean> = _exportResult.asSharedFlow()

    private val _importResult = MutableSharedFlow<Int?>(extraBufferCapacity = 1)
    val importResult: SharedFlow<Int?> = _importResult.asSharedFlow()

    val dailyGoalMinutes: StateFlow<Int> = settingsRepository.settingsFlow
        .map { it.dailyGoalMinutes }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 120)

    val summary: StateFlow<StatsSummary> = combine(
        sessionRepository.allSessions,
        _period,
        _displayedMonth
    ) { sessions, period, month ->
        StatsCalculator.calculate(
            sessions = sessions,
            period = period,
            displayedMonth = month
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        StatsCalculator.calculate(emptyList(), StatsPeriod.TODAY, YearMonth.now())
    )

    fun selectPeriod(period: StatsPeriod) {
        _period.value = period
    }

    fun previousMonth() {
        _displayedMonth.value = _displayedMonth.value.minusMonths(1)
        _selectedDate.value = null
    }

    fun nextMonth() {
        _displayedMonth.value = _displayedMonth.value.plusMonths(1)
        _selectedDate.value = null
    }

    fun selectCalendarDate(date: LocalDate) {
        _selectedDate.value = date
    }

    fun exportToUri(uri: Uri, asMarkdown: Boolean) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val sessions = sessionRepository.getAllSessionsOnce()
                    val content = if (asMarkdown) {
                        StatsCalculator.exportToMarkdown(sessions)
                    } else {
                        StatsCalculator.exportToCsv(sessions)
                    }
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    } ?: error("Flux de sortie indisponible")
                }.isSuccess
            }
            _exportResult.tryEmit(ok)
        }
    }

    fun exportBackupJson(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val json = backupManager.exportJson()
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Flux de sortie indisponible")
                }.isSuccess
            }
            _exportResult.tryEmit(ok)
        }
    }

    fun importBackupJson(uri: Uri) {
        viewModelScope.launch {
            val countOrNull = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = appContext.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Flux d'entrée indisponible")
                    backupManager.importJson(raw)
                }.getOrNull()
            }
            _importResult.tryEmit(countOrNull)
        }
    }

    class Factory(
        private val appContext: Context,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StatsViewModel(
                appContext = appContext,
                sessionRepository = container.sessionRepository,
                settingsRepository = container.settingsRepository,
                backupManager = container.backupManager
            ) as T
        }
    }
}

class SettingsViewModel(
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val settings: StateFlow<UserSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    fun setWorkMinutes(minutes: Int) {
        viewModelScope.launch { settingsRepository.setWorkMinutes(minutes) }
    }

    fun setShortBreakMinutes(minutes: Int) {
        viewModelScope.launch { settingsRepository.setShortBreakMinutes(minutes) }
    }

    fun setLongBreakMinutes(minutes: Int) {
        viewModelScope.launch { settingsRepository.setLongBreakMinutes(minutes) }
    }

    fun setCyclesBeforeLongBreak(cycles: Int) {
        viewModelScope.launch { settingsRepository.setCyclesBeforeLongBreak(cycles) }
    }

    fun setLongBreakEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setLongBreakEnabled(enabled) }
    }

    fun setAutoStartBreak(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoStartBreak(enabled) }
    }

    fun setAutoStartWork(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoStartWork(enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setKeepScreenOn(enabled) }
    }

    fun setDailyGoalMinutes(minutes: Int) {
        viewModelScope.launch { settingsRepository.setDailyGoalMinutes(minutes) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSoundEnabled(enabled) }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setVibrationEnabled(enabled) }
    }

    fun setAmbientSound(type: AmbientSoundType) {
        viewModelScope.launch { settingsRepository.setAmbientSound(type) }
    }

    fun setAmbientVolume(volume: Float) {
        viewModelScope.launch { settingsRepository.setAmbientVolume(volume) }
    }

    fun applyPreset(workMinutes: Int, shortBreakMinutes: Int, longBreakMinutes: Int, cycles: Int) {
        viewModelScope.launch {
            settingsRepository.applyPreset(workMinutes, shortBreakMinutes, longBreakMinutes, cycles)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setAccentPreset(preset: AccentPreset) {
        viewModelScope.launch { settingsRepository.setAccentPreset(preset) }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(container.settingsRepository) as T
        }
    }
}
