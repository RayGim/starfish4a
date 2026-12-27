package mobi.pocketcad.starfish4a.utils

import android.content.Intent
import android.os.BatteryManager

enum class BatteryChargeState {
    CHARGING,
    FULL,
    DISCHARGING
}

data class BatteryInfo(
    val percentage: Int,
    val temperatureC: Float,
    val chargeState: BatteryChargeState
) {
    val isOverheating: Boolean
        get() = temperatureC >= OVERHEAT_THRESHOLD_C

    companion object {
        const val OVERHEAT_THRESHOLD_C = 45.0f

        fun fromIntent(intent: Intent?): BatteryInfo? {
            if (intent == null) return null
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level < 0 || scale <= 0) return null

            val pct = ((level * 100f) / scale).toInt().coerceIn(0, 100)
            val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
            val tempC = tempTenths / 10f
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            val chargeState = when (status) {
                BatteryManager.BATTERY_STATUS_CHARGING -> BatteryChargeState.CHARGING
                BatteryManager.BATTERY_STATUS_FULL -> BatteryChargeState.FULL
                else -> BatteryChargeState.DISCHARGING
            }
            return BatteryInfo(pct, tempC, chargeState)
        }
    }
}
