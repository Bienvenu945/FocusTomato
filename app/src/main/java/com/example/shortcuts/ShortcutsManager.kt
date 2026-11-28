/**
 * Gestionnaire des App Shortcuts (appui long sur l'icône du lanceur) :
 * "Démarrer 25 min", "Pause 5 min" et "Ouvrir les stats".
 */
package com.example.shortcuts

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R

object ShortcutsManager {

    const val ACTION_SHORTCUT_START_25 = "com.example.action.SHORTCUT_START_25"
    const val ACTION_SHORTCUT_BREAK_5 = "com.example.action.SHORTCUT_BREAK_5"
    const val ACTION_SHORTCUT_OPEN_STATS = "com.example.action.SHORTCUT_OPEN_STATS"

    fun registerDynamicShortcuts(context: Context) {
        val icon = IconCompat.createWithResource(context, R.drawable.ic_tile_timer)

        val start25 = ShortcutInfoCompat.Builder(context, "dynamic_start_25")
            .setShortLabel(context.getString(R.string.shortcut_start_25_short))
            .setLongLabel(context.getString(R.string.shortcut_start_25_long))
            .setIcon(icon)
            .setIntent(
                Intent(context, MainActivity::class.java).apply {
                    action = ACTION_SHORTCUT_START_25
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            )
            .build()

        val break5 = ShortcutInfoCompat.Builder(context, "dynamic_break_5")
            .setShortLabel(context.getString(R.string.shortcut_break_5_short))
            .setLongLabel(context.getString(R.string.shortcut_break_5_long))
            .setIcon(icon)
            .setIntent(
                Intent(context, MainActivity::class.java).apply {
                    action = ACTION_SHORTCUT_BREAK_5
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            )
            .build()

        val openStats = ShortcutInfoCompat.Builder(context, "dynamic_open_stats")
            .setShortLabel(context.getString(R.string.shortcut_open_stats_short))
            .setLongLabel(context.getString(R.string.shortcut_open_stats_long))
            .setIcon(icon)
            .setIntent(
                Intent(context, MainActivity::class.java).apply {
                    action = ACTION_SHORTCUT_OPEN_STATS
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            )
            .build()

        runCatching {
            ShortcutManagerCompat.setDynamicShortcuts(context, listOf(start25, break5, openStats))
        }
    }
}
