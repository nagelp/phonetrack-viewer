package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.nagelp.phonetrackviewer.AccountStore
import io.github.nagelp.phonetrackviewer.AppViewModel
import io.github.nagelp.phonetrackviewer.LocalNetwork
import io.github.nagelp.phonetrackviewer.Screen
import io.github.nagelp.phonetrackviewer.Settings

/**
 * The root of the UI. Navigation is just a `when` over [AppViewModel.screen]: with three
 * screens a navigation library would add more than it saves.
 */
@Composable
fun App(accountStore: AccountStore, localNetwork: LocalNetwork, settings: Settings) {
    // Returns the existing ViewModel after a rotation, or creates one the first time.
    val vm = viewModel { AppViewModel(accountStore, localNetwork, settings) }
    AppTheme {
        when (val screen = vm.screen) {
            Screen.Login -> LoginScreen(
                state = vm.login,
                onLogIn = vm::logIn,
                onCancel = vm::cancelLogIn,
                onLocalNetworkDenied = vm::localNetworkDenied,
            )
            Screen.Devices -> DevicesScreen(
                sessions = vm.sessions,
                onDeviceClick = vm::openDevice,
                onRefresh = vm::loadSessions,
                onLogOut = vm::logOut,
            )
            is Screen.Day -> {
                BackHandler(onBack = vm::back)
                DayScreen(
                    device = screen.device,
                    isOlderDevice = screen.device != vm.newestDevice,
                    state = vm.days,
                    darkMap = vm.darkMap ?: isSystemInDarkTheme(),
                    onDarkMapChange = vm::setDarkMap,
                    onDaysChange = vm::showDays,
                    onBack = vm::back,
                )
            }
        }
    }
}
