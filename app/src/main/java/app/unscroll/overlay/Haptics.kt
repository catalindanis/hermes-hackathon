package app.unscroll.overlay

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/** A gentle, short vibration: a nudge, not an alarm. */
class Haptics(context: Context) {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }

    fun pulse() {
        val vibrator = vibrator ?: return
        if (!vibrator.hasVibrator()) return
        try {
            val amplitude = if (vibrator.hasAmplitudeControl()) PULSE_AMPLITUDE else VibrationEffect.DEFAULT_AMPLITUDE
            vibrator.vibrate(VibrationEffect.createOneShot(PULSE_MS, amplitude))
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not vibrate", e)
        }
    }

    private companion object {
        const val TAG = "Haptics"

        /** Short and soft, out of 255. Rendering details, not policy tunables. */
        const val PULSE_MS = 40L
        const val PULSE_AMPLITUDE = 60
    }
}
