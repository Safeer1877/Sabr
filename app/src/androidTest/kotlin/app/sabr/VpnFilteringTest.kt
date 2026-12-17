package app.sabr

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
            val safe = TestEnvironment.addresses(safeHost)
            val answered = TestEnvironment.addresses(host)
            assertTrue("$host answered $answered, safe is $safe", answered.isNotEmpty() && safe.containsAll(answered))
        }
    }

    companion object {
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
