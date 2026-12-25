package com.udithlabs.later.core

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Tactile hardware haptics tailored for later.'s physical mechanisms.
 * Gracefully no-ops on devices without a vibrator.
 */
class HapticsEngine(context: Context) {
    private val vibrator: Vibrator? = run {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private val hasVibrator: Boolean
        get() = vibrator?.hasVibrator() == true

    private val hasAmplitudeControl: Boolean
        get() = vibrator?.hasAmplitudeControl() == true

    fun squish() {
        if (!hasVibrator) return
        if (hasAmplitudeControl) {
            vibrateEffect(
                VibrationEffect.createWaveform(
                    longArrayOf(0, 18, 28, 22),
                    intArrayOf(0, 72, 0, 118),
                    -1,
                ),
            )
        } else {
            vibrateEffect(VibrationEffect.createOneShot(20, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    fun boing() {
        if (!hasVibrator) return
        if (hasAmplitudeControl) {
            vibrateEffect(
                VibrationEffect.createWaveform(
                    longArrayOf(0, 18, 42, 14, 48, 10),
                    intArrayOf(0, 130, 0, 82, 0, 44),
                    -1,
                ),
            )
        } else {
            vibrateEffect(VibrationEffect.createOneShot(24, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    fun creakTick(stretch: Float) {
        if (!hasVibrator) return
        val amp = (36 + (stretch.coerceIn(0f, 1f) * 60f).toInt()).coerceIn(24, 110)
        vibrateEffect(
            VibrationEffect.createOneShot(
                10,
                if (hasAmplitudeControl) amp else VibrationEffect.DEFAULT_AMPLITUDE,
            ),
        )
    }

    fun switchOn() {
        if (!hasVibrator) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            vibrateEffect(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else {
            vibrateEffect(VibrationEffect.createOneShot(14, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    fun switchGravityOff() {
        if (!hasVibrator) return
        if (hasAmplitudeControl) {
            vibrateEffect(VibrationEffect.createOneShot(22, 95))
        } else {
            vibrateEffect(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    fun urgencyDetent(pct: Int) {
        if (!hasVibrator) return
        val amp = (28 + (pct.coerceIn(0, 100) * 0.7f).toInt()).coerceIn(28, 105)
        vibrateEffect(
            VibrationEffect.createOneShot(
                8,
                if (hasAmplitudeControl) amp else VibrationEffect.DEFAULT_AMPLITUDE,
            ),
        )
    }

    fun pop() {
        if (!hasVibrator) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            vibrateEffect(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } else {
            vibrateEffect(VibrationEffect.createOneShot(10, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private fun vibrateEffect(effect: VibrationEffect) {
        try {
            vibrator?.vibrate(effect)
        } catch (_: SecurityException) {
            // Device policy disabled vibration
        } catch (_: Throwable) {
            // Hardware vibration unavailable
        }
    }
}
