package com.tms.spokanenewsalerts.design

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.tms.spokanenewsalerts.R
import java.util.concurrent.ConcurrentHashMap

/** The design's three families (iOS Typography.swift `Typeface`). */
sealed interface Typeface {
    /** Serif for the masthead and headlines. Weight is the variable font's `wght` value (500, 600). */
    data class Newsreader(val weight: Int) : Typeface
    /** Sans for brand, body and labels (400, 500, 600, 700). */
    data class PublicSans(val weight: Int) : Typeface
    /** Mono for meta lines and conditions. */
    data object PlexMono : Typeface
}

private val newsreaderFamilies = ConcurrentHashMap<Long, FontFamily>()

/**
 * Newsreader at a weight, following the optical-size axis with the text size the way the browser
 * does for the web design (and iOS does in `Typeface.uiFont`).
 */
private fun newsreader(weight: Int, size: Float): FontFamily {
    val opticalSize = size.coerceIn(6f, 72f)
    val key = weight.toLong() * 1000 + (opticalSize * 4).toLong()
    return newsreaderFamilies.getOrPut(key) {
        FontFamily(
            Font(
                R.font.newsreader, FontWeight(weight),
                variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("opsz", opticalSize)),
            ),
        )
    }
}

/**
 * One of the design's fonts at a size in sp (so it follows the system font size, as iOS follows
 * Dynamic Type). [tracking] is letter spacing in em and [lineHeight] a multiple of the font size,
 * as in the design's CSS.
 */
fun appFont(face: Typeface, size: Float, tracking: Float = 0f, lineHeight: Float? = null): TextStyle {
    val (family, weight) = when (face) {
        is Typeface.Newsreader -> newsreader(face.weight, size) to FontWeight(face.weight)
        is Typeface.PublicSans -> SpokaneFonts.publicSans to FontWeight(face.weight)
        Typeface.PlexMono -> SpokaneFonts.plexMono to FontWeight.Normal
    }
    return TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size.sp,
        letterSpacing = if (tracking == 0f) TextUnit.Unspecified else tracking.em,
        lineHeight = lineHeight?.em ?: TextUnit.Unspecified,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
}

/** The uppercase mono label used for dates, meta lines and sub-rules (iOS `monoLabel`). */
val monoLabelStyle: TextStyle = appFont(Typeface.PlexMono, 11f, tracking = 0.08f)

@Composable
fun MonoLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = SpokaneTheme.colors.secondary,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(text, modifier = modifier, style = monoLabelStyle, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}
