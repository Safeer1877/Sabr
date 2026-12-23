package app.sabr.guard

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Whether the guard really works right now, so Home never claims protection that is not there (S3). */
data class GuardStatus(val isConnected: Boolean = false, val hasShieldFailed: Boolean = false)

class GuardStatusRegistry(private val context: Context) {

    private val mutableStatus = MutableStateFlow(GuardStatus())
    val status: StateFlow<GuardStatus> = mutableStatus.asStateFlow()

    fun update(change: (GuardStatus) -> GuardStatus) = mutableStatus.update(change)

    /** True while the user has the guard switched on in Android's accessibility settings. */
    fun isAllowed(): Boolean {
        val service = ComponentName(context, SabrGuardService::class.java)
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return enabled.orEmpty().split(':').any { ComponentName.unflattenFromString(it) == service }
    }
}
