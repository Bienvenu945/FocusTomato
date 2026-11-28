/**
 * Base de données Room locale FocusTomatoDatabase.
 */
package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        TaskEntity::class,
        SubTaskEntity::class,
        TagEntity::class,
        SessionEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class FocusTomatoDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun sessionDao(): SessionDao
    abstract fun tagDao(): TagDao

    companion object {
        fun build(context: Context): FocusTomatoDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                FocusTomatoDatabase::class.java,
                "focustomato.db"
            ).build()
    }
}
