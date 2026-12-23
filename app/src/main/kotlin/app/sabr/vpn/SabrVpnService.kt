package app.sabr.vpn

import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.getSystemService
import app.sabr.R
import app.sabr.appContainer
import app.sabr.core.filter.DnsQueryDecider
import app.sabr.core.filter.DnsResponder
import app.sabr.core.filter.QueryGate
import app.sabr.core.network.Upstream
import app.sabr.core.network.UpstreamChoice
import app.sabr.core.protection.ProtectionSettings
import app.sabr.core.protection.Streak
import app.sabr.system.ProtectionNotifier
import app.sabr.system.ServiceEvent
import app.sabr.system.summary
import app.sabr.ui.MainActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference

class SabrVpnService : VpnService() {

    private val container by lazy { appContainer }
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sessionScope by lazy { CoroutineScope(SupervisorJob() + container.vpnSessionDispatcher) }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val workers by lazy {
        CoroutineScope(
            SupervisorJob() +
                Dispatchers.IO.limitedParallelism(MAX_CONCURRENT_QUERIES) +
                CoroutineExceptionHandler { _, error -> container.events.record(ServiceEvent.QUERY_FAILED, error.summary()) },
        )
    }
    private val settings = AtomicReference<ProtectionSettings>()
    private val lastTransport = AtomicReference<String>()

    private var session: TunnelSession? = null
    private var generation = 0
    private var recovery: Job? = null
    private var recentFailures = 0
    private var startedAtElapsed = 0L
    private var dayRefresh: Job? = null

    override fun onCreate() {
        super.onCreate()
        if (container.events.wasServiceRunning()) container.events.record(ServiceEvent.UNEXPECTED_RESTART)
        settings.set(container.protection.currentProtection().settings)
        container.protection.state
            .onEach { onProtectionChanged() }
            .launchIn(mainScope)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        showForegroundNotification()
        if (!container.protection.shouldProtect()) {
            shutDown()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_RESTART) container.filterRules.retrySoon()
        sessionScope.launch {
            ensureTunnel()
            if (intent?.action == ACTION_RESTART) reloadFilterIfNeeded()
            refreshStatus()
        }
        return START_STICKY
    }

    override fun onRevoke() {
        container.events.record(ServiceEvent.REVOKED_IN_SETTINGS)
        sessionScope.launch {
            closeSession()
            if (!container.protection.shouldProtect()) {
                shutDown()
                return@launch
            }
            delay(REARM_DELAY_MILLIS)
            if (prepare(this@SabrVpnService) == null) {
                container.events.record(ServiceEvent.REARMED)
                ensureTunnel()
                container.notifier.showRearmed()
            } else {
                container.events.record(ServiceEvent.CONSENT_MISSING)
                container.notifier.showRevoked()
                shutDown()
            }
        }
    }

    override fun onDestroy() {
        dayRefresh?.cancel()
        mainScope.cancel()
        sessionScope.cancel()
        container.applicationScope.launch(container.vpnSessionDispatcher) { closeSession() }
        workers.cancel()
        super.onDestroy()
    }

    private fun onProtectionChanged() {
        val current = container.protection.currentProtection().settings
        settings.set(current)
        sessionScope.launch {
            when {
                session == null -> Unit
                !current.isOn -> shutDown()
                else -> mainScope.launch { showForegroundNotification() }
            }
        }
    }

    private fun ensureTunnel() {
        if (session != null) return
        if (prepare(this) != null) {
            container.events.record(ServiceEvent.CONSENT_MISSING)
            shutDown()
            return
        }
        val connectivity = requireNotNull(getSystemService<ConnectivityManager>())
        val monitor = UnderlyingNetworkMonitor(connectivity, ::onNetworkChanged)
        val routesActive = CompletableDeferred<Unit>()
        val routeWatcher = VpnRouteWatcher(connectivity) { routesActive.complete(Unit) }
        routeWatcher.start()
        val descriptor = runCatching { buildInterface().establish() }
            .onFailure { container.events.record(ServiceEvent.ESTABLISH_FAILED, it.summary()) }
            .getOrNull()
        if (descriptor == null) {
            routeWatcher.stop()
            scheduleRecovery()
            return
        }
        val filterReady = workers.launch(Dispatchers.IO) { container.filterRules.get() }
        container.filterRules.onBecameReady = { container.vpnStatus.update { it.copy(isFilterReady = true) } }
        monitor.start()
        generation += 1
        val tunnel = createTunnel(descriptor, monitor, filterReady, generation)
        session = TunnelSession(descriptor, tunnel, monitor, routeWatcher).also(TunnelSession::start)
        startedAtElapsed = SystemClock.elapsedRealtime()
        container.events.markServiceRunning(true)
        reportRunningWhenReady(filterReady, routesActive, generation)
        mainScope.launch { scheduleDayRefresh() }
    }

