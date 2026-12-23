package app.sabr.ui

object TestTags {
    const val ONBOARDING_CONSENT = "onboarding_consent"
    const val ONBOARDING_TURN_ON = "onboarding_turn_on"
    const val HOME_STATUS = "home_status"
    const val HOME_TURN_OFF = "home_turn_off"
    const val COOLDOWN_TIMER = "cooldown_timer"
    const val COOLDOWN_STAY = "cooldown_stay"
    const val COOLDOWN_CONFIRM = "cooldown_confirm"
    const val VERSE = "verse"
    const val TASBIH = "tasbih"
    const val SETUP_CARD = "setup_card"
    const val SETTINGS_OPEN = "settings_open"
    const val CITY_FIELD = "city_field"
    const val GUARD_SHORT_VIDEOS = "guard_short_videos"

    fun tab(name: String): String = "tab_$name"
}
