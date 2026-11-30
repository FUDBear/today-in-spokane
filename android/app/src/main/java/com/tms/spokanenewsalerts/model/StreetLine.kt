package com.tms.spokanenewsalerts.model

import kotlin.math.hypot

/** A point on the map (the UI converts it to its map library's type). */
data class Coordinate(val latitude: Double, val longitude: Double)

/**
 * A whole-street scanner report (no exact spot given): the PC sends the street's shape as Google
 * encoded polylines, one per piece of the street (street_lines.py; `line` in `meta/reports`).
 * Ported from the site's streetLine.js.
 */
object StreetLine {
    /** Google's encoded polyline format, precision 5. */
    fun decode(text: String): List<Coordinate> {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val points = mutableListOf<Coordinate>()
        var index = 0
        var lat = 0L
        var lng = 0L
        while (index < bytes.size) {
            val deltas = LongArray(2)
            for (axis in 0 until 2) {
                var shift = 0
                var value = 0L
                var byte: Long
                do {
                    if (index >= bytes.size) return points   // cut short: keep what decoded
                    byte = (bytes[index].toLong() and 0xff) - 63
                    index += 1
                    if (shift < 64) value = value or ((byte and 0x1f) shl shift)
                    shift += 5
                } while (byte >= 0x20)
                deltas[axis] = if (value and 1L != 0L) (value shr 1).inv() else value shr 1
            }
            lat += deltas[0]
            lng += deltas[1]
            points += Coordinate(lat / 1e5, lng / 1e5)
        }
        return points
    }

    /**
     * The street's pieces grouped into separate places (street_lines.places() on the PC): pieces
     * within 5 km are one street (gaps in the map data included); same-named streets across the
     * county are separate places. Each place is a list of pieces; each piece a list of points.
     */
    fun places(paths: List<String>): List<List<List<Coordinate>>> {
        val places = mutableListOf<List<List<Coordinate>>>()
        for (piece in paths.map(::decode)) {
            if (piece.isEmpty()) continue
            val near = places.indices.filter { index ->
                places[index].any { other -> piece.any { p -> other.any { q -> kmApart(p, q) <= 5 } } }
            }
            val merged = listOf(piece) + near.flatMap { places[it] }
            for (index in near.reversed()) places.removeAt(index)
            places += merged
        }
        return places
    }

    /** The caption under the map (streetNote in App.jsx). */
    fun note(placeCount: Int): String {
        if (placeCount <= 1) return "The exact spot wasn't given, so the whole street is highlighted."
        val words = mapOf(2 to "two", 3 to "three")
        return "The exact spot wasn't given, and this street name is in ${words[placeCount] ?: "$placeCount"} places, so each is circled."
    }

    /** km per degree near Spokane, as the site measures. */
    private fun kmApart(a: Coordinate, b: Coordinate): Double =
        hypot((b.longitude - a.longitude) * 75.0, (b.latitude - a.latitude) * 110.54)
}