    private fun reportRunningWhenReady(
        filterReady: Job,
        routesActive: CompletableDeferred<Unit>,
        sessionGeneration: Int,
    ) {
        sessionScope.launch {
            filterReady.join()
            val isFilterReady = container.filterRules.isReady
            container.events.record(ServiceEvent.PROTECTION_STARTED, if (isFilterReady) "" else "filter unavailable")
            val confirmed = withTimeoutOrNull(ROUTE_CONFIRMATION_TIMEOUT_MILLIS) { routesActive.await() } != null
            if (sessionGeneration != generation || session == null) return@launch
            if (!confirmed) container.events.record(ServiceEvent.ROUTES_UNCONFIRMED)
            container.vpnStatus.update { it.copy(isRunning = true, isFilterReady = isFilterReady) }
        }
    }

    private fun createTunnel(
        descriptor: ParcelFileDescriptor,
        monitor: UnderlyingNetworkMonitor,
        filterReady: Job,
        tunnelGeneration: Int,
    ): DnsTunnel {
        val decider = DnsQueryDecider(
            rules = container.filterRules::get,
            enabledCategories = { settings.get().enabledCategories },
            allowedHosts = { settings.get().allowedHosts },
        )
        val upstream = UpstreamDnsResolver(
            servers = { upstreamServers(monitor) },
            protect = ::protect,
            protectTcp = ::protect,
        )
        val responder = DnsResponder(decider, upstream, container.blockCounter)
        val gate = QueryGate(elapsedMillis = SystemClock::elapsedRealtime)
        return DnsTunnel(descriptor, responder, workers, filterReady, gate) { failure ->
            sessionScope.launch { if (tunnelGeneration == generation) recoverFrom(failure) }
        }
    }

    /** "Restart protection": load the blocklist now instead of waiting for the next retry. */
    private fun reloadFilterIfNeeded() {
        if (container.filterRules.isReady) return
        workers.launch(Dispatchers.IO) {
            container.filterRules.get()
            container.vpnStatus.update { it.copy(isFilterReady = container.filterRules.isReady) }
        }
    }

    private fun recoverFrom(failure: Throwable?) {
        container.events.record(ServiceEvent.TUNNEL_FAILED, failure.summary())
        closeSession()
        scheduleRecovery()
    }

    private fun scheduleRecovery() {
        val ranLongEnough = SystemClock.elapsedRealtime() - startedAtElapsed > HEALTHY_RUN_MILLIS
        recentFailures = if (ranLongEnough) 1 else recentFailures + 1
        val wait = (RECOVERY_BASE_DELAY_MILLIS shl (recentFailures - 1).coerceAtMost(MAX_BACKOFF_STEPS))
            .coerceAtMost(MAX_RECOVERY_DELAY_MILLIS)
        recovery?.cancel()
        recovery = sessionScope.launch {
            delay(wait)
            if (!container.protection.shouldProtect()) return@launch
            ensureTunnel()
            if (session != null) container.events.record(ServiceEvent.TUNNEL_RECOVERED, "after ${wait / MILLIS_PER_SECOND} s")
        }
    }

    private fun onNetworkChanged(snapshot: NetworkSnapshot?) {
        setUnderlyingNetworks(snapshot?.let { arrayOf(it.network) })
        reportNetwork(snapshot)
        val transport = snapshot.transportName()
        if (lastTransport.getAndSet(transport) != transport) {
            container.events.record(ServiceEvent.NETWORK_CHANGED, transport)
        }
    }

    private fun upstreamServers(monitor: UnderlyingNetworkMonitor): UpstreamServers {
        val snapshot = monitor.preferred()
        val upstream = UpstreamChoice.choose(settings.get().useFamilyResolver, snapshot?.conditions())
        val addresses = when (upstream) {
            Upstream.FAMILY -> FamilyResolvers.addresses
            Upstream.NETWORK -> snapshot?.linkProperties?.dnsServers.orEmpty()
        }
        return UpstreamServers(snapshot?.network, addresses)
    }

