/**
 * Objets d'accès aux données (DAO) Room avec flux réactifs Flow et opérations suspend.
 */
package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Transaction
    @Query("SELECT * FROM tasks ORDER BY isCompleted ASC, isPinned DESC, priority DESC, dueDateEpochDay ASC, createdAtEpochMs DESC")
    fun observeTasksWithSubTasks(): Flow<List<TaskWithSubTasks>>

    @Transaction
    @Query("SELECT * FROM tasks ORDER BY id ASC")
    suspend fun getAllTasksWithSubTasksOnce(): List<TaskWithSubTasks>

    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTaskById(taskId: Long): TaskEntity?

    @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY sortOrder ASC, id ASC")
    suspend fun getSubTasksForTask(taskId: Long): List<SubTaskEntity>

    @Query("SELECT COUNT(*) FROM tasks WHERE isPinned = 1 AND isCompleted = 0")
    suspend fun countPinnedActiveTasks(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskEntity): Long

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Delete
    suspend fun deleteTask(task: TaskEntity)

    @Query("UPDATE tasks SET completedPomodoros = completedPomodoros + 1 WHERE id = :taskId")
    suspend fun incrementCompletedPomodoros(taskId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubTasks(subTasks: List<SubTaskEntity>)

    @Update
    suspend fun updateSubTask(subTask: SubTaskEntity)

    @Query("DELETE FROM subtasks WHERE taskId = :taskId")
    suspend fun deleteSubTasksForTask(taskId: Long)

    @Query("DELETE FROM subtasks")
    suspend fun clearAllSubTasks()

    @Query("DELETE FROM tasks")
    suspend fun clearAllTasks()

    @Transaction
    suspend fun replaceTaskWithSubTasks(task: TaskEntity, subTaskTitles: List<String>): Long {
        val id = if (task.id == 0L) {
            insertTask(task)
        } else {
            updateTask(task)
            task.id
        }
        deleteSubTasksForTask(id)
        val entities = subTaskTitles
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapIndexed { index, title ->
                SubTaskEntity(taskId = id, title = title, isCompleted = false, sortOrder = index)
            }
        if (entities.isNotEmpty()) {
            insertSubTasks(entities)
        }
        return id
    }
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY startEpochMs DESC")
    fun observeAllSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions ORDER BY startEpochMs DESC")
    suspend fun getAllSessionsOnce(): List<SessionEntity>

    @Query("SELECT * FROM sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: Long): SessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessions(sessions: List<SessionEntity>)

    @Query("DELETE FROM sessions")
    suspend fun clearAllSessions()

    @Query("UPDATE sessions SET note = :note, tag = :tag WHERE id = :sessionId")
    suspend fun updatePostSessionMetadata(sessionId: Long, note: String?, tag: String?)
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY usageCount DESC, name ASC")
    fun observeAllTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags ORDER BY usageCount DESC, name ASC")
    suspend fun getAllTagsOnce(): List<TagEntity>

    @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): TagEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTags(tags: List<TagEntity>)

    @Query("DELETE FROM tags")
    suspend fun clearAllTags()

    @Query("UPDATE tags SET usageCount = usageCount + 1 WHERE name = :name")
    suspend fun incrementUsage(name: String)

    @Transaction
    suspend fun upsertTagName(rawName: String) {
        val clean = rawName.trim().lowercase()
        if (clean.isEmpty()) return
        val existing = findByName(clean)
        if (existing == null) {
            insertTag(TagEntity(name = clean, usageCount = 1))
        } else {
            incrementUsage(clean)
        }
    }
}
