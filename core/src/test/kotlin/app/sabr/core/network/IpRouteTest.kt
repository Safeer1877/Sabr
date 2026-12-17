package app.sabr.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IpRouteTest {

    @Test
    fun `parses ipv4 and ipv6 routes`() {
        val v4 = IpRoute.parse("1.1.1.1/32")!!
        assertTrue(v4.isIpv4)
        assertEquals(32, v4.prefixLength)
        val v6 = IpRoute.parse("2606:4700:4700::1111")!!
        assertFalse(v6.isIpv4)
        assertEquals(128, v6.prefixLength)
    }

    @Test
    fun `rejects host names and bad prefixes`() {
        assertNull(IpRoute.parse("dns.google"))
        assertNull(IpRoute.parse("1.1.1.1/33"))
        assertNull(IpRoute.parse("1.1.1.1/0"))
    }

    @Test
    fun `the shipped resolver route list is valid`() {
        val routes = IpRoute.parseList(File("../blocklists/curated/resolver-routes.txt").readText())
        assertTrue(routes.size > 50)
        assertTrue(routes.any { !it.isIpv4 })
    }
}
