package com.tms.spokanenewsalerts.data

import android.content.Context
import android.os.Build
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.functions.FirebaseFunctions
import com.tms.spokanenewsalerts.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.TimeZone

/**
 * What `registerClient` is told about this install: platform, app version and build, Android
 * version, phone model, language and time zone. Nothing that identifies the phone.
 */
object ClientInfo {
    val current: Map<String, String>
        get() = mapOf(
            "platform" to "android",
            "appVersion" to BuildConfig.VERSION_NAME,
            "build" to BuildConfig.VERSION_CODE.toString(),
            "osVersion" to "Android ${Build.VERSION.RELEASE}",
            "deviceModel" to "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            "locale" to Locale.getDefault().toLanguageTag(),
            "timeZone" to TimeZone.getDefault().id,
        )
}

/**
 * The optional reader account (Firebase Authentication), shared with the website. Reading never
 * needs one; saving stories and keeping settings across devices do. Email/password or Sign in
 * with Google (docs/ANDROID_DECISIONS.md §2).
 */
class AccountRepository(private val context: Context, private val scope: CoroutineScope) {
    data class Account(val uid: String, val email: String?, val usesApple: Boolean)

    private val isEnabled = FirebaseSupport.isConfigured(context)
    private val accountState = MutableStateFlow<Account?>(null)
    private val checking = MutableStateFlow(isEnabled)

    /** null when signed out. */
    val account: StateFlow<Account?> = accountState
    /** True until Firebase has restored any saved sign-in. */
    val isChecking: StateFlow<Boolean> = checking

    private var isStarted = false
    /** Names to send with the next registerClient call: from the sign-up form or Google's profile. */
    private var pendingNames: Pair<String, String>? = null
    /** The account already registered since the app started. */
    private var registeredUid: String? = null

    /** The web client ID Google sign-in needs; it comes with google-services.json. 0 when missing. */
    private val webClientId: Int = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)

    val offersGoogle: Boolean get() = isEnabled && webClientId != 0

    fun start() {
        if (!isEnabled || isStarted) return
        isStarted = true
        FirebaseAuth.getInstance().addAuthStateListener { auth ->
            val user = auth.currentUser
            accountState.value = user?.let { Account(it.uid, it.email, it.providerData.any { info -> info.providerId == "apple.com" }) }
            checking.value = false
            user?.let { registerClient(it.uid) }
        }
    }

    suspend fun signIn(email: String, password: String) {
        FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password).await()
    }

    /** Names are optional (blank ones are never sent). */
    suspend fun createAccount(email: String, password: String, firstName: String = "", lastName: String = "") {
        pendingNames = firstName to lastName
        try {
            val result = FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password).await()
            // As the site does: the account's display name from the form (optional).
            val displayName = "$firstName $lastName".trim()
            if (displayName.isNotEmpty()) {
                runCatching { result.user?.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(displayName).build())?.await() }
            }
        } catch (error: Exception) {
            pendingNames = null
            throw error
        }
    }

    suspend fun sendPasswordReset(email: String) {
        FirebaseAuth.getInstance().sendPasswordResetEmail(email).await()
    }

    /**
     * [activity] must be the activity on screen: Google's account chooser opens over it.
     * True when this made a new account.
     */
    suspend fun signInWithGoogle(activity: Context): Boolean {
        check(offersGoogle) { "Google sign-in is not set up in this build." }
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(context.getString(webClientId))
            .build()
        val response = CredentialManager.create(activity).getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
        val credential = response.credential
        check(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "Not a Google credential." }
        val google = GoogleIdTokenCredential.createFrom(credential.data)
        if (!google.givenName.isNullOrBlank() || !google.familyName.isNullOrBlank()) {
            pendingNames = (google.givenName ?: "") to (google.familyName ?: "")
        }
        val result = FirebaseAuth.getInstance().signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await()
        return result.additionalUserInfo?.isNewUser == true
    }

    fun signOut() {
        FirebaseAuth.getInstance().signOut()
        registeredUid = null
        scope.launch { runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) } }
    }

    /**
     * Tells the server this reader uses the Android app, which version and on what phone, once per
     * launch and after each sign-in (`registerClient` in the site's Cloud Functions keeps
     * `profiles/{uid}` the same for every platform). No location, IP or device identifier is sent.
     * Failures (offline, the function not deployed yet) are ignored: it never blocks the app.
     */
    private fun registerClient(uid: String) {
        if (registeredUid == uid) return
        registeredUid = uid
        val data = ClientInfo.current.toMutableMap()
        pendingNames?.let { (first, last) ->
            if (first.isNotBlank()) data["firstName"] = first
            if (last.isNotBlank()) data["lastName"] = last
        }
        pendingNames = null
        scope.launch { runCatching { FirebaseFunctions.getInstance().getHttpsCallable("registerClient").call(data).await() } }
    }

    /**
     * Deletes the reader's saved stories and settings, then the account: the saved list
     * `users/{uid}/lists/saved`, any saves left in the old `users/{uid}/saved` documents, and
     * `users/{uid}` (settings).
     */
    suspend fun deleteAccount() {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        val db = FirebaseSupport.db
        val userDocument = db.collection("users").document(user.uid)
        val oldSaves = userDocument.collection("saved").get().await()
        val batch = db.batch()
        oldSaves.documents.forEach { batch.delete(it.reference) }
        batch.delete(userDocument.collection("lists").document("saved"))
        batch.delete(userDocument)
        batch.commit().await()
        user.delete().await()
        registeredUid = null
    }

    companion object {
        const val GENERIC_ERROR = "Something went wrong. Please try again."

        /** The site's wording for sign-in problems (AUTH_ERRORS in App.jsx); null when the reader cancelled. */
        fun message(error: Throwable): String? {
            if (error is GetCredentialCancellationException) return null
            if (error is FirebaseNetworkException) return "Couldn't reach the server. Check your connection."
            if (error is FirebaseTooManyRequestsException) return "Too many tries. Wait a minute and try again."
            val code = (error as? FirebaseAuthException)?.errorCode ?: return GENERIC_ERROR
            return when (code) {
                "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_INVALID_LOGIN_CREDENTIALS" -> "That email and password don't match an account."
                "ERROR_INVALID_EMAIL" -> "That doesn't look like an email address."
                "ERROR_USER_NOT_FOUND" -> "There's no account with that email."
                "ERROR_EMAIL_ALREADY_IN_USE" -> "There's already an account with that email. Sign in instead."
                "ERROR_WEAK_PASSWORD" -> "Use a password of at least 6 characters."
                "ERROR_TOO_MANY_REQUESTS" -> "Too many tries. Wait a minute and try again."
                "ERROR_NETWORK_REQUEST_FAILED" -> "Couldn't reach the server. Check your connection."
                "ERROR_OPERATION_NOT_ALLOWED" -> "This way of signing in isn't turned on yet."
                "ERROR_REQUIRES_RECENT_LOGIN" -> "For your security, sign out, sign back in, and then delete the account."
                else -> GENERIC_ERROR
            }
        }
    }
}
