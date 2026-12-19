package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A straight piece of a track on the screen. */
class Segment(val from: Offset, val to: Offset) {
    /** Distance from [point] to the nearest point of this segment. */
    fun distanceTo(point: Offset): Float {
        val along = to - from
        val lengthSquared = along.getDistanceSquared()
        if (lengthSquared == 0f) return (point - from).getDistance()
        // How far along the segment the nearest point is: 0 at `from`, 1 at `to`.
        val t = (((point.x - from.x) * along.x + (point.y - from.y) * along.y) / lengthSquared).coerceIn(0f, 1f)
        return (point - (from + along * t)).getDistance()
    }
}

private const val DIRECTIONS = 16

/**
 * Where to put a round clock near [dot] so that it covers no [lines]: returns its centre.
 *
 * Tries [DIRECTIONS] directions, starting at the top, at each of the [distances] from the
 * dot, nearest first. The first spot with at least [clearance] between its centre and all
 * lines wins. If there is none, the spot farthest from any line does. Spots that don't fit
 * on the [screen] with [radius] around them are skipped.
 */
fun findClockSpot(
    dot: Offset,
    lines: List<Segment>,
    screen: Size,
    radius: Float,
    clearance: Float,
    distances: List<Float>,
): Offset {
    var best: Offset? = null
    var bestGap = -1f
    for (distance in distances) {
        for (i in 0 until DIRECTIONS) {
            val angle = 2 * PI * i / DIRECTIONS
            val spot = dot + Offset(sin(angle).toFloat(), -cos(angle).toFloat()) * distance
            val fits = spot.x in radius..(screen.width - radius) && spot.y in radius..(screen.height - radius)
            if (!fits) continue
            val gap = lines.minOfOrNull { it.distanceTo(spot) } ?: Float.MAX_VALUE
            if (gap >= clearance) return spot
            if (gap > bestGap) {
                best = spot
                bestGap = gap
            }
        }
    }
    return best ?: (dot - Offset(0f, distances.first()))
}
