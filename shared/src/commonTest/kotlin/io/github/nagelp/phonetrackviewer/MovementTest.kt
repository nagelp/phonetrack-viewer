package io.github.nagelp.phonetrackviewer

import io.github.nagelp.phonetrackviewer.api.TrackPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MovementTest {
    // 0.01° of latitude is about 1.11 km.
    private fun points(vararg lats: Double) =
        lats.mapIndexed { i, lat -> TrackPoint(id = i.toLong(), time = i.toLong(), lat = lat, lon = 10.0) }

    @Test
    fun stayingHomeIsNoTrip() {
        assertTrue(movementRadiusMeters(points(50.9, 50.9001, 50.8999, 50.9, 50.9)) < 50)
    }

    @Test
    fun aTripCounts() {
        // Mostly at home, then 3 points about 3.3 km north.
        val radius = movementRadiusMeters(points(50.9, 50.9, 50.9, 50.9, 50.9, 50.93, 50.93, 50.93))
        assertTrue(radius in 3_200.0..3_400.0, "radius $radius")
    }

    @Test
    fun twoGlitchesAreIgnored() {
        assertTrue(movementRadiusMeters(points(50.9, 50.9, 50.9, 50.9, 51.5, 49.0)) < 50)
    }

    @Test
    fun tooFewPoints() {
        assertEquals(0.0, movementRadiusMeters(points(50.9, 50.0)))
    }
}
