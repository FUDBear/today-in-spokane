package com.tms.spokanenewsalerts.design

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tms.spokanenewsalerts.R

/** A tap target without Material's ripple, as the iOS app's `.buttonStyle(.plain)` rows and icons. */
fun Modifier.plainClickable(enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit): Modifier =
    clickable(interactionSource = null, indication = null, enabled = enabled, role = role, onClick = onClick)

/** Side margin of every screen. */
val ScreenMargin = 20.dp

/** A 1dp (or heavier) rule across the width. */
@Composable
fun Rule(modifier: Modifier = Modifier, color: Color = SpokaneTheme.colors.rule, thickness: Dp = 1.dp) {
    Box(modifier.fillMaxWidth().height(thickness).background(color))
}

/** Date line over a large serif title, closed by a heavy rule. */
@Composable
fun Masthead(title: String, dateLine: String, modifier: Modifier = Modifier) {
    val colors = SpokaneTheme.colors
    Column(modifier.fillMaxWidth().padding(top = 10.dp).padding(horizontal = ScreenMargin)) {
        MonoLabel(dateLine)
        Text(
            title,
            style = appFont(Typeface.Newsreader(600), 36f, tracking = -0.02f, lineHeight = 1.1f),
            color = colors.ink,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp).semantics { heading() },
        )
        Rule(color = colors.ink, thickness = 2.dp)
    }
}

/** The mono strip under the masthead: a section name and, optionally, a status on the right. */
@Composable
fun SubRule(leading: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Column(modifier.padding(horizontal = ScreenMargin)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            // The status keeps its full width at the right; the section name gives way if the two don't fit.
            MonoLabel(leading, maxLines = 1, modifier = Modifier.weight(1f))
            if (trailing != null) MonoLabel(trailing, maxLines = 1, modifier = Modifier.padding(start = 12.dp))
        }
        Rule(color = SpokaneTheme.colors.ink)
    }
}

/** Serif line for empty and error states. */
@Composable
fun EmptyNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = appFont(Typeface.Newsreader(500), 22f, lineHeight = 1.25f),
        color = SpokaneTheme.colors.secondary,
        modifier = modifier.fillMaxWidth().padding(vertical = 48.dp),
    )
}

enum class ActionKind { Filled, Outlined, Quiet }

/** Full-width action button: filled ink, ink outline, or a quieter outline (iOS `ActionButtonStyle`). */
@Composable
fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ActionKind = ActionKind.Outlined,
    enabled: Boolean = true,
    textColor: Color? = null,
    icon: Int? = null,
) {
    val colors = SpokaneTheme.colors
    val shape = RoundedCornerShape(8.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val content = textColor ?: if (kind == ActionKind.Filled) colors.onInk else colors.ink
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .alpha(if (!enabled) 0.5f else if (pressed) 0.6f else 1f)
            .clip(shape)
            .then(
                when (kind) {
                    ActionKind.Filled -> Modifier.background(colors.ink)
                    ActionKind.Outlined -> Modifier.border(BorderStroke(1.dp, colors.ink), shape)
                    ActionKind.Quiet -> Modifier.border(BorderStroke(1.dp, colors.timelineLine), shape)
                },
            )
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = appFont(Typeface.PublicSans(600), 15f), color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Two or more action buttons side by side, each taking an equal share. */
@Composable
fun ActionRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/**
 * The site's switch: a chip-colored track with a white knob when off, an ink track with a
 * paper-colored knob when on, so "on" stays clear in dark mode, where the ink is light.
 */
@Composable
fun InkSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val colors = SpokaneTheme.colors
    val knob by animateDpAsState(if (checked) 23.dp else 3.dp, tween(200), label = "knob")
    Box(
        modifier.size(width = 51.dp, height = 31.dp).clip(CircleShape).background(if (checked) colors.ink else colors.photoPlaceholder),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = knob)
                .size(25.dp)
                .then(if (checked) Modifier else Modifier.shadow(1.dp, CircleShape))
                .clip(CircleShape)
                .background(if (checked) colors.paper else Color.White),
        )
    }
}

