package app.sabr

import android.app.UiAutomation
import android.content.Context
import android.net.DnsResolver
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import app.sabr.core.dns.DnsMessageWriter
import app.sabr.core.dns.DnsRecordType
import app.sabr.core.dns.DomainName
import java.net.InetAddress
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object TestEnvironment {
    private const val POLL_MILLIS = 250L
    private const val DEFAULT_TIMEOUT_MILLIS = 20_000L
    private const val QUERY_TIMEOUT_SECONDS = 10L
    private const val RESPONSE_CODE_BYTE = 3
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
        val future = CompletableFuture<ByteArray>()
        val executor = Executors.newSingleThreadExecutor()
        val query = DnsMessageWriter.newQuery(requireNotNull(DomainName.parse(host)), type)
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
            future.get(QUERY_TIMEOUT_SECONDS, TimeUnit.SECONDS)[RESPONSE_CODE_BYTE].toInt() and RESPONSE_CODE_MASK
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
