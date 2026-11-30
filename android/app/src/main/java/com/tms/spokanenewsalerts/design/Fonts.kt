package com.tms.spokanenewsalerts.design

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.tms.spokanenewsalerts.R

/**
 * The design's fonts (all SIL Open Font License, licenses/): Newsreader for the masthead and
 * headlines, Public Sans for body and labels, IBM Plex Mono for meta lines. Newsreader and Public
 * Sans are variable fonts; each weight the design uses is listed so FontWeight picks the right one.
 * iOS also follows Newsreader's optical-size axis with the text size (Typography.swift); add an
 * "opsz" variation per style if headlines look too light or too heavy next to iOS.
 */
object SpokaneFonts {
    private fun variable(resource: Int, weight: Int) =
        Font(resource, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

    val newsreader = FontFamily(
        variable(R.font.newsreader, 400),
        variable(R.font.newsreader, 500),
        variable(R.font.newsreader, 600),
    )

    val publicSans = FontFamily(
        variable(R.font.public_sans, 400),
        variable(R.font.public_sans, 500),
        variable(R.font.public_sans, 600),
        variable(R.font.public_sans, 700),
    )

    val plexMono = FontFamily(Font(R.font.ibm_plex_mono, FontWeight.Normal))
}
