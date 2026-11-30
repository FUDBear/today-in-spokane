package com.tms.spokanenewsalerts.data

/**
 * Release builds do not ask Gemini yet (`AskModel.usesCloud`), so they carry no App Check provider.
 * When they do, install Play Integrity's here (docs/ASK.md).
 */
object AppCheckSetup {
    fun install() = Unit
}
