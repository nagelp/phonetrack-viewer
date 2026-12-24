package io.github.nagelp.phonetrackviewer

import io.github.nagelp.phonetrackviewer.api.TrackDevice
import io.github.nagelp.phonetrackviewer.api.TrackPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/** Points that may be GPS glitches: this many of the farthest are ignored. */
private const val IGNORED_OUTLIERS = 2

private const val EARTH_RADIUS_METERS = 6_371_000.0

/**
 * A stop is a place the device stayed within this distance of...
 *
 * Small enough that a slow walk close to home (a dog walk of a few hundred meters) isn't
 * mistaken for staying there: with 100 m whole walks vanished into the stop at home. Large
 * enough that GPS scatter indoors, typically up to 25 m and sometimes more, still makes one
 * stop; what jumps out of the circle for a moment is joined again in [findStops].
 */
const val STOP_RADIUS_METERS = 40.0

/** ...for at least this long. */
const val STOP_MIN_SECONDS = 5 * 60L

/**
 * A place where the device stayed: [points] `[firstIndex..lastIndex]` of a track.
 *
 * [beginsBefore] means the stop holds the track's first point, so it may have begun
 * earlier (typically: at home overnight, cut off at midnight). [endsAfter] likewise for
 * the last point.
 */
data class Stop(
    val lat: Double,
    val lon: Double,
    val arrival: Long,
    val departure: Long,
    val firstIndex: Int,
    val lastIndex: Int,
    val beginsBefore: Boolean,
    val endsAfter: Boolean,
) {
    val seconds: Long get() = departure - arrival
}

/**
 * The stops in [points] (sorted by time): places where the device stayed within
 * [STOP_RADIUS_METERS] for at least [STOP_MIN_SECONDS].
 *
 * Starting at each point, take the following points as long as they are close to it. If
 * they cover enough time, that's a stop, and the search goes on after it. This also finds
 * stops where the logger sent nothing while the phone lay still: two points close
 * together but an hour apart are a stop of an hour.
 */
fun findStops(points: List<TrackPoint>): List<Stop> {
    val stops = mutableListOf<Stop>()
    var i = 0
    while (i < points.size) {
        var end = i + 1 // after the last point close to point i
        while (end < points.size && distanceMeters(points[i], points[end]) <= STOP_RADIUS_METERS) end++
        if (points[end - 1].time - points[i].time >= STOP_MIN_SECONDS) {
            val stop = stopOf(points, i, end - 1)
            // GPS jitter sometimes jumps out of the circle for a moment, which splits one
            // stop in two. Join them again.
            val previous = stops.lastOrNull()
            if (previous != null &&
                distanceMeters(previous.lat, previous.lon, stop.lat, stop.lon) <= STOP_RADIUS_METERS &&
                stop.arrival - previous.departure < STOP_MIN_SECONDS
            ) {
                stops[stops.lastIndex] = stopOf(points, previous.firstIndex, end - 1)
            } else {
                stops += stop
            }
            i = end
        } else {
            i++
        }
    }
    return stops
}

/**
 * The last known position of [device], with its time. [tracks] can be newer than the device
 * list that [device] is from, so its track's end is preferred. If the track ends in a stop,
 * this is the stop's centre, where the stop's marker is.
 */
fun lastKnownPoint(device: TrackDevice, tracks: List<DeviceTrack>): TrackPoint? {
    val track = tracks.find { it.device.key == device.key && it.points.isNotEmpty() } ?: return device.lastPoint
    val point = track.points.last()
    val stop = track.stops.lastOrNull { it.endsAfter } ?: return point
    return point.copy(lat = stop.lat, lon = stop.lon)
}

/** The stop made of `points[first..last]`, at their average position. */
private fun stopOf(points: List<TrackPoint>, first: Int, last: Int): Stop {
    val count = last - first + 1
    return Stop(
        lat = (first..last).sumOf { points[it].lat } / count,
        lon = (first..last).sumOf { points[it].lon } / count,
        arrival = points[first].time,
        departure = points[last].time,
        firstIndex = first,
        lastIndex = last,
        beginsBefore = first == 0,
        endsAfter = last == points.lastIndex,
    )
}

/**
 * How far the device moved from where it spent the day, in meters: the distance from the
 * points' median position (usually home or work) to the farthest point, ignoring the
 * [IGNORED_OUTLIERS] farthest ones, so that a single bad GPS fix doesn't count as a trip.
 * 0 when there are too few points.
 */
fun movementRadiusMeters(points: List<TrackPoint>): Double {
    if (points.size <= IGNORED_OUTLIERS) return 0.0
    // The median is not pulled away by a few far points, unlike the average.
    val centerLat = points.map { it.lat }.sorted()[points.size / 2]
    val centerLon = points.map { it.lon }.sorted()[points.size / 2]
    val distances = points.map { distanceMeters(centerLat, centerLon, it.lat, it.lon) }.sortedDescending()
    return distances[IGNORED_OUTLIERS]
}

private fun distanceMeters(a: TrackPoint, b: TrackPoint) = distanceMeters(a.lat, a.lon, b.lat, b.lon)

/**
 * Distance in meters. Treats the earth as flat around the two points: exact enough for
 * the few kilometers this is used for, and much simpler than the full formula.
 */
fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val metersPerDegree = EARTH_RADIUS_METERS * PI / 180
    val x = (lon2 - lon1) * metersPerDegree * cos((lat1 + lat2) / 2 * PI / 180)
    val y = (lat2 - lat1) * metersPerDegree
    return sqrt(x * x + y * y)
}
