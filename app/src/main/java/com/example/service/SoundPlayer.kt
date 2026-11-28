/**
 * Lecteur audio local basé sur SoundPool (fichiers WAV dans res/raw) et contrôleur haptique.
 * Fonctionne à 100 % hors-ligne sans aucune dépendance réseau.
 */
package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.R
import com.example.core.TimerPhase

class SoundPlayer(private val context: Context) {

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(3)
        .setAudioAttributes(audioAttributes)
        .build()

    private val workEndId: Int = soundPool.load(context, R.raw.chime_work_end, 1)
    private val breakEndId: Int = soundPool.load(context, R.raw.chime_break_end, 1)
    private val tickSoftId: Int = soundPool.load(context, R.raw.tick_soft, 1)

    fun playPhaseEnd(phase: TimerPhase) {
        val soundId = when (phase) {
            TimerPhase.WORK, TimerPhase.FREE_TIMER -> workEndId
            TimerPhase.SHORT_BREAK, TimerPhase.LONG_BREAK -> breakEndId
        }
        soundPool.play(soundId, 1.0f, 1.0f, 1, 0, 1.0f)
    }

    fun playSoftTap() {
        soundPool.play(tickSoftId, 0.35f, 0.35f, 0, 0, 1.0f)
    }

    fun vibratePhaseEnd() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return

        if (!vibrator.hasVibrator()) return
        val pattern = longArrayOf(0L, 180L, 110L, 240L)
        val amplitudes = intArrayOf(0, 180, 0, 220)
        vibrator.vibrate(VibrationEffect.createWaveform(pattern, amplitudes, -1))
    }

    fun release() {
        soundPool.release()
    }
}
