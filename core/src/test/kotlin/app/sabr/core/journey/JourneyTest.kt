package app.sabr.core.journey

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class JourneyTest {

    private val lateNight = Instant.parse("2026-03-01T23:30:00Z")
    private val soon = lateNight.plusSeconds(86_400)

    @Test
    fun `a journey survives storage, whatever the user writes`() {
        val journey = Journey().withIntention(
            "  For Allah, then\nmy children | رضا ",
        ).with(Moment(lateNight, MomentKind.OVERCAME, Trigger.ALONE))
            .with(Moment(lateNight.plusSeconds(60), MomentKind.SLIPPED))
        assertEquals(journey, Journey.decode(journey.encode()))
        assertEquals(1, journey.overcame)
    }

    @Test
    fun `a damaged line loses only that moment, and a foreign file is refused`() {
        val text = Journey().with(Moment(lateNight, MomentKind.OVERCAME)).encode()
        assertEquals(1, Journey.decode("$text\nnonsense\n5 UNKNOWN -")!!.moments.size)
        assertNull(Journey.decode("something else"))
        assertNull(Journey.decode(""))
    }

    private fun noted(vararg triggers: Trigger) = triggers.foldIndexed(Journey()) { index, journey, trigger ->
        journey.with(Moment(lateNight.plusSeconds(index.toLong()), MomentKind.OVERCAME, trigger))
    }

    @Test
    fun `what was hard long ago is not held against anyone`() {
        val journey = noted(Trigger.ALONE, Trigger.ALONE, Trigger.ALONE, Trigger.ALONE)
        assertEquals(Trigger.ALONE, journey.pattern(ZoneOffset.UTC, lateNight.plus(Duration.ofDays(60))).trigger)
        assertEquals(Pattern(null, null), journey.pattern(ZoneOffset.UTC, lateNight.plus(Duration.ofDays(120))))
    }

    @Test
    fun `a pattern is only named when the user's own notes really show one`() {
        assertEquals(
            Pattern(null, null),
            noted(Trigger.ALONE, Trigger.ALONE, Trigger.ALONE).pattern(ZoneOffset.UTC, soon),
        )
        assertEquals(
            Pattern(DayPart.LATE_NIGHT, Trigger.ALONE),
            noted(Trigger.ALONE, Trigger.ALONE, Trigger.ALONE, Trigger.SAD).pattern(ZoneOffset.UTC, soon),
        )
        assertNull(noted(Trigger.ALONE, Trigger.ALONE, Trigger.SAD, Trigger.SAD).pattern(ZoneOffset.UTC, soon).trigger)
    }

    @Test
    fun `old moments fall off the end instead of growing forever`() {
        val journey = (0L..600L).fold(
            Journey(),
        ) { journey, second -> journey.with(Moment(Instant.ofEpochSecond(second), MomentKind.OVERCAME)) }
        assertEquals(Journey.MAX_MOMENTS, journey.moments.size)
        assertEquals(600L, journey.moments.last().at.epochSecond)
    }

    @Test
    fun `a diary survives storage, and an empty page keeps its mood`() {
        val journey = Journey()
            .write(Entry(lateNight, Mood.LIGHT, " Prayed fajr\nwith my father | الحمد لله "))
            .write(Entry(lateNight.plusSeconds(5), Mood.HEAVY, ""))
            .with(Moment(lateNight, MomentKind.LOOSENED, Trigger.BORED))
        assertEquals(journey, Journey.decode(journey.encode()))
        assertEquals("Prayed fajr\nwith my father | الحمد لله", journey.entries.first().text)
    }

    @Test
    fun `a journey from before the diary is still read`() {
        val old = Journey().withIntention("For Allah").with(Moment(lateNight, MomentKind.OVERCAME))
        val text = old.encode().replaceFirst("sabr-journey-2", "sabr-journey-1")
        assertEquals(old, Journey.decode(text))
    }

    @Test
    fun `writing a page again replaces it, and removing it leaves the others`() {
        val first = Entry(lateNight, Mood.LOW, "one")
        val second = Entry(lateNight.plusSeconds(60), Mood.GOOD, "two")
        val journey = Journey().write(second).write(first).write(first.copy(text = "one more"))
        assertEquals(listOf("one more", "two"), journey.entries.map { it.text })
        assertEquals(listOf(second), journey.remove(journey.entries.first()).entries)
    }

    @Test
    fun `a memory is a page with words from exactly some time ago`() {
        val journey = Journey().write(Entry(lateNight, Mood.CALM, "a year ago"))
            .write(Entry(Instant.parse("2027-02-22T10:00:00Z"), Mood.CALM, ""))
        assertEquals("a year ago", journey.memory(LocalDate.parse("2027-03-01"), ZoneOffset.UTC)?.text)
        assertNull(journey.memory(LocalDate.parse("2027-03-02"), ZoneOffset.UTC))
    }
}
