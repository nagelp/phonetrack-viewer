package io.github.nagelp.phonetrackviewer.api

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * All access to the PhoneTrack server app goes through this class.
 *
 * These endpoints belong to PhoneTrack's own web frontend; they are not a documented
 * public API and may change. Tested with PhoneTrack 1.8.1 on Nextcloud 35.
 *
 * URLs always contain `index.php`: on servers without "pretty URLs" the short form
 * gives 404, and the long form works everywhere.
 */
class PhoneTrackClient(private val http: HttpClient, val account: Account) {
    private val baseUrl = "${account.serverUrl}/index.php/apps/phonetrack"

    /**
     * All sessions with their devices, each with the time of its newest point. Devices
     * and sessions are sorted by that time, most recent first.
     */
    suspend fun sessions(): List<TrackSession> {
        val text = http.get("$baseUrl/sessions") { authenticate(account) }.bodyAsText()
        // Parsing is CPU work: do it on a background thread so the UI never stutters.
        val sessions = withContext(Dispatchers.Default) { parseSessions(text) }

        // The session list doesn't say when a device last sent a position, so ask for each
        // device's newest point. `async` starts all requests at once; `awaitAll` waits for
        // them. coroutineScope makes sure none outlives this function if one fails.
        val withLastSeen = coroutineScope {
            sessions.map { session ->
                async {
                    session.copy(devices = session.devices.map { it.copy(lastSeen = lastSeen(it)) })
                }
            }.awaitAll()
        }
        // Newest first; devices without points at the end. sortedBy* is stable, so ties
        // keep the alphabetical order from parseSessions.
        val newestFirst = compareByDescending<Long?> { it ?: Long.MIN_VALUE }
        return withLastSeen
            .map { session -> session.copy(devices = session.devices.sortedWith(compareBy(newestFirst) { it.lastSeen })) }
            .sortedWith(compareBy(newestFirst) { session -> session.devices.firstOrNull()?.lastSeen })
    }

    /** Time of the device's newest point. */
    private suspend fun lastSeen(device: TrackDevice): Long? = newestBefore(device, FAR_FUTURE)

    /**
     * About the time of the device's oldest point: at most a day before it. [lastSeen] is
     * the time of its newest point.
     *
     * The server can't be asked for the oldest point directly, so this halves the time span
     * again and again, asking only "is there a point before this time?" (one tiny request
     * each, about 14 in all).
     */
    suspend fun firstSeen(device: TrackDevice, lastSeen: Long): Long {
        var noneBefore = EARLIEST // assumed: no points before this
        var someBefore = lastSeen + 1
        while (someBefore - noneBefore > DAY_SECONDS) {
            val middle = (noneBefore + someBefore) / 2
            if (newestBefore(device, middle) != null) someBefore = middle else noneBefore = middle
        }
        return noneBefore
    }

    /** Time of the device's newest point before [time]. When limited, the server returns the newest points. */
    private suspend fun newestBefore(device: TrackDevice, time: Long): Long? {
        val text = http.get("$baseUrl/session/${device.sessionId}/device/${device.id}/points") {
            authenticate(account)
            parameter("minTimestamp", 0)
            parameter("maxTimestamp", time)
            parameter("maxPoints", 1)
        }.bodyAsText()
        return parsePoints(text).maxOfOrNull { it.time }
    }

    /** All points of [device] with `from <= time < until` (Unix seconds), oldest first. */
    suspend fun points(device: TrackDevice, from: Long, until: Long): List<TrackPoint> {
        // The server's bounds are exclusive, and when more than maxPoints match it returns
        // the *newest* ones. So we page backwards in time until a page comes back short.
        val byId = HashMap<Long, TrackPoint>()
        var maxExclusive = until
        while (true) {
            val text = http.get("$baseUrl/session/${device.sessionId}/device/${device.id}/points") {
                authenticate(account)
                parameter("minTimestamp", from - 1)
                parameter("maxTimestamp", maxExclusive)
                parameter("maxPoints", PAGE_SIZE)
            }.bodyAsText()
            val page = withContext(Dispatchers.Default) { parsePoints(text) }
            page.forEach { byId[it.id] = it }
            if (page.size < PAGE_SIZE) break
            // Next page: everything older than this one, plus the rest of its oldest second
            // (several points can share a timestamp; duplicates are removed by id).
            val next = page.minOf { it.time } + 1
            if (next >= maxExclusive) break // a whole page within one second: give up paging
            maxExclusive = next
        }
        return withContext(Dispatchers.Default) {
            byId.values.sortedWith(compareBy({ it.time }, { it.id }))
        }
    }

    private companion object {
        const val PAGE_SIZE = 5000 // a busy day has about 1,700 points
        const val FAR_FUTURE = 4_102_444_800L // 2100-01-01
        const val EARLIEST = 946_684_800L // 2000-01-01, before PhoneTrack existed
        const val DAY_SECONDS = 86_400L
    }
}

/** Parses `GET /sessions`: an object keyed by session id, each with a `devices` object. */
internal fun parseSessions(json: String): List<TrackSession> =
    Json.parseToJsonElement(json).children().mapNotNull { session ->
        val sessionId = session.stringAt("id") ?: return@mapNotNull null
        val devices = (session as? JsonObject)?.get("devices").children()
            .mapNotNull { device ->
                TrackDevice(
                    sessionId = sessionId,
                    id = device.stringAt("id") ?: return@mapNotNull null,
                    name = device.stringAt("alias")?.takeIf { it.isNotBlank() }
                        ?: device.stringAt("name") ?: "?",
                    color = device.stringAt("color")?.takeIf { it.isNotBlank() },
                )
            }
            .sortedBy { it.name.lowercase() }
        TrackSession(id = sessionId, name = session.stringAt("name") ?: sessionId, devices = devices)
    }.sortedBy { it.name.lowercase() }

/** Parses the points endpoint: an array of point objects. Incomplete points are skipped. */
internal fun parsePoints(json: String): List<TrackPoint> =
    Json.parseToJsonElement(json).children().mapNotNull { point ->
        TrackPoint(
            id = point.longAt("id") ?: return@mapNotNull null,
            time = point.longAt("timestamp") ?: return@mapNotNull null,
            lat = point.doubleAt("lat") ?: return@mapNotNull null,
            lon = point.doubleAt("lon") ?: return@mapNotNull null,
        )
    }
