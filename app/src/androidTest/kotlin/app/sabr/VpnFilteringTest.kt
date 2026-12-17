package app.sabr

import android.util.Log
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.sabr.core.dns.DnsMessageReader
import app.sabr.core.dns.DnsMessageWriter
import app.sabr.core.dns.DnsRecordType
import app.sabr.core.dns.DnsResponseCode
import app.sabr.core.dns.DomainName
import app.sabr.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

@RunWith(AndroidJUnit4::class)
class VpnFilteringTest {

    @Before
    fun startProtection() {
        ActivityScenario.launch(MainActivity::class.java)
        TestEnvironment.startProtection()
    }

    @Test
    fun vpnIsRunningWithFilterReady() {
        val status = TestEnvironment.container.vpnStatus.status.value
        assertTrue(status.isRunning)
        assertTrue(status.isFilterReady)
    }

    @Test
    fun adultDomainsDoNotResolve() {
        listOf("pornhub.com", "www.xvideos.com", "cdn.xhamster.com").forEach { host ->
            assertFalse(host, TestEnvironment.resolves(host))
        }
    }

    @Test
    fun ordinaryDomainsStillResolve() {
        listOf("example.com", "wikipedia.org").forEach { host ->
            assertTrue(host, TestEnvironment.resolves(host))
        }
    }

    @Test
    fun ipv6LookupsAreFilteredToo() {
        assertEquals(DnsResponseCode.NAME_ERROR, TestEnvironment.responseCode("pornhub.com", DnsRecordType.AAAA))
    }

    @Test
    fun safeSearchIsEnforcedForSearchEnginesAndYouTube() {
        mapOf(
            "www.google.com" to "forcesafesearch.google.com",
            "www.youtube.com" to "restrict.youtube.com",
            "www.bing.com" to "strict.bing.com",
            "duckduckgo.com" to "safe.duckduckgo.com",
        ).forEach { (host, safeHost) ->
            val answered = TestEnvironment.addresses(host)
            // Sabr answers each rewritten query with a fresh upstream lookup of the safe host, and some safe hosts
            // appear to rotate between address pools: in CI, www.bing.com (rewritten to strict.bing.com) and a separate
            // strict.bing.com lookup returned different Microsoft IPv4 pairs with the same IPv6 addresses. So look the
            // safe host up until its pool covers the answer, and log every lookup so a real SafeSearch bypass can be
            // told apart from rotation.
            val safeLookups = mutableListOf<Set<String>>()
            while (safeLookups.size < SAFE_HOST_LOOKUPS && !safeLookups.flatten().containsAll(answered)) {
                safeLookups += TestEnvironment.freshAddresses(safeHost)
            }
            val covered = answered.isNotEmpty() && safeLookups.flatten().containsAll(answered)
            Log.i(LOG_TAG, "SafeSearch $host answered $answered; $safeHost answered $safeLookups")
            assertTrue(
                "$host answered $answered and then ${if (covered) "-" else TestEnvironment.freshAddresses(host)}; " +
                    "$safeHost answered $safeLookups",
                covered,
            )
        }
    }

    companion object {
        private const val SAFE_HOST_LOOKUPS = 20
        private const val LOG_TAG = "SabrSafeSearchTest"

        fun sendRawDns(resolver: String, host: String): ByteArray? = runCatching {
            DatagramSocket().use { socket ->
                socket.soTimeout = SOCKET_TIMEOUT_MILLIS
                val query = DnsMessageWriter.newQuery(requireNotNull(DomainName.parse(host)), DnsRecordType.A)
                socket.connect(InetSocketAddress(InetAddress.getByName(resolver), DNS_PORT))
                socket.send(DatagramPacket(query, query.size))
                val buffer = ByteArray(BUFFER_BYTES)
                val packet = DatagramPacket(buffer, buffer.size)
                socket.receive(packet)
                buffer.copyOf(packet.length).also { response ->
                    check(DnsMessageReader.isResponseTo(response, requireNotNull(DnsMessageReader.readQuery(query))))
                }
            }
        }.getOrNull()

        fun canConnect(address: String, port: Int): Boolean = runCatching {
            Socket().use { it.connect(InetSocketAddress(InetAddress.getByName(address), port), SOCKET_TIMEOUT_MILLIS) }
        }.isSuccess

        private const val SOCKET_TIMEOUT_MILLIS = 4_000
        private const val DNS_PORT = 53
        private const val BUFFER_BYTES = 4_096
    }
}
