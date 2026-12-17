package app.sabr.system

import android.content.pm.PackageManager

class BypassAppDetector(private val packageManager: PackageManager) {

    fun installed(): List<BypassApp> = BypassApp.entries.filter { app -> isInstalled(app.packageName) }

    private fun isInstalled(packageName: String): Boolean = packageManager.getLaunchIntentForPackage(packageName) != null
}

enum class BypassApp(val packageName: String, val displayName: String) {
    TOR_BROWSER("org.torproject.torbrowser", "Tor Browser"),
    TOR_BROWSER_ALPHA("org.torproject.torbrowser_alpha", "Tor Browser Alpha"),
    ORBOT("org.torproject.android", "Orbot"),
    ORFOX("info.guardianproject.orfox", "Orfox"),
    OPERA("com.opera.browser", "Opera"),
    OPERA_BETA("com.opera.browser.beta", "Opera Beta"),
    OPERA_GX("com.opera.gx", "Opera GX"),
    ALOHA("com.aloha.browser", "Aloha"),
    PSIPHON("com.psiphon3", "Psiphon"),
    PSIPHON_PRO("com.psiphon3.subscription", "Psiphon Pro"),
    CLOUDFLARE_WARP("com.cloudflare.onedotonedotonedotone", "1.1.1.1 + WARP"),
    NEXTDNS("com.nextdns.app", "NextDNS"),
    ADGUARD("com.adguard.android", "AdGuard"),
    INTRA("app.intra", "Intra"),
}
