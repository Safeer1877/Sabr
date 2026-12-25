package app.sabr.prayer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Asks the phone once where it is, and only roughly: Sabr has no permission to know the street. What it
 * learns goes nowhere but into the choice of a city.
 */
class WhereIAm(private val context: Context) {

    private val manager = context.getSystemService<LocationManager>()

    val isAllowed: Boolean
        get() = context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Null where the phone cannot tell, as with location switched off. */
    @SuppressLint("MissingPermission") // Checked right here.
    suspend fun find(): Location? {
        val locations = manager?.takeIf { isAllowed } ?: return null
        return withTimeoutOrNull(PATIENCE_MILLIS) { providers(locations).firstNotNullOfOrNull { ask(locations, it) } }
            ?: providers(locations).firstNotNullOfOrNull { runCatching { locations.getLastKnownLocation(it) }.getOrNull() }
    }

    private fun providers(locations: LocationManager): List<String> =
        listOf(FUSED, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .filter { name -> runCatching { locations.isProviderEnabled(name) }.getOrDefault(false) }

    @SuppressLint("MissingPermission") // Only reached through find().
    private suspend fun ask(locations: LocationManager, provider: String): Location? =
        if (provider == LocationManager.PASSIVE_PROVIDER) {
            null
        } else {
            suspendCancellableCoroutine { waiting ->
                val signal = CancellationSignal()
                waiting.invokeOnCancellation { signal.cancel() }
                runCatching {
                    LocationManagerCompat.getCurrentLocation(
                        locations,
                        provider,
                        signal,
                        ContextCompat.getMainExecutor(context),
                    ) {
                        if (waiting.isActive) waiting.resume(it)
                    }
                }.onFailure { if (waiting.isActive) waiting.resume(null) }
            }
        }

    companion object {
        const val PERMISSION = Manifest.permission.ACCESS_COARSE_LOCATION
        private const val FUSED = "fused"
        private const val PATIENCE_MILLIS = 12_000L
    }
}
