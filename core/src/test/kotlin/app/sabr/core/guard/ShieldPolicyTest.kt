package app.sabr.core.guard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShieldPolicyTest {

    private val window = ScreenRegion(0, 0, 1_000, 2_000)

    private fun score(explicit: Float, gore: Float = 0f) = ImageScore(gore, explicit, 1 - explicit - gore)

    private fun covers(level: ShieldLevel, explicit: Float, second: Float?) =
        ShieldPolicy.shouldCover(level, score(explicit)) { second }

    @Test
    fun `strict covers everything standard covers, and off covers nothing`() {
        for (first in 0..100) {
            for (second in 0..100 step 5) {
                assertFalse(covers(ShieldLevel.OFF, first / 100f, second / 100f))
                if (covers(ShieldLevel.STANDARD, first / 100f, second / 100f)) {
                    assertTrue(covers(ShieldLevel.STRICT, first / 100f, second / 100f))
                }
            }
        }
    }

    @Test
    fun `certain alone, in doubt together`() {
        assertTrue(covers(ShieldLevel.STANDARD, 0.95f, second = 0f))
        assertTrue(covers(ShieldLevel.STANDARD, 0.2f, second = 0.6f))
        assertFalse(covers(ShieldLevel.STANDARD, 0.85f, second = 0.1f))
    }

    @Test
    fun `the slow second model is asked only when there is a doubt`() {
        for (explicit in listOf(0.01f, 0.95f)) {
            ShieldPolicy.shouldCover(
                ShieldLevel.STANDARD,
                score(explicit),
            ) { throw AssertionError("asked at $explicit") }
        }
    }

    @Test
    fun `without the second model the first one decides alone`() {
        assertTrue(covers(ShieldLevel.STANDARD, 0.8f, second = null))
        assertFalse(covers(ShieldLevel.STANDARD, 0.7f, second = null))
    }

    @Test
    fun `gore is covered in strict only`() {
        val gore = score(explicit = 0f, gore = 0.9f)
        assertTrue(ShieldPolicy.shouldCover(ShieldLevel.STRICT, gore) { 0f })
        assertFalse(ShieldPolicy.shouldCover(ShieldLevel.STANDARD, gore) { 0f })
    }

    @Test
    fun `after a find Sabr is careful for a minute, and never looser than was chosen`() {
        val alertness = Alertness()
        assertEquals(ShieldLevel.STANDARD, alertness.level(ShieldLevel.STANDARD, 0))
        alertness.onFound(1_000)
        assertEquals(ShieldLevel.STRICT, alertness.level(ShieldLevel.STANDARD, 60_000))
        assertEquals(ShieldLevel.OFF, alertness.level(ShieldLevel.OFF, 60_000))
        assertEquals(ShieldLevel.STANDARD, alertness.level(ShieldLevel.STANDARD, 61_000))
    }

    @Test
    fun `a tall video is also looked at in squares that reach both ends`() {
        val views = RegionPlanner.views(window, window)
        assertEquals(window, views.first())
        assertTrue(views.drop(1).all { it.width == it.height && window.contains(it) })
        assertEquals(window.top to window.bottom, views[1].top to views.last().bottom)
        val square = ScreenRegion(0, 0, 900, 1_000)
        assertEquals(listOf(square), RegionPlanner.views(square, window))
    }

    @Test
    fun `what was seen takes the place of what the app named`() {
        val seen = ScreenRegion(0, 100, 1_000, 900)
        val named = ScreenRegion(0, 90, 1_000, 910)
        val elsewhere = ScreenRegion(0, 1_200, 400, 1_600)
        assertEquals(listOf(seen, elsewhere), RegionPlanner.combine(listOf(named, elsewhere), listOf(seen), 100))
    }

    @Test
    fun `pictures that touch are judged one by one`() {
        val both = ScreenRegion(0, 100, 500, 1_100)
        val upper = ScreenRegion(0, 100, 500, 600)
        val lower = ScreenRegion(0, 600, 500, 1_100)
        val parts = listOf(upper, lower)
        assertEquals(parts, RegionPlanner.combine(parts, listOf(both), 100))
        // A part that is not known, or too small to be looked at, must not slip through.
        assertEquals(listOf(both, upper), RegionPlanner.combine(listOf(upper), listOf(both), 100))
        assertEquals(listOf(both, upper, upper), RegionPlanner.combine(listOf(upper, upper), listOf(both), 100))
        assertEquals(listOf(both) + parts, RegionPlanner.combine(parts, listOf(both), 501))
        val many = parts + List(RegionPlanner.MAX_REGIONS) { ScreenRegion(500, it * 100, 600, it * 100 + 100) }
        assertTrue(both in RegionPlanner.combine(many, listOf(both), 100))
    }

    @Test
    fun `what is hidden already is not asked about again`() {
        val cover = ScreenRegion(0, 100, 500, 600)
        val within = ScreenRegion(20, 120, 480, 580)
        val larger = ScreenRegion(0, 100, 500, 1_100)
        val open = ScreenRegion(0, 1_200, 500, 1_700)
        assertEquals(listOf(larger, open), RegionPlanner.open(listOf(cover, within, larger, open), listOf(cover)))
        assertEquals(listOf(cover), RegionPlanner.open(listOf(cover), emptyList()))
    }

    @Test
    fun `a cover stays through one harmless moment of a video, but not through two`() {
        val lingering = Lingering()
        val video = ScreenRegion(0, 100, 1_000, 900)
        assertEquals(listOf(video), lingering.keep(listOf(video), listOf(video), emptyList()))
        assertEquals(emptyList<ScreenRegion>(), lingering.keep(listOf(video), listOf(video), listOf(video)))
        assertEquals(listOf(video), lingering.keep(listOf(video), listOf(video), emptyList()))
        assertEquals(emptyList<ScreenRegion>(), lingering.keep(listOf(video), listOf(video), emptyList()))
        assertEquals(emptyList<ScreenRegion>(), lingering.keep(listOf(video), emptyList(), emptyList()))
    }

    @Test
    fun `pictures are clipped to the window, biggest first, without small or repeated ones`() {
        val big = ScreenRegion(-50, 100, 1_000, 900)
        val sameButInset = ScreenRegion(10, 110, 990, 890)
        val icon = ScreenRegion(0, 0, 40, 40)
        val second = ScreenRegion(0, 1_000, 500, 1_500)
        val plan = RegionPlanner.plan(window, listOf(icon, second, big, sameButInset, second), minimumSide = 100)
        assertEquals(listOf(ScreenRegion(0, 100, 1_000, 900), second), plan)
    }

    @Test
    fun `an app that exposes no pictures is still checked in tiles that cover the whole window`() {
        val plan = RegionPlanner.plan(window, emptyList(), minimumSide = 100)
        assertEquals(window.area, plan.sumOf { it.area })
        assertTrue(plan.all { window.contains(it) })
    }

    @Test
    fun `the plan never grows past its limit`() {
        val many = (0 until 60).map { ScreenRegion(it, it * 10, it + 120, it * 10 + 120) }
        assertTrue(RegionPlanner.plan(window, many, minimumSide = 100).size <= RegionPlanner.MAX_REGIONS)
    }
}
