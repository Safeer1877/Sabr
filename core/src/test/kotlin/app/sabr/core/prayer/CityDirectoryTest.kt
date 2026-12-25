package app.sabr.core.prayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId

/** Runs against the city list that ships in the app. */
class CityDirectoryTest {

    private val text = File("../app/src/main/assets/prayer/cities.tsv").readText()
    private val cities = CityDirectory(text)

    @Test
    fun `people find their city however they spell it`() {
        assertEquals("SA", cities.search("makkah").first().countryCode)
        assertEquals("SA", cities.search("Mecca").first().countryCode)
        assertEquals("PK", cities.search("lahore").first().countryCode)
        assertEquals("TR", cities.search("istanbul").first().countryCode)
        assertEquals("GB", cities.search("LONDON ").first().countryCode)
        assertTrue(cities.search("لاہور").any { it.countryCode == "PK" })
        assertTrue(cities.search("القاهرة").any { it.countryCode == "EG" })
        assertTrue(cities.search("").isEmpty())
    }

    @Test
    fun `the bundled spellings are folded the way a search is`() {
        text.lineSequence().drop(1).filter { it.isNotEmpty() }.forEach { line ->
            val (name, spellings) = line.split('\t')
            val folded = spellings.split('|').drop(1)
            assertEquals(line, folded, folded.map(CityDirectory::fold))
            assertEquals(line, CityDirectory.fold(name), folded.first())
        }
    }

    @Test
    fun `a point on the map becomes the city someone there would name`() {
        assertEquals("Lahore", cities.nearest(31.47, 74.41)?.name)
        assertEquals("London", cities.nearest(51.50, -0.09)?.name)
        assertEquals("SA", cities.nearest(21.42, 39.83)?.countryCode)
        assertNull("the middle of an ocean", cities.nearest(-40.0, -110.0))
    }

    @Test
    fun `the phone's time zone suggests nearby cities`() {
        assertEquals(setOf("Karachi", "Lahore"), cities.inTimeZone("Asia/Karachi", limit = 2).map { it.name }.toSet())
    }

    @Test
    fun `every city has a real time zone and position`() {
        assertTrue(cities.size > 20_000)
        ZoneId.getAvailableZoneIds().forEach { zone ->
            cities.inTimeZone(zone, limit = Int.MAX_VALUE).forEach {
                assertTrue("$it", it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0)
            }
        }
        assertEquals(cities.size, ZoneId.getAvailableZoneIds().sumOf { cities.inTimeZone(it, Int.MAX_VALUE).size })
    }
}
