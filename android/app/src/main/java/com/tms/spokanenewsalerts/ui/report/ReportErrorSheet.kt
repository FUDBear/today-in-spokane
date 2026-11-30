package com.tms.spokanenewsalerts.ui.report

import com.tms.spokanenewsalerts.ui.LocalApp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.tms.spokanenewsalerts.BuildConfig
import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
import com.tms.spokanenewsalerts.data.FirebaseSupport
import com.tms.spokanenewsalerts.design.ActionButton
import com.tms.spokanenewsalerts.design.ActionKind
import com.tms.spokanenewsalerts.design.FieldBox
import com.tms.spokanenewsalerts.design.SheetHeader
import com.tms.spokanenewsalerts.design.SheetTitle
import com.tms.spokanenewsalerts.design.SpokaneTheme
import com.tms.spokanenewsalerts.design.Typeface
import com.tms.spokanenewsalerts.design.accent
import com.tms.spokanenewsalerts.design.appFont
import com.tms.spokanenewsalerts.design.plainClickable
import com.tms.spokanenewsalerts.model.ErrorReport
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private enum class SendState { Editing, Sending, Sent, Failed }

/**
 * Adds one document to `errorReports` (anyone may add; nobody can read). The security rules accept
 * exactly the fields in [ErrorReport.fields] plus `createdAt`, so nothing else is sent.
 */
private suspend fun send(context: android.content.Context, report: ErrorReport, reasons: Set<String>, message: String) {
    check(FirebaseSupport.isConfigured(context)) { "Firebase is not set up in this build." }
    val data = report.fields(reasons, message, FirebaseAuth.getInstance().currentUser?.uid, BuildConfig.VERSION_NAME).toMutableMap()
    data["createdAt"] = FieldValue.serverTimestamp()
    FirebaseSupport.db.collection(ErrorReport.collection).add(data).await()
}

/**
 * "Report error" on a story or road closure (the site's ReportError window): what's wrong, as chips
 * (several allowed), an optional note, then Send report and a thank-you.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportErrorSheet(report: ErrorReport, onDismiss: () -> Unit) {
    val app = LocalApp.current
    val colors = SpokaneTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val focus = LocalFocusManager.current
    var picked by remember { mutableStateOf(emptySet<String>()) }
    var message by remember { mutableStateOf("") }
    var state by remember { mutableStateOf(SendState.Editing) }
    val canSend = ErrorReport.canSend(picked, message) && state != SendState.Sending

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SheetHeader("REPORT AN ERROR", title = null, onClose = onDismiss)
        if (state == SendState.Sent) {
            SheetTitle("Thanks")
            Text("We'll take a look and fix it.", style = appFont(Typeface.PublicSans(400), 15f, lineHeight = 1.45f), color = colors.body)
            ActionButton("Done", onClick = onDismiss, kind = ActionKind.Filled)
            return@Column
        }
        SheetTitle("What's wrong?")
        Text(report.headline, style = appFont(Typeface.PublicSans(400), 15f, lineHeight = 1.45f), color = colors.secondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            report.reasons.forEach { reason ->
                val isOn = reason.key in picked
                Box(
                    Modifier.heightIn(min = 36.dp).clip(CircleShape)
                        .then(if (isOn) Modifier.background(colors.ink) else Modifier.border(1.dp, colors.timelineLine, CircleShape))
                        .plainClickable(role = Role.Checkbox) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            picked = if (isOn) picked - reason.key else picked + reason.key
                        }
                        .semantics { selected = isOn }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // One weight either way, so picking a chip never re-wraps the rows.
                    Text(reason.label, style = appFont(Typeface.PublicSans(500), 14f), color = if (isOn) colors.onInk else colors.ink)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Anything else? (optional)", style = appFont(Typeface.PublicSans(600), 14f), color = colors.ink)
            FieldBox(minHeight = 108.dp) {
                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 84.dp)) {
                    if (message.isEmpty()) Text("What should it say?", style = appFont(Typeface.PublicSans(400), 16f), color = colors.tertiary)
                    BasicTextField(
                        value = message,
                        onValueChange = { message = it.take(ErrorReport.messageLimit) },
                        textStyle = appFont(Typeface.PublicSans(400), 16f, lineHeight = 1.4f).copy(color = colors.ink),
                        cursorBrush = SolidColor(colors.ink),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        minLines = 4, maxLines = 8,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (state == SendState.Failed) {
            Text("Couldn't send the report. Please try again.", style = appFont(Typeface.PublicSans(400), 14f), color = colors.accent)
        }
        ActionButton(
            if (state == SendState.Sending) "Sending…" else "Send report",
            onClick = {
                focus.clearFocus()
                state = SendState.Sending
                scope.launch {
                    state = try {
                        send(context, report, picked, message)
                        ReaderAnalytics.reportedError(
                            report.kind.rawValue, report.reasons.map { it.key }.filter { it in picked }, report.itemID,
                            app.alerts.timeline.value.loadedAlerts.firstOrNull { it.id == report.itemID },
                        )
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        SendState.Sent
                    } catch (_: Exception) {
                        SendState.Failed
                    }
                }
            },
            kind = ActionKind.Filled, enabled = canSend,
        )
    }
}
