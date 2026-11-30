package com.tms.spokanenewsalerts.data

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/**
 * Play builds prove themselves to Firebase with Play Integrity before a question may go to Gemini.
 * The app is registered under App Check > Apps > Play Integrity in the Firebase console
 * (docs/ASK.md). Debug builds use a debug token instead (src/debug).
 */
object AppCheckSetup {
    fun install() {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
    }
}