/** A labelled switch, with an optional category dot and note (the site's Toggle). */
@Composable
fun SettingsToggle(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
    color: Color? = null,
) {
    val colors = SpokaneTheme.colors
    val haptics = LocalHapticFeedback.current
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(
                    value = checked, role = Role.Switch, interactionSource = remember { MutableInteractionSource() }, indication = null,
                    onValueChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCheckedChange(it)
                    },
                )
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (color != null) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(label, style = appFont(Typeface.PublicSans(600), 16f), color = colors.ink)
                if (note != null) {
                    Text(note, style = appFont(Typeface.PublicSans(400), 13f), color = colors.secondary, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            InkSwitch(checked)
        }
        Rule()
    }
}

data class FilterItem(
    val key: String,
    val label: String,
    val color: Color,
    val count: Int,
    /** Set when tapping the filter again, once selected, edits it (Schools: pick schools). It then shows a small gear. */
    val editLabel: String? = null,
)

/**
 * A scrolling row of filters: "All …" first, then each item with its color dot and count.
 * The phone version of the website's sidebar filter list.
 */
@Composable
fun FilterChips(
    allKey: String,
    allLabel: String,
    total: Int,
    items: List<FilterItem>,
    selection: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    onEdit: ((String) -> Unit)? = null,
) {
    val colors = SpokaneTheme.colors
    val haptics = LocalHapticFeedback.current
    Row(
        modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()).padding(horizontal = ScreenMargin),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        (listOf(FilterItem(allKey, allLabel, colors.tertiary, total)) + items).forEach { item ->
            val isSelected = selection == item.key
            val isEditable = isSelected && item.editLabel != null && onEdit != null
            Box(
                Modifier
                    .heightIn(min = 44.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (isEditable) onEdit?.invoke(item.key) else onSelect(item.key)
                    }
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${item.label}, ${item.count}"
                        selected = isSelected
                        if (isEditable) stateDescription = item.editLabel.orEmpty()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier
                        .heightIn(min = 34.dp)
                        .clip(CircleShape)
                        .then(if (isSelected) Modifier.background(colors.photoPlaceholder) else Modifier.border(1.dp, colors.rule, CircleShape))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(item.color))
                    Text(item.label, style = appFont(Typeface.PublicSans(if (isSelected) 600 else 400), 14f), color = colors.ink, maxLines = 1)
                    Text(item.count.toString(), style = appFont(Typeface.PlexMono, 12f), color = colors.tertiary, maxLines = 1)
                    if (isEditable) {
                        Icon(painterResource(R.drawable.ic_tab_settings), contentDescription = null, tint = colors.secondary, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
    }
}

/** The 44dp close button at the top right of every sheet. */
@Composable
fun CloseButton(onClick: () -> Unit, modifier: Modifier = Modifier, label: String = "Close") {
    Box(
        modifier.size(44.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_ui_close), contentDescription = null, tint = SpokaneTheme.colors.secondary, modifier = Modifier.size(20.dp))
    }
}

/** The mono label and close button that head every sheet, then its serif title. */
@Composable
fun SheetHeader(label: String, title: String?, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MonoLabel(label, modifier = Modifier.weight(1f))
            CloseButton(onClose)
        }
        if (title != null) SheetTitle(title)
    }
}

@Composable
fun SheetTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = appFont(Typeface.Newsreader(600), 30f, tracking = -0.015f), color = SpokaneTheme.colors.ink, modifier = modifier.semantics { heading() })
}

/** A labelled text field box in the site's style; [content] is the BasicTextField. */
@Composable
fun FieldBox(modifier: Modifier = Modifier, minHeight: Dp = 44.dp, content: @Composable () -> Unit) {
    val colors = SpokaneTheme.colors
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier.fillMaxWidth().defaultMinSize(minHeight = minHeight).clip(shape).background(colors.field).border(1.dp, colors.timelineLine, shape)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) { content() }
}

/** A sheet over the screen in the app's paper, as the iOS sheets: drag down, tap outside or press back to close. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PaperSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val colors = SpokaneTheme.colors
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.paper,
        contentColor = colors.ink,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        dragHandle = {
            Box(Modifier.padding(top = 8.dp, bottom = 4.dp).size(width = 36.dp, height = 5.dp).clip(CircleShape).background(colors.timelineLine))
        },
    ) { content() }
}
