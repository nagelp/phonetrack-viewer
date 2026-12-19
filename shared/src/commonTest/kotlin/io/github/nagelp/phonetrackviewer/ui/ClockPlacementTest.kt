package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClockPlacementTest {
    private val dot = Offset(500f, 500f)

    private fun spot(vararg lines: Segment, dot: Offset = this.dot) =
        findClockSpot(dot, lines.toList(), Size(1000f, 1000f), radius = 36f, clearance = 44f, distances = listOf(56f, 84f))

    private fun line(x: Float, y: Float) = Segment(dot, Offset(x, y))

    @Test
    fun aboveTheDotIfFree() {
        assertEquals(Offset(500f, 444f), spot())
        assertEquals(Offset(500f, 444f), spot(line(500f, 900f)))
    }

    @Test
    fun avoidsTheLines() {
        // Lines to the top, right and bottom: only the left is free.
        val lines = arrayOf(line(500f, 100f), line(900f, 500f), line(500f, 900f))
        val spot = spot(*lines)
        assertTrue(spot.x < 500f)
        assertTrue(lines.all { it.distanceTo(spot) >= 44f })
    }

    @Test
    fun movesOutIfTheGapIsNarrow() {
        // Lines in four directions leave gaps too narrow for the clock right next to the dot.
        val lines = arrayOf(line(500f, 100f), line(900f, 500f), line(500f, 900f), line(100f, 500f))
        val spot = spot(*lines)
        assertEquals(84f, (spot - dot).getDistance(), 0.1f)
        assertTrue(lines.all { it.distanceTo(spot) >= 44f })
    }

    @Test
    fun staysOnTheScreen() {
        val corner = Offset(5f, 5f)
        val spot = spot(dot = corner)
        assertTrue(spot.x >= 36f && spot.y >= 36f, "$spot")
    }
}
