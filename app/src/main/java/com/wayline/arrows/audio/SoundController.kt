package com.wayline.arrows.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class SoundController {
    private val executor = Executors.newSingleThreadExecutor()
    private val sampleRate = 22050

    fun playExit(
        enabled: Boolean,
        comboStep: Int = 0,
        eventTags: Set<String> = emptySet(),
        portalAbsorb: Boolean = false
    ) {
        if (!enabled) return
        executor.execute {
            val scaleSemitones = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16)
            val semi = scaleSemitones[comboStep.coerceAtLeast(0) % scaleSemitones.size]
            val comboMult = 2.0.pow(semi / 12.0)

            val hasMirror = "mirror" in eventTags
            val hasWarp = "warp" in eventTags
            val hasBomb = "bomb" in eventTags || "blackhole" in eventTags
            val hasKey = "key" in eventTags
            val hasSwitch = "switch" in eventTags
            val hasShatter = "shatter" in eventTags
            val hasPhase = "phase" in eventTags || "jump" in eventTags

            val duration = if (hasBomb) 0.28 else if (hasWarp || hasKey) 0.20 else 0.14
            val count = (sampleRate * duration).toInt()
            val buf = ShortArray(count)
            val baseFreq = when {
                hasBomb -> 190.0
                hasWarp -> 620.0 * comboMult
                hasKey -> 784.0 * comboMult
                hasMirror -> 740.0 * comboMult
                portalAbsorb -> 380.0
                else -> 440.0 * comboMult
            }

            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * (if (hasBomb) 10.5 else 18.0))
                var sample = when {
                    hasBomb -> {
                        val drop = (baseFreq * (1.0 - t * 2.4)).coerceAtLeast(45.0)
                        val noise = if (t < 0.08) (Random.nextDouble() * 2.0 - 1.0) * 0.45 * exp(-t * 25.0) else 0.0
                        sin(2.0 * PI * drop * t) * 0.8 + noise
                    }
                    hasWarp -> {
                        val sweep = baseFreq * (1.0 + 0.65 * sin(t * 22.0))
                        sin(2.0 * PI * sweep * t) * 0.55 + sin(2.0 * PI * sweep * 1.5 * t) * 0.25
                    }
                    hasKey -> {
                        val n = if (t < 0.08) baseFreq else baseFreq * 1.25
                        sin(2.0 * PI * n * t) * 0.6 + sin(2.0 * PI * n * 2.0 * t) * 0.25
                    }
                    hasShatter -> {
                        val crack = if (t < 0.05) (Random.nextDouble() * 2.0 - 1.0) * 0.5 else 0.0
                        sin(2.0 * PI * (1200.0 - t * 1800.0) * t) * 0.45 + crack
                    }
                    hasSwitch -> {
                        val click = if (t < 0.025) sin(2.0 * PI * 980.0 * t) * 0.6 else 0.0
                        sin(2.0 * PI * 520.0 * comboMult * t) * 0.5 + click
                    }
                    hasPhase -> {
                        sin(2.0 * PI * (baseFreq + t * 500.0) * t) * 0.45 + sin(2.0 * PI * (baseFreq * 1.5) * t) * 0.28
                    }
                    portalAbsorb -> {
                        val freq = (baseFreq * (1.0 - t * 2.1)).coerceAtLeast(110.0)
                        sin(2.0 * PI * freq * t) * 0.68
                    }
                    else -> {
                        val freq = baseFreq + t * 340.0
                        val over = if (hasMirror) sin(2.0 * PI * freq * 2.01 * t) * 0.28 else 0.0
                        sin(2.0 * PI * freq * t) * 0.62 + over
                    }
                }
                buf[i] = (sample * env * 13000).toInt().coerceIn(-32767, 32767).toShort()
            }
            playPcm(buf)
        }
    }

    fun playMistake(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            val count = (sampleRate * 0.24).toInt()
            val buf = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val thudEnv = exp(-t * 16.0)
                val thud = sin(2.0 * PI * (138.0 - t * 180.0).coerceAtLeast(52.0) * t) * 0.72
                val buzz = sin(2.0 * PI * 195.0 * t) * 0.28 * exp(-t * 14.0)
                val crack = if (t < 0.065) (Random.nextDouble() * 2.0 - 1.0) * 0.45 * exp(-t * 36.0) else 0.0
                buf[i] = ((thud + buzz) * thudEnv + crack).let {
                    (it * 19000).toInt().coerceIn(-32767, 32767).toShort()
                }
            }
            playPcm(buf)
        }
    }

    fun playVictory(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.5)
            val count = (sampleRate * 0.56).toInt()
            val buf = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                var sum = 0.0
                for (n in notes.indices) {
                    val start = n * 0.085
                    if (t >= start) {
                        val lt = t - start
                        sum += sin(2.0 * PI * notes[n] * lt) * exp(-lt * 7.8) * 0.30
                    }
                }
                buf[i] = (sum * 15500).toInt().coerceIn(-32767, 32767).toShort()
            }
            playPcm(buf)
        }
    }

    fun playSplashIntro(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            // Warm architectural 3-note rising chime + shimmer tail (~2.4s)
            val totalSec = 2.35
            val count = (sampleRate * totalSec).toInt()
            val buf = ShortArray(count)
            val chord = doubleArrayOf(261.63, 392.00, 523.25, 659.25, 783.99) // C4 G4 C5 E5 G5
            val starts = doubleArrayOf(0.18, 0.42, 0.68, 0.96, 1.24)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                var sample = 0.0
                // Soft airy rise sweep in opening 0.9s
                if (t < 1.1) {
                    val riseEnv = sin((t / 1.1) * PI) * 0.14
                    val riseFreq = 180.0 + t * 240.0
                    sample += sin(2.0 * PI * riseFreq * t) * riseEnv
                }
                // Warm bell-like arpeggio notes with gentle harmonics
                for (n in chord.indices) {
                    val st = starts[n]
                    if (t >= st) {
                        val lt = t - st
                        val env = (1.0 - exp(-lt * 26.0)) * exp(-lt * 2.2)
                        val f = chord[n]
                        sample += (sin(2.0 * PI * f * lt) * 0.24 + sin(2.0 * PI * f * 2.0 * lt) * 0.07) * env
                    }
                }
                // Gentle final fade-out
                val fadeOut = if (t > totalSec - 0.35) ((totalSec - t) / 0.35).coerceIn(0.0, 1.0) else 1.0
                buf[i] = (sample * fadeOut * 16500).toInt().coerceIn(-32767, 32767).toShort()
            }
            playPcm(buf)
        }
    }

    private fun playPcm(pcm: ShortArray) {
        try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((pcm.size * 1000L) / sampleRate + 40L)
            track.release()
        } catch (_: Exception) {}
    }
}
