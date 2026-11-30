package com.tms.spokanenewsalerts.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.tms.spokanenewsalerts.AppTab

/** The bottom bar: Now, Roads, Saved, with the bold or filled icon for the selected tab. */
@Composable
fun TabBar(selection: AppTab, onSelect: (AppTab) -> Unit, modifier: Modifier = Modifier) {
    val colors = SpokaneTheme.colors
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    Column(modifier.fillMaxWidth().background(colors.paper)) {
        Rule()
        // Tab labels stay near their designed size; the bar has no room to grow.
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.2f))) {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 8.dp, bottom = 4.dp).padding(horizontal = 6.dp)) {
                AppTab.bar.forEach { tab ->
                    val isSelected = selection == tab
                    val tint = if (isSelected) colors.ink else colors.tertiary
                    Column(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                                if (!isSelected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(tab)
                            }
                            .semantics { selected = isSelected },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        Icon(painterResource(if (isSelected) tab.selectedIcon else tab.icon), contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                        Text(tab.label, style = appFont(Typeface.PublicSans(600), 11f), color = tint, maxLines = 1)
                    }
                }
            }
        }
    }
}
