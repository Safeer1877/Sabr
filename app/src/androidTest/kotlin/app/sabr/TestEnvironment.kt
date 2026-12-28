package app.sabr

import android.app.UiAutomation
import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.DnsResolver
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.os.Build
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.core.content.getSystemService
import androidx.test.platform.app.InstrumentationRegistry
import app.sabr.core.dns.DnsMessageWriter
import app.sabr.core.dns.DnsRecordType
import app.sabr.core.dns.DomainName
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object TestEnvironment {
    private const val POLL_MILLIS = 250L
    private const val DEFAULT_TIMEOUT_MILLIS = 20_000L
    private const val QUERY_TIMEOUT_SECONDS = 10L
    private const val RESPONSE_CODE_BYTE = 3
    private const val DNS_PORT = 53
    private const val MAX_ANSWER_BYTES = 4_096
    private const val RESPONSE_CODE_MASK = 0x0F

    val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    val container: AppContainer get() = context.appContainer

    /** Android switches every accessibility service off while a test holds the default connection. */
    val automation: UiAutomation
        get() = InstrumentationRegistry.getInstrumentation()
            .getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)

    fun shell(command: String): String {
        val output = automation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(output).bufferedReader().use { it.readText() }
    }

    /** Android gives no picture at all when it is too busy to take one in time, so it is asked again. */
    fun screenshot(from: UiAutomation = automation): Bitmap {
        var picture: Bitmap? = null
        waitUntil("Android to take a picture of the screen") {
            picture = from.takeScreenshot()
            picture != null
        }
        return checkNotNull(picture)
    }

    fun grantVpnConsent() {
        shell("appops set ${context.packageName} ACTIVATE_VPN allow")
    }

    fun startProtection() {
        grantVpnConsent()
        container.protection.turnOn()
        container.starter.start()
        waitUntil("the VPN to start") { container.vpnStatus.status.value.isRunning }
        waitUntil("DNS to go through the filter") { !resolves("pornhub.com") }
    }

    fun resolves(host: String): Boolean = runCatching {
        InetAddress.getAllByName(
            host,
        ).isNotEmpty()
    }.getOrDefault(false)

    fun addresses(host: String): Set<String> = InetAddress.getAllByName(host).mapNotNull { it.hostAddress }.toSet()

    /** A and AAAA addresses from a lookup that skips Android's DNS cache, so it reaches Sabr every time. */
    fun freshAddresses(host: String): Set<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return addresses(host)
        val future = CompletableFuture<List<InetAddress>>()
        val executor = Executors.newSingleThreadExecutor()
        DnsResolver.getInstance().query(
            null,
            host,
            DnsResolver.FLAG_NO_CACHE_LOOKUP,
            executor,
            CancellationSignal(),
            object : DnsResolver.Callback<List<InetAddress>> {
                override fun onAnswer(answer: List<InetAddress>, rcode: Int) {
                    future.complete(answer)
                }

                override fun onError(error: DnsResolver.DnsException) {
                    future.completeExceptionally(error)
                }
            },
        )
        return try {
            future.get(QUERY_TIMEOUT_SECONDS, TimeUnit.SECONDS).mapNotNull { it.hostAddress }.toSet()
        } finally {
            executor.shutdown()
        }
    }

    fun responseCode(host: String, type: Int = DnsRecordType.A): Int {
        val query = DnsMessageWriter.newQuery(requireNotNull(DomainName.parse(host)), type)
        val answer = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) askDnsServer(query) else askResolver(query)
        return answer[RESPONSE_CODE_BYTE].toInt() and RESPONSE_CODE_MASK
    }

    /**
     * The network that carries Sabr. Android 9 filters lookups through it, but still names Wi-Fi as an
     * app's active network, because Sabr does not carry all traffic.
     */
    @Suppress("DEPRECATION")
    fun sabrLinkProperties(): LinkProperties {
        val networks = requireNotNull(context.getSystemService<ConnectivityManager>())
        val network = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            networks.activeNetwork
        } else {
            networks.allNetworks.first {
                networks.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        }
        return requireNotNull(networks.getLinkProperties(network))
    }

    /** Android 8 and 9 have no public resolver class, so the question goes to the network's DNS server itself. */
    private fun askDnsServer(query: ByteArray): ByteArray {
        val server = sabrLinkProperties().dnsServers.first()
        return DatagramSocket().use { socket ->
            socket.soTimeout = TimeUnit.SECONDS.toMillis(QUERY_TIMEOUT_SECONDS).toInt()
            socket.send(DatagramPacket(query, query.size, server, DNS_PORT))
            DatagramPacket(ByteArray(MAX_ANSWER_BYTES), MAX_ANSWER_BYTES).also(socket::receive).data
        }
    }

    private fun askResolver(query: ByteArray): ByteArray {
        val future = CompletableFuture<ByteArray>()
        val executor = Executors.newSingleThreadExecutor()
        DnsResolver.getInstance().rawQuery(
            null,
            query,
            DnsResolver.FLAG_NO_CACHE_LOOKUP,
            executor,
            CancellationSignal(),
            object : DnsResolver.Callback<ByteArray> {
                override fun onAnswer(answer: ByteArray, rcode: Int) {
                    future.complete(answer)
                }

                override fun onError(error: DnsResolver.DnsException) {
                    future.completeExceptionally(error)
                }
            },
        )
        return try {
            future.get(QUERY_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } finally {
            executor.shutdown()
        }
    }

    fun waitUntil(
        what: String,
        timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
        found: () -> String = { "" },
        condition: () -> Boolean,
    ) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMillis
        while (!condition()) {
            check(SystemClock.elapsedRealtime() < deadline) { "Timed out waiting for $what. ${found()}" }
            SystemClock.sleep(POLL_MILLIS)
        }
    }
}
