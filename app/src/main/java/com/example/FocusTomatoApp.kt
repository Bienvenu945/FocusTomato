/**
 * Classe Application principale initialisant AppContainer, les canaux de notification
 * et les raccourcis système au démarrage.
 */
package com.example

import android.app.Application
import com.example.di.AppContainer
import com.example.shortcuts.ShortcutsManager

class FocusTomatoApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationHelper.ensureChannels()
        ShortcutsManager.registerDynamicShortcuts(this)
    }
}
