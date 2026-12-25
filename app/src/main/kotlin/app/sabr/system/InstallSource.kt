package app.sabr.system

import android.content.Context
import android.content.pm.PackageInstaller
import android.os.Build

/**
 * How this copy of Sabr came onto the phone. From Android 13 on, an app that was installed from a file may
 * not use accessibility until the user allows "restricted settings" for it on its App info page. Android
 * says so only as "access was denied", so Sabr has to know beforehand and show the way.
 */
object InstallSource {
    fun needsTrust(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val source = runCatching {
            context.packageManager.getInstallSourceInfo(context.packageName).packageSource
        }.getOrNull()
        return source == PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE ||
            source == PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE
    }

    /** Whether this Android knows restricted settings at all. */
    val canRestrict: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
}
