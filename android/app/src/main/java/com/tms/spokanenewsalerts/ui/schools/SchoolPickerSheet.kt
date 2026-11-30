package com.tms.spokanenewsalerts.ui.schools

import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tms.spokanenewsalerts.design.ActionButton
import com.tms.spokanenewsalerts.design.ActionKind
import com.tms.spokanenewsalerts.design.EmptyNote
import com.tms.spokanenewsalerts.design.FieldBox
import com.tms.spokanenewsalerts.design.MonoLabel
import com.tms.spokanenewsalerts.design.Rule
import com.tms.spokanenewsalerts.design.ScreenMargin
import com.tms.spokanenewsalerts.design.SheetHeader
import com.tms.spokanenewsalerts.design.SpokaneTheme
import com.tms.spokanenewsalerts.design.Typeface
import com.tms.spokanenewsalerts.design.appFont
import com.tms.spokanenewsalerts.design.plainClickable
import com.tms.spokanenewsalerts.model.School
import com.tms.spokanenewsalerts.ui.LocalApp
import com.tms.spokanenewsalerts.ui.now.SkeletonRow

/**
 * The school picker (the site's SchoolsModal), opened from Settings and the Schools category.
 * Schools are chips grouped by level; tapping one picks it or drops it, saved as you go. Only the
 * list scrolls: the heading and search stay at the top, the count and Done at the bottom.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchoolPickerSheet(onDismiss: () -> Unit) {
    val app = LocalApp.current
    val colors = SpokaneTheme.colors
    val haptics = LocalHapticFeedback.current
    val prefs by app.prefs.prefs.collectAsStateWithLifecycle()
    val schools by app.schools.schools.collectAsStateWithLifecycle()
    val account by app.accounts.account.collectAsStateWithLifecycle()
    var find by remember { mutableStateOf("") }
    val picked = prefs.schools

    fun toggle(id: Int) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        app.prefs.update { current -> current.copy(schools = if (id in current.schools) current.schools - id else current.schools + id) }
        ReaderAnalytics.changedSetting("schools", app.prefs.prefs.value.schools.size.toString())
    }

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.94f).navigationBarsPadding()) {
        Column(Modifier.padding(horizontal = ScreenMargin).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SheetHeader("YOUR SCHOOLS", "Pick your schools", onClose = onDismiss)
            Text(
                "Their games, no-school days, dances and other events appear in your timeline at 6 AM on the day.",
                style = appFont(Typeface.PublicSans(400), 15f, lineHeight = 1.45f), color = colors.body,
            )
            if (account == null) {
                // Signed out, picks stay on this phone; signing in keeps them everywhere.
                Box(Modifier.heightIn(min = 44.dp).plainClickable {
                    app.router.signInFromSchoolPicker()
                    ReaderAnalytics.promptedSignIn("schools")
                }, contentAlignment = Alignment.CenterStart) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = colors.ink, fontWeight = FontWeight.Bold)) { append("Sign in") }
                            append(" to keep your schools on all your devices.")
                        },
                        style = appFont(Typeface.PublicSans(400), 14f, lineHeight = 1.45f), color = colors.body,
                    )
                }
            }
            FieldBox {
                Box(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
                    if (find.isEmpty()) Text("Find a school", style = appFont(Typeface.PublicSans(400), 16f), color = colors.tertiary)
                    BasicTextField(
                        value = find, onValueChange = { find = it }, singleLine = true,
                        textStyle = appFont(Typeface.PublicSans(400), 16f).copy(color = colors.ink),
                        cursorBrush = SolidColor(colors.ink),
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Rule()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = ScreenMargin).padding(bottom = 16.dp)) {
            val list = schools
            if (list == null) {
                repeat(3) { SkeletonRow() }
            } else {
                val needle = find.trim().lowercase()
                val shown = list.filter { needle.isEmpty() || it.name.lowercase().contains(needle) }
                if (shown.isEmpty()) {
                    EmptyNote(if (list.isEmpty()) "The school list isn't available yet." else "No school matches “$find”.")
                }
                School.Level.entries.forEach { level ->
                    val group = shown.filter { it.level == level }
                    if (group.isNotEmpty()) {
                        MonoLabel(level.rawValue.uppercase(), color = colors.tertiary, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            group.forEach { school ->
                                val isPicked = school.id in picked
                                // A tap-to-pick school: filled in ink when picked.
                                Box(
                                    Modifier.heightIn(min = 44.dp).plainClickable(role = Role.Checkbox) { toggle(school.id) }
                                        .semantics { contentDescription = school.name; selected = isPicked },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        Modifier.heightIn(min = 34.dp).clip(CircleShape)
                                            .background(if (isPicked) colors.ink else colors.field)
                                            .border(1.dp, if (isPicked) colors.ink else colors.timelineLine, CircleShape)
                                            .padding(horizontal = 13.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(school.shortName, style = appFont(Typeface.PublicSans(600), 14f), color = if (isPicked) colors.onInk else colors.body, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Rule()
        Row(Modifier.fillMaxWidth().padding(horizontal = ScreenMargin, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            MonoLabel(if (picked.isEmpty()) "NONE PICKED" else "${picked.size} PICKED", modifier = Modifier.weight(1f))
            ActionButton("Done", onClick = onDismiss, kind = ActionKind.Filled, modifier = Modifier.width(110.dp))
        }
    }
}
