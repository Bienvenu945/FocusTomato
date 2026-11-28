/**
 * Entités Room et convertisseurs de types pour la persistance 100 % locale :
 * tâches, sous-tâches, tags et sessions Pomodoro terminées.
 */
package com.example.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import androidx.room.TypeConverter
import com.example.core.TimerPhase

enum class TaskCategory {
    WORK,
    STUDY,
    LIFE,
    SPORT,
    LEISURE
}

enum class TaskPriority {
    LOW,
    MEDIUM,
    HIGH
}

enum class TaskRecurrence {
    NONE,
    DAILY,
    WEEKLY,
    MONTHLY
}

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val category: TaskCategory = TaskCategory.WORK,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val tagsCsv: String = "",
    val estimatedPomodoros: Int = 1,
    val completedPomodoros: Int = 0,
    val dueDateEpochDay: Long? = null,
    val isPinned: Boolean = false,
    val recurrence: TaskRecurrence = TaskRecurrence.NONE,
    val isCompleted: Boolean = false,
    val completedAtEpochMs: Long? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "subtasks",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("taskId")]
)
data class SubTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val taskId: Long,
    val title: String,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "tags",
    indices = [Index(value = ["name"], unique = true)]
)
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val usageCount: Int = 1
)

@Entity(
    tableName = "sessions",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("taskId"), Index("startEpochMs")]
)
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val durationSeconds: Long,
    val phase: TimerPhase,
    val taskId: Long? = null,
    val taskTitleSnapshot: String? = null,
    val tag: String? = null,
    val note: String? = null
)

data class TaskWithSubTasks(
    @Embedded val task: TaskEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "taskId"
    )
    val subTasks: List<SubTaskEntity>
)

class Converters {
    @TypeConverter
    fun fromTimerPhase(phase: TimerPhase): String = phase.name

    @TypeConverter
    fun toTimerPhase(value: String): TimerPhase =
        runCatching { TimerPhase.valueOf(value) }.getOrDefault(TimerPhase.WORK)

    @TypeConverter
    fun fromTaskCategory(category: TaskCategory): String = category.name

    @TypeConverter
    fun toTaskCategory(value: String): TaskCategory =
        runCatching { TaskCategory.valueOf(value) }.getOrDefault(TaskCategory.WORK)

    @TypeConverter
    fun fromTaskPriority(priority: TaskPriority): String = priority.name

    @TypeConverter
    fun toTaskPriority(value: String): TaskPriority =
        runCatching { TaskPriority.valueOf(value) }.getOrDefault(TaskPriority.MEDIUM)

    @TypeConverter
    fun fromTaskRecurrence(recurrence: TaskRecurrence): String = recurrence.name

    @TypeConverter
    fun toTaskRecurrence(value: String): TaskRecurrence =
        runCatching { TaskRecurrence.valueOf(value) }.getOrDefault(TaskRecurrence.NONE)
}
