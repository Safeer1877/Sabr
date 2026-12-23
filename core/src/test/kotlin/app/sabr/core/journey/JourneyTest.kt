package app.sabr.core.journey

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class JourneyTest {

    private val lateNight = Instant.parse("2026-03-01T23:30:00Z")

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

    @Test
    fun `a pattern is only named when the user's own notes really show one`() {
        fun journey(vararg triggers: Trigger) = triggers.foldIndexed(Journey()) { index, journey, trigger ->
            journey.with(Moment(lateNight.plusSeconds(index.toLong()), MomentKind.OVERCAME, trigger))
        }
        assertEquals(Pattern(null, null), journey(Trigger.ALONE, Trigger.ALONE, Trigger.ALONE).pattern(ZoneOffset.UTC))
        assertEquals(
            Pattern(DayPart.LATE_NIGHT, Trigger.ALONE),
            journey(Trigger.ALONE, Trigger.ALONE, Trigger.ALONE, Trigger.SAD).pattern(ZoneOffset.UTC),
        )
        assertNull(journey(Trigger.ALONE, Trigger.ALONE, Trigger.SAD, Trigger.SAD).pattern(ZoneOffset.UTC).trigger)
    }

    @Test
    fun `old moments fall off the end instead of growing forever`() {
        val journey = (0L..600L).fold(
            Journey(),
        ) { journey, second -> journey.with(Moment(Instant.ofEpochSecond(second), MomentKind.OVERCAME)) }
        assertEquals(Journey.MAX_MOMENTS, journey.moments.size)
        assertEquals(600L, journey.moments.last().at.epochSecond)
    }
}
