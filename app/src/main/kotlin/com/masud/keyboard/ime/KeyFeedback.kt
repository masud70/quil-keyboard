package com.masud.keyboard.ime

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.masud.keyboard.core.layout.KeyType
import com.masud.keyboard.core.settings.Feedback

/** Keypress sound and vibration, each with its own strength (FR-54). */
class KeyFeedback(context: Context) {
    private val audio: AudioManager? = context.getSystemService(AudioManager::class.java)

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }

    var settings = Feedback()

    fun onKeyDown(type: KeyType) {
        if (settings.sound) {
            val effect = when (type) {
                KeyType.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
                KeyType.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                KeyType.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                else -> AudioManager.FX_KEYPRESS_STANDARD
            }
            audio?.playSoundEffect(effect, settings.soundVolumePercent / 100f)
        }
        if (settings.vibration) vibrate(settings.vibrationStrengthPercent / 100f)
    }

    private fun vibrate(strength: Float) {
        val v = vibrator?.takeIf { it.hasVibrator() } ?: return
        val durationMs = (8 + 22 * strength).toLong()
        val amplitude = if (v.hasAmplitudeControl()) {
            (40 + 215 * strength).toInt().coerceIn(1, 255)
        } else {
            VibrationEffect.DEFAULT_AMPLITUDE
        }
        v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
    }
}
