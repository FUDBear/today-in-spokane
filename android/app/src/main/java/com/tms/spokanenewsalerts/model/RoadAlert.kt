package com.tms.spokanenewsalerts.model

import java.time.Instant

/**
 * Road work and closures from `meta/roads`, written by the PC from WSDOT and the local
 * governments' notices (see roads.py and localroads.py in the pipeline repo).
 */
class RoadsReport(alerts: List<RoadAlert>, val updatedAt: Instant?) {
    /** Newest first; the more serious first on the same day. */
    val alerts: List<RoadAlert> = RoadAlert.sorted(alerts)

    /** "6 ALERTS · 12:05", counting what's shown after filtering. */
    fun statusLine(showing: Int): String {
        val text = "$showing ${if (showing == 1) "ALERT" else "ALERTS"}"
        val updatedAt = updatedAt ?: return text
        return "$text · ${SpokaneTime.clock(updatedAt)}"
    }

    /** What a tapped road closure notification opens. */
    sealed class Target {
        /** One closure: its detail. */
        data class Detail(val alert: RoadAlert) : Target()

        /** Several: the list, scrolled to this one (the first still listed). */
        data class ListAt(val id: String) : Target()

        /** All of them have since been cleared: just the list. */
        data object None : Target()
    }

    /** `ids` are a notification's road ids (`meta/roads` → `alerts[].id`), in its order. */
    fun target(ids: List<String>): Target {
        val found = ids.mapNotNull { id -> alerts.firstOrNull { it.id == id } }
        val first = found.firstOrNull() ?: return Target.None
        return if (found.size == 1) Target.Detail(first) else Target.ListAt(first.id)
    }

    override fun equals(other: Any?): Boolean =
        other is RoadsReport && other.alerts == alerts && other.updatedAt == updatedAt

    override fun hashCode(): Int = 31 * alerts.hashCode() + (updatedAt?.hashCode() ?: 0)

    override fun toString(): String = "RoadsReport(alerts=$alerts, updatedAt=$updatedAt)"

    companion object {
        val empty = RoadsReport(emptyList(), null)

        /** Firestore timestamps must already be converted. */
        fun fromFields(fields: Map<String, Any?>): RoadsReport =
            RoadsReport(Fields.maps(fields["alerts"]).mapNotNull(RoadAlert::fromFields), Fields.date(fields["updatedAt"]))
    }
}

