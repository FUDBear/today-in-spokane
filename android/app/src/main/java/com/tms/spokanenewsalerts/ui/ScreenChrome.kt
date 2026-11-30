package com.tms.spokanenewsalerts.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tms.spokanenewsalerts.AppTab
import com.tms.spokanenewsalerts.R
import com.tms.spokanenewsalerts.design.FieldBox
import com.tms.spokanenewsalerts.design.Masthead
import com.tms.spokanenewsalerts.design.MonoLabel
import com.tms.spokanenewsalerts.design.Palette
import com.tms.spokanenewsalerts.design.ScreenMargin
import com.tms.spokanenewsalerts.design.SkySymbol
import com.tms.spokanenewsalerts.design.SpokaneTheme
import com.tms.spokanenewsalerts.design.SubRule
import com.tms.spokanenewsalerts.design.Typeface
import com.tms.spokanenewsalerts.design.appFont
import com.tms.spokanenewsalerts.design.plainClickable
import com.tms.spokanenewsalerts.model.AskPlan
import com.tms.spokanenewsalerts.model.Conditions
import com.tms.spokanenewsalerts.model.SpokaneTime
import kotlinx.coroutines.launch

/** The site's dotted underline under a value that opens its source. */
fun Modifier.dottedUnderline(color: Color): Modifier = drawBehind {
    val y = size.height - 1.dp.toPx()
    drawLine(
        color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.dp.toPx(), 3.dp.toPx())),
    )
}

