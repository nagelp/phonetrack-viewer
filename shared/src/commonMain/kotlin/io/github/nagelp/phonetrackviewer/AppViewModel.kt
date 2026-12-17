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
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.time.Clock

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

/** One device's points in the shown days. */
data class DeviceTrack(val device: TrackDevice, val points: List<TrackPoint>)

/**
 * The shown days, from [first] to [last] inclusive (the same date for a single day), with
 * the tracks of all devices that have points in them, hidden devices included: checking
 * a device then shows it at once, without loading.
 */
data class DaysState(
    val first: LocalDate,
    val last: LocalDate = first,
    val loading: Boolean = false,
    val tracks: List<DeviceTrack> = emptyList(),
    val error: String? = null,
)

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
                Loadable.Loaded(
                    client.sessions()
                        .flatMap { it.devices }
                        .sortedByDescending { it.lastSeen ?: Long.MIN_VALUE },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Loadable.Failed(describeError(e))
            }
            showDays(days.first, days.last)
        }
    }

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

    /**
     * The days shown last time. If they ended "today" back then, they are moved to end
     * today now: yesterday's "today" becomes today, "the last 7 days" stay the last 7 days.
     */
    private fun initialDays(): DaysState {
        val today = today()
        val saved = settings.lastDays ?: return DaysState(today, loading = true)
        if (!saved.endedToday) return DaysState(saved.first, saved.last, loading = true)
        val shift = saved.last.daysUntil(today)
        return DaysState(saved.first.plus(shift, DateTimeUnit.DAY), today, loading = true)
    }

    /** Shows the days from [first] to [last], both included, for all devices. */
    fun showDays(first: LocalDate, last: LocalDate) {
        val client = phoneTrack ?: return
        daysJob?.cancel() // a newer request wins; don't let an old answer overwrite it
        days = DaysState(first, last, loading = true)
        settings.lastDays = SavedDays(first, last, endedToday = last == today())
        // Without the device list, loadDevices calls this again once it has it.
        val allDevices = (devices as? Loadable.Loaded)?.value ?: return
        daysJob = viewModelScope.launch {
            // Days go from midnight to midnight in the phone's current time zone.
            val zone = TimeZone.currentSystemDefault()
            val from = first.atStartOfDayIn(zone).epochSeconds
            val until = last.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).epochSeconds
            days = try {
                // Devices whose last position is older than the first day have nothing to
                // show: skip them. Load the others at the same time.
                val tracks = coroutineScope {
                    allDevices
                        .filter { (it.lastSeen ?: Long.MIN_VALUE) >= from }
                        .map { device -> async { DeviceTrack(device, client.points(device, from, until)) } }
                        .awaitAll()
                }
                DaysState(first, last, tracks = tracks.filter { it.points.isNotEmpty() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DaysState(first, last, error = describeError(e))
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
