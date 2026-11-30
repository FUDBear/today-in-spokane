package com.tms.spokanenewsalerts.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreetLineTests {
    /** Google's documented example for the encoded polyline format. */
    @Test fun decodesGooglesExample() {
        val points = StreetLine.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, points.size)
        assertEquals(38.5, points[0].latitude, 1e-9)
        assertEquals(-120.2, points[0].longitude, 1e-9)
        assertEquals(40.7, points[1].latitude, 1e-9)
        assertEquals(-120.95, points[1].longitude, 1e-9)
        assertEquals(43.252, points[2].latitude, 1e-9)
        assertEquals(-126.453, points[2].longitude, 1e-9)
    }

    @Test fun cutShortTextKeepsWhatDecoded() {
        assertEquals(1, StreetLine.decode("_p~iF~ps|U_ul").size)
        assertTrue(StreetLine.decode("").isEmpty())
    }

    /**
     * Two pieces of one street close together are one place; a same-named street across the
     * county is a second place.
     */
    @Test fun piecesGroupIntoPlaces() {
        val downtownA = encode(listOf(47.6588 to -117.4260, 47.6588 to -117.4200))
        val downtownB = encode(listOf(47.6590 to -117.4150, 47.6590 to -117.4100))   // ~0.4 km east of A
        val cheney = encode(listOf(47.4874 to -117.5758, 47.4880 to -117.5700))
        assertEquals(1, StreetLine.places(listOf(downtownA, downtownB)).size)
        assertEquals(2, StreetLine.places(listOf(downtownA, cheney, downtownB)).size)
    }

    /** A gap in the map data (here ~3 km) still counts as one street; 5 km is the limit. */
    @Test fun gapUnderFiveKilometersIsOnePlace() {
        val west = encode(listOf(47.6588 to -117.4260, 47.6588 to -117.4200))
        val east = encode(listOf(47.6588 to -117.3800, 47.6588 to -117.3700))     // ~3 km past the end of west
        assertEquals(1, StreetLine.places(listOf(west, east)).size)
    }

    @Test fun caption() {
        assertEquals("The exact spot wasn't given, so the whole street is highlighted.", StreetLine.note(placeCount = 1))
        assertEquals("The exact spot wasn't given, and this street name is in two places, so each is circled.",
                     StreetLine.note(placeCount = 2))
        assertEquals("The exact spot wasn't given, and this street name is in 4 places, so each is circled.",
                     StreetLine.note(placeCount = 4))
    }

    /** The encoder below and the decoder agree on Spokane's coordinates. */
    @Test fun roundTrip() {
        val points = StreetLine.decode(encode(listOf(47.6588 to -117.4260, 47.6590 to -117.4150)))
        assertEquals(listOf(Coordinate(47.6588, -117.426), Coordinate(47.659, -117.415)), points)
    }

    /** Encodes points the way the PC does (test helper). */
    private fun encode(points: List<Pair<Double, Double>>): String {
        val out = StringBuilder()
        var last = 0L to 0L
        for ((lat, lng) in points) {
            val current = Math.round(lat * 1e5) to Math.round(lng * 1e5)
            for (delta in listOf(current.first - last.first, current.second - last.second)) {
                var value = if (delta < 0) (delta shl 1).inv() else delta shl 1
                while (value >= 0x20) {
                    out.append(((0x20L or (value and 0x1f)) + 63).toInt().toChar())
                    value = value shr 5
                }
                out.append((value + 63).toInt().toChar())
            }
            last = current
        }
        return out.toString()
    }
}
