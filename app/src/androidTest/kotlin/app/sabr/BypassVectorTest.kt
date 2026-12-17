package app.sabr

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.sabr.core.dns.DnsResponseCode
import app.sabr.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BypassVectorTest {

    @Before
    fun startProtection() {
        ActivityScenario.launch(MainActivity::class.java)
        TestEnvironment.startProtection()
    }

    @Test
    fun dnsOverHttpsHostnamesAreBlocked() {
        listOf(
            "dns.google",
            "cloudflare-dns.com",
            "mozilla.cloudflare-dns.com",
            "dns.quad9.net",
            "dns.adguard-dns.com",
            "dns.nextdns.io",
        )
            .forEach { host -> assertFalse(host, TestEnvironment.resolves(host)) }
    }

    @Test
    fun firefoxCanaryDisablesDefaultDnsOverHttps() {
        assertFalse(TestEnvironment.resolves("use-application-dns.net"))
    }

    @Test
    fun dnsOverHttpsByIpAddressIsDropped() {
        listOf("1.1.1.1", "8.8.8.8", "9.9.9.9").forEach { resolver ->
            assertFalse(resolver, VpnFilteringTest.canConnect(resolver, HTTPS_PORT))
        }
    }

    @Test
    fun dnsOverTlsIsDropped() {
        listOf("1.1.1.1", "8.8.8.8").forEach { resolver ->
            assertFalse(resolver, VpnFilteringTest.canConnect(resolver, DOT_PORT))
        }
    }

    @Test
    fun hardcodedPlainDnsResolversAreFilteredInsteadOfBypassingSabr() {
        val answer = requireNotNull(VpnFilteringTest.sendRawDns("8.8.8.8", "pornhub.com")) {
            "No answer from intercepted resolver"
        }
        assertEquals(DnsResponseCode.NAME_ERROR, answer[RESPONSE_CODE_BYTE].toInt() and RESPONSE_CODE_MASK)
    }

    @Test
    fun translationCacheAndArchiveProxiesAreBlocked() {
        listOf("www-pornhub-com.translate.goog", "webcache.googleusercontent.com", "web.archive.org", "archive.ph")
            .forEach { host -> assertFalse(host, TestEnvironment.resolves(host)) }
    }

    @Test
    fun torAndProxyServicesAreBlocked() {
        listOf("torproject.org", "www.torproject.org", "croxyproxy.com").forEach { host ->
            assertFalse(host, TestEnvironment.resolves(host))
        }
    }

    @Test
    fun socialAppsAreBlockedOnlyAfterChoosingStricter() {
        val container = TestEnvironment.container
        assertEquals(DnsResponseCode.NO_ERROR, TestEnvironment.responseCode("www.reddit.com"))
        val settings = container.protection.currentProtection().settings
        container.protection.request(settings.copy(blockSocialApps = true))
        TestEnvironment.waitUntil("Reddit to be blocked") {
            TestEnvironment.responseCode("www.reddit.com") == DnsResponseCode.NAME_ERROR
        }
        assertEquals(DnsResponseCode.NAME_ERROR, TestEnvironment.responseCode("old.reddit.com"))
    }

    private companion object {
        const val HTTPS_PORT = 443
        const val DOT_PORT = 853
        const val RESPONSE_CODE_BYTE = 3
        const val RESPONSE_CODE_MASK = 0x0F
    }
}