    private fun buildInterface(): Builder = Builder()
        .setSession(getString(R.string.vpn_session_name))
        .setMtu(TUNNEL_MTU)
        .addAddress(TunnelAddresses.INTERFACE_IPV4, TunnelAddresses.IPV4_HOST_PREFIX)
        .addAddress(TunnelAddresses.INTERFACE_IPV6, TunnelAddresses.IPV6_HOST_PREFIX)
        .addDnsServer(TunnelAddresses.RESOLVER_IPV4)
        .addRoute(TunnelAddresses.RESOLVER_IPV4, TunnelAddresses.IPV4_HOST_PREFIX)
        .setConfigureIntent(openAppIntent())
        .apply {
            container.resolverRoutes.forEach { route -> addRoute(route.address, route.prefixLength) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setMetered(false)
        }

    private fun refreshStatus() {
        container.blockCounter.refresh()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            container.vpnStatus.update { it.copy(isAlwaysOn = isAlwaysOn, isLockdown = isLockdownEnabled) }
        }
        reportNetwork(session?.monitor?.preferred())
    }

    private fun reportNetwork(snapshot: NetworkSnapshot?) {
        val properties = snapshot?.linkProperties ?: return
        val hasPrivateDnsProvider = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            properties.isPrivateDnsActive && properties.privateDnsServerName != null
        container.vpnStatus.update {
            it.copy(hasPrivateDnsProvider = hasPrivateDnsProvider, hasProxy = properties.httpProxy != null)
        }
    }

    private fun scheduleDayRefresh() {
        dayRefresh?.cancel()
        dayRefresh = mainScope.launch {
            while (isActive) {
                val since = settings.get().protectedSinceEpochMillis
                val elapsed = (System.currentTimeMillis() - since).coerceAtLeast(0)
                delay(MILLIS_PER_DAY - elapsed % MILLIS_PER_DAY)
                showForegroundNotification()
            }
        }
    }

    private fun showForegroundNotification() {
        val current = settings.get()
        val day = Streak.dayNumber(current.protectedSinceEpochMillis, System.currentTimeMillis())
        ServiceCompat.startForeground(
            this,
            ProtectionNotifier.STATUS_NOTIFICATION_ID,
            container.notifier.statusNotification(day),
            foregroundServiceType(),
        )
    }

    private fun foregroundServiceType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun closeSession() {
        session?.close()
        session = null
        container.vpnStatus.stopped()
    }

    private fun shutDown() {
        recovery?.cancel()
        sessionScope.launch {
            closeSession()
            container.events.markServiceRunning(false)
            container.events.record(ServiceEvent.PROTECTION_STOPPED)
            mainScope.launch {
                dayRefresh?.cancel()
                ServiceCompat.stopForeground(this@SabrVpnService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private class TunnelSession(
        private val descriptor: ParcelFileDescriptor,
        private val tunnel: DnsTunnel,
        val monitor: UnderlyingNetworkMonitor,
        private val routeWatcher: VpnRouteWatcher,
    ) {
        private val thread = Thread(tunnel::run, THREAD_NAME)

        fun start() = thread.start()

        fun close() {
            routeWatcher.stop()
            monitor.stop()
            tunnel.stop()
            thread.join(JOIN_TIMEOUT_MILLIS)
            runCatching { descriptor.close() }
            if (!thread.isAlive) tunnel.release()
        }
    }

    companion object {
        const val ACTION_START = "app.sabr.action.START"
        const val ACTION_REFRESH_STATUS = "app.sabr.action.REFRESH_STATUS"
        const val ACTION_RESTART = "app.sabr.action.RESTART"
        private const val MAX_CONCURRENT_QUERIES = 32
        private const val TUNNEL_MTU = 1500
        private const val REARM_DELAY_MILLIS = 1_500L
        private const val MILLIS_PER_DAY = 86_400_000L
        private const val THREAD_NAME = "sabr-dns-tunnel"
        private const val JOIN_TIMEOUT_MILLIS = 2_000L
        private const val HEALTHY_RUN_MILLIS = 60_000L
        private const val RECOVERY_BASE_DELAY_MILLIS = 1_000L
        private const val MAX_RECOVERY_DELAY_MILLIS = 30_000L
        private const val MAX_BACKOFF_STEPS = 5
        private const val MILLIS_PER_SECOND = 1_000L
        private const val ROUTE_CONFIRMATION_TIMEOUT_MILLIS = 10_000L
    }
}

object TunnelAddresses {
    const val INTERFACE_IPV4 = "192.0.2.1"
    const val RESOLVER_IPV4 = "192.0.2.2"
    const val INTERFACE_IPV6 = "fd53:6162:7200::1"
    const val IPV4_HOST_PREFIX = 32
    const val IPV6_HOST_PREFIX = 128
}
