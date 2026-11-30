package com.tms.spokanenewsalerts.data

import android.content.Context
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.Source
import com.tms.spokanenewsalerts.model.Backend
import com.tms.spokanenewsalerts.model.LocalEvents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Local events from `meta/events`. Read only once the Events tab is first opened (or an event's
 * screen is, or a question is asked). (iOS `EventsStore`.)
 */
class EventsRepository(context: Context, private val scope: CoroutineScope) {
    private val isEnabled = FirebaseSupport.isConfigured(context)
    private val state = MutableStateFlow<LocalEvents?>(null)
    /** null until the first load finishes. */
    val events: StateFlow<LocalEvents?> = state
    private var listener: Job? = null

    private val document: DocumentReference get() = FirebaseSupport.db.collection(Backend.metaCollection).document(Backend.eventsDocument)

    fun start() {
        if (listener != null || state.value != null) return
        if (!isEnabled) {
            state.value = LocalEvents.empty
            return
        }
        listener = scope.launch {
            document.snapshots().collect { snapshot ->
                // Missing or unreadable reads as no events, so the tab says so instead of loading forever.
                state.value = snapshot?.let { decode(it.data) } ?: LocalEvents.empty
            }
        }
    }

    suspend fun refresh() {
        if (!isEnabled) return
        runCatching { document.get(Source.SERVER).await() }.getOrNull()?.let { state.value = decode(it.data) }
    }

    private fun decode(data: Map<String, Any?>?): LocalEvents =
        if (data == null) LocalEvents.empty else LocalEvents.fromFields(FirebaseSupport.plainFields(data))
}
