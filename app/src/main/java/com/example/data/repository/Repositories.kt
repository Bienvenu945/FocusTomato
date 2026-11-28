/**
 * Repositories de la couche données : SettingsRepository, SessionRepository et TaskRepository.
 */
package com.example.data.repository

import com.example.core.CompletedPhaseEvent
import com.example.core.SessionRecord
import com.example.core.TimerPhase
import com.example.core.TimerSnapshot
import com.example.data.db.SessionDao
import com.example.data.db.SessionEntity
import com.example.data.db.SubTaskEntity
import com.example.data.db.TagDao
import com.example.data.db.TagEntity
import com.example.data.db.TaskCategory
import com.example.data.db.TaskDao
import com.example.data.db.TaskEntity
import com.example.data.db.TaskPriority
import com.example.data.db.TaskRecurrence
import com.example.data.db.TaskWithSubTasks
import com.example.data.prefs.AccentPreset
import com.example.data.prefs.AmbientSoundType
import com.example.data.prefs.SettingsDataStore
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class SettingsRepository(private val dataStore: SettingsDataStore) {
    val settingsFlow: Flow<UserSettings> = dataStore.settingsFlow

    suspend fun getSettingsOnce(): UserSettings = dataStore.getSettingsOnce()

    suspend fun setWorkMinutes(minutes: Int) =
        dataStore.updateSettings { it.copy(workMinutes = minutes) }

    suspend fun setShortBreakMinutes(minutes: Int) =
        dataStore.updateSettings { it.copy(shortBreakMinutes = minutes) }

    suspend fun setLongBreakMinutes(minutes: Int) =
        dataStore.updateSettings { it.copy(longBreakMinutes = minutes) }

    suspend fun setCyclesBeforeLongBreak(cycles: Int) =
        dataStore.updateSettings { it.copy(cyclesBeforeLongBreak = cycles) }

    suspend fun setLongBreakEnabled(enabled: Boolean) =
        dataStore.updateSettings { it.copy(longBreakEnabled = enabled) }

    suspend fun setAutoStartBreak(enabled: Boolean) =
        dataStore.updateSettings { it.copy(autoStartBreak = enabled) }

    suspend fun setAutoStartWork(enabled: Boolean) =
        dataStore.updateSettings { it.copy(autoStartWork = enabled) }

    suspend fun setKeepScreenOn(enabled: Boolean) =
        dataStore.updateSettings { it.copy(keepScreenOn = enabled) }

    suspend fun setDailyGoalMinutes(minutes: Int) =
        dataStore.updateSettings { it.copy(dailyGoalMinutes = minutes) }

    suspend fun setSoundEnabled(enabled: Boolean) =
        dataStore.updateSettings { it.copy(soundEnabled = enabled) }

    suspend fun setVibrationEnabled(enabled: Boolean) =
        dataStore.updateSettings { it.copy(vibrationEnabled = enabled) }

    suspend fun setAmbientSound(type: AmbientSoundType) =
        dataStore.updateSettings { it.copy(ambientSound = type) }

    suspend fun setAmbientVolume(volume: Float) =
        dataStore.updateSettings { it.copy(ambientVolume = volume) }

    suspend fun applyPreset(workMinutes: Int, shortBreakMinutes: Int, longBreakMinutes: Int, cycles: Int) =
        dataStore.updateSettings {
            it.copy(
                workMinutes = workMinutes,
                shortBreakMinutes = shortBreakMinutes,
                longBreakMinutes = longBreakMinutes,
                cyclesBeforeLongBreak = cycles
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) =
        dataStore.updateSettings { it.copy(themeMode = mode) }

    suspend fun setAccentPreset(preset: AccentPreset) =
        dataStore.updateSettings { it.copy(accentPreset = preset) }

    suspend fun saveTimerSnapshot(snapshot: TimerSnapshot) =
        dataStore.saveTimerSnapshot(snapshot)

    suspend fun readTimerSnapshot(): TimerSnapshot? =
        dataStore.readTimerSnapshot()
}

class SessionRepository(
    private val sessionDao: SessionDao,
    private val taskDao: TaskDao,
    private val tagDao: TagDao
) {
    val allSessions: Flow<List<SessionRecord>> = sessionDao.observeAllSessions().map { list ->
        list.map { it.toRecord() }
    }

    val allTags: Flow<List<TagEntity>> = tagDao.observeAllTags()

    suspend fun getAllSessionsOnce(): List<SessionRecord> =
        sessionDao.getAllSessionsOnce().map { it.toRecord() }

    /** Enregistre une session terminée et incrémente la tâche liée si phase de travail. */
    suspend fun recordCompletedPhase(event: CompletedPhaseEvent): Long {
        val task = event.taskId?.let { taskDao.getTaskById(it) }
        val entity = SessionEntity(
            startEpochMs = event.startEpochMs,
            endEpochMs = event.endEpochMs,
            durationSeconds = event.durationSeconds,
            phase = event.phase,
            taskId = event.taskId,
            taskTitleSnapshot = task?.title,
            tag = null,
            note = null
        )
        val insertedId = sessionDao.insertSession(entity)
        if ((event.phase == TimerPhase.WORK || event.phase == TimerPhase.FREE_TIMER) && event.taskId != null) {
            taskDao.incrementCompletedPomodoros(event.taskId)
        }
        return insertedId
    }

    suspend fun updatePostSessionNoteAndTag(sessionId: Long, note: String?, tag: String?) {
        val sanitizedNote = note?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
        val sanitizedTag = tag?.trim()?.lowercase()?.take(40)?.takeIf { it.isNotEmpty() }
        sessionDao.updatePostSessionMetadata(sessionId, sanitizedNote, sanitizedTag)
        if (sanitizedTag != null) {
            tagDao.upsertTagName(sanitizedTag)
        }
    }

    private fun SessionEntity.toRecord(): SessionRecord = SessionRecord(
        id = id,
        startEpochMs = startEpochMs,
        endEpochMs = endEpochMs,
        durationSeconds = durationSeconds,
        phase = phase,
        taskId = taskId,
        taskTitle = taskTitleSnapshot,
        tag = tag,
        note = note
    )
}

sealed interface PinToggleResult {
    data object Updated : PinToggleResult
    data object LimitReached : PinToggleResult
}

class TaskRepository(
    private val taskDao: TaskDao,
    private val tagDao: TagDao
) {
    val tasksWithSubTasks: Flow<List<TaskWithSubTasks>> = taskDao.observeTasksWithSubTasks()

    suspend fun saveTask(
        existingId: Long = 0L,
        title: String,
        category: TaskCategory,
        priority: TaskPriority,
        tagsCsv: String,
        estimatedPomodoros: Int,
        dueDateEpochDay: Long?,
        recurrence: TaskRecurrence,
        subTaskTitles: List<String>
    ): Long {
        val cleanTitle = title.trim()
        val existing = if (existingId != 0L) taskDao.getTaskById(existingId) else null
        val normalizedTags = tagsCsv.split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
        normalizedTags.forEach { tagDao.upsertTagName(it) }

        val task = if (existing != null) {
            existing.copy(
                title = cleanTitle,
                category = category,
                priority = priority,
                tagsCsv = normalizedTags.joinToString(", "),
                estimatedPomodoros = estimatedPomodoros.coerceIn(1, 20),
                dueDateEpochDay = dueDateEpochDay,
                recurrence = recurrence
            )
        } else {
            TaskEntity(
                title = cleanTitle,
                category = category,
                priority = priority,
                tagsCsv = normalizedTags.joinToString(", "),
                estimatedPomodoros = estimatedPomodoros.coerceIn(1, 20),
                dueDateEpochDay = dueDateEpochDay,
                recurrence = recurrence
            )
        }

        // Préserve l'état coché des sous-tâches existantes portant le même titre lors d'une édition
        val oldSubTasks = if (existingId != 0L) taskDao.getSubTasksForTask(existingId) else emptyList()
        val id = if (task.id == 0L) {
            taskDao.insertTask(task)
        } else {
            taskDao.updateTask(task)
            task.id
        }
        taskDao.deleteSubTasksForTask(id)
        val mergedSubs = subTaskTitles
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapIndexed { idx, subTitle ->
                val wasCompleted = oldSubTasks.firstOrNull { it.title == subTitle }?.isCompleted ?: false
                SubTaskEntity(taskId = id, title = subTitle, isCompleted = wasCompleted, sortOrder = idx)
            }
        if (mergedSubs.isNotEmpty()) {
            taskDao.insertSubTasks(mergedSubs)
        }
        return id
    }

    /** Épingle ou désépingle une tâche en appliquant la limite stricte de 3 tâches actives épinglées. */
    suspend fun togglePin(task: TaskEntity): PinToggleResult {
        if (!task.isPinned) {
            val activePinned = taskDao.countPinnedActiveTasks()
            if (activePinned >= MAX_PINNED_TASKS) {
                return PinToggleResult.LimitReached
            }
        }
        taskDao.updateTask(task.copy(isPinned = !task.isPinned))
        return PinToggleResult.Updated
    }

    /**
     * Marque une tâche comme terminée ou la réouvre.
     * Si la tâche est récurrente et passe à terminée, génère automatiquement la prochaine occurrence.
     */
    suspend fun toggleTaskCompleted(taskWithSubs: TaskWithSubTasks) {
        val task = taskWithSubs.task
        val nowCompleted = !task.isCompleted
        taskDao.updateTask(
            task.copy(
                isCompleted = nowCompleted,
                isPinned = if (nowCompleted) false else task.isPinned,
                completedAtEpochMs = if (nowCompleted) System.currentTimeMillis() else null
            )
        )

        if (nowCompleted && task.recurrence != TaskRecurrence.NONE) {
            val baseDate = task.dueDateEpochDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now()
            val nextDate = when (task.recurrence) {
                TaskRecurrence.DAILY -> baseDate.plusDays(1)
                TaskRecurrence.WEEKLY -> baseDate.plusWeeks(1)
                TaskRecurrence.MONTHLY -> baseDate.plusMonths(1)
                TaskRecurrence.NONE -> baseDate
            }
            val nextTaskId = taskDao.insertTask(
                TaskEntity(
                    title = task.title,
                    category = task.category,
                    priority = task.priority,
                    tagsCsv = task.tagsCsv,
                    estimatedPomodoros = task.estimatedPomodoros,
                    completedPomodoros = 0,
                    dueDateEpochDay = nextDate.toEpochDay(),
                    isPinned = false,
                    recurrence = task.recurrence,
                    isCompleted = false
                )
            )
            val clonedSubs = taskWithSubs.subTasks.mapIndexed { idx, sub ->
                SubTaskEntity(
                    taskId = nextTaskId,
                    title = sub.title,
                    isCompleted = false,
                    sortOrder = idx
                )
            }
            if (clonedSubs.isNotEmpty()) {
                taskDao.insertSubTasks(clonedSubs)
            }
        }
    }

    suspend fun toggleSubTaskCompleted(subTask: SubTaskEntity) {
        taskDao.updateSubTask(subTask.copy(isCompleted = !subTask.isCompleted))
    }

    suspend fun deleteTask(task: TaskEntity) {
        taskDao.deleteTask(task)
    }

    companion object {
        const val MAX_PINNED_TASKS = 3
    }
}
