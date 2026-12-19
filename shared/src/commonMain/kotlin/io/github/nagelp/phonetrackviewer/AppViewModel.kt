package io.github.nagelp.phonetrackviewer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.nagelp.phonetrackviewer.api.LoginFlow
import io.github.nagelp.phonetrackviewer.api.PhoneTrackClient
import io.github.nagelp.phonetrackviewer.api.TrackDevice
import io.github.nagelp.phonetrackviewer.api.TrackPoint
import io.github.nagelp.phonetrackviewer.api.createHttpClient
import io.github.nagelp.phonetrackviewer.api.describeError
import io.github.nagelp.phonetrackviewer.api.normalizeServerUrl
import io.github.nagelp.phonetrackviewer.api.revokeAppPassword
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Instant

/** Which screen is shown. */
sealed interface Screen {
    data object Login : Screen
    data object Map : Screen
}

sealed interface LoginState {
    data object Idle : LoginState
    data object Starting : LoginState
    /** The server is in the local network: Android 17+ needs the user's permission first. */
    data object NeedsLocalNetworkPermission : LoginState
    data class WaitingForBrowser(val loginUrl: String) : LoginState
    data class Failed(val message: String) : LoginState
}

/** Something loaded from the server. */
sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Loaded<T>(val value: T) : Loadable<T>
    data class Failed(val message: String) : Loadable<Nothing>
}

/** One device's points in the shown days, and the [stops] among them (see [findStops]). */
data class DeviceTrack(val device: TrackDevice, val points: List<TrackPoint>, val stops: List<Stop>)

/**
 * The shown days, from [first] to [last] inclusive (the same date for a single day), with
 * the tracks of all devices that have points in them, hidden devices included: checking
 * a device then shows it at once, without loading.
 *
 * If the days include today, [lastKnown] is where the user's current phone (the device that
 * sent a position most recently) was last, even if that was before [first].
 */
data class DaysState(
    val first: LocalDate,
    val last: LocalDate = first,
    val loading: Boolean = false,
    val tracks: List<DeviceTrack> = emptyList(),
    val lastKnown: LastKnown? = null,
    val error: String? = null,
    /** These same days were just reloaded in the background: leave the map where it is. */
    val reloaded: Boolean = false,
)

/** The last known position of a device. */
data class LastKnown(val device: TrackDevice, val point: TrackPoint)

/**
 * The app's state and the actions that change it.
 *
 * A ViewModel survives configuration changes (screen rotation, dark mode switch), which
 * on Android recreate the Activity and its UI. Work started in [viewModelScope] keeps
 * running through those and is cancelled when the user leaves the app for good.
 *
 * The state is held in Compose `mutableStateOf` properties: when one changes, Compose
 * redraws exactly the parts of the UI that read it.
 */
