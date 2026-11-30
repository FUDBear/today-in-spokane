package com.tms.spokanenewsalerts.data

import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
import android.content.Context
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.tms.spokanenewsalerts.model.Backend
import com.tms.spokanenewsalerts.model.DisplayPrefs
import com.tms.spokanenewsalerts.model.NewsAlert
import com.tms.spokanenewsalerts.model.RoadsReport
import com.tms.spokanenewsalerts.model.SavedList
import com.tms.spokanenewsalerts.model.School
import com.tms.spokanenewsalerts.model.SchoolEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.util.Date

/** Road work and closures from `meta/roads`. Read only once the Roads tab is first opened. */
class RoadsRepository(context: Context, private val scope: CoroutineScope) {
    private val isEnabled = FirebaseSupport.isConfigured(context)
    private val state = MutableStateFlow<RoadsReport?>(null)
    /** null until the first load finishes. */
    val report: StateFlow<RoadsReport?> = state
    private var listener: Job? = null

    private val document: DocumentReference get() = FirebaseSupport.db.collection(Backend.metaCollection).document(Backend.roadsDocument)

    fun start() {
        if (listener != null || state.value != null) return
        if (!isEnabled) {
            state.value = RoadsReport.empty
            return
        }
        listener = scope.launch {
            document.snapshots().collect { snapshot ->
                // A failed listener reads as an empty report, so the tab says so instead of loading forever.
                state.value = snapshot?.let { decode(it.data) } ?: RoadsReport.empty
            }
        }
    }

    suspend fun refresh() {
        if (!isEnabled) return
        runCatching { document.get(Source.SERVER).await() }.getOrNull()?.let { state.value = decode(it.data) }
    }

    private fun decode(data: Map<String, Any?>?): RoadsReport =
        if (data == null) RoadsReport.empty else RoadsReport.fromFields(FirebaseSupport.plainFields(data))
}

/**
 * School calendars: the list of schools (`meta/schools`) and the picked schools' events
 * (`schools/{id}`). Picked schools' events go into the timeline, so their calendars are read from launch.
 */
class SchoolsRepository(context: Context, private val scope: CoroutineScope) {
    private val isEnabled = FirebaseSupport.isConfigured(context)
    private val listState = MutableStateFlow<List<School>?>(null)
    /** null until the list has loaded. */
    val schools: StateFlow<List<School>?> = listState
    private val eventsState = MutableStateFlow<Map<Int, List<SchoolEvent>>>(emptyMap())
    /** Events of each watched school, by school id; a school is missing until it has loaded. */
    val events: StateFlow<Map<Int, List<SchoolEvent>>> = eventsState

    private val eventListeners = mutableMapOf<Int, Job>()
    private var watched: List<Int> = emptyList()
    private var isStarted = false

    /** Starts reading the list; [watch] follows the picked schools from then on. */
    fun start(picked: List<Int>) {
        if (!isStarted) {
            isStarted = true
            if (!isEnabled) {
                listState.value = emptyList()
            } else {
                scope.launch {
                    FirebaseSupport.db.collection(Backend.metaCollection).document(Backend.schoolListDocument).snapshots().collect { snapshot ->
                        // Missing or unreadable reads as an empty list, so the picker says so instead of loading forever.
                        listState.value = snapshot?.data?.let { School.list(FirebaseSupport.plainFields(it)) } ?: emptyList()
                    }
                }
            }
        }
        watch(picked)
    }

    /** Follows exactly these schools' calendars (the reader's picks). */
    fun watch(picked: List<Int>) {
        if (!isStarted || picked == watched) return
        watched = picked
        if (!isEnabled) return
        eventListeners.keys.filter { it !in picked }.forEach { id ->
            eventListeners.remove(id)?.cancel()
            eventsState.update { it - id }
        }
        for (id in picked) {
            if (eventListeners[id] != null) continue
            eventListeners[id] = scope.launch {
                FirebaseSupport.db.collection(Backend.schoolsCollection).document(id.toString()).snapshots().collect { snapshot ->
                    val list = snapshot?.data?.let { SchoolEvent.list(FirebaseSupport.plainFields(it)) } ?: emptyList()   // unreadable: no events
                    if (id in watched) eventsState.update { it + (id to list) }
                }
            }
        }
    }
}

/**
 * Saved stories, kept in the reader's account so they match the website and follow them to any
 * device: ONE document, `users/{uid}/lists/saved` = `{ items: { <alertId>: entry }, updatedAt }`
 * (useSaved in site/src/data.js), so opening the app costs one read however many are saved. At
 * most [SavedList.limit]; saving one more drops the oldest. As on the site, saving needs an
 * account: signed out, Save asks the reader to sign in and saves once they have.
 */
class SavedRepository(context: Context, private val scope: CoroutineScope) {
    private val isEnabled = FirebaseSupport.isConfigured(context)
    private val alertsState = MutableStateFlow<List<NewsAlert>>(emptyList())
    /** Newest first. Empty while signed out. */
    val alerts: StateFlow<List<NewsAlert>> = alertsState
    private val uidState = MutableStateFlow<String?>(null)
    /** The signed-in account, so screens update the moment the reader signs in or out. */
    val uid: StateFlow<String?> = uidState

