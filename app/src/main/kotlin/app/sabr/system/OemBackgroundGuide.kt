package app.sabr.system

import android.content.ComponentName
import android.os.Build
import java.util.Locale

enum class OemBackgroundGuide(val brand: String, private val makers: Set<String>, val screens: List<ComponentName>) {
    XIAOMI(
        "Xiaomi",
        setOf("xiaomi", "redmi", "poco"),
        listOf(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
    ),
    SAMSUNG(
        "Samsung",
        setOf("samsung"),
        listOf(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity")),
    ),
    OPPO(
        "Oppo and Realme",
        setOf("oppo", "realme", "oneplus"),
        listOf(
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
        ),
    ),
    VIVO(
        "Vivo",
        setOf("vivo", "iqoo"),
        listOf(
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
        ),
    ),
    HUAWEI(
        "Huawei and Honor",
        setOf("huawei", "honor"),
        listOf(
            ComponentName(
                "com.huawei.systemmanager",
                "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            ),
        ),
    ),
    ;

    companion object {
        fun forThisDevice(): OemBackgroundGuide? {
            val maker = Build.MANUFACTURER.lowercase(Locale.ROOT)
            return entries.firstOrNull { maker in it.makers }
        }
    }
}
