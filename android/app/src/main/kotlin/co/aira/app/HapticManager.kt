package co.aira.app

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

object HapticManager {
    private const val TAG = "HapticManager"
    private const val DEBOUNCE_MS = 1000L
    private var lastVibrationTime = 0L

    private fun getVibrator(context: Context): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager =
                        context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as?
                                VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to acquire vibrator service", e)
            null
        }
    }

    private fun triggerHaptic(context: Context, effectId: Int, fallbackPattern: LongArray) {
        val now = System.currentTimeMillis()
        if (now - lastVibrationTime < DEBOUNCE_MS) return
        lastVibrationTime = now

        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(effectId))
            } else {
                @Suppress("DEPRECATION") vibrator.vibrate(fallbackPattern, -1)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to trigger haptic feedback", e)
        }
    }

    /** Triggers on completely successfully scheduling a new reminder from Share/Quick Tile */
    fun successFeedback(context: Context) {
        triggerHaptic(
                context,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) VibrationEffect.EFFECT_TICK
                else VibrationEffect.EFFECT_CLICK,
                longArrayOf(0, 10)
        )
    }

    /** Triggers on marking a reminder completely Done in the UI or Notification */
    fun completionFeedback(context: Context) {
        triggerHaptic(
                context,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                        VibrationEffect.EFFECT_DOUBLE_CLICK
                else VibrationEffect.EFFECT_HEAVY_CLICK,
                longArrayOf(0, 15, 50, 15)
        )
    }

    /** Triggers on rescheduling a reminder (Later or Recurring Reschedule) */
    fun rescheduleFeedback(context: Context) {
        triggerHaptic(
                context,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) VibrationEffect.EFFECT_CLICK
                else VibrationEffect.EFFECT_TICK,
                longArrayOf(0, 15)
        )
    }
}
