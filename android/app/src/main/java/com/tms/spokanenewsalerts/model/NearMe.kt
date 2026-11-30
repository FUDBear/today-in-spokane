package com.tms.spokanenewsalerts.model

import kotlin.math.floor

/**
 * "Only alerts near me": the server's map squares, about 0.7 x 0.7 miles (newsalerts/nearby.py on
 * the PC). The reader's location never leaves the phone; the app follows the one topic for the
 * square it is in and the chosen range, and the server sends each alert to every square in range.
 * These numbers must match the server's.
 */
object NearMeGrid {
    const val cellLat = 0.01
    const val cellLng = 0.015

    /**
     * The topic for the square holding a point, for a range: downtown Spokane (47.6588, -117.4260)
     * at 1 mile is "near1_4765_-7829". `floor`, not truncation: longitudes here are negative.
     */
    fun topic(lat: Double, lng: Double, miles: Int): String =
        "near${miles}_${floor(lat / cellLat).toLong()}_${floor(lng / cellLng).toLong()}"
}

/** The reader's "near me" choices, kept on this phone only. */
data class NearMeSettings(
    val isOn: Boolean = false,
    val miles: Int = 2,
    val source: Source = Source.CURRENT,
    val pinned: Point? = null,
    /** The last location read for [Source.CURRENT]. */
    val lastLocation: Point? = null,
) {
    enum class Source(val rawValue: String) {
        /** The phone's location, read each time the app opens. */
        CURRENT("current"),

        /** A spot the reader drops on a map, such as home. Needs no permission. */
        PINNED("pinned");

        companion object {
            fun fromRaw(rawValue: String?): Source? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    data class Point(val lat: Double, val lng: Double)

    /** Where alerts are measured from, or null until there is a location or a pin. */
    val point: Point? get() = if (source == Source.PINNED) pinned else lastLocation

    /** On, with somewhere to measure from. Until then the phone gets every breaking alert as before. */
    val isActive: Boolean get() = isOn && point != null

    /** The one square topic to follow, or null when not active. */
    val squareTopic: String?
        get() {
            val point = point
            return if (isOn && point != null) NearMeGrid.topic(point.lat, point.lng, miles) else null
        }

    /**
     * Earlier builds offered 5 or 10 miles (and before that 2 to 25); anything past the slider's
     * ends becomes the nearest end.
     */
    val withSupportedRange: NearMeSettings get() = copy(miles = miles.coerceIn(ranges.first, ranges.last))

    /** The settings as a plain map, for keeping on the device (same keys as the iOS app's saved JSON). */
    val fields: Map<String, Any?>
        get() = mapOf(
            "isOn" to isOn,
            "miles" to miles,
            "source" to source.rawValue,
            "pinned" to pinned?.let { mapOf("lat" to it.lat, "lng" to it.lng) },
            "lastLocation" to lastLocation?.let { mapOf("lat" to it.lat, "lng" to it.lng) },
        )

    companion object {
        /** The slider's whole miles (the server's push.near_ranges). */
        val ranges = 1..5

        /** "Within 2 miles" */
        fun label(miles: Int): String = if (miles == 1) "Within 1 mile" else "Within $miles miles"

        /** Reads [fields] back, with defaults for anything missing. Apply [withSupportedRange] to what was saved. */
        fun fromFields(fields: Map<String, Any?>): NearMeSettings {
            fun point(value: Any?): Point? {
                val map = Fields.map(value) ?: return null
                return Point(Fields.double(map["lat"]) ?: return null, Fields.double(map["lng"]) ?: return null)
            }
            val defaults = NearMeSettings()
            return NearMeSettings(
                isOn = fields["isOn"] as? Boolean ?: defaults.isOn,
                miles = Fields.int(fields["miles"]) ?: defaults.miles,
                source = Source.fromRaw(fields["source"] as? String) ?: defaults.source,
                pinned = point(fields["pinned"]),
                lastLocation = point(fields["lastLocation"]),
            )
        }
    }
}
