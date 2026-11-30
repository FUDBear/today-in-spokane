package com.tms.spokanenewsalerts.ui.now

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tms.spokanenewsalerts.R
import com.tms.spokanenewsalerts.design.CategoryBadge
import com.tms.spokanenewsalerts.design.MonoLabel
import com.tms.spokanenewsalerts.design.SpokaneTheme
import com.tms.spokanenewsalerts.design.Typeface
import com.tms.spokanenewsalerts.design.accent
import com.tms.spokanenewsalerts.design.appFont
import com.tms.spokanenewsalerts.design.plainClickable
import com.tms.spokanenewsalerts.model.NewsAlert
import com.tms.spokanenewsalerts.model.SpokaneTime

object TimelineMetrics {
    val railWidth = 38.dp
    val railGap = 14.dp
}

/** The left rail of a timeline row: a 38dp node with a line running down to the next row. */
@Composable
internal fun TimelineRail(node: @Composable () -> Unit) {
    Column(Modifier.width(TimelineMetrics.railWidth).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        node()
        Box(Modifier.padding(vertical = 4.dp).width(1.5.dp).weight(1f).background(SpokaneTheme.colors.timelineLine))
    }
}

/** The small outlined NWS tag beside a meta line (.scanner-tag on the site). */
@Composable
fun TagPill(tag: NewsAlert.Tag) {
    val colors = SpokaneTheme.colors
    Box(
        Modifier.heightIn(min = 15.dp).border(1.dp, colors.secondary, RoundedCornerShape(3.dp)).padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(tag.label, style = appFont(Typeface.PlexMono, 9.5f, tracking = 0.1f), color = colors.secondary, maxLines = 1)
    }
}

/** One story in the timeline: badge on the rail, meta line, headline (2 lines) and a one-line preview of the details. */
@Composable
fun TimelineRow(alert: NewsAlert, isSaved: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SpokaneTheme.colors
    val spoken = listOfNotNull(
        if (alert.isBreaking) "Breaking" else null, alert.label, alert.tag?.spokenLabel, alert.title, alert.preview,
        alert.forecast?.chips?.joinToString(", "), alert.ownMeta ?: SpokaneTime.clock(alert.time),
    ).filter { it.isNotEmpty() }.joinToString(". ")
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min).plainClickable(onClick = onClick).clearAndSetSemantics {
            contentDescription = spoken
            role = Role.Button
            onClick { onClick(); true }
        },
        horizontalArrangement = Arrangement.spacedBy(TimelineMetrics.railGap),
    ) {
        TimelineRail { CategoryBadge(alert.category, icon = alert.icon) }
        Column(Modifier.weight(1f).padding(top = 7.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MonoLabel(alert.metaLine(), color = if (alert.isBreaking) colors.accent else colors.secondary, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                // Scanner reports carry no tag; their source line says it.
                alert.tag?.takeIf { it.showsPill }?.let { TagPill(it) }
                if (isSaved) {
                    Icon(painterResource(R.drawable.ic_tab_saved_fill), contentDescription = "Saved", tint = colors.ink, modifier = Modifier.size(11.dp))
                }
            }
            Text(
                alert.title,
                style = appFont(Typeface.Newsreader(if (alert.isBreaking) 600 else 500), if (alert.isBreaking) 23f else 19f, tracking = -0.01f, lineHeight = 1.22f),
                color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            // The start of the details, one line (the site's .source.preview). The place and source show on the story screen.
            if (alert.preview.isNotEmpty()) {
                Text(alert.preview, style = appFont(Typeface.PublicSans(400), 13f), color = colors.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // The morning forecast's quick facts: high and low, the chance of rain, the wind (.fc-chips on the site).
            alert.forecast?.chips?.takeIf { it.isNotEmpty() }?.let { chips ->
                FlowRow(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    chips.forEach { chip ->
                        Text(
                            chip, style = appFont(Typeface.PlexMono, 12f), color = colors.ink, maxLines = 1,
                            modifier = Modifier.clip(CircleShape).background(colors.card).padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Loading placeholder with the same rail geometry as a real row. */
@Composable
fun SkeletonRow(modifier: Modifier = Modifier) {
    val tone = SpokaneTheme.colors.photoPlaceholder
    @Composable
    fun bar(width: Dp?, height: Dp) {
        Box((if (width == null) Modifier.fillMaxWidth() else Modifier.width(width)).height(height).clip(RoundedCornerShape(3.dp)).background(tone))
    }
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(TimelineMetrics.railGap)) {
        TimelineRail { Box(Modifier.size(TimelineMetrics.railWidth).clip(CircleShape).background(tone)) }
        Column(Modifier.weight(1f).padding(top = 10.dp, bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            bar(110.dp, 9.dp)
            bar(null, 16.dp)
            bar(190.dp, 16.dp)
            bar(150.dp, 10.dp)
        }
    }
}
