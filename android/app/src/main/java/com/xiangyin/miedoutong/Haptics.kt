package com.xiangyin.miedoutong

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** 只在麦克风真正开始收音、录音真正结束时给短振反馈。 */
object Haptics {

    fun recordingStarted(context: Context) {
        if (!Prefs.vibration(context)) return
        vibrate(context, longArrayOf(0, 30))
    }

    fun recordingStopped(context: Context) {
        if (!Prefs.vibration(context)) return
        vibrate(context, longArrayOf(0, 18, 70, 18))
    }

    private fun vibrate(context: Context, pattern: LongArray) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(VibratorManager::class.java)
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            } ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(pattern, -1)
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        } catch (_: Exception) {
            // 个别机型没有振动器或系统关闭了振动，不影响录音
        }
    }
}
