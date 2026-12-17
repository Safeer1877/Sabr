package app.sabr.core.dns

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainNameTest {

    @Test
    fun `normalizes case and trailing root dot`() {
        assertEquals("www.example.com", DomainName.parse("WWW.Example.COM.")?.value)
    }

    @Test
    fun `converts unicode names to punycode`() {
        assertEquals("xn--bcher-kva.example", DomainName.parse("Bücher.example")?.value)
    }

    @Test
    fun `keeps existing punycode unchanged`() {
        assertEquals("xn--bcher-kva.example", DomainName.parse("XN--BCHER-KVA.example")?.value)
    }

    @Test
    fun `rejects empty, oversized and malformed names`() {
        assertNull(DomainName.parse(""))
        assertNull(DomainName.parse("."))
        assertNull(DomainName.parse("a..b"))
        assertNull(DomainName.parse("bad host.com"))
        assertNull(DomainName.parse("a".repeat(64) + ".com"))
        assertNull(DomainName.parse(List(130) { "ab" }.joinToString(".")))
    }

    @Test
    fun `lists self and every parent for suffix matching`() {
        val parents = DomainName.parse("a.b.example.com")!!.selfAndParents().toList()
        assertEquals(listOf("a.b.example.com", "b.example.com", "example.com", "com"), parents)
    }

    @Test
    fun `subdomain check does not match lookalike suffixes`() {
        val domain = DomainName.parse("notexample.com")!!
        assertFalse(domain.isSameOrSubdomainOf("example.com"))
        assertTrue(DomainName.parse("cdn.example.com")!!.isSameOrSubdomainOf("example.com"))
    }
}
