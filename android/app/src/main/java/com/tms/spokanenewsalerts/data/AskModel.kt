package com.tms.spokanenewsalerts.data

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.Firebase
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.InferenceSource
import com.google.firebase.ai.OnDeviceConfig
import com.google.firebase.ai.OnDeviceModelStatus
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.generationConfig
import com.tms.spokanenewsalerts.BuildConfig
import com.tms.spokanenewsalerts.model.AskPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.time.Instant

/**
 * Reads a plain-sentence question with Firebase AI Logic's hybrid inference: Gemini Nano on the
 * phone where it has one, and Google's Gemini in the cloud where it doesn't.
 *
 * The model only says what the question is asking for (an [AskPlan]). It is never asked for the
 * answer and never sees the app's listings: `AskSearch` finds those. Only the question's own words
 * and today's date are sent to it. (iOS `AskModel`; the website's `site/src/askModel.js`.)
 */
@OptIn(PublicPreviewAPI::class)   // hybrid inference is a public preview
class AskModel(private val context: Context, private val scope: CoroutineScope) {
    /** What read the question. */
    enum class Engine(val rawValue: String) {
        /** The phone's own model: the question did not leave the phone. */
        ON_DEVICE("on_device"),

        /** Gemini, through Firebase AI Logic: this phone has no on-device model. */
        CLOUD("cloud"),

        /** No model could be reached: the question's words were looked up as they are. */
        WORDS("words"),
    }

    data class Reading(val plan: AskPlan, val engine: Engine)

    /** Whether this phone can read a question itself (Gemini Nano is on it and ready). Null until checked. */
    var readsOnDevice: Boolean? by mutableStateOf(null)
        private set

    /**
     * Whether a question may go to Gemini when the phone can't read it. Debug builds only for now:
     * a Play build stays on the phone until the app has a production App Check provider (Play
     * Integrity), Play's Data safety form says a question may be sent to Google, and the owner
     * turns this on (docs/ASK.md). Then this becomes true for every build.
     */
    val usesCloud: Boolean get() = BuildConfig.DEBUG && isConfigured

    private val isConfigured: Boolean get() = FirebaseSupport.isConfigured(context)
    private var status: OnDeviceModelStatus = OnDeviceModelStatus.UNAVAILABLE
    private var isAppCheckInstalled = false
    private var isDownloading = false

    /** A question is read once however often its answer is shown. */
    private val readings = mutableMapOf<String, Reading>()

    /** Asks the phone whether its model is ready. Cheap; called when the search box opens and before each question. */
    suspend fun refreshDeviceModel() {
        status = (if (isConfigured) runCatching { model(InferenceMode.ONLY_ON_DEVICE).onDeviceExtension?.checkStatus() }.getOrNull() else null)
            ?: OnDeviceModelStatus.UNAVAILABLE
        readsOnDevice = status == OnDeviceModelStatus.AVAILABLE
    }

    /** Reads the question. Never fails: with no model to ask, it reads the words as they are. */
    suspend fun read(question: String, now: Instant = Instant.now()): Reading {
        readings[question]?.let { return it }
        refreshDeviceModel()
        val onDevice = readsOnDevice == true
        // The phone's model is several gigabytes, kept by Android and shared between apps. The SDK
        // does not fetch it by itself; debug builds do, so a test phone has it for the next question.
        if (BuildConfig.DEBUG && status == OnDeviceModelStatus.DOWNLOADABLE) startDownload()
        // "hybrid" is the app's route: the phone's model when it is ready, Gemini when it isn't. If
        // the phone's model then fails on this question, Gemini gets one try of its own.
        val routes = when {
            usesCloud -> listOfNotNull("hybrid" to InferenceMode.PREFER_ON_DEVICE, ("cloud only" to InferenceMode.ONLY_IN_CLOUD).takeIf { onDevice })
            onDevice -> listOf("on device only" to InferenceMode.ONLY_ON_DEVICE)
            else -> emptyList()
        }
        for ((name, mode) in routes) {
            try {
                return readWithModel(question, now, mode).also { readings[question] = it }
            } catch (error: CancellationException) {
                throw error   // the reader left the screen
            } catch (error: Exception) {
                Log.i(TAG, "No model could read the question ($name): $error")
            }
        }
        return Reading(AskPlan.fromWords(question), Engine.WORDS)
    }

