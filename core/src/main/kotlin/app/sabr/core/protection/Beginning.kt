package app.sabr.core.protection

import app.sabr.core.cooldown.Cooldown
import app.sabr.core.guard.ShieldLevel

/** What someone hopes for from Sabr. Each answer sets something up, so that nobody has to look for it. */
enum class Hope { PICTURES, SCROLLING, PRAYER, QURAN }

/** The answers of the welcome. */
data class Beginning(
    val wishes: Set<Hope> = emptySet(),
    val waitMinutes: Int = Cooldown.MINIMUM_MINUTES,
) {
    /** Adds what was wished for to [settings]. It only ever makes protection stronger. */
    fun strengthen(settings: ProtectionSettings): ProtectionSettings {
        val guard = settings.guard
        val isAboutPictures = Hope.PICTURES in wishes
        return settings.copy(
            cooldownMinutes = maxOf(settings.cooldownMinutes, waitMinutes),
            guard = guard.copy(
                hideShortVideos = guard.hideShortVideos || Hope.SCROLLING in wishes,
                checkBrowsers = guard.checkBrowsers || isAboutPictures,
                shieldLevel = if (isAboutPictures) {
                    maxOf(
                        guard.shieldLevel,
                        ShieldLevel.STANDARD,
                    )
                } else {
                    guard.shieldLevel
                },
            ),
        )
    }
}
