package app.sabr.core.guard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Runs against the rule files that ship in the app, so a mistake in the data fails here. */
class GuardRulesTest {

    private val rules = ShortVideoRules.parse(asset("short-video.txt"))
    private val terms = SearchTerms.parse(asset("search-terms.txt"))

    @Test
    fun `short video screens are recognised and the rest of the app is not`() {
        assertTrue(rules.matches("com.instagram.android", screen(ids = setOf("clips_viewer_view_pager"))))
        assertTrue(rules.matches("com.google.android.youtube", screen(ids = setOf("reel_watch_player"))))
        assertTrue(rules.matches("com.facebook.katana", screen(selectedLabels = setOf("Reels"))))
        assertTrue(rules.matches("com.zhiliaoapp.musically", screen()))
        assertTrue(rules.matches("com.facebook.katana", screen(selectedLabels = setOf("ريلز"))))
        assertTrue(rules.isWholeApp("com.zhiliaoapp.musically"))
        assertFalse(rules.isWholeApp("com.instagram.android"))
        assertFalse(rules.matches("com.instagram.android", screen(ids = setOf("feed_tab", "row_feed_photo_imageview"))))
        assertFalse(rules.matches("com.google.android.youtube", screen(ids = setOf("watch_player"))))
        assertFalse(rules.matches("com.whatsapp", screen(ids = setOf("clips_viewer_view_pager"))))
    }

    @Test
    fun `short video pages on the web are recognised on any subdomain`() {
        listOf(
            "m.youtube.com/shorts/abc",
            "https://www.instagram.com/reels/",
            "instagram.com/reel/xyz?a=b",
            "www.tiktok.com/@x",
        ).forEach {
            assertTrue(it, rules.matchesAddress(WebAddress.parse(it)!!))
        }
        listOf("youtube.com/watch?v=shorts", "instagram.com/reelsfan", "nottiktok.com", "youtube.com").forEach {
            assertFalse(it, rules.matchesAddress(WebAddress.parse(it)!!))
        }
    }

    @Test
    fun `address bars are read without mistaking a search for a site`() {
        assertEquals(WebAddress("example.com", "a/b"), WebAddress.parse("https://user@Example.com:8080/A/b/?q=1#x"))
        assertEquals(WebAddress("example.com", ""), WebAddress.parse("example.com"))
        listOf("", "how to pray fajr", "sabr", "Search or type URL").forEach { assertNull(it, WebAddress.parse(it)) }
    }

    @Test
    fun `the search inside a results page is read`() {
        assertEquals("fajr time", WebAddress.searchIn("google.com/search?hl=en&q=fajr+time#top"))
        assertEquals("a b", WebAddress.searchIn("duckduckgo.com/?q=a%20b"))
        assertEquals("fajr time", WebAddress.searchIn("fajr time"))
        assertEquals("100%", WebAddress.searchIn("example.com/?q=100%"))
        assertEquals("", WebAddress.searchIn("example.com/page"))
    }

    @Test
    fun `someone looking for help is never turned away`() {
        listOf("free porn", "PORN", "pórn videos").forEach { assertTrue(it, terms.isExplicitSearch(it)) }
        listOf(
            "how to stop watching porn",
            "is porn haram",
            "porn addiction help",
            "tawbah after porn",
            "quit porn islam",
            "middlesex hospital",
            "essex university",
            "breast cancer symptoms",
            "fajr time lahore",
        ).forEach { assertFalse(it, terms.isExplicitSearch(it)) }
    }

    private fun screen(ids: Set<String> = emptySet(), selectedLabels: Set<String> = emptySet()) = object : ScreenQuery {
        override fun shows(viewId: String) = viewId in ids
        override fun isSelected(viewId: String) = false
        override fun isSelectedLabel(label: String) = label in selectedLabels
    }

    private fun asset(name: String): String = File("../app/src/main/assets/guard/$name").readText()
}
