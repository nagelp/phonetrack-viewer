package io.github.nagelp.phonetrackviewer

import io.github.nagelp.phonetrackviewer.api.TrackPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StopsTest {
    // 0.001° of latitude is about 111 m, 0.001° of longitude about 70 m.
    private class Builder {
        val points = mutableListOf<TrackPoint>()
        fun at(minute: Int, lat: Double, lon: Double = 10.0) = atSecond(minute * 60, lat, lon)
        fun atSecond(second: Int, lat: Double, lon: Double = 10.0) {
            points += TrackPoint(id = points.size.toLong(), time = second.toLong(), lat = lat, lon = lon)
        }
    }

    private fun track(block: Builder.() -> Unit) = Builder().apply(block).points

    @Test
    fun drivingHasNoStops() {
        // One point a minute, 1.1 km apart.
        assertEquals(emptyList(), findStops(track { for (m in 0..30) at(m, 50.9 + m * 0.01) }))
    }

    @Test
    fun aBreakBetweenTwoDrives() {
        val points = track {
            for (m in 0..9) at(m, 50.9 + m * 0.01) // drive north
            for (m in 10..30) at(m, 51.0 + (m % 2) * 0.0002) // 20 minutes at a café, jittering 22 m
            for (m in 31..40) at(m, 51.0 + (m - 30) * 0.01) // drive on
        }
        val stops = findStops(points)
        assertEquals(1, stops.size)
        val stop = stops.single()
        assertEquals(10 * 60L, stop.arrival)
        assertEquals(30 * 60L, stop.departure)
        assertFalse(stop.beginsBefore)
        assertFalse(stop.endsAfter)
        assertEquals(51.0001, stop.lat, 0.0001)
    }

    @Test
    fun noPointsWhileStandingStillIsAStopToo() {
        // Loggers often send nothing while the phone lies still: one point on arrival, the
        // next an hour later when leaving.
        val stops = findStops(track { at(0, 50.9); at(60, 50.9003); at(61, 50.92) })
        assertEquals(1, stops.size)
        assertEquals(60 * 60L, stops.single().seconds)
    }

    @Test
    fun shortWaitsAreNoStops() {
        val stops = findStops(track { at(0, 50.9); at(3, 50.9); at(4, 50.92) })
        assertEquals(emptyList(), stops)
    }

    @Test
    fun aGlitchDoesNotSplitAStop() {
        val stops = findStops(
            track {
                for (m in 0..20) at(m, 50.9)
                at(21, 50.9015) // 170 m off for a moment
                for (m in 22..40) at(m, 50.9)
            },
        )
        assertEquals(1, stops.size)
        assertEquals(0L, stops.single().arrival)
        assertEquals(40 * 60L, stops.single().departure)
    }

    @Test
    fun stopsAtTheEdgesMayBeLonger() {
        val stops = findStops(
            track {
                for (m in 0..30) at(m, 50.9) // at home until the day's first drive
                for (m in 31..40) at(m, 50.9 + (m - 30) * 0.01)
                for (m in 41..60) at(m, 51.0) // arrived, still there
            },
        )
        assertEquals(2, stops.size)
        assertTrue(stops[0].beginsBefore)
        assertFalse(stops[0].endsAfter)
        assertFalse(stops[1].beginsBefore)
        assertTrue(stops[1].endsAfter)
    }

    @Test
    fun aShortSlowWalkIsNoStop() {
        // A dog walk: out about 180 m and back on a parallel street 40 m away, 20 minutes,
        // a point every 30 s. It never gets far, but it moves all the time, so it must be
        // drawn as a route and not swallowed by the stops at home.
        val points = track {
            for (m in 0..30) at(m, 51.0) // at home
            for (s in 0..19) atSecond(1_800 + s * 30, 51.0 - s * 0.00008) // south, 9 m per point
            for (s in 0..19) atSecond(2_400 + s * 30, 50.99848 + s * 0.00008, 10.0006) // and back
            for (m in 51..80) at(m, 51.0) // home again
        }
        val stops = findStops(points)
        assertEquals(2, stops.size)
        // The stops reach at most 40 m into the walk; the rest of it is drawn as moving.
        assertTrue(stops[0].departure <= 1_800 + 4 * 30, "first stop ends at ${stops[0].departure}")
        assertTrue(stops[1].arrival >= 2_400 + 17 * 30, "second stop begins at ${stops[1].arrival}")
    }

    @Test
    fun jitterAtHomeStaysOneStop() {
        // Two hours at home, a point every 2 minutes, scattered up to 25 m in every direction
        // as indoor GPS is. That must stay a single stop, not break up into pieces and lines.
        val offsets = listOf(0, 18, -22, 7, -15, 25, -9, 12, -25, 3, 20, -6, -18, 10, 24, -12)
        val stops = findStops(
            track {
                for (m in 0..60) {
                    val north = offsets[m % offsets.size] * 0.000009 // 1 m of latitude
                    val east = offsets[(m * 7 + 3) % offsets.size] * 0.0000143 // 1 m of longitude
                    at(m * 2, 51.0 + north, 10.0 + east)
                }
            },
        )
        assertEquals(1, stops.size)
        assertEquals(0L, stops.single().arrival)
        assertEquals(120 * 60L, stops.single().departure)
    }
}
