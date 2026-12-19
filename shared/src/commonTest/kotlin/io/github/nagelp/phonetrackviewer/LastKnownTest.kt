package io.github.nagelp.phonetrackviewer

import io.github.nagelp.phonetrackviewer.api.TrackDevice
import io.github.nagelp.phonetrackviewer.api.TrackPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LastKnownTest {
    private fun point(minute: Int, lat: Double) = TrackPoint(minute.toLong(), minute * 60L, lat, 10.0)
    private val device = TrackDevice("1", "1", "phone", color = null, lastPoint = point(10, 50.1))
    private fun track(vararg points: TrackPoint) = DeviceTrack(device, points.toList(), findStops(points.toList()))

    @Test
    fun withoutATrackItIsTheDevicesNewestPoint() {
        assertEquals(device.lastPoint, lastKnownPoint(device, emptyList()))
        assertEquals(device.lastPoint, lastKnownPoint(device, listOf(track())))
        assertNull(lastKnownPoint(device.copy(lastPoint = null), emptyList()))
    }

    @Test
    fun onTheMoveItIsTheTracksEnd() {
        val end = point(12, 50.2)
        assertEquals(end, lastKnownPoint(device, listOf(track(point(10, 50.1), end))))
    }

    @Test
    fun atAStopItIsTheStopsCentreWithTheNewestTime() {
        val last = lastKnownPoint(device, listOf(track(point(0, 50.0), point(10, 50.1), point(30, 50.1004))))!!
        assertEquals(50.1002, last.lat, 0.00001)
        assertEquals(30 * 60L, last.time)
    }
}
