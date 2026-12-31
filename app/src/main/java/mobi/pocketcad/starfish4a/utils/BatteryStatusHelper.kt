package mobi.pocketcad.starfish4a.utils

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.core.content.ContextCompat

enum class BatteryChargeState {
    CHARGING,
    FULL,
    DISCHARGING
}

enum class BatteryPowerSource {
    NONE,
    AC,
    USB,
    WIRELESS,
    DOCK,
    UNKNOWN
}

data class BatteryInfo(
    val percentage: Int,
    val temperatureC: Float,
    val chargeState: BatteryChargeState,
    val powerSource: BatteryPowerSource = BatteryPowerSource.NONE
) {
    val isOverheating: Boolean
        get() = temperatureC >= OVERHEAT_THRESHOLD_C

    companion object {
        const val OVERHEAT_THRESHOLD_C = 45.0f
        private const val BATTERY_PLUGGED_DOCK_COMPAT = 8

        fun powerSourceFromPlugged(plugged: Int): BatteryPowerSource = when {
            plugged == 0 -> BatteryPowerSource.NONE
            (plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> BatteryPowerSource.WIRELESS
            (plugged and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> BatteryPowerSource.AC
            (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> BatteryPowerSource.USB
            (plugged and BATTERY_PLUGGED_DOCK_COMPAT) != 0 -> BatteryPowerSource.DOCK
            else -> BatteryPowerSource.UNKNOWN
        }

        fun readCurrent(context: Context): BatteryInfo? {
            val stickyIntent = try {
                ContextCompat.registerReceiver(
                    context,
                    null,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
            } catch (_: Exception) {
                null
            }
            return fromIntent(stickyIntent)
        }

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
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            val powerSource = powerSourceFromPlugged(plugged)
            return BatteryInfo(pct, tempC, chargeState, powerSource)
        }
    }
}
