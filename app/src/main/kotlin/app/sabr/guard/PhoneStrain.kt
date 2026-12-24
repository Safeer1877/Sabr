package app.sabr.guard

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.getSystemService

/** Whether the phone needs its strength for other things: battery saver is on, the battery is low, or it is hot. */
class PhoneStrain(context: Context) {

    private val power = context.getSystemService<PowerManager>()
    private val battery = context.getSystemService<BatteryManager>()

    val isHigh: Boolean get() = power?.isPowerSaveMode == true || isHot() || isBatteryLow()

    private fun isHot(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        (power?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE) >= PowerManager.THERMAL_STATUS_MODERATE

    /** A phone that does not know its battery level answers zero or less. */
    private fun isBatteryLow(): Boolean {
        val percent = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: return false
        return percent in 1..LOW_PERCENT && battery.isCharging.not()
    }

    private companion object {
        const val LOW_PERCENT = 15
    }
}
