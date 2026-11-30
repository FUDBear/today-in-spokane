import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
// app/google-services.json comes from the Firebase console (see docs/SETUP.md) and stays out of Git.
// Without it the app still builds; Firebase features are unavailable until it is added.
if (file("google-services.json").exists()) { apply(plugin = "com.google.gms.google-services") }

// Machine-local values (never committed): MAPS_API_KEY for the road and story maps.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

// Release signing comes from environment variables on the build machine, never from source.
val releaseSigningNames = listOf("SNA_KEYSTORE_PATH", "SNA_KEYSTORE_PASSWORD", "SNA_KEY_ALIAS", "SNA_KEY_PASSWORD")
val releaseSigningValues = releaseSigningNames.associateWith { providers.environmentVariable(it).orNull }
val releaseSigningRequested = releaseSigningValues.values.any { it != null }
val releaseSigningReady = releaseSigningValues.values.all { !it.isNullOrBlank() }
if (releaseSigningRequested) {
    require(releaseSigningReady) { "Release signing needs all four SNA_ signing environment variables (values are not printed)." }
    val keystore = File(releaseSigningValues.getValue("SNA_KEYSTORE_PATH")!!)
    require(keystore.isAbsolute && keystore.isFile) { "SNA_KEYSTORE_PATH must be an absolute path to an existing keystore." }
}

android {
    namespace = "com.tms.spokanenewsalerts"
    compileSdk = 37
    defaultConfig {
        // Same identifier as the iOS app. It can never change once the app is on Google Play.
        applicationId = "com.tms.spokanenewsalerts"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "1.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["mapsApiKey"] = localProperties.getProperty("MAPS_API_KEY", "")
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    if (releaseSigningReady) {
        signingConfigs.create("release") {
            storeFile = File(releaseSigningValues.getValue("SNA_KEYSTORE_PATH")!!)
            storePassword = releaseSigningValues.getValue("SNA_KEYSTORE_PASSWORD")
            keyAlias = releaseSigningValues.getValue("SNA_KEY_ALIAS")
            keyPassword = releaseSigningValues.getValue("SNA_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            if (releaseSigningReady) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

dependencies {
    // Same versions as PrecepGo-Android. Add new libraries here as milestones need them (docs/PLAN.md).
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation(platform("com.google.firebase:firebase-bom:34.18.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-functions")
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.firebase:firebase-analytics")
    // Ask (docs/ASK.md): Firebase AI Logic's hybrid inference. Gemini Nano on phones that have it, Gemini in the
    // cloud on the rest. The on-device half is not in the Firebase BoM yet, so both versions are pinned together.
    implementation("com.google.firebase:firebase-ai:18.2.0")
    implementation("com.google.firebase:firebase-ai-ondevice:16.0.0-beta08")
    // AI Logic only answers apps that pass App Check. Debug builds use a debug token (src/debug); release builds
    // use Play Integrity (src/release).
    implementation("com.google.firebase:firebase-appcheck")
    implementation("com.google.firebase:firebase-appcheck-playintegrity")
    debugImplementation("com.google.firebase:firebase-appcheck-debug")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    // Play services pulls in an old Fragment library; the permission prompts (Activity Result API) need 1.3 or newer.
    constraints { implementation("androidx.fragment:fragment:1.8.5") }
    testImplementation("junit:junit:4.13.2")
}

tasks.register("verifyReleaseSigning") {
    group = "verification"
    description = "Require external release signing credentials without printing their values."
    doLast { check(releaseSigningReady) { "Release signing is not configured. See docs/RELEASE.md." } }
}
