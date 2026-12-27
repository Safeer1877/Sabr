package app.sabr.guard

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.LocaleList
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.net.toUri
import app.sabr.R
import app.sabr.core.guard.Door
import app.sabr.system.Language
import app.sabr.system.Languages
import app.sabr.system.speaking

/**
 * Closes the pages of Android on which Sabr could be switched off or removed within seconds, if the user
 * asked for that. Turning the switch in Guard off opens them again, after the same wait as everything else
 * that makes Sabr weaker, so nobody is ever locked in (invariants S2 and N1).
 */
class DoorGuard(private val service: AccessibilityService, private val main: Handler) {

    private val systemPages: Set<String> by lazy { service.systemPages() }
    private var door: Door? = null
    private var languages: LocaleList? = null
    private var lastClosedAt = -SAME_VISIT_MILLIS
    private var owesReason = false

    fun closeIfAtDoor(root: AccessibilityNodeInfo, packageName: String): Boolean {
        if (packageName !in systemPages || !doorNow().isAt(ScreenReader(root, packageName).texts())) {
            onLeft()
            return false
        }
        val now = SystemClock.elapsedRealtime()
        val sinceLast = now - lastClosedAt
        if (sinceLast < SETTLE_MILLIS) return true
        lastClosedAt = now
        // Stepping back answers a question with no. If the page is still there, only Home leaves it.
        val isStuck = sinceLast < SAME_VISIT_MILLIS
        owesReason = !isStuck
        if (isStuck) {
            main.post { service.goHome() }
            giveReason(mayStepBackLate = true)
        } else {
            main.post { service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) }
        }
        return true
    }

    /**
     * Another page is open. Only now has the step back arrived, and the reason can follow. Opened any
     * sooner, the reason itself would be stepped out of on a busy phone.
     */
    fun onLeft() {
        if (!owesReason) return
        owesReason = false
        if (SystemClock.elapsedRealtime() - lastClosedAt < SAME_VISIT_MILLIS) giveReason(mayStepBackLate = false)
    }

    private fun giveReason(mayStepBackLate: Boolean) {
        main.postDelayed({ service.startActivity(PauseActivity.doorIntent(service, mayStepBackLate)) }, REASON_MILLIS)
    }

    /**
     * The pages of Android speak the language of the phone, which can be another one than Sabr's and can
     * change at any time. Known are all of them, so that the choice of a language never opens the door.
     */
    private fun doorNow(): Door {
        val now = Languages.ofPhone(service)
        door?.takeIf { languages == now }?.let { return it }
        val texts = Language.entries.map { service.speaking(LocaleList.forLanguageTags(it.tag)) }
        return Door(
            names = texts.flatMapTo(HashSet()) {
                listOf(it.getString(R.string.app_name), it.getString(R.string.guard_service_label))
            },
            descriptions = texts.mapTo(HashSet()) { it.getString(R.string.guard_service_description) },
            words = systemPages.flatMapTo(HashSet()) { service.wordsOf(it, now) } + service.ownWords(),
        ).also {
            door = it
            languages = now
        }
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
private fun Context.wordsOf(systemApp: String, languages: LocaleList): List<String> = runCatching {
    val texts = createPackageContext(systemApp, 0).speaking(languages).resources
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
