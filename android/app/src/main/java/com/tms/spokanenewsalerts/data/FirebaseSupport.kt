package com.tms.spokanenewsalerts.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow

/** Whether Firebase is set up in this build, and the conversions that keep Firebase types out of `model/`. */
object FirebaseSupport {
    /**
     * False when the build has no `app/google-services.json` (docs/SETUP.md): the app still opens,
     * but nothing can be read, saved or pushed.
     */
    fun isConfigured(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()

    val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    /** Swaps Firestore timestamps for `Instant`s at every depth, so the models never see Firebase types. */
    fun plain(value: Any?): Any? = when (value) {
        is Timestamp -> value.toInstant()
        is Map<*, *> -> value.entries.associate { (key, item) -> key.toString() to plain(item) }
        is List<*> -> value.map(::plain)
        else -> value
    }

    @Suppress("UNCHECKED_CAST")
    fun plainFields(data: Map<String, Any?>?): Map<String, Any?> = plain(data ?: emptyMap<String, Any?>()) as Map<String, Any?>
}

/** One answer from a document listener: the snapshot, or null when the listener failed (it is then detached for good). */
fun DocumentReference.snapshots(includeMetadataChanges: Boolean = false): Flow<DocumentSnapshot?> = callbackFlow {
    val registration = addSnapshotListener(if (includeMetadataChanges) MetadataChanges.INCLUDE else MetadataChanges.EXCLUDE) { snapshot, error ->
        trySend(if (error != null) null else snapshot)
    }
    awaitClose { registration.remove() }
}

/** Whether the phone has a usable connection, for the timeline's "LAST UPDATED" line (iOS NWPathMonitor). */
class Connectivity(context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val state = MutableStateFlow(!hasInternet())
    val isOffline: StateFlow<Boolean> = state

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { state.value = false }
        override fun onLost(network: Network) { state.value = !hasInternet() }
    }

    fun start() {
        runCatching { manager?.registerDefaultNetworkCallback(callback) }
    }

    private fun hasInternet(): Boolean {
        val capabilities = manager?.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
