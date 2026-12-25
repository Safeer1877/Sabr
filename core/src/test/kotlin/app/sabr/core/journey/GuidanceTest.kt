package app.sabr.core.journey

import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.NightWindow
import app.sabr.core.protection.ProtectionPolicy
import app.sabr.core.protection.ProtectionSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class GuidanceTest {

    private val settings = ProtectionSettings.protectedDefaults(0)
    private val night = GuardSettings(night = NightWindow(1_350, 270), pausedApps = setOf("com.example.app"))

    private fun journey(hour: Int, trigger: Trigger?, times: Int = 4, kind: MomentKind = MomentKind.OVERCAME) =
        (1..times).fold(Journey()) { journey, day ->
            journey.with(Moment(Instant.parse("2026-03-0${day}T00:00:00Z").plusSeconds(hour * 3_600L), kind, trigger))
        }

    private val now = Instant.parse("2026-03-10T00:00:00Z")

    private fun suggest(journey: Journey, settings: ProtectionSettings = this.settings) =
        Guidance.suggest(journey, settings, ZoneOffset.UTC, now)

    @Test
    fun `nothing is suggested without a real pattern`() {
        assertNull(suggest(Journey()))
        assertNull(suggest(journey(23, Trigger.SCROLLING, times = 2)))
    }

    @Test
    fun `each pattern leads to the help that fits, and never to what is already on`() {
        assertEquals(Suggestion.HIDE_SHORT_VIDEOS, suggest(journey(10, Trigger.SCROLLING)))
        assertEquals(Suggestion.NIGHT_GUARD, suggest(journey(23, Trigger.ALONE)))
        assertEquals(Suggestion.ALLY, suggest(journey(23, Trigger.ALONE), settings.copy(guard = night)))
        assertNull(
            suggest(journey(10, Trigger.SCROLLING), settings.copy(guard = GuardSettings(hideShortVideos = true))),
        )
    }

    @Test
    fun `turning focus off again and again suggests a longer wait`() {
        val loosened = journey(10, null, times = 2, kind = MomentKind.LOOSENED)
        assertEquals(Suggestion.LONGER_WAIT, suggest(loosened))
        assertNull(suggest(loosened, settings.copy(cooldownMinutes = 30)))
    }

    @Test
    fun `someone who only needed a site is not told that something is hard for them`() {
        assertEquals(Pattern(null, null), journey(23, Trigger.NEEDS_SITE, 9).pattern(ZoneOffset.UTC, now))
    }

    @Test
    fun `what is suggested never weakens protection`() {
        assertTrue(!ProtectionPolicy.weakens(settings, settings.copy(guard = night.copy(hideShortVideos = true))))
        assertTrue(!ProtectionPolicy.weakens(settings, settings.copy(cooldownMinutes = 15)))
    }
}
