package com.wayline.arrows.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

class SoundController {
    private val executor = Executors.newSingleThreadExecutor()
    private val sampleRate = 22050
    @Volatile private var lastGridTickMs = 0L

    fun playExit(
        enabled: Boolean,
        comboStep: Int = 0,
        eventTags: Set<String> = emptySet(),
        portalAbsorb: Boolean = false
    ) {
        if (!enabled) return
        executor.execute {
            val scaleSemitones = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16, 19, 21)
            val semi = scaleSemitones[comboStep.coerceAtLeast(0) % scaleSemitones.size]
            val comboMult = 2.0.pow(semi / 12.0)

            val hasMirror = "mirror" in eventTags
            val hasWarp = "warp" in eventTags
            val hasBomb = "bomb" in eventTags || "blackhole" in eventTags
            val hasKey = "key" in eventTags
            val hasSwitch = "switch" in eventTags
            val hasShatter = "shatter" in eventTags
            val hasPhase = "phase" in eventTags || "jump" in eventTags

            val duration = when {
                hasBomb -> 0.32
                hasWarp || hasKey -> 0.24
                else -> 0.17
            }
            val count = (sampleRate * duration).toInt()
            val buf = ShortArray(count)
            val baseFreq = when {
                hasBomb -> 185.0
                hasWarp -> 620.0 * comboMult
                hasKey -> 784.0 * comboMult
                hasMirror -> 740.0 * comboMult
                portalAbsorb -> 380.0
                else -> 432.0 * comboMult
            }

            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val attack = (1.0 - exp(-t * 140.0))
                val env = attack * exp(-t * (if (hasBomb) 9.0 else 15.5))
                val sample = when {
                    hasBomb -> {
                        val drop = (baseFreq * (1.0 - t * 2.2)).coerceAtLeast(42.0)
                        val noise = if (t < 0.09) (Random.nextDouble() * 2.0 - 1.0) * 0.48 * exp(-t * 24.0) else 0.0
                        sin(2.0 * PI * drop * t) * 0.85 + sin(2.0 * PI * drop * 0.5 * t) * 0.35 + noise
                    }
                    hasWarp -> {
                        val sweep = baseFreq * (1.0 + 0.58 * sin(t * 24.0))
                        sin(2.0 * PI * sweep * t) * 0.52 +
                            sin(2.0 * PI * sweep * 1.5 * t) * 0.25 +
                            sin(2.0 * PI * sweep * 2.0 * t) * 0.12
                    }
                    hasKey -> {
                        val n = if (t < 0.085) baseFreq else baseFreq * 1.25
                        sin(2.0 * PI * n * t) * 0.58 + sin(2.0 * PI * n * 2.0 * t) * 0.26 + sin(2.0 * PI * n * 3.0 * t) * 0.10
                    }
                    hasShatter -> {
                        val crack = if (t < 0.06) (Random.nextDouble() * 2.0 - 1.0) * 0.52 else 0.0
                        sin(2.0 * PI * (1280.0 - t * 1900.0) * t) * 0.44 + crack
                    }
                    hasSwitch -> {
                        val click = if (t < 0.028) sin(2.0 * PI * 980.0 * t) * 0.62 else 0.0
                        sin(2.0 * PI * 520.0 * comboMult * t) * 0.48 + click
                    }
                    hasPhase -> {
                        sin(2.0 * PI * (baseFreq + t * 520.0) * t) * 0.45 + sin(2.0 * PI * (baseFreq * 1.5) * t) * 0.28
                    }
                    portalAbsorb -> {
                        val freq = (baseFreq * (1.0 - t * 2.0)).coerceAtLeast(105.0)
                        sin(2.0 * PI * freq * t) * 0.65 + sin(2.0 * PI * freq * 1.5 * t) * 0.20
                    }
                    else -> {
                        // Sleek marimba + soft whoosh harmonic tail
                        val freq = baseFreq + t * 320.0
                        val over = if (hasMirror) sin(2.0 * PI * freq * 2.01 * t) * 0.30 else sin(2.0 * PI * freq * 2.0 * t) * 0.14
                        val air = if (t < 0.09) (Random.nextDouble() * 2.0 - 1.0) * 0.08 * exp(-t * 32.0) else 0.0
                        sin(2.0 * PI * freq * t) * 0.62 + over + air
                    }
                }
                buf[i] = softClip(sample * env * 0.85)
            }
            playPcm(buf)
        }
    }

    /** Warm bubbling water-drop & silky liquid wave sound when entering the @marqqo1 liquid portal. */
    fun playLiquidSplash(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            val totalSec = 0.68
            val count = (sampleRate * totalSec).toInt()
            val buf = ShortArray(count)
            val drops = arrayOf(
                Triple(0.00, 260.0, 690.0),
                Triple(0.11, 340.0, 880.0),
                Triple(0.24, 420.0, 1040.0),
                Triple(0.39, 510.0, 1180.0)
            )
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                var sample = 0.0
                // Soft liquid rush bed
                val washEnv = sin((t / totalSec).coerceIn(0.0, 1.0) * PI) * 0.16
                val washTone = sin(2.0 * PI * (190.0 + 180.0 * sin(t * 7.5)) * t) * 0.55
                val foam = (Random.nextDouble() * 2.0 - 1.0) * 0.10 * exp(-t * 4.5)
                sample += (washTone + foam) * washEnv

                // Distinct bubbly rising droplet bloops
                for ((start, f0, f1) in drops) {
                    if (t >= start) {
                        val lt = t - start
                        val dDur = 0.18
                        if (lt < dDur) {
                            val p = lt / dDur
                            val env = (1.0 - exp(-lt * 110.0)) * exp(-lt * 18.0)
                            val freq = f0 + (f1 - f0) * p * p
                            sample += (sin(2.0 * PI * freq * lt) * 0.42 + sin(2.0 * PI * freq * 1.98 * lt) * 0.12) * env
                        }
                    }
                }
                buf[i] = softClip(sample * 1.05)
            }
            playPcm(buf)
        }
    }

    /** Crisp sparkling bubble-pop chime for opening YouTube directly on second tap. */
    fun playLiquidPop(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            val totalSec = 0.28
            val count = (sampleRate * totalSec).toInt()
            val buf = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = (1.0 - exp(-t * 160.0)) * exp(-t * 16.0)
                val p = (t / 0.12).coerceIn(0.0, 1.0)
                val freq = 360.0 + 760.0 * p * p
                val sparkle = if (t > 0.05) sin(2.0 * PI * 1318.5 * (t - 0.05)) * exp(-(t - 0.05) * 20.0) * 0.30 else 0.0
                buf[i] = softClip((sin(2.0 * PI * freq * t) * 0.62 + sparkle) * env * 1.1)
            }
            playPcm(buf)
        }
    }

    /** Tactile wooden marimba tick for buttons, toggles, and navigation. */
    fun playUiTap(enabled: Boolean, bright: Boolean = false) {
        if (!enabled) return
        executor.execute {
            val count = (sampleRate * 0.075).toInt()
            val buf = ShortArray(count)
            val base = if (bright) 680.0 else 470.0
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = (1.0 - exp(-t * 280.0)) * exp(-t * 58.0)
                val f = base + t * (if (bright) 900.0 else -650.0)
                val s = sin(2.0 * PI * f * t) * 0.72 + sin(2.0 * PI * f * 2.0 * t) * 0.18
                buf[i] = softClip(s * env * 0.55)
            }
            playPcm(buf)
        }
    }

    /** Throttled micro-tick when dragging the Grid Opacity slider. */
    fun playGridTick(enabled: Boolean, value01: Float) {
        if (!enabled) return
        val now = System.currentTimeMillis()
        if (now - lastGridTickMs < 65L) return
        lastGridTickMs = now
        executor.execute {
            val count = (sampleRate * 0.032).toInt()
            val buf = ShortArray(count)
            val f = 420.0 + value01.coerceIn(0f, 1f) * 520.0
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = (1.0 - exp(-t * 320.0)) * exp(-t * 110.0)
                buf[i] = softClip(sin(2.0 * PI * f * t) * env * 0.36)
            }
            playPcm(buf)
        }
    }

    /** Silky swoosh + harmonic bell when cycling Parchment / Obsidian / Sage theme. */
    fun playThemeSwitch(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            val totalSec = 0.28
            val count = (sampleRate * totalSec).toInt()
            val buf = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = sin((t / totalSec).coerceIn(0.0, 1.0) * PI)
                val sweep = 290.0 + t * 1150.0
                val n1 = sin(2.0 * PI * sweep * t) * 0.28
                val n2 = if (t > 0.08) sin(2.0 * PI * 783.99 * (t - 0.08)) * exp(-(t - 0.08) * 14.0) * 0.35 else 0.0
                val air = (Random.nextDouble() * 2.0 - 1.0) * 0.09 * env
                buf[i] = softClip((n1 * env + n2 + air) * 0.8)
            }
            playPcm(buf)
        }
    }

    /** Soft reverse silk rewind sweep for Undo. */
    fun playUndo(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            val totalSec = 0.16
            val count = (sampleRate * totalSec).toInt()
            val buf = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = (1.0 - exp(-t * 120.0)) * exp(-t * 19.0)
                val freq = (660.0 - t * 2100.0).coerceAtLeast(220.0)
                buf[i] = softClip((sin(2.0 * PI * freq * t) * 0.56 + sin(2.0 * PI * freq * 1.5 * t) * 0.18) * env * 0.72)
            }
            playPcm(buf)
        }
    }

    /** Soft crystalline sonar ping when long-pressing an arrow to preview its path. */
    fun playHoldPreview(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            val totalSec = 0.15
            val count = (sampleRate * totalSec).toInt()
            val buf = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = (1.0 - exp(-t * 160.0)) * exp(-t * 22.0)
                val s = sin(2.0 * PI * 880.0 * t) * 0.45 + sin(2.0 * PI * 1320.0 * t) * 0.18
                buf[i] = softClip(s * env * 0.55)
            }
            playPcm(buf)
        }
    }

    /** Radiant ascending sparkle arpeggio when a Hint unlocks. */
    fun playHintReveal(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            val totalSec = 0.48
            val count = (sampleRate * totalSec).toInt()
            val buf = ShortArray(count)
            val notes = doubleArrayOf(659.25, 880.0, 1174.66, 1567.98)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                var sum = 0.0
                for (n in notes.indices) {
                    val st = n * 0.055
                    if (t >= st) {
                        val lt = t - st
                        val env = (1.0 - exp(-lt * 100.0)) * exp(-lt * 9.5)
                        sum += (sin(2.0 * PI * notes[n] * lt) * 0.30 + sin(2.0 * PI * notes[n] * 2.0 * lt) * 0.08) * env
                    }
                }
                buf[i] = softClip(sum)
            }
            playPcm(buf)
        }
    }

    /** Lush upward breeze chime when launching into a level board. */
    fun playSwarmWhoosh(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            val totalSec = 0.42
            val count = (sampleRate * totalSec).toInt()
            val buf = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val p = (t / totalSec).coerceIn(0.0, 1.0)
                val env = sin(p * PI)
                val sweep = 220.0 + 480.0 * p * p
                val air = (Random.nextDouble() * 2.0 - 1.0) * 0.14 * env
                val chime = if (t > 0.18) sin(2.0 * PI * 523.25 * (t - 0.18)) * exp(-(t - 0.18) * 12.0) * 0.25 else 0.0
                buf[i] = softClip((sin(2.0 * PI * sweep * t) * 0.28 * env + air + chime) * 0.85)
            }
            playPcm(buf)
        }
    }

    /** Soft glass chime when tapping/inspecting an obstacle tile. */
    fun playObstacleInspect(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            val totalSec = 0.19
            val count = (sampleRate * totalSec).toInt()
            val buf = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = (1.0 - exp(-t * 140.0)) * exp(-t * 17.0)
                val s = sin(2.0 * PI * 987.77 * t) * 0.50 + sin(2.0 * PI * 1975.5 * t) * 0.20
                buf[i] = softClip(s * env * 0.6)
            }
            playPcm(buf)
        }
    }

    /** Two-tone gentle chime for pause/resume modals. */
    fun playPauseToggle(enabled: Boolean, paused: Boolean) {
        if (!enabled) return
        executor.execute {
            val totalSec = 0.20
            val count = (sampleRate * totalSec).toInt()
            val buf = ShortArray(count)
            val f1 = if (paused) 523.25 else 392.00
            val f2 = if (paused) 392.00 else 523.25
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                var s = 0.0
                if (t < 0.09) s += sin(2.0 * PI * f1 * t) * exp(-t * 24.0) * 0.5
                if (t >= 0.065) {
                    val lt = t - 0.065
                    s += sin(2.0 * PI * f2 * lt) * exp(-lt * 20.0) * 0.55
                }
                buf[i] = softClip(s * 0.72)
            }
            playPcm(buf)
        }
    }

    /** Golden escalating bell ping synced with each star popping in during Match Finish. */
    fun playStarPop(enabled: Boolean, starIndex1to3: Int) {
        if (!enabled) return
        executor.execute {
            val totalSec = 0.36
            val count = (sampleRate * totalSec).toInt()
            val buf = ShortArray(count)
            val f = when (starIndex1to3) {
                1 -> 659.25   // E5
                2 -> 830.61   // G#5
                else -> 1046.50 // C6
            }
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = (1.0 - exp(-t * 150.0)) * exp(-t * 8.5)
                val bell = sin(2.0 * PI * f * t) * 0.58 +
                    sin(2.0 * PI * f * 2.0 * t) * 0.22 +
                    sin(2.0 * PI * f * 3.0 * t) * 0.08
                buf[i] = softClip(bell * env * 0.9)
            }
            playPcm(buf)
        }
    }

    fun playMistake(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            val count = (sampleRate * 0.26).toInt()
            val buf = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val thudEnv = exp(-t * 15.0)
                val thud = sin(2.0 * PI * (142.0 - t * 185.0).coerceAtLeast(50.0) * t) * 0.74
                val buzz = sin(2.0 * PI * 195.0 * t) * 0.28 * exp(-t * 13.0)
                val crack = if (t < 0.065) (Random.nextDouble() * 2.0 - 1.0) * 0.45 * exp(-t * 36.0) else 0.0
                buf[i] = softClip(((thud + buzz) * thudEnv + crack) * 1.15)
            }
            playPcm(buf)
        }
    }

    fun playOutOfHearts(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            val totalSec = 0.72
            val count = (sampleRate * totalSec).toInt()
            val buf = ShortArray(count)
            val notes = doubleArrayOf(392.00, 329.63, 261.63)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                var sum = 0.0
                for (n in notes.indices) {
                    val st = n * 0.14
                    if (t >= st) {
                        val lt = t - st
                        sum += sin(2.0 * PI * notes[n] * lt) * exp(-lt * 4.8) * 0.34
                    }
                }
                buf[i] = softClip(sum)
            }
            playPcm(buf)
        }
    }

    /** Grand multi-voice celebratory fanfare + confetti shimmer tail for Match Finish! */
    fun playVictory(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.5, 1318.51, 1567.98)
            val starts = doubleArrayOf(0.0, 0.08, 0.16, 0.26, 0.37, 0.50)
            val totalSec = 1.25
            val count = (sampleRate * totalSec).toInt()
            val buf = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                var sum = 0.0
                // Warm low tonic pad foundation
                if (t > 0.20) {
                    val lt = t - 0.20
                    sum += sin(2.0 * PI * 261.63 * lt) * exp(-lt * 2.6) * 0.20
                }
                for (n in notes.indices) {
                    val start = starts[n]
                    if (t >= start) {
                        val lt = t - start
                        val env = (1.0 - exp(-lt * 80.0)) * exp(-lt * (if (n == notes.lastIndex) 3.4 else 5.8))
                        sum += (sin(2.0 * PI * notes[n] * lt) * 0.24 + sin(2.0 * PI * notes[n] * 2.0 * lt) * 0.07) * env
                    }
                }
                val fade = if (t > totalSec - 0.25) ((totalSec - t) / 0.25).coerceIn(0.0, 1.0) else 1.0
                buf[i] = softClip(sum * fade * 1.1)
            }
            playPcm(buf)
        }
    }

    fun playSplashIntro(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            // Warm architectural 5-note rising chime + shimmer tail (~2.45s)
            val totalSec = 2.45
            val count = (sampleRate * totalSec).toInt()
            val buf = ShortArray(count)
            val chord = doubleArrayOf(261.63, 392.00, 523.25, 659.25, 783.99, 1046.5)
            val starts = doubleArrayOf(0.18, 0.42, 0.68, 0.96, 1.24, 1.54)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                var sample = 0.0
                if (t < 1.2) {
                    val riseEnv = sin((t / 1.2) * PI) * 0.14
                    val riseFreq = 180.0 + t * 250.0
                    sample += sin(2.0 * PI * riseFreq * t) * riseEnv
                }
                for (n in chord.indices) {
                    val st = starts[n]
                    if (t >= st) {
                        val lt = t - st
                        val env = (1.0 - exp(-lt * 26.0)) * exp(-lt * 2.1)
                        val f = chord[n]
                        sample += (sin(2.0 * PI * f * lt) * 0.22 + sin(2.0 * PI * f * 2.0 * lt) * 0.07) * env
                    }
                }
                val fadeOut = if (t > totalSec - 0.35) ((totalSec - t) / 0.35).coerceIn(0.0, 1.0) else 1.0
                buf[i] = softClip(sample * fadeOut * 0.95)
            }
            playPcm(buf)
        }
    }

    private fun softClip(sample: Double): Short {
        return (tanh(sample) * 19500.0).toInt().coerceIn(-32767, 32767).toShort()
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