    /** A story the reader tried to save while signed out; saved once they sign in. */
    var pendingSave: NewsAlert? = null
    /** When each story was saved, to find the oldest when the list is full. */
    private var savedAt: Map<String, Instant> = emptyMap()
    private var listener: Job? = null

    val isSignedIn: Boolean get() = uidState.value != null

    fun isSaved(id: String): Boolean = alertsState.value.any { it.id == id }

    fun alert(id: String): NewsAlert? = alertsState.value.firstOrNull { it.id == id }

    /** Follows the signed-in account (null when signed out). */
    fun bind(uid: String?) {
        if (!isEnabled || uid == uidState.value) return
        listener?.cancel()
        listener = null
        uidState.value = uid
        alertsState.value = emptyList()
        savedAt = emptyMap()
        if (uid == null) return
        // Android never wrote the old per-story documents (users/{uid}/saved); the website and the
        // iOS app move a reader's old saves into the list, so there is nothing to migrate here.
        listener = scope.launch {
            listDocument(uid).snapshots().collect { snapshot ->
                val decoded = SavedList.decode(FirebaseSupport.plainFields(snapshot?.data))
                alertsState.value = decoded.alerts
                savedAt = decoded.savedAt
            }
        }
        pendingSave?.let { pending ->
            pendingSave = null
            save(pending, afterSignIn = true)
        }
    }

    fun toggle(alert: NewsAlert) {
        if (isSaved(alert.id)) remove(alert) else save(alert)
    }

    fun save(alert: NewsAlert, afterSignIn: Boolean = false) {
        val uid = uidState.value
        if (uid == null) {
            pendingSave = alert
            return
        }
        ReaderAnalytics.saved(alert, afterSignIn)
        val current = alertsState.value
        val entry = alert.savedFields.toMutableMap()
        entry["time"] = Timestamp(Date.from(alert.time))
        entry["savedAt"] = FieldValue.serverTimestamp()
        val items = mutableMapOf<String, Any?>(alert.id to entry)
        // Full: the oldest makes room, in the same write.
        SavedList.dropWhenSaving(alert, current, savedAt)?.let { items[it] = FieldValue.delete() }
        listDocument(uid).set(mapOf("items" to items, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
    }

    private fun remove(alert: NewsAlert) {
        val uid = uidState.value ?: return
        ReaderAnalytics.unsaved(alert)
        listDocument(uid).set(
            mapOf("items" to mapOf(alert.id to FieldValue.delete()), "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge(),
        )
    }

    private fun listDocument(uid: String): DocumentReference =
        FirebaseSupport.db.collection("users").document(uid).collection("lists").document("saved")
}

/**
 * What appears in the feed (`DisplayPrefs`), kept on the device and, when signed in, in
 * `users/{uid}` so it matches the website and follows the reader to any device.
 */
class PrefsRepository(context: Context, private val scope: CoroutineScope, private val store: LocalStore) {
    private val isEnabled = FirebaseSupport.isConfigured(context)
    private val state = MutableStateFlow(store.json(LocalStore.Key.DISPLAY_PREFS)?.let { DisplayPrefs.fromFields(it.toMap()) } ?: DisplayPrefs())
    val prefs: StateFlow<DisplayPrefs> = state
    private var uid: String? = null
    private var listener: Job? = null

    /** Follows the signed-in account (null when signed out). */
    fun bind(uid: String?) {
        if (!isEnabled || uid == this.uid) return
        listener?.cancel()
        listener = null
        this.uid = uid
        if (uid == null) return
        var isFirst = true
        listener = scope.launch {
            document(uid).snapshots().collect { snapshot ->
                if (snapshot == null) return@collect
                val stored = FirebaseSupport.plainFields(snapshot.data)["prefs"] as? Map<*, *>
                val first = isFirst
                isFirst = false
                val keepLocalSchools = first && store.bool(LocalStore.Key.SIGNED_OUT_SCHOOLS) == true
                if (first) store.remove(LocalStore.Key.SIGNED_OUT_SCHOOLS)
                if (stored != null) {
                    @Suppress("UNCHECKED_CAST")
                    val account = DisplayPrefs.fromFields(stored as Map<String, Any?>)
                    val merged = if (keepLocalSchools) account.adding(state.value.schools) else account
                    store(merged)
                    if (merged != account) upload(merged, uid)
                } else if (first) {
                    // A new account starts with this device's choices.
                    upload(state.value, uid)
                }
            }
        }
    }

    fun update(change: (DisplayPrefs) -> DisplayPrefs) {
        val before = state.value
        val next = change(before)
        if (uid == null && next.schools != before.schools && next.schools.isNotEmpty()) {
            store.set(LocalStore.Key.SIGNED_OUT_SCHOOLS, true)
        }
        store(next)
        uid?.let { upload(next, it) }
    }

    private fun store(prefs: DisplayPrefs) {
        state.value = prefs
        store.set(LocalStore.Key.DISPLAY_PREFS, prefs.fields.toJson())
    }

    private fun upload(prefs: DisplayPrefs, uid: String) {
        // The fields the site writes and the security rules allow, merged into what is stored, so a
        // setting the website adds later is not wiped by this app.
        document(uid).set(mapOf("prefs" to prefs.fields, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
    }

    private fun document(uid: String): DocumentReference = FirebaseSupport.db.collection("users").document(uid)
}
