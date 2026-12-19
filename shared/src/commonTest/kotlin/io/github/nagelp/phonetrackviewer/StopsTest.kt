package io.github.nagelp.phonetrackviewer

import io.github.nagelp.phonetrackviewer.api.TrackPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StopsTest {
    // 0.001° of latitude is about 111 m.
    private class Builder {
        val points = mutableListOf<TrackPoint>()
        fun at(minute: Int, lat: Double) {
            points += TrackPoint(id = points.size.toLong(), time = minute * 60L, lat = lat, lon = 10.0)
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
}
