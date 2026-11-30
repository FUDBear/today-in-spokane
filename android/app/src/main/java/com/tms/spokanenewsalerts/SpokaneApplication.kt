package com.tms.spokanenewsalerts

import android.app.Application

/** Creates the app's dependencies once; Firebase starts itself from google-services.json before this runs. */
class SpokaneApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
