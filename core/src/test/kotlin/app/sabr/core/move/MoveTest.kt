package app.sabr.core.move

import app.sabr.core.feed.HadithTaste
import app.sabr.core.feed.Signal
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.NightWindow
import app.sabr.core.guard.ShieldLevel
import app.sabr.core.journey.DayPart
import app.sabr.core.journey.Entry
import app.sabr.core.journey.Journey
import app.sabr.core.journey.Moment
import app.sabr.core.journey.MomentKind
import app.sabr.core.journey.Mood
import app.sabr.core.journey.Trigger
import app.sabr.core.practice.Habits
import app.sabr.core.practice.Practice
import app.sabr.core.practice.SavedKind
import app.sabr.core.practice.Step
import app.sabr.core.practice.Story
import app.sabr.core.prayer.AsrRule
import app.sabr.core.prayer.City
import app.sabr.core.prayer.MosqueTimes
import app.sabr.core.prayer.PrayerMethod
import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerSettings
import app.sabr.core.protection.ProtectionPolicy
import app.sabr.core.protection.ProtectionSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MoveTest {

    private val luggage = Luggage(
        practice = Practice().count(20_000, "subhanallah", 33, 40).change(20_001) { copy(pages = 4, hadMorning = true) }
            .toggleSaved(SavedKind.AYAH, 255, 5).readPage(1, 604).copy(lastAyah = 9, lastWord = 2, pageGoal = 2),
        journey = Journey(
            intention = "For Allah, and for my children. لله",
            moments = listOf(Moment(Instant.ofEpochMilli(1_000), MomentKind.OVERCAME, Trigger.ALONE)),
            entries = listOf(Entry(Instant.ofEpochMilli(2_000), Mood.GOOD, "First line\nsecond line")),
            isLocked = true,
        ),
        taste = HadithTaste().learn(setOf("patience"), Signal.CHOSEN, 20_000).toggleLike(65).see(65, 20_000),
        steadfast = Steadfast(NOW - 100 * DAY, stars = 130, writtenAtMillis = NOW - DAY),
        prayer = PrayerSettings(
            City("Al Madinah", "SA", 24.47, 39.61, "Asia/Riyadh"),
            PrayerMethod.UMM_AL_QURA,
            AsrRule.STANDARD,
            adjustments = mapOf(PrayerName.FAJR to 2),
            mosque = MosqueTimes(mapOf(PrayerName.ASR to 990), jumuah = 780),
        ),
        waitMinutes = 30,
        guard = GuardSettings(
            hideShortVideos = true,
            shieldLevel = ShieldLevel.STRICT,
            pausedApps = setOf("com.example.game"),
            night = NightWindow(1_320, 300),
            dayMinutes = 30,
        ),
    )

    @Test
    fun `everything arrives as it left, and only with the password`() {
        val file = MoveFile.seal(luggage.encode(), "صبر جميل 12")
        val opened = MoveFile.open(file, " صبر جميل 12 ") as Opened.Content
        assertEquals(luggage, Luggage.decode(opened.text))
        assertEquals(Opened.WrongPassword, MoveFile.open(file, "another one"))
        assertFalse("Nothing may be readable from outside", String(file, Charsets.ISO_8859_1).contains("practice"))
        assertFalse(file.contentEquals(MoveFile.seal(luggage.encode(), "صبر جميل 12")))
    }

    @Test
    fun `a file that was changed or is not from Sabr is refused`() {
        val file = MoveFile.seal("text", "password")
        listOf(12, file.lastIndex).forEach { place ->
            val changed = file.copyOf().also { it[place] = (it[place] + 1).toByte() }
            assertEquals("byte $place", Opened.WrongPassword, MoveFile.open(changed, "password"))
        }
        listOf(ByteArray(0), ByteArray(500), file.copyOf(30)).forEach {
            assertEquals(Opened.Unknown, MoveFile.open(it, "password"))
        }
        assertNull(Luggage.decode("something else"))
        assertEquals(Luggage(waitMinutes = 9), Luggage.decode("sabr-move-1\npractice ???\nwait 9\nlater 1 2 3"))
    }

    /** The iPhone's tests open the same file. If this one changes, the two no longer understand each other. */
    @Test
    fun `a file from an earlier Sabr is opened`() {
        val bytes = checkNotNull(javaClass.getResourceAsStream("/move/preview-9.sabr")).readBytes()
        assertEquals(luggage, Luggage.decode((MoveFile.open(bytes, "sabr jamil 12") as Opened.Content).text))
    }

    @Test
    fun `protection only becomes stronger`() {
        val mine = ProtectionSettings.protectedDefaults(NOW).copy(
            guard = GuardSettings(checkBrowsers = true, night = NightWindow(1_350, 270), dayMinutes = 60),
        )
        val joined = luggage.strengthen(mine, NOW)
        assertFalse(ProtectionPolicy.weakens(mine, joined))
        assertEquals(NOW - 100 * DAY, joined.protectedSinceEpochMillis)
        assertEquals(30, joined.cooldownMinutes)
        assertEquals(30, joined.guard.dayMinutes)
        assertEquals(NightWindow(1_350, 270), joined.guard.night)
        assertTrue(joined.guard.hideShortVideos && joined.guard.checkBrowsers && !joined.guard.pauseAtPrayer)
        assertEquals(joined, luggage.strengthen(joined, NOW))
        val off = mine.copy(isOn = false)
        assertEquals("the days begin when focus is on", NOW, luggage.strengthen(off, NOW).protectedSinceEpochMillis)
        assertFalse(luggage.strengthen(off, NOW).isOn)
    }

    @Test
    fun `the stars go on counting, and are never fewer than before`() {
        val stars = checkNotNull(luggage.stars(mine = 3, NOW))
        val settings = luggage.strengthen(ProtectionSettings.protectedDefaults(NOW), NOW)
        assertEquals(131, stars.total(settings, NOW))
        assertEquals(141, stars.total(settings, NOW + 10 * DAY))
        assertNull(luggage.stars(mine = 200, NOW))
    }

    @Test
    fun `what was on this phone is joined with what comes, and twice is the same as once`() {
        val here = Practice().count(20_001, "subhanallah", 10).visit(20_002).copy(lastAyah = 40)
        val joined = here.joined(luggage.practice)
        assertEquals(setOf(20_000L, 20_001L, 20_002L), joined.days.keys)
        assertEquals(43, joined.totalOf("subhanallah"))
        assertEquals(4, joined.on(20_001).pages)
        assertEquals(40, joined.lastAyah)
        assertEquals(joined, joined.joined(luggage.practice))

        val journey = Journey(entries = listOf(Entry(Instant.ofEpochMilli(9_000), Mood.CALM, "Here")))
        val both = journey.joined(luggage.journey)
        assertEquals(2, both.entries.size)
        assertEquals(luggage.journey.intention, both.intention)
        assertEquals(both, both.joined(luggage.journey))

        val taste = HadithTaste().toggleLike(1).joined(luggage.taste)
        assertEquals(setOf(65, 1), taste.liked)
        assertEquals(taste, taste.joined(luggage.taste))
    }

    /** Whoever opens the file has already opened Sabr, so the new phone knows this day but no habits yet. */
    @Test
    fun `a new phone knows the habits of the old one`() {
        val old = Practice(habits = Habits().take(Step.PAGES, DayPart.EVENING, 20_000))
        val new = Practice().visit(20_001).run { copy(habits = habits.offer(Step.MOMENT, DayPart.MORNING, 20_001)) }
        val joined = new.joined(old).habits
        assertEquals(old.habits.weights, joined.weights)
        assertEquals(new.habits.offers, joined.offers)
        assertEquals(20_001L, joined.day)
    }

    /** The clock of a newer phone is finer than what the file keeps. */
    @Test
    fun `the file of this very phone brings nothing twice`() {
        val now = Instant.parse("2026-03-06T10:00:00.123456Z")
        val journey = Journey(
            moments = listOf(Moment(now, MomentKind.OVERCAME, Trigger.ALONE)),
            entries = listOf(Entry(now, Mood.GOOD, "One page")),
        )
        val joined = journey.joined(checkNotNull(Journey.decode(journey.encode())))
        assertEquals(1, joined.entries.size)
        assertEquals(1, joined.moments.size)
    }

    @Test
    fun `years that are only kept as a sum are not counted twice`() {
        val years = (0L until 2_000L).fold(Practice()) { practice, day -> practice.visit(day) }
        val here = Practice().visit(1_999).visit(2_000)
        val joined = here.joined(years)
        assertEquals(2_001, Story(joined, 2_000).daysCame)
        assertEquals(2_001, Story(joined.joined(years), 2_000).daysCame)
    }

    private companion object {
        const val DAY = 86_400_000L
        const val NOW = 1_800_000_000_000L
    }
}
