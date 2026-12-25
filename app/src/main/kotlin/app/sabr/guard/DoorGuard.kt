package app.sabr.guard

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.net.toUri
import app.sabr.R
import app.sabr.core.guard.Door

/**
 * Closes the pages of Android on which Sabr could be switched off or removed within seconds, if the user
 * asked for that. Turning the switch in Guard off opens them again, after the same wait as everything else
 * that makes Sabr weaker, so nobody is ever locked in (invariants S2 and N1).
 */
class DoorGuard(private val service: AccessibilityService, private val main: Handler) {

    private val systemPages: Set<String> by lazy { service.systemPages() }
    private val door: Door by lazy {
        Door(
            names = setOf(service.getString(R.string.app_name), service.getString(R.string.guard_service_label)),
            serviceDescription = service.getString(R.string.guard_service_description),
            words = systemPages.flatMapTo(HashSet(), service::wordsOf) + service.ownWords(),
        )
    }
    private var lastClosedAt = -SAME_VISIT_MILLIS

    fun closeIfAtDoor(root: AccessibilityNodeInfo, packageName: String): Boolean {
        if (packageName !in systemPages || !door.isAt(ScreenReader(root, packageName).texts())) return false
        val now = SystemClock.elapsedRealtime()
        val sinceLast = now - lastClosedAt
        if (sinceLast < SETTLE_MILLIS) return true
        lastClosedAt = now
        // Stepping back answers a question with no. If the page is still there, only Home leaves it.
        val isStuck = sinceLast < SAME_VISIT_MILLIS
        main.post {
            service.performGlobalAction(
                if (isStuck) AccessibilityService.GLOBAL_ACTION_HOME else AccessibilityService.GLOBAL_ACTION_BACK,
            )
        }
        main.postDelayed({ service.startActivity(PauseActivity.doorIntent(service)) }, REASON_MILLIS)
        return true
    }

    private companion object {
        const val SETTLE_MILLIS = 1_000L
        const val SAME_VISIT_MILLIS = 6_000L
        const val REASON_MILLIS = 250L
    }
}

/** The apps that show such pages. They have other names on other makes, so the phone is asked. */
private fun Context.systemPages(): Set<String> {
    val own = "package:$packageName".toUri()
    return listOf(
        Intent(Settings.ACTION_SETTINGS),
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, own),
        Intent(Intent.ACTION_DELETE, own),
    ).mapNotNullTo(HashSet()) {
        packageManager.resolveActivity(it, 0)?.activityInfo?.packageName
    } + VPN_DIALOGS + SAMSUNG_ACCESSIBILITY
}

/** What the phone itself writes there, in the language it is set to. */
@SuppressLint("DiscouragedApi")
private fun Context.wordsOf(systemApp: String): List<String> = runCatching {
    val texts = packageManager.getResourcesForApplication(systemApp)
    wordNames.map { texts.getIdentifier(it, "string", systemApp) }.filter { it != 0 }.map(texts::getString)
}.getOrDefault(emptyList())

private fun Context.ownWords(): Set<String> =
    Door.parseWords(assets.open("guard/door.txt").bufferedReader().use { it.readText() })

private const val VPN_DIALOGS = "com.android.vpndialogs"
private const val SAMSUNG_ACCESSIBILITY = "com.samsung.accessibility"
private val wordNames = listOf(
    "force_stop",
    "uninstall_text",
    "clear_user_data_text",
    "uninstall_application_text",
    "uninstall_application_text_all_users",
    "disconnect",
)
