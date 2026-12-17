package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.nagelp.phonetrackviewer.Loadable
import io.github.nagelp.phonetrackviewer.api.TrackDevice
import io.github.nagelp.phonetrackviewer.api.TrackSession

/** Lists all PhoneTrack sessions with their devices. Tapping a device opens its map. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(
    sessions: Loadable<List<TrackSession>>,
    onDeviceClick: (TrackDevice) -> Unit,
    onRefresh: () -> Unit,
    onLogOut: () -> Unit,
) {
    var confirmLogOut by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Devices") },
                actions = {
                    IconButton(onClick = onRefresh) { Icon(Icons.Filled.Refresh, "Reload") }
                    IconButton(onClick = { confirmLogOut = true }) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, "Log out")
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (sessions) {
                Loadable.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                is Loadable.Failed -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(sessions.message)
                    Button(onClick = onRefresh) { Text("Try again") }
                }
                is Loadable.Loaded ->
                    if (sessions.value.none { it.devices.isNotEmpty() }) {
                        Text(
                            "No PhoneTrack devices found on the server.",
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    } else {
                        SessionList(sessions.value, onDeviceClick)
                    }
            }
        }
    }

    if (confirmLogOut) {
        AlertDialog(
            onDismissRequest = { confirmLogOut = false },
            title = { Text("Log out?") },
            text = { Text("The app password is deleted from this phone and from the server.") },
            confirmButton = {
                TextButton(onClick = { confirmLogOut = false; onLogOut() }) { Text("Log out") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogOut = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SessionList(sessions: List<TrackSession>, onDeviceClick: (TrackDevice) -> Unit) {
    // LazyColumn only composes the rows that are visible, like RecyclerView.
    LazyColumn(Modifier.fillMaxSize()) {
        for (session in sessions) {
            if (session.devices.isEmpty()) continue
            item(key = "session-${session.id}") {
                Text(
                    session.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
                )
            }
            items(session.devices, key = { "device-${it.sessionId}-${it.id}" }) { device ->
                ListItem(
                    onClick = { onDeviceClick(device) },
                    supportingContent = {
                        Text(device.lastSeen?.let { "Last position: ${formatDateTime(it)}" } ?: "No positions yet")
                    },
                    leadingContent = {
                        Box(
                            Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(deviceColor(device)),
                        )
                    },
                ) {
                    Text(device.name)
                }
            }
        }
    }
}
