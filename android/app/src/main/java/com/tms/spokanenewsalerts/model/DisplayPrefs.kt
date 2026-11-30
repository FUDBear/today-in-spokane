package com.tms.spokanenewsalerts.model

/**
 * Light or dark mode, as the reader picks it in Settings > Appearance. Saved as `prefs.theme` with
 * the other settings (`"system"`, `"light"`, `"dark"`), so it matches the website (theme.js).
 */
enum class AppTheme(val rawValue: String, val label: String) {
    SYSTEM("system", "System"), LIGHT("light", "Light"), DARK("dark", "Dark");

    val id: String get() = rawValue

    companion object {
        /** Anything other than "light" or "dark" follows the phone, as on the site. */
        fun fromStored(stored: String?): AppTheme = entries.firstOrNull { it.rawValue == stored } ?: SYSTEM
    }
}

/**
 * What appears in the feed, shared with the website (`usePrefs` in site/src/data.js): stored on
 * the device, and in `users/{uid}.prefs` when signed in so it follows the reader everywhere.
 */
data class DisplayPrefs(
    /**
     * Category key → shown. Missing keys count as shown. The feed filters by category only (the
     * site's `wanted`); older `updates`, `importantOnly` and `scanner` settings are ignored.
     */
    val categories: Map<String, Boolean> = emptyMap(),
    /**
     * Apptegy ids of the schools picked in the school picker, in the order picked; their events
     * go into the Now timeline.
     */
    val schools: List<Int> = emptyList(),
    /** Light or dark mode: "system" (follows the phone), "light" or "dark" ([AppTheme]). */
    val theme: String = AppTheme.SYSTEM.rawValue,
    /** Whose school lunch is in the timeline: "elementary", "middle", "high" or "off" ([LunchLevel]). */
    val lunch: String = LunchLevel.ELEMENTARY.rawValue,
    /** The morning forecast in the timeline (Settings' "Morning forecast"). Shown unless turned off. */
    val forecast: Boolean = true,
) {
    fun shows(category: AlertCategory): Boolean = categories[category.rawValue] != false

    /** The site's `wanted` filter, and its "Morning forecast" switch. */
    fun wants(alert: NewsAlert): Boolean = shows(alert.category) && (forecast || alert.tag != NewsAlert.Tag.FORECAST)

    /** "Morning forecast" reads as on only while Weather is shown too, as on the site. */
    val showsForecast: Boolean get() = forecast && shows(AlertCategory.WEATHER)

    /** Turning the forecast on also shows Weather again; turning it off leaves Weather alone. */
    fun showingForecast(on: Boolean): DisplayPrefs =
        if (on) copy(forecast = true, categories = categories + (AlertCategory.WEATHER.rawValue to true)) else copy(forecast = false)

    /** These prefs with `schools` added after the ones already picked (picks made signed out, at sign-in). */
    fun adding(schools: List<Int>): DisplayPrefs {
        val all = this.schools.toMutableList()
        for (id in schools) if (id !in all) all += id
        return copy(schools = all)
    }

    val shownCategoryCount: Int get() = AlertCategory.entries.count(::shows)

    val appTheme: AppTheme get() = AppTheme.fromStored(theme)

    val lunchLevel: LunchLevel get() = LunchLevel.fromStored(lunch)

    /** The `prefs` map as the site writes it: every category listed. */
    val fields: Map<String, Any?>
        get() = mapOf(
            "categories" to AlertCategory.entries.associate { it.rawValue to shows(it) },
            "schools" to schools,
            "theme" to appTheme.rawValue,
            "lunch" to lunchLevel.rawValue,
            "forecast" to forecast,
        )

    companion object {
        val default = DisplayPrefs()

        /**
         * Reads `prefs` as the site writes it, filling in defaults for anything missing (also how
         * prefs kept on the device by an older version, without `schools`, `theme` or `lunch`, still load).
         */
        fun fromFields(fields: Map<String, Any?>): DisplayPrefs = DisplayPrefs(
            categories = (Fields.map(fields["categories"]) ?: emptyMap())
                .mapNotNull { (key, value) -> (value as? Boolean)?.let { key to it } }.toMap(),
            schools = (fields["schools"] as? List<*> ?: emptyList<Any?>()).mapNotNull { (it as? Number)?.toInt() },
            theme = AppTheme.fromStored(fields["theme"] as? String).rawValue,
            lunch = LunchLevel.fromStored(fields["lunch"] as? String).rawValue,
            forecast = fields["forecast"] != false,
        )
    }
}
