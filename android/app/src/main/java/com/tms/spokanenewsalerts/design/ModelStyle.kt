package com.tms.spokanenewsalerts.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tms.spokanenewsalerts.R
import com.tms.spokanenewsalerts.model.AlertCategory
import com.tms.spokanenewsalerts.model.EventKind
import com.tms.spokanenewsalerts.model.NewsAlert
import com.tms.spokanenewsalerts.model.RoadAlert

/** The colors and drawables that go with the models, which carry only names (`model/` has no Android imports). */

fun AlertCategory.color(colors: SpokaneColors): Color = when (this) {
    AlertCategory.FIRE -> Palette.fire
    AlertCategory.TRAFFIC -> Palette.traffic
    AlertCategory.WEATHER -> Palette.weather
    AlertCategory.CRIME -> Palette.crime
    AlertCategory.GOVERNMENT -> colors.governmentInk
    AlertCategory.COMMUNITY -> Palette.community
    AlertCategory.SCHOOLS -> Palette.schools
    AlertCategory.SPORTS -> Palette.sports
}

val AlertCategory.icon: Int
    get() = when (this) {
        AlertCategory.FIRE -> R.drawable.ic_category_fire
        AlertCategory.TRAFFIC -> R.drawable.ic_category_traffic
        AlertCategory.WEATHER -> R.drawable.ic_category_weather
        AlertCategory.CRIME -> R.drawable.ic_category_crime
        AlertCategory.GOVERNMENT -> R.drawable.ic_category_government
        AlertCategory.COMMUNITY -> R.drawable.ic_category_community
        AlertCategory.SCHOOLS -> R.drawable.ic_category_schools
        AlertCategory.SPORTS -> R.drawable.ic_category_sports
    }

/** The site's category colors, reused so Events looks like the rest of the app. */
val EventKind.color: Color
    get() = when (this) {
        EventKind.MUSIC -> Palette.crime          // purple
        EventKind.SPORTS -> Palette.sports        // navy
        EventKind.ARTS -> Palette.schools         // raspberry
        EventKind.FAMILY -> Palette.traffic       // amber
        EventKind.FOOD -> Palette.olive
        EventKind.COMMUNITY -> Palette.community  // green
    }

val EventKind.icon: Int
    get() = when (this) {
        EventKind.MUSIC -> R.drawable.ic_category_event_music
        EventKind.SPORTS -> R.drawable.ic_category_sports
        EventKind.ARTS -> R.drawable.ic_category_event_arts
        EventKind.FAMILY -> R.drawable.ic_category_event_family
        EventKind.FOOD -> R.drawable.ic_entry_lunch
        EventKind.COMMUNITY -> R.drawable.ic_category_community
    }

fun RoadAlert.Impact.color(colors: SpokaneColors): Color = when (this) {
    RoadAlert.Impact.HIGH -> Palette.fire
    RoadAlert.Impact.MEDIUM -> Palette.traffic
    else -> colors.secondary
}

val RoadAlert.Source.color: Color
    get() = when (this) {
        RoadAlert.Source.WSDOT -> Palette.wsdot
        RoadAlert.Source.SPOKANE -> Palette.cityOfSpokane
        RoadAlert.Source.VALLEY -> Palette.spokaneValley
        RoadAlert.Source.COUNTY -> Palette.spokaneCounty
    }

/** The drawable for one of the iOS asset names the models return ("wx-clear", "cond-air"), or null. */
fun symbolDrawable(name: String?): Int? = when (name) {
    "wx-clear" -> R.drawable.ic_wx_clear
    "wx-clear-night" -> R.drawable.ic_wx_clear_night
    "wx-partly" -> R.drawable.ic_wx_partly
    "wx-partly-night" -> R.drawable.ic_wx_partly_night
    "wx-cloudy" -> R.drawable.ic_wx_cloudy
    "wx-fog" -> R.drawable.ic_wx_fog
    "wx-drizzle" -> R.drawable.ic_wx_drizzle
    "wx-sleet" -> R.drawable.ic_wx_sleet
    "wx-rain" -> R.drawable.ic_wx_rain
    "wx-heavy-rain" -> R.drawable.ic_wx_heavy_rain
    "wx-snow" -> R.drawable.ic_wx_snow
    "wx-storm" -> R.drawable.ic_wx_storm
    "wx-smoke" -> R.drawable.ic_wx_smoke
    "wx-haze" -> R.drawable.ic_wx_haze
    "wx-wind" -> R.drawable.ic_wx_wind
    "cond-air" -> R.drawable.ic_cond_air
    "cond-gas" -> R.drawable.ic_cond_gas
    else -> null
}

