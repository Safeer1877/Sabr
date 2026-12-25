package app.sabr.core.protection

import app.sabr.core.cooldown.Cooldown
import app.sabr.core.guard.ShieldLevel

/** What should stay away, besides the websites, which are guarded in any case. */
enum class Care { PICTURES, SCROLLING }

/** The answers given when protection is turned on for the first time. */
data class Beginning(
    val cares: Set<Care> = emptySet(),
    val waitMinutes: Int = Cooldown.MINIMUM_MINUTES,
) {
    /** Adds what was chosen to [settings]. It only ever makes protection stronger. */
    fun strengthen(settings: ProtectionSettings): ProtectionSettings {
        val guard = settings.guard
        val isAboutPictures = Care.PICTURES in cares
        return settings.copy(
            cooldownMinutes = maxOf(settings.cooldownMinutes, waitMinutes),
            guard = guard.copy(
                hideShortVideos = guard.hideShortVideos || Care.SCROLLING in cares,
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
