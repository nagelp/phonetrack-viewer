package io.github.nagelp.phonetrackviewer

import io.github.nagelp.phonetrackviewer.api.TrackDevice
import io.github.nagelp.phonetrackviewer.api.TrackPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReplayTest {
    /** A track from (minute, latitude) pairs. */
    private fun track(vararg points: Pair<Int, Double>): DeviceTrack {
        val list = points.mapIndexed { i, (minute, lat) -> TrackPoint(i.toLong(), minute * 60L, lat, 10.0) }
        return DeviceTrack(TrackDevice(sessionId = "1", id = "1", name = "phone", color = null), list, findStops(list))
    }

    // 10 minutes slow, 10 minutes three times as fast, 8 hours at work, 10 minutes back.
    private val workday = track(0 to 50.0, 10 to 50.1, 20 to 50.4, 500 to 50.4, 510 to 50.1)

    @Test
    fun aDayTakesTenSeconds() {
        val replay = assertNotNull(buildReplay(listOf(workday)))
        assertEquals(10.0, replay.seconds, 0.001)
        assertEquals(0.0, replay.timeAt(0.0), 0.001)
        assertEquals(510 * 60.0, replay.timeAt(10.0), 0.001)
    }

    @Test
    fun stopsAreShortPausesAndTravelIsProportional() {
        val replay = assertNotNull(buildReplay(listOf(workday)))
        assertEquals(listOf(false, true, false), replay.steps.map { it.pause })
        val (there, work, back) = replay.steps
        assertEquals(20 * 60L, work.from)
        assertEquals(500 * 60L, work.until)
        assertEquals(1.2, work.seconds, 0.001)
        assertEquals(2.0, there.seconds / back.seconds, 0.001) // 20 and 10 minutes
        // Halfway there in time, but only a quarter of the way: the second half was faster.
        assertEquals(50.1, replay.positionAt(0, there.seconds / 2)!!.latitude, 0.0001)
        // Standing still at work.
        assertEquals(50.4, replay.positionAt(0, work.startsAt + 0.5)!!.latitude, 0.0001)
    }

    @Test
    fun oneDeviceMovingIsNoPause() {
        // An old phone lies at home all the time.
        val oldPhone = track(0 to 50.0, 510 to 50.0)
        val replay = assertNotNull(buildReplay(listOf(workday, oldPhone)))
        assertEquals(listOf(false, true, false), replay.steps.map { it.pause })
    }

    @Test
    fun devicesAppearOneAfterTheOther() {
        val first = track(0 to 50.0, 10 to 50.1)
        val second = track(20 to 50.1, 30 to 50.2)
        val replay = assertNotNull(buildReplay(listOf(first, second)))
        assertNotNull(replay.positionAt(0, 0.1))
        assertNull(replay.positionAt(1, 0.1))
        assertNull(replay.positionAt(0, 9.9))
        assertNotNull(replay.positionAt(1, 9.9))
    }

    @Test
    fun manyStopsTakeAtMostHalfAndLongRangesThirtySeconds() {
        // 100 days, each with a drive there, a stop and a drive back, then the night.
        val points = (0 until 100).flatMap { day ->
            val m = day * 24 * 60
            listOf(m + 480 to 50.0, m + 500 to 50.2, m + 1000 to 50.2, m + 1020 to 50.0)
        }
        val replay = assertNotNull(buildReplay(listOf(track(*points.toTypedArray()))))
        assertEquals(30.0, replay.seconds, 0.001)
        assertTrue(replay.steps.filter { it.pause }.sumOf { it.seconds } <= 15.001)
    }

    @Test
    fun aRangePausesAtItsLongestStops() {
        // 6 days, each with 8 stops of 30 minutes between drives, then the night.
        val points = (0 until 6).flatMap { day ->
            (0 until 9).flatMap { i ->
                val m = day * 24 * 60 + 480 + i * 60
                val lat = 50.0 + i % 2 * 0.2
                listOf(m to lat, m + 30 to lat) // then 30 minutes of driving
            }
        }
        val replay = assertNotNull(buildReplay(listOf(track(*points.toTypedArray()))))
        val pauses = replay.steps.filter { it.pause }
        val shown = pauses.filter { it.seconds > 0 }
        assertTrue(shown.size in 10..20, "${shown.size} of ${pauses.size}")
        assertTrue(shown.all { it.seconds >= 0.4 }, "${shown.map { it.seconds }}")
        // All 5 nights are among them, with more time than the breaks.
        val nights = shown.filter { it.until - it.from > 5 * 60 * 60 }
        assertEquals(5, nights.size)
        assertTrue(nights.minOf { it.seconds } > (shown - nights.toSet()).maxOf { it.seconds })
    }

    @Test
    fun nothingToReplay() {
        assertNull(buildReplay(emptyList()))
        assertNull(buildReplay(listOf(track(0 to 50.0))))
    }
}
