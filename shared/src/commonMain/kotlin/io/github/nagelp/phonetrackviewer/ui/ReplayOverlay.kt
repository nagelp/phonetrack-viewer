package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.nagelp.phonetrackviewer.Replay
import io.github.nagelp.phonetrackviewer.ReplayStep
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.maplibre.compose.camera.Viewport
import org.maplibre.compose.map.MapState
import org.maplibre.spatialk.geojson.Position
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Instant

/** The tail shows where the dot was during this many seconds before. */
private const val TAIL_SECONDS = 0.7
private const val TAIL_PIECES = 24

/** Shorter pauses show no clock: it would only flicker. */
private const val MIN_CLOCK_SECONDS = 0.35

private val ClockInk = Color(0xFF202020)
private val CLOCK_RADIUS = 36.dp

/** Distances between dot and clock to try. */
private val CLOCK_DISTANCES = listOf(56.dp, 72.dp, 92.dp)

/** Free space around the clock: enough for half a line or stop marker. */
private val CLOCK_MARGIN = 12.dp

/**
 * Plays [replay] on top of the map: for each device a white dot with a fading tail runs
 * along its track. During stops, a clock next to the dot runs from arrival to departure,
 * placed where it covers no track if possible.
 * [colors] are the devices' colours, in the replay's order.
 */
@Composable
fun ReplayOverlay(
    replay: Replay,
    colors: List<Color>,
    mapState: MapState,
    /** Called with the time being shown (Unix seconds), in steps of 5 minutes. */
    onTimeChange: (Long) -> Unit,
    onFinished: () -> Unit,
) {
    var elapsed by remember(replay) { mutableDoubleStateOf(0.0) }
    val clockPlace = remember(replay) { ClockPlace() }
    LaunchedEffect(replay) {
        var lastFrame = withFrameNanos { it }
        while (elapsed < replay.seconds) {
            // Runs once per screen refresh. The limit avoids a jump after leaving the app.
            withFrameNanos { now ->
                elapsed = (elapsed + ((now - lastFrame) / 1e9).coerceAtMost(0.1)).coerceAtMost(replay.seconds)
                lastFrame = now
            }
            // Faster changes couldn't be read, and formatting the time takes a moment.
            onTimeChange(replay.timeAt(elapsed).toLong() / 300 * 300)
        }
        delay(700) // let the eye rest on the end
        onFinished()
    }

    // `elapsed` changes with every frame. It is only read while drawing, so Compose just
    // redraws this canvas each time instead of running the composables again.
    Canvas(Modifier.fillMaxSize()) {
        val viewport = mapState.viewport ?: return@Canvas
        fun onScreen(device: Int, at: Double): Offset? =
            replay.positionAt(device, at)
                ?.let { viewport.screenLocationFromPosition(it) }
                ?.let { Offset(it.x.toPx(), it.y.toPx()) }

        // The first device is the newest: draw it last, on top.
        for (device in colors.indices.reversed()) {
            drawTail { piece -> onScreen(device, (elapsed - TAIL_SECONDS * (1 - piece)).coerceAtLeast(0.0)) }
            onScreen(device, elapsed)?.let { drawDot(it, colors[device]) }
        }

        val step = replay.stepAt(elapsed)
        if (step.pause && step.seconds >= MIN_CLOCK_SECONDS) {
            val device = colors.indices.firstOrNull { replay.positionAt(it, elapsed) != null }
            val dot = device?.let { onScreen(it, elapsed) }
            if (dot != null && Rect(Offset.Zero, size).contains(dot)) {
                if (clockPlace.step != step) { // search once per stop, not for every frame
                    clockPlace.step = step
                    clockPlace.fromDot = clockSpot(replay, viewport, replay.positionAt(device, elapsed)!!, dot) - dot
                }
                drawClock(dot + clockPlace.fromDot, replay.timeAt(elapsed), colors[device])
            }
        }
    }
}

/** Where the clock of the current stop is, seen from the dot. */
private class ClockPlace {
    var step: ReplayStep? = null
    var fromDot = Offset.Zero
}

