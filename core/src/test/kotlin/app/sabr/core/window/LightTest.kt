package app.sabr.core.window

import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalTime
import kotlin.math.pow

class LightTest {

    @Test
    fun `text can be read on every part of the sky in every light`() = Light.entries.forEach { light ->
        val c = light.colors
        val skies = listOf(c.skyTop, c.skyMiddle, c.skyBottom).flatMap { sky ->
            listOf(sky, blend(sky, c.cloudOne), blend(sky, c.cloudTwo))
        }
        for ((name, text) in listOf("ink" to c.ink, "soft ink" to c.inkSoft, "alarm" to c.alarm)) {
            skies.forEach { sky -> readable("$light $name on ${Integer.toHexString(sky)}", text, sky) }
        }
    }

    @Test
    fun `text can be read on the ground and on buttons in every light`() = Light.entries.forEach { light ->
        val c = light.colors
        readable("$light ground", c.groundInk, c.ground)
        readable("$light alarm on ground", c.alarm, c.ground)
        readable("$light button", c.onInk, c.ink)
        // On the ground a button is filled with its ink and written on in the colour of the ground.
        readable("$light button on ground", c.ground, c.groundInk)
    }

    @Test
    fun `the light follows the last prayer that has begun`() {
        fun at(hour: Long) = Instant.ofEpochSecond(hour * 3_600)
        val times = PrayerName.entries.mapIndexed { index, name -> PrayerTime(name, at(5L + index * 3)) }

        assertNull(Light.of(times, at(4)))
        assertEquals(Light.FAJR, Light.of(times, at(5)))
        assertEquals(Light.DUHA, Light.of(times, at(9)))
        assertEquals(Light.DUHA, Light.of(times, at(12)))
        assertEquals(Light.ASR, Light.of(times, at(14)))
        assertEquals(Light.MAGHRIB, Light.of(times, at(17)))
        assertEquals(Light.ISHA, Light.of(times, at(23)))
    }

    @Test
    fun `without a city the clock decides, and the night belongs to Isha`() {
        assertEquals(Light.ISHA, Light.of(LocalTime.of(2, 0)))
        assertEquals(Light.FAJR, Light.of(LocalTime.of(5, 30)))
        assertEquals(Light.DUHA, Light.of(LocalTime.NOON))
        assertEquals(Light.ISHA, Light.of(LocalTime.of(23, 0)))
    }

    private fun readable(what: String, text: Int, behind: Int) {
        val lights = listOf(luminance(text), luminance(behind)).sorted()
        val contrast = (lights[1] + 0.05) / (lights[0] + 0.05)
        assertTrue("$what has a contrast of only $contrast", contrast >= 4.5)
    }

    private fun blend(one: Int, other: Int): Int = listOf(16, 8, 0).sumOf { shift ->
        (((one shr shift) and 0xFF) + ((other shr shift) and 0xFF)) / 2 shl shift
    }

    private fun luminance(colour: Int): Double = listOf(
        16 to 0.2126,
        8 to 0.7152,
        0 to 0.0722,
    ).sumOf { (shift, weight) ->
        val value = ((colour shr shift) and 0xFF) / 255.0
        weight * if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
    }
}
