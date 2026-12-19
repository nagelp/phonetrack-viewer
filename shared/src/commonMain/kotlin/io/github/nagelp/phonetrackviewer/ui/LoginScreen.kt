package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.nagelp.phonetrackviewer.LoginState

@Composable
fun LoginScreen(
    state: LoginState,
    onLogIn: (server: String, openInBrowser: (String) -> Unit) -> Unit,
    onCancel: () -> Unit,
    onLocalNetworkDenied: () -> Unit,
) {
    // rememberSaveable: the typed text survives rotation.
    var server by rememberSaveable { mutableStateOf("") }
    var showingAbout by rememberSaveable { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val busy = state is LoginState.Starting || state is LoginState.WaitingForBrowser
    val submit = { if (server.isNotBlank() && !busy) onLogIn(server) { uriHandler.openUri(it) } }
    val requestLocalNetwork = rememberLocalNetworkPermissionRequest { granted ->
        if (granted) onLogIn(server) { uriHandler.openUri(it) } else onLocalNetworkDenied()
    }

    if (showingAbout) AboutDialog(onDismiss = { showingAbout = false })

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text("PhoneTrack Viewer", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Enter the address of your Nextcloud server. You will log in in your browser; " +
                    "this app never sees your password.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.widthIn(max = 480.dp),
            )
            OutlinedTextField(
                value = server,
                onValueChange = { server = it },
                label = { Text("Server address") },
                placeholder = { Text("cloud.example.org") },
                singleLine = true,
                enabled = !busy,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { submit() }),
                modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp),
            )
            when (state) {
                LoginState.Idle, is LoginState.Failed -> {
                    Button(onClick = submit, enabled = server.isNotBlank()) { Text("Log in") }
                    if (state is LoginState.Failed) {
                        Text(state.message, color = MaterialTheme.colorScheme.error)
                    }
                }
                LoginState.Starting -> CircularProgressIndicator()
                LoginState.NeedsLocalNetworkPermission -> {
                    Text(
                        "Your server is in your local network. Android asks for your permission " +
                            "before an app may connect to devices there.",
                        modifier = Modifier.widthIn(max = 480.dp),
                    )
                    Button(onClick = requestLocalNetwork) { Text("Allow") }
                }
                is LoginState.WaitingForBrowser -> {
                    CircularProgressIndicator()
                    Text("Finish logging in in your browser, then come back here.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onCancel) { Text("Cancel") }
                        TextButton(onClick = { uriHandler.openUri(state.loginUrl) }) {
                            Text("Open browser again")
                        }
                    }
                }
            }
            // Here too: who can't log in should also be able to report it.
            TextButton(onClick = { showingAbout = true }) { Text("About this app") }
        }
    }
}
