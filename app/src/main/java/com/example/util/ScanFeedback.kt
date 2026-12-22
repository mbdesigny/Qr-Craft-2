package com.example.util

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object ScanFeedback {

    fun trigger(context: Context, playSound: Boolean, vibrate: Boolean) {
        if (vibrate) {
            triggerVibration(context)
        }
        if (playSound) {
            triggerBeep()
        }
    }

    private fun triggerVibration(context: Context) {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(VibratorManager::class.java)
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(
                        VibrationEffect.createOneShot(60L, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(60L)
                }
            }
        }
    }

    private fun triggerBeep() {
        runCatching {
            val toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 65)
            toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
            // Release after short tone finishes on a lightweight daemon thread
            Thread {
                runCatching {
                    Thread.sleep(160L)
                    toneGenerator.release()
                }
            }.apply { isDaemon = true }.start()
        }
    }
}
