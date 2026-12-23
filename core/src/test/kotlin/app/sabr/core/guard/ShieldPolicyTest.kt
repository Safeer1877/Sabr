package app.sabr.core.guard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShieldPolicyTest {

    private val window = ScreenRegion(0, 0, 1_000, 2_000)

    @Test
    fun `strict covers everything standard covers, and off covers nothing`() {
        for (step in 0..100) {
            val score = ImageScore(gore = 0f, explicit = step / 100f, safe = 1 - step / 100f)
            assertFalse(ShieldPolicy.shouldCover(ShieldLevel.OFF, score))
            if (ShieldPolicy.shouldCover(ShieldLevel.STANDARD, score)) {
                assertTrue(ShieldPolicy.shouldCover(ShieldLevel.STRICT, score))
            }
        }
        assertTrue(ShieldPolicy.shouldCover(ShieldLevel.STANDARD, ImageScore(0f, 0.95f, 0.05f)))
        assertFalse(ShieldPolicy.shouldCover(ShieldLevel.STANDARD, ImageScore(0f, 0.6f, 0.4f)))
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
