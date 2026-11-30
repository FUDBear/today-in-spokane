package com.tms.spokanenewsalerts.design

import androidx.compose.ui.graphics.Color

/**
 * The site's colors (site/src/styles.css) with their dark-mode values, as in the iOS app's
 * Design/Palette.swift. Names match iOS so code ports line for line.
 */
data class SpokaneColors(
    val paper: Color,
    val card: Color,
    val photoPlaceholder: Color,
    val ink: Color,
    val body: Color,
    val secondary: Color,
    val tertiary: Color,
    val rule: Color,
    val timelineLine: Color,
    /** Text and icons on an ink-filled button or chip. */
    val onInk: Color,
    /** Search and form field fill. */
    val field: Color,
    /** Government's circle: the ink in light mode, a warm gray in dark mode. */
    val governmentInk: Color,
    val isDark: Boolean,
)

val LightSpokaneColors = SpokaneColors(
    paper = Color(0xFFF6F4F0), card = Color(0xFFEFECE6), photoPlaceholder = Color(0xFFE6E1D8),
    ink = Color(0xFF1C1A17), body = Color(0xFF33302B), secondary = Color(0xFF5E5952), tertiary = Color(0xFF8A847A),
    rule = Color(0xFFE4E0D8), timelineLine = Color(0xFFCFC9BE), onInk = Color(0xFFFFFFFF), field = Color(0xFFFBFAF7),
    governmentInk = Color(0xFF1C1A17), isDark = false,
)

val DarkSpokaneColors = SpokaneColors(
    paper = Color(0xFF151412), card = Color(0xFF24221F), photoPlaceholder = Color(0xFF34312C),
    ink = Color(0xFFF2EFE9), body = Color(0xFFD9D5CD), secondary = Color(0xFFABA499), tertiary = Color(0xFF807A70),
    rule = Color(0xFF2A2724), timelineLine = Color(0xFF3B3732), onInk = Color(0xFF151412), field = Color(0xFF1D1B19),
    governmentInk = Color(0xFF6F6A62), isDark = true,
)

/** Fire red doubles as the brand mark, the breaking accent and error text. */
val SpokaneColors.accent: Color get() = Color(0xFFA83E2E)

/** Community green, for "done" notes. */
val SpokaneColors.success: Color get() = Color(0xFF3F724D)

/** Colors that are the same in light and dark mode (sRGB equivalents of the site's oklch values). */
object Palette {
    val fire = Color(0xFFA83E2E)        // oklch(0.52 0.17 30)
    val traffic = Color(0xFFA46B23)     // oklch(0.58 0.13 65)
    val weather = Color(0xFF266E88)     // oklch(0.5 0.1 220)
    val crime = Color(0xFF5E4988)       // oklch(0.46 0.11 300)
    val community = Color(0xFF3F724D)   // oklch(0.5 0.1 155)
    val schools = Color(0xFFA53C75)     // oklch(0.52 0.15 350), raspberry
    val sports = Color(0xFF2F4989)      // oklch(0.42 0.11 265), navy
    val olive = Color(0xFF887000)   // oklch(0.55 0.12 95)

    /** US AQI bands → color, as on the site (aqiColor in categories.js). */
    fun aqi(value: Int): Color = when {
        value <= 50 -> community
        value <= 100 -> olive
        value <= 150 -> Color(0xFFA45E00)   // oklch(0.55 0.13 65)
        value <= 200 -> fire
        value <= 300 -> Color(0xFF763584)   // oklch(0.45 0.14 320)
        else -> Color(0xFF751E26)           // oklch(0.38 0.12 20)
    }

    /** The site's road source colors (ROAD_SOURCES in App.jsx). */
    val wsdot = Color(0xFF3E7A5A)
    val cityOfSpokane = Color(0xFF2F5E8C)
    val spokaneValley = Color(0xFF8C5A2F)
    val spokaneCounty = Color(0xFF6B4F8C)
}
