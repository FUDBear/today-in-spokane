package com.tms.spokanenewsalerts.data

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug builds prove themselves to Firebase with a debug token. The first launch that asks Gemini
 * prints it in Logcat (tag `DebugAppCheckProvider`); register it in the Firebase console under
 * App Check > Apps > the Android app > Manage debug tokens. Never commit a debug token.
 * (The release build's copy of this file does nothing: docs/ASK.md.)
 */
object AppCheckSetup {
    fun install() {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
    }
}
