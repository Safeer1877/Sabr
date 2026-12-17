package app.sabr.vpn

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class VpnStatus(
    val isRunning: Boolean = false,
    val isFilterReady: Boolean = true,
    val isAlwaysOn: Boolean? = null,
    val isLockdown: Boolean? = null,
    val hasPrivateDnsProvider: Boolean? = null,
    val hasProxy: Boolean? = null,
)

class VpnStatusRegistry {
    private val mutableStatus = MutableStateFlow(VpnStatus())
    val status: StateFlow<VpnStatus> = mutableStatus.asStateFlow()

    fun update(transform: (VpnStatus) -> VpnStatus) = mutableStatus.update(transform)

    fun stopped() = mutableStatus.update { VpnStatus(isFilterReady = it.isFilterReady) }
}
