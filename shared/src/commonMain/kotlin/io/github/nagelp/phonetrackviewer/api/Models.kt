package io.github.nagelp.phonetrackviewer.api

/** A Nextcloud login: the server plus an app password from Login Flow v2. */
class Account(
    /** Without trailing slash and without `/index.php`, e.g. `https://cloud.example.org`. */
    val serverUrl: String,
    val loginName: String,
    val appPassword: String,
) {
    // Never print the password, not even by accident in a log message.
    override fun toString() = "Account($loginName @ $serverUrl)"
}

/** A PhoneTrack session: a named group of devices. */
data class TrackSession(
    val id: String,
    val name: String,
    val devices: List<TrackDevice>,
)

/** A logging device (usually a phone) inside a session. */
data class TrackDevice(
    val sessionId: String,
    val id: String,
    /** The alias if one is set, otherwise the device name. */
    val name: String,
    /** Colour chosen in PhoneTrack, e.g. `#ff8800`, or null. */
    val color: String?,
    /** The newest point, or null if the device has none. */
    val lastPoint: TrackPoint? = null,
) {
    /** Unix time (seconds) of the newest point, or null if the device has none. */
    val lastSeen: Long? get() = lastPoint?.time

    /** Identifies the device across sessions, e.g. for saving which devices are hidden. */
    val key: String get() = "$sessionId/$id"
}

/** One logged position. Only the fields the app uses so far. */
data class TrackPoint(
    val id: Long,
    /** Unix time in seconds. */
    val time: Long,
    val lat: Double,
    val lon: Double,
)
