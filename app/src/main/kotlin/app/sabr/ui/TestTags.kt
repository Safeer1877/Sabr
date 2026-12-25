package app.sabr.ui

object TestTags {
    const val ONBOARDING_TURN_ON = "onboarding_turn_on"
    const val HOME_STATUS = "home_status"
    const val HOME_TURN_OFF = "home_turn_off"
    const val COOLDOWN_TIMER = "cooldown_timer"
    const val COOLDOWN_STAY = "cooldown_stay"
    const val COOLDOWN_CONFIRM = "cooldown_confirm"
    const val VERSE = "verse"
    const val TASBIH = "tasbih"
    const val SETUP_CARD = "setup_card"
    const val GUARD_OPEN = "guard_open"
    const val SETTINGS_OPEN = "settings_open"
    const val CITY_FIELD = "city_field"
    const val GUARD_SHORT_VIDEOS = "guard_short_videos"
    const val BEADS = "beads"
    const val DHIKR_OPEN = "dhikr_open"
    const val REASONS = "reasons"
    const val DIARY_TEXT = "diary_text"
    const val DIARY_SAVE = "diary_save"
    const val LOOK_OPEN = "look_open"

    const val QURAN_READ = "quran_read"
    const val HADITH_ASK = "hadith_ask"
    const val READER = "reader"
    const val QURAN_WAY = "quran_way"
    const val READER_LOOK = "reader_look"
    const val PAGE_READ = "page_read"
    const val FIND_FIELD = "find_field"
    const val MOMENT = "moment"
    const val MOMENT_OPEN = "moment_open"

    fun light(name: String): String = "light_$name"

    fun tab(name: String): String = "tab_$name"
}
