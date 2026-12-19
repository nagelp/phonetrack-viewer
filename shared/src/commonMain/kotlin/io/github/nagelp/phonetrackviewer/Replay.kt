package io.github.nagelp.phonetrackviewer

import io.github.nagelp.phonetrackviewer.api.TrackPoint
import org.maplibre.spatialk.geojson.Position
import kotlin.math.sqrt

private const val DAY_SECONDS = 24 * 60 * 60.0

/** A replay takes this long for up to a day... */
private const val MIN_REPLAY_SECONDS = 10.0

/** ...plus this for each further day... */
private const val SECONDS_PER_EXTRA_DAY = 2.0

/** ...but never longer than this. */
private const val MAX_REPLAY_SECONDS = 30.0

/** Pauses (stops) take this long on average, but together at most half of the replay. */
private const val PAUSE_SECONDS = 1.2

/**
 * With many stops they get shorter, down to this average: less, and the clock couldn't be
 * read. If that's still too much, only the longest stops get a pause.
 */
private const val MIN_PAUSE_SECONDS = 0.6

/** Slower than this for [STOP_MIN_SECONDS] is a pause: not even a slow walk (1 km/h). */
private const val MIN_MOVING_SPEED = 0.3 // m/s

/**
 * A part of the replay: real time [from] to [until] (Unix seconds), shown within [seconds]
 * starting at [startsAt] seconds into the replay. In a [pause] no device moves; if its
 * [seconds] are 0, the replay skips it.
 */
class ReplayStep(val from: Long, val until: Long, val pause: Boolean, val startsAt: Double, val seconds: Double)

/**
 * A quick run through the shown days. All devices share one clock, so a change of phones
 * plays in the right order.
 *
 * While a device moves, the replay runs proportionally to real time: fast travel looks fast.
 * Stops can't be proportional, or the replay of a normal day would stand still most of the
 * time. Each gets a short pause instead, somewhat longer for longer stops. If there are too
 * many stops, as in a range of days, only the longest get one; the replay skips the others.
 *
 * Elapsed times are seconds since the start of the replay, from 0 to [seconds].
 */
class Replay(val paths: List<List<TrackPoint>>, val steps: List<ReplayStep>) {
    val seconds: Double = steps.lastOrNull()?.let { it.startsAt + it.seconds } ?: 0.0

    fun stepAt(elapsed: Double): ReplayStep {
        val found = steps.binarySearchBy(elapsed) { it.startsAt }
        // Not found gives -(index of the next step) - 1; we want the step before that.
        val index = if (found >= 0) found else -found - 2
        return steps[index.coerceIn(steps.indices)]
    }

    /** The real time (Unix seconds) shown at [elapsed]. */
    fun timeAt(elapsed: Double): Double {
        val step = stepAt(elapsed)
        val fraction = if (step.seconds > 0) ((elapsed - step.startsAt) / step.seconds).coerceIn(0.0, 1.0) else 1.0
        return step.from + (step.until - step.from) * fraction
    }

    /** Where device number [device] was at [elapsed], or null outside its first and last point. */
    fun positionAt(device: Int, elapsed: Double): Position? {
        val path = paths[device]
        val time = timeAt(elapsed)
        val found = path.binarySearchBy(time) { it.time.toDouble() }
        if (found >= 0) return Position(longitude = path[found].lon, latitude = path[found].lat)
        val next = -found - 1
        if (next == 0 || next == path.size) return null
        // Between two points: assume a straight line at constant speed.
        val a = path[next - 1]
        val b = path[next]
        val fraction = (time - a.time) / (b.time - a.time)
        return Position(
            longitude = a.lon + (b.lon - a.lon) * fraction,
            latitude = a.lat + (b.lat - a.lat) * fraction,
        )
    }
}

/** Prepares the replay of [tracks], or null if there is nothing to replay. */
fun buildReplay(tracks: List<DeviceTrack>): Replay? {
    val paths = tracks.map(::replayPath)
    val start = paths.mapNotNull { it.firstOrNull()?.time }.minOrNull() ?: return null
    val end = paths.mapNotNull { it.lastOrNull()?.time }.maxOrNull() ?: return null
    if (end <= start) return null

    // Split the time into parts where any device moves and the pauses between them.
    class Part(val from: Long, val until: Long, val pause: Boolean)
    val parts = mutableListOf<Part>()
    var reached = start
    for (moving in movingTimes(paths)) {
        if (moving.first > reached) parts += Part(reached, moving.first, pause = true)
        parts += Part(moving.first, moving.last, pause = false)
        reached = moving.last
    }
    if (end > reached) parts += Part(reached, end, pause = true)

    // Share out the replay's seconds.
    val extraDays = (end - start) / DAY_SECONDS - 1
    val total = (MIN_REPLAY_SECONDS + SECONDS_PER_EXTRA_DAY * extraDays).coerceIn(MIN_REPLAY_SECONDS, MAX_REPLAY_SECONDS)
    val mostPauses = (total / 2 / MIN_PAUSE_SECONDS).toInt()
    val pauses = parts.filter { it.pause }.sortedByDescending { it.until - it.from }.take(mostPauses).toSet()
    val pauseSeconds = minOf(pauses.size * PAUSE_SECONDS, total / 2)
    val movingTime = parts.filter { !it.pause }.sumOf { it.until - it.from }
    // Most of the pause time is shared equally, the rest by length. The square root keeps
    // a night from taking everything.
    fun weight(part: Part) = sqrt((part.until - part.from).toDouble())
    val pauseWeights = pauses.sumOf(::weight)
    var startsAt = 0.0
    val steps = parts.map { part ->
        val seconds = when {
            !part.pause -> (total - pauseSeconds) * (part.until - part.from) / movingTime
            part in pauses -> pauseSeconds * (0.7 / pauses.size + 0.3 * weight(part) / pauseWeights)
            else -> 0.0
        }
        ReplayStep(part.from, part.until, part.pause, startsAt, seconds).also { startsAt += seconds }
    }
    return Replay(paths, steps)
}

/** The track's points, with each stop reduced to its arrival and departure at its centre. */
private fun replayPath(track: DeviceTrack): List<TrackPoint> {
    val path = ArrayList<TrackPoint>()
    var next = 0 // first point not yet in the path
    for (stop in track.stops) {
        path += track.points.subList(next, stop.firstIndex)
        path += track.points[stop.firstIndex].copy(lat = stop.lat, lon = stop.lon)
        path += track.points[stop.lastIndex].copy(lat = stop.lat, lon = stop.lon)
        next = stop.lastIndex + 1
    }
    path += track.points.subList(next, track.points.size)
    return path
}

/** The times during which at least one device moves, in order, without overlaps. */
private fun movingTimes(paths: List<List<TrackPoint>>): List<LongRange> {
    val moving = paths.flatMap { path ->
        path.zipWithNext().mapNotNull { (a, b) ->
            val seconds = b.time - a.time
            val pause = seconds >= STOP_MIN_SECONDS &&
                distanceMeters(a.lat, a.lon, b.lat, b.lon) / seconds < MIN_MOVING_SPEED
            if (pause || seconds <= 0) null else a.time..b.time
        }
    }.sortedBy { it.first }
    val joined = mutableListOf<LongRange>()
    for (range in moving) {
        val last = joined.lastOrNull()
        if (last != null && range.first - last.last < STOP_MIN_SECONDS) {
            joined[joined.lastIndex] = last.first..maxOf(last.last, range.last)
        } else {
            joined += range
        }
    }
    return joined
}