data class RoadAlert(
    val id: String,
    val source: Source,
    val title: String? = null,
    val text: String,
    val context: String? = null,
    val impact: Impact,
    val roads: List<String> = emptyList(),
    val url: String? = null,
    val until: Instant? = null,
    val updatedAt: Instant? = null,
    val location: Location? = null,
) {
    enum class Impact(val rawValue: String, val rank: Int) {
        HIGH("high", 0), MEDIUM("medium", 1), LOW("low", 2), UNKNOWN("unknown", 3);

        companion object {
            fun fromRaw(rawValue: String?): Impact? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    enum class Source(
        /** As the PC writes it in `source`. */
        val rawValue: String,
        /** As listed in the filters. */
        val filterLabel: String,
        /** As printed on the source line. */
        val shortLabel: String,
    ) {
        WSDOT("WSDOT", "State highways", "WSDOT"),
        SPOKANE("City of Spokane", "City of Spokane", "CITY OF SPOKANE"),
        VALLEY("City of Spokane Valley", "Spokane Valley", "SPOKANE VALLEY"),
        COUNTY("Spokane County", "Spokane County", "SPOKANE COUNTY");

        companion object {
            fun fromRaw(rawValue: String?): Source? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    /** Where WSDOT puts the alert on its map. Build with [Location.of], which refuses bad spots. */
    data class Location(val latitude: Double, val longitude: Double) {
        companion object {
            /** Null when either is missing, zero or off the globe. */
            fun of(latitude: Double?, longitude: Double?): Location? {
                if (latitude == null || longitude == null || latitude == 0.0 || longitude == 0.0) return null
                if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
                return Location(latitude, longitude)
            }
        }
    }

    /** Search, as on the site: title, notice, context and road names. `needle` is already lowercased. */
    fun matches(needle: String): Boolean =
        needle.isEmpty() || "${title ?: ""} $text ${context ?: ""} ${roads.joinToString(" ")}".lowercase().contains(needle)

    /** "HIGH IMPACT · I-90" */
    val metaLine: String
        get() {
            val impactText = if (impact == Impact.UNKNOWN) null else "${impact.rawValue.uppercase()} IMPACT"
            return (listOfNotNull(impactText) + roads).joinToString(" · ")
        }

    /** "WSDOT · UNTIL OCT 16 · UPDATED OCT 14" */
    val sourceLine: String
        get() {
            val parts = mutableListOf(source.shortLabel)
            until?.let { parts += "UNTIL ${SpokaneTime.shortDate(it)}" }
            updatedAt?.let {
                val verb = when (source) {
                    Source.SPOKANE -> "WEEKLY NOTICE OF"
                    Source.VALLEY -> "POSTED"
                    Source.WSDOT, Source.COUNTY -> "UPDATED"
                }
                parts += "$verb ${SpokaneTime.shortDate(it)}"
            }
            return parts.joinToString(" · ")
        }

    companion object {
        /** Null without text. `until` and `updatedAt` are ISO strings. */
        fun fromFields(fields: Map<String, Any?>): RoadAlert? {
            val text = Fields.text(fields["text"]) ?: return null
            val roads = fields["roads"] as? List<*>
            return RoadAlert(
                id = Fields.text(fields["id"]) ?: text,
                source = Source.fromRaw(Fields.text(fields["source"])) ?: Source.WSDOT,
                title = Fields.text(fields["title"]),
                text = text,
                context = Fields.text(fields["context"]),
                impact = Impact.fromRaw(Fields.text(fields["impact"])?.lowercase()) ?: Impact.UNKNOWN,
                roads = if (roads != null && roads.all { it is String }) roads.map { it as String }.filter { it.isNotEmpty() }
                else emptyList(),
                url = Fields.webURL(fields["url"]),
                until = Fields.text(fields["until"])?.let(SpokaneTime::parseISO),
                updatedAt = Fields.text(fields["updatedAt"])?.let(SpokaneTime::parseISO),
                location = Location.of(Fields.double(fields["lat"]), Fields.double(fields["lng"])),
            )
        }

        /** Newest first; the more serious first on the same day (as on the site). */
        fun sorted(alerts: List<RoadAlert>): List<RoadAlert> =
            alerts.sortedWith(
                compareByDescending<RoadAlert> { it.updatedAt ?: Instant.MIN }.thenBy { it.impact.rank },
            )
    }
}

/**
 * The alerts at one spot on the map. WSDOT often files a closure and its roadwork at the same
 * milepost, so they share a pin rather than hiding one under the other.
 */
data class RoadPin(val location: RoadAlert.Location, val alerts: List<RoadAlert>) {
    val id: String get() = "${location.latitude},${location.longitude}"

    /** The most serious alert here sets the pin's color. */
    val impact: RoadAlert.Impact
        get() = alerts.map { it.impact }.minByOrNull { it.rank } ?: RoadAlert.Impact.UNKNOWN

    /** "SR 27", or "SR 27 · 2" when two alerts share the spot. */
    val label: String
        get() {
            val road = alerts.firstNotNullOfOrNull { it.roads.firstOrNull() } ?: ""
            return if (alerts.size > 1) listOf(road, "${alerts.size}").filter { it.isNotEmpty() }.joinToString(" · ") else road
        }

    /**
     * True when a pin was placed from the streets a city or County notice names, using
     * OpenStreetMap's street data (roadpins.py on the PC), which has to be credited.
     */
    val isFromStreetMap: Boolean get() = alerts.any { it.source != RoadAlert.Source.WSDOT }

    /** What to search a maps app for at this spot: the pin's label, or "Road alert". */
    val mapsQuery: String get() = label.ifEmpty { "Road alert" }

    companion object {
        /**
         * Pins for the alerts that have a location, in the alerts' order within each pin. The most
         * serious pins come last so they're drawn on top.
         */
        fun pins(alerts: List<RoadAlert>): List<RoadPin> {
            val grouped = LinkedHashMap<RoadAlert.Location, MutableList<RoadAlert>>()
            for (alert in alerts) {
                val location = alert.location ?: continue
                grouped.getOrPut(location) { mutableListOf() }.add(alert)
            }
            // Stable: pins of the same impact keep the order their first alert was listed in.
            return grouped.map { RoadPin(it.key, it.value) }.sortedByDescending { it.impact.rank }
        }
    }
}
