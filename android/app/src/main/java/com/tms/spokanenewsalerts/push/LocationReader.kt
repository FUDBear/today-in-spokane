package com.tms.spokanenewsalerts.push

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import com.tms.spokanenewsalerts.data.LocalStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * One-off readings of the phone's location for "Only alerts near me": approximate location only
 * (ACCESS_COARSE_LOCATION), read when the app comes to the foreground, never in the background.
 * The location stays on the phone; only the map square it falls in is used (as a push topic).
 * Uses the platform's LocationManager, so there is no Google Play services location dependency.
 */
class LocationReader(private val context: Context, private val store: LocalStore) {
    private val denied = MutableStateFlow(isDeniedNow())
    /** The reader was asked and said no (or turned it off in Settings). */
    val isDenied: StateFlow<Boolean> = denied

    /** Set by the activity on screen: shows the system's location prompt and returns once it is answered. */
    var permissionRequester: (suspend () -> Unit)? = null

    private val isGranted: Boolean
        get() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun isDeniedNow() = !isGranted && store.bool(LocalStore.Key.LOCATION_ASKED) == true

    /** The phone's location, asking for permission the first time; null when it isn't allowed or can't be found. */
    @SuppressLint("MissingPermission")
    suspend fun read(): Location? {
        if (!isGranted && store.bool(LocalStore.Key.LOCATION_ASKED) != true) {
            permissionRequester?.invoke() ?: return null
            store.set(LocalStore.Key.LOCATION_ASKED, true)
        }
        denied.value = isDeniedNow()
        if (!isGranted) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) } ?: return null
        val fresh = if (Build.VERSION.SDK_INT >= 30) {
            withTimeoutOrNull(10_000) {
                suspendCancellableCoroutine<Location?> { continuation ->
                    val signal = CancellationSignal()
                    continuation.invokeOnCancellation { signal.cancel() }
                    runCatching {
                        manager.getCurrentLocation(provider, signal, context.mainExecutor) { location ->
                            if (continuation.isActive) continuation.resume(location)
                        }
                    }.onFailure { if (continuation.isActive) continuation.resume(null) }
                }
            }
        } else {
            null
        }
        // The squares are about 0.7 miles across, so a recent reading from any provider is plenty.
        return fresh ?: manager.getProviders(true).mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    }
}