class AppViewModel(
    private val accountStore: AccountStore,
    private val localNetwork: LocalNetwork,
    private val settings: Settings,
) : ViewModel() {
    private val http = createHttpClient()
    private var phoneTrack: PhoneTrackClient? = accountStore.load()?.let { PhoneTrackClient(http, it) }

    var screen: Screen by mutableStateOf(if (phoneTrack == null) Screen.Login else Screen.Map)
        private set

    // ---- Login ----

    var login: LoginState by mutableStateOf(LoginState.Idle)
        private set
    private var loginJob: Job? = null

    /** Starts Login Flow v2; [openInBrowser] is called with the login page URL. */
    fun logIn(serverInput: String, openInBrowser: (String) -> Unit) {
        loginJob?.cancel()
        loginJob = viewModelScope.launch {
            login = LoginState.Starting
            try {
                val serverUrl = normalizeServerUrl(serverInput)
                if (localNetwork.needsPermission(serverUrl)) {
                    login = LoginState.NeedsLocalNetworkPermission
                    return@launch
                }
                val flow = LoginFlow(http, serverUrl)
                val started = flow.start()
                login = LoginState.WaitingForBrowser(started.loginUrl)
                openInBrowser(started.loginUrl)
                val account = flow.awaitAccount(started)
                accountStore.save(account)
                phoneTrack = PhoneTrackClient(http, account)
                login = LoginState.Idle
                screen = Screen.Map
                loadDevices()
            } catch (e: CancellationException) {
                throw e // cancelled on purpose: not an error (see "Coroutine cancellation")
            } catch (e: Exception) {
                login = LoginState.Failed(describeError(e))
            }
        }
    }

    /** The user said no to local network access. */
    fun localNetworkDenied() {
        login = LoginState.Failed(
            "Your server is in the local network, and Android only lets the app reach it " +
                "with the \"Local network access\" permission. You can allow it in the app settings.",
        )
    }

    fun cancelLogIn() {
        loginJob?.cancel()
        login = LoginState.Idle
    }

    fun logOut() {
        val client = phoneTrack ?: return
        phoneTrack = null
        accountStore.clear()
        daysJob?.cancel()
        devices = Loadable.Loading
        days = DaysState(days.first, days.last)
        screen = Screen.Login
        // Best effort: also invalidate the app password on the server.
        viewModelScope.launch {
            try {
                revokeAppPassword(http, client.account)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }
    }

    // ---- Devices ----

    /** All devices of all sessions, the one that sent a position most recently first. */
    var devices: Loadable<List<TrackDevice>> by mutableStateOf(Loadable.Loading)
        private set

    /** Keys of the devices the user unchecked. New devices are shown. */
    var hiddenDevices: Set<String> by mutableStateOf(settings.hiddenDevices)
        private set

    /** Loads the devices, then the shown days. Also used to refresh everything. */
    fun loadDevices() {
        val client = phoneTrack ?: return
        viewModelScope.launch {
            devices = Loadable.Loading
            devices = try {
                Loadable.Loaded(fetchDevices(client))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Loadable.Failed(describeError(e))
            }
            showDays(days.first, days.last)
        }
    }

    private suspend fun fetchDevices(client: PhoneTrackClient): List<TrackDevice> =
        client.sessions().flatMap { it.devices }.sortedByDescending { it.lastSeen ?: Long.MIN_VALUE }

    fun setDeviceVisible(device: TrackDevice, visible: Boolean) {
        hiddenDevices = if (visible) hiddenDevices - device.key else hiddenDevices + device.key
        settings.hiddenDevices = hiddenDevices
    }

    /** The device that sent a position most recently: most likely the user's current phone. */
    val newestDevice: TrackDevice?
        get() = (devices as? Loadable.Loaded)?.value?.firstOrNull { it.lastSeen != null }

    // ---- Map ----

    /** Dark or light map; null until the user picks one: then the map follows the phone. */
    var darkMap: Boolean? by mutableStateOf(settings.darkMap)
        private set

    fun setDarkMap(dark: Boolean) {
        darkMap = dark
        settings.darkMap = dark
    }

    // ---- Shown days ----

    var days: DaysState by mutableStateOf(initialDays())
        private set
    private var daysJob: Job? = null

    /** When days were last loaded successfully (Unix seconds). */
    private var loadedAt = 0L

    /** The days shown last time, or today. */
    private fun initialDays(): DaysState {
        val saved = settings.lastDays?.asOf(today()) ?: return DaysState(today(), loading = true)
        return DaysState(saved.first, saved.last, loading = true)
    }

    /**
     * The user came back to the app: if the shown days end today, load what is new. The old
     * data stays visible meanwhile, and also if loading fails (no connection, for example).
     */
    fun onReturn() {
        val client = phoneTrack ?: return
        if (days.loading || devices is Loadable.Loading) return // also when the app just started
        val wanted = settings.lastDays?.asOf(today()) ?: return
        if (!wanted.endedToday) return
        if (wanted.last != days.last || days.error != null || devices is Loadable.Failed) {
            // A new day has begun, or there is nothing to keep: load as if the app had started.
            days = DaysState(wanted.first, wanted.last, loading = true)
            loadDevices()
            return
        }
        if (Clock.System.now().epochSeconds - loadedAt < MIN_RELOAD_SECONDS) return
        val shown = days
        days = shown.copy(loading = true)
        daysJob?.cancel()
        daysJob = viewModelScope.launch {
            val newDevices = try {
                fetchDevices(client)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            val newDays = newDevices?.let { loadDays(client, it, shown.first, shown.last) }
            if (newDays == null || newDays.error != null) {
                days = shown
            } else {
                devices = Loadable.Loaded(newDevices)
                days = newDays.copy(reloaded = true)
            }
        }
    }

    /** Shows the days from [first] to [last], both included, for all devices. */
    fun showDays(first: LocalDate, last: LocalDate) {
        val client = phoneTrack ?: return
        daysJob?.cancel() // a newer request wins; don't let an old answer overwrite it
        days = DaysState(first, last, loading = true)
        settings.lastDays = SavedDays(first, last, endedToday = last == today())
        // Without the device list, loadDevices calls this again once it has it.
        val allDevices = (devices as? Loadable.Loaded)?.value ?: return
        daysJob = viewModelScope.launch { days = loadDays(client, allDevices, first, last) }
    }

    /** Loads the tracks of all devices from [first] to [last]. */
    private suspend fun loadDays(
        client: PhoneTrackClient,
        allDevices: List<TrackDevice>,
        first: LocalDate,
        last: LocalDate,
    ): DaysState {
        val (from, until) = secondsOf(first, last)
        return try {
            // Devices whose last position is older than the first day have nothing to
            // show: skip them. Load the others at the same time.
            val tracks = coroutineScope {
                allDevices
                    .filter { (it.lastSeen ?: Long.MIN_VALUE) >= from }
                    .map { device ->
                        async {
                            val points = client.points(device, from, until)
                            // Plain number crunching: on a background thread.
                            DeviceTrack(device, points, withContext(Dispatchers.Default) { findStops(points) })
                        }
                    }
                    .awaitAll()
            }
            loadedAt = Clock.System.now().epochSeconds
            val newest = allDevices.firstOrNull { it.lastPoint != null }.takeIf { last >= today() }
            DaysState(
                first,
                last,
                tracks = tracks.filter { it.points.isNotEmpty() },
                lastKnown = newest?.let { device -> lastKnownPoint(device, tracks)?.let { LastKnown(device, it) } },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DaysState(first, last, error = describeError(e))
        }
    }

    // ---- Random day ----

    /** When each device's data begins (Unix seconds), by device key: found once, on demand. */
    private val firstSeen = HashMap<String, Long>()

    /**
     * Shows a random day on which a checked device went somewhere: moved at least
     * [RANDOM_DAY_MIN_RADIUS_METERS] from where it spent the day (see [movementRadiusMeters]).
     * Tries random days of random devices until one qualifies; the shown days stay until then.
     */
    fun showRandomDay() {
        val client = phoneTrack ?: return
        val allDevices = (devices as? Loadable.Loaded)?.value ?: return
        daysJob?.cancel()
        days = days.copy(loading = true, error = null)
        daysJob = viewModelScope.launch {
            try {
                val withPoints = allDevices.filter { it.lastSeen != null }
                val candidates = withPoints.filter { it.key !in hiddenDevices }.ifEmpty { withPoints }
                // The span of days of each candidate, oldest data first. Unknown beginnings
                // are looked up at the same time.
                val zone = TimeZone.currentSystemDefault()
                val spans = coroutineScope {
                    candidates.map { device ->
                        async {
                            val lastSeen = device.lastSeen!!
                            val begin = firstSeen[device.key] ?: client.firstSeen(device, lastSeen)
                            firstSeen[device.key] = begin
                            device to dateOf(begin, zone)..dateOf(lastSeen, zone)
                        }
                    }.awaitAll()
                }
                // Each day of each device equally likely: pick a device by its number of days.
                val dayCounts = spans.map { (_, span) -> span.start.daysUntil(span.endInclusive) + 1 }
                repeat(RANDOM_DAY_TRIES) {
                    var pick = Random.nextInt(dayCounts.sum())
                    var index = 0
                    while (pick >= dayCounts[index]) {
                        pick -= dayCounts[index]
                        index++
                    }
                    val (device, span) = spans[index]
                    val day = span.start.plus(pick, DateTimeUnit.DAY)
                    val (from, until) = secondsOf(day, day)
                    if (movementRadiusMeters(client.points(device, from, until)) >= RANDOM_DAY_MIN_RADIUS_METERS) {
                        settings.lastDays = SavedDays(day, day, endedToday = day == today())
                        days = DaysState(day, day, loading = true)
                        days = loadDays(client, allDevices, day, day)
                        return@launch
                    }
                }
                days = days.copy(
                    loading = false,
                    error = "No day with a trip found in $RANDOM_DAY_TRIES tries. Try again?",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                days = days.copy(loading = false, error = describeError(e))
            }
        }
    }

    override fun onCleared() {
        http.close()
    }

    init {
        loadDevices()
    }
}

fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

/** Coming back to the app within this time doesn't reload: see [AppViewModel.onReturn]. */
private const val MIN_RELOAD_SECONDS = 60

/** A random day must have moved this far: see [AppViewModel.showRandomDay]. */
const val RANDOM_DAY_MIN_RADIUS_METERS = 2_000.0

/** Random days to try before giving up. Each try is one small request. */
private const val RANDOM_DAY_TRIES = 40

/**
 * The days from [first] to [last] as Unix seconds `from <= time < until`. Days go from
 * midnight to midnight in the phone's current time zone.
 */
private fun secondsOf(first: LocalDate, last: LocalDate): Pair<Long, Long> {
    val zone = TimeZone.currentSystemDefault()
    return first.atStartOfDayIn(zone).epochSeconds to
        last.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).epochSeconds
}

private fun dateOf(seconds: Long, zone: TimeZone): LocalDate =
    Instant.fromEpochSeconds(seconds).toLocalDateTime(zone).date
