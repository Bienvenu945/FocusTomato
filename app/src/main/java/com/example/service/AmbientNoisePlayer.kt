/**
 * Générateur de paysages sonores 100 % hors-ligne par synthèse DSP (AudioTrack PCM) :
 * bruit brun profond, pluie douce et tic-tac horloger 60 BPM.
 * Aucun fichier audio lourd ni requête réseau.
 */
package com.example.service

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.data.prefs.AmbientSoundType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class AmbientNoisePlayer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null
    private var currentType: AmbientSoundType = AmbientSoundType.NONE
    @Volatile
    private var currentVolume: Float = 0.55f

    @Synchronized
    fun updatePlayback(shouldPlay: Boolean, type: AmbientSoundType, volume: Float) {
        currentVolume = volume.coerceIn(0.05f, 1.0f)
        if (!shouldPlay || type == AmbientSoundType.NONE) {
            stop()
            return
        }
        if (currentType == type && playJob?.isActive == true) {
            return
        }
        stop()
        currentType = type
        startLoop(type)
    }

    @Synchronized
    fun stop() {
        playJob?.cancel()
        playJob = null
        currentType = AmbientSoundType.NONE
    }

    private fun startLoop(type: AmbientSoundType) {
        playJob = scope.launch {
            val sampleRate = 22050
            val minBufBytes = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBufBytes * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@launch

            val chunkSamples = sampleRate / 4 // 250 ms par tranche
            val pcm = ShortArray(chunkSamples)
            val random = Random(System.nanoTime())

            var brownState = 0f
            var rainLow = 0f
            var rainPrev = 0f
            var dropEnv = 0f
            var sampleCounter = 0L

            runCatching { track.play() }.onFailure {
                track.release()
                return@launch
            }

            try {
                while (isActive) {
                    val vol = currentVolume
                    for (i in 0 until chunkSamples) {
                        val sampleFloat = when (type) {
                            AmbientSoundType.BROWN_NOISE -> {
                                val white = (random.nextFloat() * 2f) - 1f
                                brownState = (brownState + (0.025f * white)) / 1.025f
                                (brownState * 3.4f).coerceIn(-0.95f, 0.95f)
                            }
                            AmbientSoundType.RAIN -> {
                                val white = (random.nextFloat() * 2f) - 1f
                                rainLow = rainLow * 0.88f + white * 0.12f
                                val hiss = (white - rainPrev) * 0.18f
                                rainPrev = white
                                if (random.nextInt(3200) == 0) {
                                    dropEnv = 0.45f
                                }
                                val droplet = dropEnv * sin(2.0 * PI * 980.0 * (sampleCounter % 220) / sampleRate).toFloat()
                                dropEnv *= 0.985f
                                (rainLow * 1.4f + hiss * 0.45f + droplet * 0.3f).coerceIn(-0.95f, 0.95f)
                            }
                            AmbientSoundType.CLOCK_TICK -> {
                                val posInSecond = (sampleCounter % sampleRate).toInt()
                                val isDoubleBeat = posInSecond < 450
                                if (isDoubleBeat) {
                                    val t = posInSecond.toFloat() / sampleRate.toFloat()
                                    val env = exp(-t * 140.0).toFloat()
                                    val tone = sin(2.0 * PI * 1450.0 * t).toFloat()
                                    (env * tone * 0.65f).coerceIn(-0.95f, 0.95f)
                                } else {
                                    0f
                                }
                            }
                            AmbientSoundType.NONE -> 0f
                        }
                        sampleCounter++
                        pcm[i] = (sampleFloat * vol * Short.MAX_VALUE * 0.55f)
                            .toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            .toShort()
                    }
                    val written = track.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
                    if (written < 0) break
                }
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.release()
                }
            }
        }
    }
}
