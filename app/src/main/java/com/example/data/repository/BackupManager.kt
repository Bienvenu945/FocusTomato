/**
 * Gestionnaire de sauvegarde et restauration complète 100 % hors-ligne au format JSON.
 * Permet de migrer tâches, sous-tâches, tags et historique des sessions sans cloud ni compte.
 */
package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.TimerPhase
import com.example.data.db.FocusTomatoDatabase
import com.example.data.db.SessionEntity
import com.example.data.db.SubTaskEntity
import com.example.data.db.TagEntity
import com.example.data.db.TaskCategory
import com.example.data.db.TaskEntity
import com.example.data.db.TaskPriority
import com.example.data.db.TaskRecurrence
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupSubTaskDto(
    val title: String,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0
)

@Serializable
data class BackupTaskDto(
    val id: Long,
    val title: String,
    val category: String = TaskCategory.WORK.name,
    val priority: String = TaskPriority.MEDIUM.name,
    val tagsCsv: String = "",
    val estimatedPomodoros: Int = 1,
    val completedPomodoros: Int = 0,
    val dueDateEpochDay: Long? = null,
    val isPinned: Boolean = false,
    val recurrence: String = TaskRecurrence.NONE.name,
    val isCompleted: Boolean = false,
    val completedAtEpochMs: Long? = null,
    val createdAtEpochMs: Long = 0L,
    val subTasks: List<BackupSubTaskDto> = emptyList()
)

@Serializable
data class BackupTagDto(
    val name: String,
    val usageCount: Int = 1
)

@Serializable
data class BackupSessionDto(
    val startEpochMs: Long,
    val endEpochMs: Long,
    val durationSeconds: Long,
    val phase: String,
    val taskId: Long? = null,
    val taskTitleSnapshot: String? = null,
    val tag: String? = null,
    val note: String? = null
)

@Serializable
data class FocusTomatoBackup(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val tasks: List<BackupTaskDto> = emptyList(),
    val tags: List<BackupTagDto> = emptyList(),
    val sessions: List<BackupSessionDto> = emptyList()
)

class BackupManager(
    private val database: FocusTomatoDatabase
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportJson(): String {
        val taskDao = database.taskDao()
        val sessionDao = database.sessionDao()
        val tagDao = database.tagDao()

        val tasksWithSubs = taskDao.getAllTasksWithSubTasksOnce()
        val tags = tagDao.getAllTagsOnce()
        val sessions = sessionDao.getAllSessionsOnce()

        val backup = FocusTomatoBackup(
            schemaVersion = 1,
            exportedAtEpochMs = System.currentTimeMillis(),
            tasks = tasksWithSubs.map { item ->
                val t = item.task
                BackupTaskDto(
                    id = t.id,
                    title = t.title,
                    category = t.category.name,
                    priority = t.priority.name,
                    tagsCsv = t.tagsCsv,
                    estimatedPomodoros = t.estimatedPomodoros,
                    completedPomodoros = t.completedPomodoros,
                    dueDateEpochDay = t.dueDateEpochDay,
                    isPinned = t.isPinned,
                    recurrence = t.recurrence.name,
                    isCompleted = t.isCompleted,
                    completedAtEpochMs = t.completedAtEpochMs,
                    createdAtEpochMs = t.createdAtEpochMs,
                    subTasks = item.subTasks.sortedBy { it.sortOrder }.map { sub ->
                        BackupSubTaskDto(
                            title = sub.title,
                            isCompleted = sub.isCompleted,
                            sortOrder = sub.sortOrder
                        )
                    }
                )
            },
            tags = tags.map { BackupTagDto(name = it.name, usageCount = it.usageCount) },
            sessions = sessions.map { s ->
                BackupSessionDto(
                    startEpochMs = s.startEpochMs,
                    endEpochMs = s.endEpochMs,
                    durationSeconds = s.durationSeconds,
                    phase = s.phase.name,
                    taskId = s.taskId,
                    taskTitleSnapshot = s.taskTitleSnapshot,
                    tag = s.tag,
                    note = s.note
                )
            }
        )
        return json.encodeToString(backup)
    }

    suspend fun importJson(rawJson: String): Int {
        val backup = json.decodeFromString<FocusTomatoBackup>(rawJson)
        val taskDao = database.taskDao()
        val sessionDao = database.sessionDao()
        val tagDao = database.tagDao()

        database.withTransaction {
            sessionDao.clearAllSessions()
            taskDao.clearAllSubTasks()
            taskDao.clearAllTasks()
            tagDao.clearAllTags()

            val oldToNewTaskId = mutableMapOf<Long, Long>()
            backup.tasks.forEach { dto ->
                val newId = taskDao.insertTask(
                    TaskEntity(
                        title = dto.title,
                        category = runCatching { TaskCategory.valueOf(dto.category) }.getOrDefault(TaskCategory.WORK),
                        priority = runCatching { TaskPriority.valueOf(dto.priority) }.getOrDefault(TaskPriority.MEDIUM),
                        tagsCsv = dto.tagsCsv,
                        estimatedPomodoros = dto.estimatedPomodoros.coerceIn(1, 20),
                        completedPomodoros = dto.completedPomodoros.coerceAtLeast(0),
                        dueDateEpochDay = dto.dueDateEpochDay,
                        isPinned = dto.isPinned,
                        recurrence = runCatching { TaskRecurrence.valueOf(dto.recurrence) }.getOrDefault(TaskRecurrence.NONE),
                        isCompleted = dto.isCompleted,
                        completedAtEpochMs = dto.completedAtEpochMs,
                        createdAtEpochMs = if (dto.createdAtEpochMs > 0L) dto.createdAtEpochMs else System.currentTimeMillis()
                    )
                )
                oldToNewTaskId[dto.id] = newId
                if (dto.subTasks.isNotEmpty()) {
                    taskDao.insertSubTasks(
                        dto.subTasks.mapIndexed { idx, sub ->
                            SubTaskEntity(
                                taskId = newId,
                                title = sub.title,
                                isCompleted = sub.isCompleted,
                                sortOrder = idx
                            )
                        }
                    )
                }
            }

            if (backup.tags.isNotEmpty()) {
                tagDao.insertTags(
                    backup.tags.distinctBy { it.name.trim().lowercase() }
                        .filter { it.name.isNotBlank() }
                        .map { TagEntity(name = it.name.trim().lowercase(), usageCount = it.usageCount.coerceAtLeast(1)) }
                )
            }

            if (backup.sessions.isNotEmpty()) {
                sessionDao.insertSessions(
                    backup.sessions.map { s ->
                        SessionEntity(
                            startEpochMs = s.startEpochMs,
                            endEpochMs = s.endEpochMs,
                            durationSeconds = s.durationSeconds.coerceAtLeast(1L),
                            phase = runCatching { TimerPhase.valueOf(s.phase) }.getOrDefault(TimerPhase.WORK),
                            taskId = s.taskId?.let { oldToNewTaskId[it] },
                            taskTitleSnapshot = s.taskTitleSnapshot,
                            tag = s.tag,
                            note = s.note
                        )
                    }
                )
            }
        }
        return backup.sessions.size + backup.tasks.size
    }
}