/** A weather icon in the newspaper's ink: one of the app's line drawings, tinted like the text beside it. */
@Composable
fun SkySymbol(name: String?, size: Dp = 15.dp, color: Color = SpokaneTheme.colors.ink) {
    val drawable = symbolDrawable(name) ?: return
    Icon(painterResource(drawable), contentDescription = null, tint = color, modifier = Modifier.size(size))
}

val NewsAlert.Icon.drawable: Int
    get() = when (this) {
        NewsAlert.Icon.LIGHTNING -> R.drawable.ic_entry_lightning
        NewsAlert.Icon.CONGESTION -> R.drawable.ic_entry_congestion
        NewsAlert.Icon.LUNCH -> R.drawable.ic_entry_lunch
        NewsAlert.Icon.TORNADO -> R.drawable.ic_entry_tornado
        NewsAlert.Icon.STORM -> R.drawable.ic_wx_storm
        NewsAlert.Icon.FLOOD -> R.drawable.ic_entry_flood
        NewsAlert.Icon.FOG -> R.drawable.ic_wx_fog
        NewsAlert.Icon.SMOKE -> R.drawable.ic_entry_smoke
        NewsAlert.Icon.FIRE -> R.drawable.ic_category_fire
        NewsAlert.Icon.SLEET -> R.drawable.ic_wx_sleet
        NewsAlert.Icon.SNOW -> R.drawable.ic_wx_snow
        NewsAlert.Icon.THERMOMETER -> R.drawable.ic_entry_thermometer
        NewsAlert.Icon.SUN -> R.drawable.ic_wx_clear
        NewsAlert.Icon.WIND -> R.drawable.ic_cond_air
        NewsAlert.Icon.RAIN -> R.drawable.ic_wx_rain
        NewsAlert.Icon.PARTLY -> R.drawable.ic_wx_partly
        NewsAlert.Icon.CLOUDY -> R.drawable.ic_wx_cloudy
        NewsAlert.Icon.DRIZZLE -> R.drawable.ic_wx_drizzle
        NewsAlert.Icon.CLEAR_NIGHT -> R.drawable.ic_wx_clear_night
        NewsAlert.Icon.PARTLY_NIGHT -> R.drawable.ic_wx_partly_night
        NewsAlert.Icon.SOFTBALL -> R.drawable.ic_sport_softball
        NewsAlert.Icon.FOOTBALL -> R.drawable.ic_sport_football
        NewsAlert.Icon.BASKETBALL -> R.drawable.ic_sport_basketball
        NewsAlert.Icon.VOLLEYBALL -> R.drawable.ic_sport_volleyball
        NewsAlert.Icon.BASEBALL -> R.drawable.ic_sport_baseball
        NewsAlert.Icon.SOCCER -> R.drawable.ic_sport_soccer
        NewsAlert.Icon.HOCKEY -> R.drawable.ic_sport_hockey
        NewsAlert.Icon.WRESTLING -> R.drawable.ic_sport_wrestling
        NewsAlert.Icon.SWIMMING -> R.drawable.ic_sport_swimming
        NewsAlert.Icon.CROSS_COUNTRY -> R.drawable.ic_sport_cross_country
        NewsAlert.Icon.TRACK -> R.drawable.ic_sport_track
        NewsAlert.Icon.TENNIS -> R.drawable.ic_sport_tennis
        NewsAlert.Icon.GOLF -> R.drawable.ic_sport_golf
        NewsAlert.Icon.GYMNASTICS -> R.drawable.ic_sport_gymnastics
        NewsAlert.Icon.BOWLING -> R.drawable.ic_sport_bowling
        NewsAlert.Icon.CHEER -> R.drawable.ic_sport_cheer
    }

/** A category's icon (or an entry's own, [icon]) in white on a circle of the category's color. */
@Composable
fun CategoryBadge(category: AlertCategory, modifier: Modifier = Modifier, diameter: Dp = 38.dp, iconSize: Dp = 23.dp, icon: NewsAlert.Icon? = null) {
    Box(modifier.size(diameter).clip(CircleShape).background(category.color(SpokaneTheme.colors)), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon?.drawable ?: category.icon), contentDescription = null, tint = Color.White, modifier = Modifier.size(iconSize))
    }
}
