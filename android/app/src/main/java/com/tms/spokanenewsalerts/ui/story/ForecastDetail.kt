package com.tms.spokanenewsalerts.ui.story

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.tms.spokanenewsalerts.design.MonoLabel
import com.tms.spokanenewsalerts.design.Palette
import com.tms.spokanenewsalerts.design.Rule
import com.tms.spokanenewsalerts.design.SpokaneTheme
import com.tms.spokanenewsalerts.design.Typeface
import com.tms.spokanenewsalerts.design.appFont
import com.tms.spokanenewsalerts.design.drawable
import com.tms.spokanenewsalerts.design.icon
import com.tms.spokanenewsalerts.model.AlertCategory
import com.tms.spokanenewsalerts.model.Forecast

/**
 * The morning forecast's page, between its headline and its credit: the big high and low, the
 * four parts of the day, the Weather Service's text for today and tonight, then rain, wind,
 * sunrise and sunset (ForecastDetail in the website's App.jsx). Called inside the story's column.
 */
@Composable
fun ForecastDetail(forecast: Forecast) {
    val colors = SpokaneTheme.colors
    val body = appFont(Typeface.PublicSans(400), 16f, lineHeight = 1.55f)

    forecast.high?.let { high ->
        val spoken = listOfNotNull("High $high degrees", forecast.low?.let { "low $it degrees" }).joinToString(", ")
        Row(Modifier.clearAndSetSemantics { contentDescription = spoken }, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("$high°", style = appFont(Typeface.Newsreader(500), 72f, tracking = -0.03f, lineHeight = 0.95f), color = colors.ink, modifier = Modifier.alignByBaseline())
            forecast.low?.let {
                Text("$it°", style = appFont(Typeface.Newsreader(500), 36f, lineHeight = 1f), color = colors.secondary, modifier = Modifier.alignByBaseline())
            }
            MonoLabel(forecast.temperatureLabel, modifier = Modifier.padding(start = 8.dp).alignByBaseline())
        }
    }

    if (forecast.parts.isNotEmpty()) {
        Column(Modifier.fillMaxWidth()) {
            Rule()
            Row(Modifier.fillMaxWidth()) {
                forecast.parts.forEach { part ->
                    val spoken = listOfNotNull(
                        part.label, part.tempF?.let { "$it degrees" },
                        if (part.precipChance >= 10) "${part.precipChance} percent chance of ${forecast.precipKind.lowercase()}" else null,
                    ).joinToString(", ")
                    Column(
                        Modifier.weight(1f).padding(vertical = 14.dp, horizontal = 2.dp).clearAndSetSemantics { contentDescription = spoken },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MonoLabel(part.label.uppercase(), maxLines = 1)
                        Icon(
                            painterResource(part.icon?.drawable ?: AlertCategory.WEATHER.icon), contentDescription = null,
                            tint = colors.ink, modifier = Modifier.size(26.dp),
                        )
                        Text(part.tempF?.let { "$it°" } ?: "–", style = appFont(Typeface.Newsreader(500), 22f), color = colors.ink)
                        Text(part.chance, style = appFont(Typeface.PlexMono, 12f), color = if (colors.isDark) colors.secondary else Palette.weather)
                    }
                }
            }
            Rule()
        }
    }

    if (forecast.summary.isNotEmpty()) Text(forecast.summary, style = body, color = colors.body)
    forecast.tonight?.let { tonight ->
        Text(
            buildAnnotatedString {
                withStyle(appFont(Typeface.PublicSans(700), 16f).toSpanStyle()) { append("Tonight: ") }
                append(tonight)
            },
            style = body, color = colors.body,
        )
    }

    // Two to a line: rain or snow, wind, sunrise, sunset.
    Column(Modifier.fillMaxWidth().padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        forecast.facts.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                pair.forEach { (label, value) ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MonoLabel(label)
                        Text(value, style = appFont(Typeface.PublicSans(600), 15f), color = colors.ink)
                    }
                }
                if (pair.size == 1) Column(Modifier.weight(1f)) {}
            }
        }
    }
}
