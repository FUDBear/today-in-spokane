package com.tms.spokanenewsalerts.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalSpokaneColors = staticCompositionLocalOf { LightSpokaneColors }

/**
 * The app's look. [darkTheme] will follow Settings > Appearance (prefs.theme: "system", "light",
 * "dark"), synced with the website; until Milestone 8 it follows the phone.
 * Material 3 is only a base for system components (pickers, dialogs); screens draw with
 * [SpokaneTheme.colors] and [SpokaneFonts], as the iOS app does.
 */
@Composable
fun SpokaneTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (darkTheme) DarkSpokaneColors else LightSpokaneColors
    val material = if (darkTheme) {
        darkColorScheme(primary = colors.ink, onPrimary = colors.onInk, background = colors.paper, surface = colors.paper,
                        onBackground = colors.ink, onSurface = colors.ink)
    } else {
        lightColorScheme(primary = colors.ink, onPrimary = colors.onInk, background = colors.paper, surface = colors.paper,
                         onBackground = colors.ink, onSurface = colors.ink)
    }
    CompositionLocalProvider(LocalSpokaneColors provides colors) {
        MaterialTheme(colorScheme = material, content = content)
    }
}

object SpokaneTheme {
    val colors: SpokaneColors
        @Composable @ReadOnlyComposable get() = LocalSpokaneColors.current
}
