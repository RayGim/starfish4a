package mobi.pocketcad.starfish4a.utils

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import android.view.Window
import kotlin.math.roundToInt

object ScreenBrightnessHelper {
    const val UNSET = -1
    const val MIN_PERCENT = 1
    const val MAX_PERCENT = 100
    const val DEFAULT_SYSTEM_MAX = 255
    const val DEFAULT_PERCENT = 70

    fun isValidPercent(percent: Int): Boolean = percent in MIN_PERCENT..MAX_PERCENT

    fun clampPercent(percent: Int): Int = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    fun percentToWindowBrightness(percent: Int): Float =
        clampPercent(percent) / 100f

    fun systemBrightnessToPercent(rawBrightness: Int, maxBrightness: Int = DEFAULT_SYSTEM_MAX): Int {
        if (rawBrightness < 0) return DEFAULT_PERCENT
        val scale = when {
            rawBrightness <= DEFAULT_SYSTEM_MAX -> DEFAULT_SYSTEM_MAX
            maxBrightness >= rawBrightness -> maxBrightness
            else -> rawBrightness
        }
        return ((rawBrightness * 100f) / scale).roundToInt().coerceIn(MIN_PERCENT, MAX_PERCENT)
    }

    fun getSystemBrightnessPercent(context: Context): Int {
        return try {
            val rawBrightness = Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS
            )
            val maxBrightness = getSystemMaxBrightness(context)
            systemBrightnessToPercent(rawBrightness, maxBrightness)
        } catch (_: Exception) {
            DEFAULT_PERCENT
        }
    }

    fun applyToWindow(window: Window?, percent: Int) {
        if (window == null || !isValidPercent(percent)) return
        val params = window.attributes
        val targetBrightness = percentToWindowBrightness(percent)
        if (params.screenBrightness != targetBrightness) {
            params.screenBrightness = targetBrightness
            window.attributes = params
        }
    }

    @SuppressLint("DiscouragedApi")
    private fun getSystemMaxBrightness(context: Context): Int {
        return try {
            val resId = context.resources.getIdentifier(
                "config_screenBrightnessSettingMaximum",
                "integer",
                "android"
            )
            if (resId > 0) {
                context.resources.getInteger(resId).takeIf { it > 0 } ?: DEFAULT_SYSTEM_MAX
            } else {
                DEFAULT_SYSTEM_MAX
            }
        } catch (_: Exception) {
            DEFAULT_SYSTEM_MAX
        }
    }
}