/** The best place on the screen for a clock at the stop at [position], shown at [dot]. */
private fun DrawScope.clockSpot(replay: Replay, viewport: Viewport, position: Position, dot: Offset): Offset {
    // Asking the map for the screen position of every point would be slow for long ranges.
    // Close to the dot the map is practically flat, so it's enough to ask how far on the
    // screen a small step east and a small step north go (this includes map rotation).
    val step = 0.001 // degrees
    fun screenStep(east: Double, north: Double): Offset {
        val there = Position(longitude = position.longitude + east, latitude = position.latitude + north)
        val at = viewport.screenLocationFromPosition(there) ?: return Offset.Zero
        return (Offset(at.x.toPx(), at.y.toPx()) - dot) / step.toFloat()
    }
    val perDegreeEast = screenStep(step, 0.0)
    val perDegreeNorth = screenStep(0.0, step)

    val radius = CLOCK_RADIUS.toPx()
    val clearance = radius + CLOCK_MARGIN.toPx()
    val distances = CLOCK_DISTANCES.map { it.toPx() }
    val reach = distances.last() + clearance // lines farther from the dot can't matter
    val lines = ArrayList<Segment>()
    for (path in replay.paths) {
        var previous: Offset? = null
        for (point in path) {
            val here = dot +
                perDegreeEast * (point.lon - position.longitude).toFloat() +
                perDegreeNorth * (point.lat - position.latitude).toFloat()
            previous?.let { Segment(it, here) }?.takeIf { it.distanceTo(dot) < reach }?.let { lines += it }
            previous = here
        }
    }
    return findClockSpot(dot, lines, size, radius, clearance, distances)
}

/** A line fading in from its end to the dot; [at] gives its position from 0 (end) to 1 (dot). */
private fun DrawScope.drawTail(at: (Double) -> Offset?) {
    var previous = at(0.0)
    for (i in 1..TAIL_PIECES) {
        val fraction = i / TAIL_PIECES.toFloat()
        val next = at(fraction.toDouble())
        if (previous != null && next != null && previous != next) {
            drawLine(
                Color.White.copy(alpha = fraction),
                previous,
                next,
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Butt, // round ends would overlap and show as beads
            )
        }
        previous = next
    }
}

private fun DrawScope.drawDot(center: Offset, color: Color) {
    drawCircle(Color.Black.copy(alpha = 0.3f), 11.dp.toPx(), center)
    drawCircle(color, 10.dp.toPx(), center)
    drawCircle(Color.White, 6.dp.toPx(), center)
}

/** An analog clock around [center] showing [time] (Unix seconds). */
private fun DrawScope.drawClock(center: Offset, time: Double, color: Color) {
    val radius = CLOCK_RADIUS.toPx()
    drawCircle(Color.White, radius, center)
    drawCircle(color, radius, center, style = Stroke(3.dp.toPx()))

    /** A line from the centre outwards; [turn] is 0 at 12 o'clock and 0.25 at 3 o'clock. */
    fun hand(turn: Double, from: Float, to: Float, width: Dp) {
        val angle = turn * 2 * PI
        val direction = Offset(sin(angle).toFloat(), -cos(angle).toFloat())
        drawLine(
            ClockInk,
            center + direction * (radius * from),
            center + direction * (radius * to),
            strokeWidth = width.toPx(),
            cap = StrokeCap.Round,
        )
    }
    for (hour in 0 until 12) hand(hour / 12.0, from = if (hour % 3 == 0) 0.74f else 0.8f, to = 0.86f, width = 1.5.dp)
    val local = Instant.fromEpochSeconds(time.toLong()).toLocalDateTime(TimeZone.currentSystemDefault())
    val hours = local.time.toSecondOfDay() / 3600.0
    hand(hours / 12, from = 0f, to = 0.48f, width = 4.dp)
    hand(hours % 1, from = 0f, to = 0.7f, width = 2.5.dp)
}
