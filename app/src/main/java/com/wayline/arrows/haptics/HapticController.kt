package com.wayline.arrows.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class HapticController(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vm?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun onArrowExit(enabled: Boolean, heavy: Boolean = false) {
        if (!enabled || vibrator?.hasVibrator() != true) return
        val dur = if (heavy) 32L else 18L
        val amp = if (heavy) 145 else 78
        vibrator.vibrate(VibrationEffect.createOneShot(dur, amp))
    }

    fun onSpecialEvent(enabled: Boolean) {
        if (!enabled || vibrator?.hasVibrator() != true) return
        val timings = longArrayOf(0, 16, 22, 22)
        val amps = intArrayOf(0, 100, 0, 130)
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
    }

    fun onBlockedMistake(enabled: Boolean) {
        if (!enabled || vibrator?.hasVibrator() != true) return
        val timings = longArrayOf(0, 40, 45, 70)
        val amps = intArrayOf(0, 165, 0, 220)
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
    }

    fun onLevelComplete(enabled: Boolean) {
        if (!enabled || vibrator?.hasVibrator() != true) return
        val timings = longArrayOf(0, 28, 40, 28, 40, 60)
        val amps = intArrayOf(0, 90, 0, 130, 0, 180)
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
    }

    fun onLiquidDrop(enabled: Boolean) {
        if (!enabled || vibrator?.hasVibrator() != true) return
        val timings = longArrayOf(0, 18, 55, 14, 48, 22)
        val amps = intArrayOf(0, 95, 0, 125, 0, 155)
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
    }

    fun onUiTick(enabled: Boolean) {
        if (!enabled || vibrator?.hasVibrator() != true) return
        vibrator.vibrate(VibrationEffect.createOneShot(10L, 55))
    }

    fun onStarPop(enabled: Boolean, starIndex: Int) {
        if (!enabled || vibrator?.hasVibrator() != true) return
        vibrator.vibrate(VibrationEffect.createOneShot((18 + starIndex * 6).toLong(), (90 + starIndex * 30).coerceAtMost(220)))
    }
}
