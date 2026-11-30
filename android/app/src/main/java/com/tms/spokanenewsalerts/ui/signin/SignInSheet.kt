package com.tms.spokanenewsalerts.ui.signin

import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tms.spokanenewsalerts.data.AccountRepository
import com.tms.spokanenewsalerts.design.ActionButton
import com.tms.spokanenewsalerts.design.ActionKind
import com.tms.spokanenewsalerts.design.FieldBox
import com.tms.spokanenewsalerts.design.MonoLabel
import com.tms.spokanenewsalerts.design.Rule
import com.tms.spokanenewsalerts.design.SheetHeader
import com.tms.spokanenewsalerts.design.SpokaneTheme
import com.tms.spokanenewsalerts.design.Typeface
import com.tms.spokanenewsalerts.design.accent
import com.tms.spokanenewsalerts.design.appFont
import com.tms.spokanenewsalerts.design.success
import kotlinx.coroutines.launch

private enum class Mode { SignIn, Create, Reset }

/**
 * Sign in, create an account, or reset a password (the site's sign-in window), with Sign in with
 * Google where iOS has Sign in with Apple (docs/ANDROID_DECISIONS.md §2).
 */
@Composable
fun SignInSheet(accounts: AccountRepository, forSchools: Boolean, privacyUrl: String, onDismiss: () -> Unit) {
    val colors = SpokaneTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account by accounts.account.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf(Mode.SignIn) }
    var firstName by rememberSaveable { mutableStateOf("") }
    var lastName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    // Why the sheet opened, for the statistics.
    val reason = if (forSchools) "schools" else "save"

    // Already signed in (or just signed in): there's nothing for this sheet to do.
    LaunchedEffect(account) { if (account != null) onDismiss() }

    fun run(action: suspend () -> Unit) {
        isBusy = true
        error = null
        note = null
        scope.launch {
            try {
                action()
            } catch (failure: Exception) {
                error = AccountRepository.message(failure)
            }
            isBusy = false
        }
    }

    fun switchTo(next: Mode) {
        mode = next
        error = null
        note = null
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SheetHeader(
            label = if (forSchools) "YOUR SCHOOLS" else "SAVE STORIES",
            title = when (mode) {
                Mode.SignIn -> "Sign in"
                Mode.Create -> "Create an account"
                Mode.Reset -> "Reset your password"
            },
            onClose = onDismiss,
        )
        Text(
            when {
                mode == Mode.Reset -> "Enter your email and we'll send you a link."
                forSchools -> "Sign in to keep your schools and settings on all your devices."
                else -> "Sign in to save stories and read them later on any device."
            },
            style = appFont(Typeface.PublicSans(400), 15f, lineHeight = 1.45f), color = colors.body,
        )
        if (mode != Mode.Reset && accounts.offersGoogle) {
            ActionButton(
                if (mode == Mode.Create) "Sign up with Google" else "Sign in with Google",
                onClick = {
                    run {
                        if (accounts.signInWithGoogle(context)) ReaderAnalytics.signedUp("google", reason) else ReaderAnalytics.signedIn("google", reason)
                    }
                },
                kind = ActionKind.Outlined, enabled = !isBusy,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Rule(Modifier.weight(1f))
                MonoLabel("OR", color = colors.tertiary)
                Rule(Modifier.weight(1f))
            }
        }
        if (mode == Mode.Create) {
            // Optional, as on the site: they go to the reader's profile.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field("First name", firstName, { firstName = it }, Modifier.weight(1f), capitalization = KeyboardCapitalization.Words)
                Field("Last name", lastName, { lastName = it }, Modifier.weight(1f), capitalization = KeyboardCapitalization.Words)
            }
        }
        Field("Email", email, { email = it }, keyboardType = KeyboardType.Email)
        if (mode != Mode.Reset) {
            Field("Password", password, { password = it }, keyboardType = KeyboardType.Password, isSecret = true)
        }
        error?.let { Text(it, style = appFont(Typeface.PublicSans(400), 14f), color = colors.accent) }
        note?.let { Text(it, style = appFont(Typeface.PublicSans(400), 14f), color = colors.success) }
        ActionButton(
            if (isBusy) "One moment…" else when (mode) {
                Mode.SignIn -> "Sign in"
                Mode.Create -> "Create account"
                Mode.Reset -> "Send reset link"
            },
            onClick = {
                val address = email.trim()
                when (mode) {
                    Mode.Reset -> run {
                        accounts.sendPasswordReset(address)
                        note = "If there's an account for that email, a link to reset the password is on its way."
                    }
                    Mode.Create -> run {
                        accounts.createAccount(address, password, firstName.trim().take(60), lastName.trim().take(60))
                        ReaderAnalytics.signedUp("password", reason)
                    }
                    Mode.SignIn -> run {
                        accounts.signIn(address, password)
                        ReaderAnalytics.signedIn("password", reason)
                    }
                }
            },
            kind = ActionKind.Filled,
            enabled = !isBusy && email.isNotEmpty() && (mode == Mode.Reset || password.length >= 6),
        )
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            when (mode) {
                Mode.SignIn -> {
                    LinkText("Create an account") { switchTo(Mode.Create) }
                    Spacer(Modifier.weight(1f))
                    LinkText("Forgot password?") { switchTo(Mode.Reset) }
                }
                Mode.Create -> {
                    Text("Already have an account? ", style = appFont(Typeface.PublicSans(600), 14f), color = colors.secondary)
                    LinkText("Sign in") { switchTo(Mode.SignIn) }
                }
                Mode.Reset -> LinkText("Back to sign in") { switchTo(Mode.SignIn) }
            }
        }
        // As on the site's sign-in window.
        Text(
            buildAnnotatedString {
                append("How we handle your information: ")
                withLink(LinkAnnotation.Url(privacyUrl, TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline)))) { append("Privacy policy") }
            },
            style = appFont(Typeface.PublicSans(400), 13f, lineHeight = 1.4f), color = colors.secondary,
        )
    }
}

@Composable
private fun LinkText(text: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = appFont(Typeface.PublicSans(600), 14f), color = SpokaneTheme.colors.ink)
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    isSecret: Boolean = false,
) {
    val colors = SpokaneTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = appFont(Typeface.PublicSans(600), 14f), color = colors.ink)
        FieldBox {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = appFont(Typeface.PublicSans(400), 16f).copy(color = colors.ink),
                cursorBrush = SolidColor(colors.ink),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, capitalization = capitalization, autoCorrectEnabled = false),
                visualTransformation = if (isSecret) PasswordVisualTransformation() else VisualTransformation.None,
                modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp),
            )
        }
    }
}
