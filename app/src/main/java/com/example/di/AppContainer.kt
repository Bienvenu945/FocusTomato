/**
 * Conteneur d'injection de dépendances typé fournissant les singletons locaux :
 * base Room, DataStore, repositories, SoundPlayer, NotificationHelper et TimerCoordinator.
 */
package com.example.di

import android.content.Context
import com.example.data.db.FocusTomatoDatabase
import com.example.data.prefs.SettingsDataStore
import com.example.data.repository.BackupManager
import com.example.data.repository.SessionRepository
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TaskRepository
import com.example.service.AmbientNoisePlayer
import com.example.service.ExactAlarmScheduler
import com.example.service.NotificationHelper
import com.example.service.SoundPlayer
import com.example.service.TimerCoordinator

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: FocusTomatoDatabase by lazy {
        FocusTomatoDatabase.build(appContext)
    }

    private val settingsDataStore: SettingsDataStore by lazy {
        SettingsDataStore(appContext)
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(settingsDataStore)
    }

    val taskRepository: TaskRepository by lazy {
        TaskRepository(database.taskDao(), database.tagDao())
    }

    val sessionRepository: SessionRepository by lazy {
        SessionRepository(database.sessionDao(), database.taskDao(), database.tagDao())
    }

    val backupManager: BackupManager by lazy {
        BackupManager(database)
    }

    val notificationHelper: NotificationHelper by lazy {
        NotificationHelper(appContext)
    }

    val soundPlayer: SoundPlayer by lazy {
        SoundPlayer(appContext)
    }

    val ambientNoisePlayer: AmbientNoisePlayer by lazy {
        AmbientNoisePlayer()
    }

    private val exactAlarmScheduler: ExactAlarmScheduler by lazy {
        ExactAlarmScheduler(appContext)
    }

    val timerCoordinator: TimerCoordinator by lazy {
        TimerCoordinator(
            context = appContext,
            settingsRepository = settingsRepository,
            sessionRepository = sessionRepository,
            notificationHelper = notificationHelper,
            soundPlayer = soundPlayer,
            ambientNoisePlayer = ambientNoisePlayer,
            exactAlarmScheduler = exactAlarmScheduler
        )
    }
}