/** Live temperature, AQI, gas price and search on the left; settings on the right. */
@Composable
fun BrandBar(conditions: Conditions?, searchable: Boolean) {
    val app = LocalApp.current
    val colors = SpokaneTheme.colors
    val browse = app.browse
    val router = app.router
    // No app name here: the masthead below names the screen.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The narrowest phones have no room for the weather.
        val showsWeather = maxWidth >= 360.dp
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = ScreenMargin, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (conditions != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    val temperature = conditions.temperature
                    if (temperature != null && showsWeather) {
                        ConditionsLink(
                            conditions.skySymbol(), temperature, colors.secondary, conditions.weatherLink,
                            "${temperature.dropLast(1)} degrees" + (conditions.sky?.let { ", $it" } ?: "") + ". Opens the forecast",
                        )
                    }
                    conditions.aqi?.let { aqi ->
                        ConditionsLink(
                            Conditions.airIconName, aqi.toString(), Palette.aqi(aqi), conditions.aqiLink,
                            "Air quality index $aqi" + (conditions.aqiLabel?.let { ", $it" } ?: "") + ". Opens the air quality page",
                        )
                    }
                    conditions.gas?.let { gas ->
                        // Phones have room for gas only; diesel is in the conditions card.
                        ConditionsLink(Conditions.gasIconName, gas.regular, colors.secondary, gas.url, "Gas ${gas.regular} a gallon. Opens the gas price page")
                    }
                }
            }
            if (searchable) {
                Box(
                    Modifier.size(width = 30.dp, height = 44.dp)
                        .plainClickable { if (browse.isSearching) browse.endSearch() else browse.isSearching = true }
                        .semantics { contentDescription = if (browse.isSearching) "Close search" else "Search" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_ui_search), contentDescription = null,
                        tint = if (browse.isSearching) colors.ink else colors.secondary, modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            // Settings left the tab bar for this gear (as on the site).
            Box(
                Modifier.size(width = 30.dp, height = 44.dp)
                    .plainClickable { router.tab = AppTab.Settings }
                    .semantics { contentDescription = "Settings"; selected = router.tab == AppTab.Settings },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_tab_settings), contentDescription = null,
                    tint = if (router.tab == AppTab.Settings) colors.ink else colors.secondary, modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

/**
 * One part of the header's conditions line: a 16dp line icon and its value with a dotted underline,
 * both in the value's color, opening the page the value comes from (which is its credit).
 */
@Composable
private fun ConditionsLink(icon: String?, text: String, color: Color, url: String, label: String) {
    val uriHandler = LocalUriHandler.current
    Row(
        Modifier.heightIn(min = 44.dp)
            .plainClickable { runCatching { uriHandler.openUri(url) } }
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick { runCatching { uriHandler.openUri(url) }; true }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SkySymbol(icon, size = 16.dp, color = color)
        Text(text, style = appFont(Typeface.PlexMono, 12f), color = color, maxLines = 1, modifier = Modifier.dottedUnderline(color))
    }
}

/**
 * The search box shown under the brand bar while searching. One query filters every tab, and a
 * sentence can be asked (docs/ASK.md): the Ask row under the box, or the keyboard's search key.
 */
@Composable
fun SearchBar(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val browse = app.browse
    val colors = SpokaneTheme.colors
    val focus = remember { FocusRequester() }
    val question = browse.query.trim().takeIf { AskPlan.isQuestion(it) }
    // Opens the answer and clears the search, as on the iPhone and the website.
    val ask = { asked: String ->
        browse.endSearch()
        app.router.ask(asked)
    }
    LaunchedEffect(Unit) { app.ask.refreshDeviceModel() }
    Column(modifier.fillMaxWidth()) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FieldBox(Modifier.weight(1f), minHeight = 40.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.ic_ui_search), contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(16.dp))
                Box(Modifier.weight(1f)) {
                    if (browse.query.isEmpty()) {
                        Text("Search, or ask a question", style = appFont(Typeface.PublicSans(400), 15f), color = colors.tertiary, maxLines = 1)
                    }
                    BasicTextField(
                        value = browse.query,
                        onValueChange = { browse.query = it },
                        singleLine = true,
                        textStyle = appFont(Typeface.PublicSans(400), 15f).copy(color = colors.ink),
                        cursorBrush = SolidColor(colors.ink),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { question?.let(ask) }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
                if (browse.query.isNotEmpty()) {
                    Box(
                        Modifier.size(width = 28.dp, height = 36.dp).plainClickable { browse.query = "" }.semantics { contentDescription = "Clear search" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.ic_ui_clear), contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Box(Modifier.heightIn(min = 44.dp).plainClickable { browse.endSearch() }, contentAlignment = Alignment.Center) {
            Text("Cancel", style = appFont(Typeface.PublicSans(600), 15f), color = colors.ink)
        }
    }
    if (question != null) {
        // "Ask: <the question>", and where it will be read.
        Column(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).plainClickable { ask(question) }.padding(top = 8.dp, bottom = 6.dp)
                .semantics(mergeDescendants = true) { },
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("Ask: $question", style = appFont(Typeface.PublicSans(600), 15f, lineHeight = 1.3f), color = colors.ink, maxLines = 2)
            Text(app.ask.noteBeforeAsking, style = appFont(Typeface.PublicSans(400), 13f, lineHeight = 1.35f), color = colors.secondary)
        }
    }
    }
    LaunchedEffect(Unit) { if (browse.query.isEmpty()) runCatching { focus.requestFocus() } }
}

/** Temperature with tonight's low, the AQI tinted by band, and gas prices (the site's conditions card). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConditionsCard(conditions: Conditions, modifier: Modifier = Modifier) {
    val colors = SpokaneTheme.colors
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.card).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MonoLabel("CONDITIONS · SPOKANE")
        // Three stats side by side when they fit; otherwise the later ones wrap onto their own lines.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            conditions.temperature?.let { temperature ->
                val note = conditions.lowNote ?: conditions.sky
                Stat(temperature, colors.ink, note, conditions.weatherLink, "${temperature.dropLast(1)} degrees" + (note?.let { ", $it" } ?: "") + ". Opens the forecast", conditions.skySymbol())
            }
            conditions.aqi?.let { aqi ->
                Stat(aqi.toString(), Palette.aqi(aqi), listOfNotNull("AQI", conditions.aqiLabel).joinToString(" · "), conditions.aqiLink,
                     "Air quality index $aqi" + (conditions.aqiLabel?.let { ", $it" } ?: "") + ". Opens the air quality page")
            }
            conditions.gas?.let { gas ->
                // "$4.85" over "Gas · Diesel $7.18", opening the page the prices come from.
                Stat(gas.regular, colors.ink, listOfNotNull("Gas", gas.diesel?.let { "Diesel $it" }).joinToString(" · "), gas.url,
                     "Gas ${gas.regular} a gallon" + (gas.diesel?.let { ", diesel $it" } ?: "") + ". Opens the gas price page")
            }
        }
    }
}

/** Every stat opens its source, so each note has the site's dotted underline. */
@Composable
private fun Stat(value: String, color: Color, note: String?, url: String, label: String, symbol: String? = null) {
    val uriHandler = LocalUriHandler.current
    Column(
        Modifier.plainClickable { runCatching { uriHandler.openUri(url) } }.clearAndSetSemantics {
            contentDescription = label
            role = Role.Button
            onClick { runCatching { uriHandler.openUri(url) }; true }
        },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SkySymbol(symbol, size = 30.dp)
            Text(value, style = appFont(Typeface.Newsreader(600), 34f), color = color)
        }
        if (!note.isNullOrEmpty()) {
            Text(note, style = appFont(Typeface.PublicSans(400), 13f), color = SpokaneTheme.colors.secondary, modifier = Modifier.dottedUnderline(SpokaneTheme.colors.secondary))
        }
    }
}

/** Paper fading to clear behind the status bar, so content scrolls under it cleanly. */
@Composable
fun StatusBarFade(modifier: Modifier = Modifier) {
    val paper = SpokaneTheme.colors.paper
    val height = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(
        modifier.fillMaxWidth().height(height + 10.dp).background(
            Brush.verticalGradient(0f to paper, 0.62f to paper, 0.8f to paper.copy(alpha = 0.85f), 1f to paper.copy(alpha = 0f)),
        ),
    )
}

/**
 * The shared page layout: brand bar (and search), masthead and sub-rule above scrolling content,
 * with the conditions card at the end, as on the site's phone layout. Pulling down refreshes when
 * [onRefresh] is given.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScroll(
    title: String,
    section: String?,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    status: String? = null,
    /** Off for screens that aren't lists of news (Settings). */
    isNewsScreen: Boolean = true,
    bottomPadding: Dp = 0.dp,
    onRefresh: (suspend () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val app = LocalApp.current
    val browse = app.browse
    val timeline by app.alerts.timeline.collectAsStateWithLifecycle()
    val conditions by app.alerts.conditions.collectAsStateWithLifecycle()
    val fresh = conditions?.takeIf { it.isFresh() }
    val scope = rememberCoroutineScope()
    var isRefreshing by remember { mutableStateOf(false) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val list: @Composable () -> Unit = {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = top, bottom = bottomPadding + 24.dp),
        ) {
            item(key = "chrome-brand") { BrandBar(fresh, searchable = isNewsScreen) }
            if (isNewsScreen && (browse.isSearching || browse.query.isNotEmpty())) {
                item(key = "chrome-search") { SearchBar(Modifier.padding(horizontal = ScreenMargin).padding(bottom = 4.dp)) }
            }
            item(key = "chrome-masthead") { Masthead(title, SpokaneTime.mastheadDate(timeline.day)) }
            if (section != null) item(key = "chrome-section") { SubRule(section, trailing = status) }
            content()
            if (isNewsScreen && fresh != null) {
                item(key = "chrome-conditions") { ConditionsCard(fresh, Modifier.padding(horizontal = ScreenMargin).padding(top = 36.dp)) }
            }
        }
    }
    Box(modifier.fillMaxSize()) {
        if (onRefresh != null) {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    isRefreshing = true
                    scope.launch {
                        onRefresh()
                        isRefreshing = false
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) { list() }
        } else {
            list()
        }
    }
}
