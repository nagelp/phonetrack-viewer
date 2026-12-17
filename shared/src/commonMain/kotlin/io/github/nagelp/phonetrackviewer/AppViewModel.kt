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
import io.github.nagelp.phonetrackviewer.api.TrackSession
import io.github.nagelp.phonetrackviewer.api.createHttpClient
import io.github.nagelp.phonetrackviewer.api.describeError
import io.github.nagelp.phonetrackviewer.api.normalizeServerUrl
import io.github.nagelp.phonetrackviewer.api.revokeAppPassword
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.Instant

/** Which screen is shown. */
sealed interface Screen {
    data object Login : Screen
    data object Devices : Screen
    data class Day(val device: TrackDevice) : Screen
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

/** The shown days, from [first] to [last] inclusive: the same date for a single day. */
data class DaysState(
    val first: LocalDate,
    val last: LocalDate = first,
    val loading: Boolean = false,
    val points: List<TrackPoint> = emptyList(),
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

    var screen: Screen by mutableStateOf(if (phoneTrack == null) Screen.Login else Screen.Devices)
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
                screen = Screen.Devices
                loadSessions()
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
        sessions = Loadable.Loading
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

    // ---- Sessions and devices ----

    var sessions: Loadable<List<TrackSession>> by mutableStateOf(Loadable.Loading)
        private set

    fun loadSessions() {
        val client = phoneTrack ?: return
        viewModelScope.launch {
            sessions = Loadable.Loading
            sessions = try {
                Loadable.Loaded(client.sessions())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Loadable.Failed(describeError(e))
            }
        }
    }

    /** The device that sent a position most recently: most likely the user's current phone. */
    val newestDevice: TrackDevice?
        get() = (sessions as? Loadable.Loaded)?.value
            ?.flatMap { it.devices }
            ?.maxByOrNull { it.lastSeen ?: Long.MIN_VALUE }

    // ---- Map ----

    /** Dark or light map; null until the user picks one: then the map follows the phone. */
    var darkMap: Boolean? by mutableStateOf(settings.darkMap)
        private set

    fun setDarkMap(dark: Boolean) {
        darkMap = dark
        settings.darkMap = dark
    }

    // ---- Days of one device ----

    var days: DaysState by mutableStateOf(DaysState(first = today()))
        private set
    private var daysJob: Job? = null

    /** Opens today, or the device's last day with points if it has none since. */
    fun openDevice(device: TrackDevice) {
        screen = Screen.Day(device)
        val lastDay = device.lastSeen?.let {
            Instant.fromEpochSeconds(it).toLocalDateTime(TimeZone.currentSystemDefault()).date
        }
        val today = today()
        val day = if (lastDay != null && lastDay < today) lastDay else today
        showDays(day, day)
    }

    /** Shows the days from [first] to [last], both included. */
    fun showDays(first: LocalDate, last: LocalDate) {
        val device = (screen as? Screen.Day)?.device ?: return
        val client = phoneTrack ?: return
        daysJob?.cancel() // a newer request wins; don't let an old answer overwrite it
        days = DaysState(first, last, loading = true)
        daysJob = viewModelScope.launch {
            // Days go from midnight to midnight in the phone's current time zone.
            val zone = TimeZone.currentSystemDefault()
            val from = first.atStartOfDayIn(zone).epochSeconds
            val until = last.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).epochSeconds
            days = try {
                DaysState(first, last, points = client.points(device, from, until))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DaysState(first, last, error = describeError(e))
            }
        }
    }

    fun back() {
        if (screen is Screen.Day) {
            daysJob?.cancel()
            screen = Screen.Devices
        }
    }

    override fun onCleared() {
        http.close()
    }

    init {
        loadSessions()
    }
}

fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
