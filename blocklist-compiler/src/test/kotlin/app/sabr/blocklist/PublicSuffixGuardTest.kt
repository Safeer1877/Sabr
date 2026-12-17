package app.sabr.blocklist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PublicSuffixGuardTest {

    private val suffixes = PublicSuffixList.parse("com\ncz\nco.cz\nio\nngrok.io\nhu\nsex.hu\n")

    private fun guard(decisions: String) = PublicSuffixGuard(suffixes, PublicSuffixGuard.parseDecisions(decisions))

    @Test
    fun `a public suffix without a decision fails the build and names every such entry`() {
        val error = assertThrows(PublicSuffixException::class.java) {
            guard("").apply("adult", listOf("adult.example", "co.cz", "sex.hu"))
        }
        assertTrue(error.message!!, error.message!!.contains("co.cz") && error.message!!.contains("sex.hu"))
    }

    @Test
    fun `dropped suffixes are left out and ordinary entries pass through`() {
        val result = guard("drop adult co.cz").apply("adult", listOf("adult.example", "co.cz", "shop.co.cz"))
        assertEquals(listOf("adult.example", "shop.co.cz"), result.domains)
        assertEquals(listOf("co.cz"), result.dropped)
    }

    @Test
    fun `kept suffixes stay in the list`() {
        val result = guard("keep bypass ngrok.io").apply("bypass", listOf("ngrok.io", "dns.example"))
        assertEquals(listOf("ngrok.io", "dns.example"), result.domains)
        assertEquals(listOf("ngrok.io"), result.kept)
    }

    @Test
    fun `a decision applies only to its own category`() {
        assertThrows(PublicSuffixException::class.java) {
            guard("keep bypass ngrok.io").apply("adult", listOf("ngrok.io"))
        }
    }

    @Test
    fun `a decision for a name that is not a public suffix is refused`() {
        assertThrows(PublicSuffixException::class.java) { guard("drop adult example.co.cz") }
    }

    @Test
    fun `a decision for an unknown category is refused`() {
        assertThrows(PublicSuffixException::class.java) { guard("drop adlt co.cz") }
    }

    @Test
    fun `deciding the same entry twice is refused`() {
        assertThrows(PublicSuffixException::class.java) { guard("drop adult co.cz\nkeep adult co.cz") }
    }

    @Test
    fun `malformed decision lines are refused`() {
        listOf("block adult co.cz", "drop co.cz", "drop adult co.cz extra", "drop adult bad..name").forEach { line ->
            assertThrows(line, PublicSuffixException::class.java) { PublicSuffixGuard.parseDecisions(line) }
        }
    }

    @Test
    fun `comments and blank lines are ignored`() {
        val decisions = PublicSuffixGuard.parseDecisions("# heading\n\ndrop adult CO.CZ   # reason\n")
        assertEquals(listOf(SuffixDecision(SuffixAction.DROP, "adult", "co.cz")), decisions)
    }

    @Test
    fun `the repository decisions file is well formed`() {
        val file = File("../blocklists/curated/${PublicSuffixGuard.DECISIONS_FILE}")
        val decisions = PublicSuffixGuard.parseDecisions(file.readText())
        assertTrue(decisions.isNotEmpty())
        assertTrue(decisions.all { it.category in BlocklistCompiler.CATEGORIES })
    }
}
