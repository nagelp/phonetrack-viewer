package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.nagelp.phonetrackviewer.AccountStore
import io.github.nagelp.phonetrackviewer.AppViewModel
import io.github.nagelp.phonetrackviewer.LocalNetwork
import io.github.nagelp.phonetrackviewer.Screen
import io.github.nagelp.phonetrackviewer.Settings

/**
 * The root of the UI. Navigation is just a `when` over [AppViewModel.screen]: with two
 * screens a navigation library would add more than it saves.
 */
@Composable
fun App(accountStore: AccountStore, localNetwork: LocalNetwork, settings: Settings) {
    // Returns the existing ViewModel after a rotation, or creates one the first time.
    val vm = viewModel { AppViewModel(accountStore, localNetwork, settings) }
    // ON_START: the app becomes visible, at its start and whenever the user returns to it.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onReturn() }
    AppTheme {
        when (val screen = vm.screen) {
            Screen.Login -> LoginScreen(
                state = vm.login,
                onLogIn = vm::logIn,
                onCancel = vm::cancelLogIn,
                onLocalNetworkDenied = vm::localNetworkDenied,
            )
            Screen.Map -> MapScreen(
                devices = vm.devices,
                hiddenDevices = vm.hiddenDevices,
                newestDevice = vm.newestDevice,
                onDeviceVisibleChange = vm::setDeviceVisible,
                state = vm.days,
                darkMap = vm.darkMap ?: isSystemInDarkTheme(),
                onDarkMapChange = vm::setDarkMap,
                onDaysChange = vm::showDays,
                onRandomDay = vm::showRandomDay,
                onRefresh = vm::loadDevices,
                onLogOut = vm::logOut,
            )
        }
    }
}