    /** One try, with Firebase AI Logic choosing the model by [mode]. */
    private suspend fun readWithModel(question: String, now: Instant, mode: InferenceMode): Reading {
        installAppCheck()
        // The phone's model takes no form to fill in: the instructions, the form and the question go as one prompt.
        val response = withTimeoutOrNull(WAIT_MILLIS) { model(mode).generateContent(AskPlan.prompt(question, now)) }
            ?: throw IllegalStateException("the model took too long")
        val form = JSONObject(AskPlan.jsonIn(response.text.orEmpty()) ?: throw IllegalStateException("the model's reply has no form in it"))
        fun list(name: String): List<String> = form.optJSONArray(name)?.let { array -> (0 until array.length()).map { array.optString(it) } }.orEmpty()
        // What the model hands back is cleaned, then held to the question's own words.
        val plan = AskPlan.fromModel(
            topics = list("topics"), days = form.optString("when"), eventKinds = list("eventKinds"), categories = list("categories"),
            keywords = list("keywords"), freeOnly = form.optBoolean("freeOnly", false),
        ).grounded(question)
        return Reading(plan, if (response.inferenceSource == InferenceSource.ON_DEVICE) Engine.ON_DEVICE else Engine.CLOUD)
    }

    /**
     * Firebase AI Logic's hybrid model: one handle for the phone's model and the cloud's, and [mode]
     * says which may answer. Both are asked for the likeliest reading, not a sampled one (temperature
     * 0, and only the top choice on the phone): the same question should not read one way now and
     * another way a minute later.
     */
    private fun model(mode: InferenceMode) = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
        modelName = cloudModelName,
        generationConfig = generationConfig { temperature = 0f },
        onDeviceConfig = OnDeviceConfig(mode = mode, maxOutputTokens = MAX_REPLY_TOKENS, temperature = 0f, topK = 1),
    )

    /** AI Logic only answers apps that pass App Check; the phone's own model needs none of it. */
    private fun installAppCheck() {
        if (isAppCheckInstalled || !usesCloud) return
        isAppCheckInstalled = true
        runCatching { AppCheckSetup.install() }.onFailure { Log.i(TAG, "App Check was not set up: $it") }
    }

    private fun startDownload() {
        if (isDownloading) return
        isDownloading = true
        scope.launch {
            runCatching { model(InferenceMode.ONLY_ON_DEVICE).onDeviceExtension?.download()?.collect { step -> Log.d(TAG, "The phone's model: $step") } }
                .onFailure { Log.i(TAG, "The phone's model was not fetched: $it") }
            isDownloading = false
            refreshDeviceModel()
        }
    }

    // --- Saying where the question is read

    /** Under the Ask row, before the question is asked. */
    val noteBeforeAsking: String
        get() = when {
            readsOnDevice == true && usesCloud -> "Read on this phone. If it can’t be, Google’s Gemini reads it."
            // A Play build: the phone reads it, or its words are looked for. Nothing goes to Google.
            readsOnDevice == true -> "Read on this phone."
            usesCloud -> "Read by Google’s Gemini. Only the question is sent."
            else -> "Looks for these words in events, alerts and roads."
        }

    /** Under the answer. A model only ever sorts the question; said where one did. */
    fun noteAfterAsking(reading: Reading): String {
        val text = when (reading.engine) {
            Engine.ON_DEVICE -> "Your question was read on this phone, by its on-device model. It did not leave your phone."
            Engine.CLOUD ->
                if (readsOnDevice == true) "This phone’s own model could not read this question, so Google’s Gemini read it. Only the question was sent, with nothing about you."
                else "This phone has no on-device model, so Google’s Gemini read your question. Only the question was sent, with nothing about you."
            // Nothing read it: the phone has no model (or it failed), and Gemini wasn't asked or reachable.
            Engine.WORDS -> "No model read your question on this phone, so the app looked for its words."
        }
        return text + if (reading.engine == Engine.WORDS) "" else " The listings are the app’s own: the model only sorts the question."
    }

    companion object {
        /** The cloud model: Gemini's fast, low-cost one, which is enough to sort a sentence into a search. */
        const val cloudModelName = "gemini-3.5-flash-lite"

        private const val TAG = "ask"
        /** The form is a few short lists; this stops the rare answer that never ends. */
        private const val MAX_REPLY_TOKENS = 300
        /** A model that has not answered by then is given up on. */
        private const val WAIT_MILLIS = 30_000L
    }
}
