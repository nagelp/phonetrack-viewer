package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import io.github.nagelp.phonetrackviewer.Loadable
import io.github.nagelp.phonetrackviewer.api.TrackDevice

/**
 * A sheet that slides up from the bottom: all devices with a checkbox in their colour,
 * plus reload and log out. Unchecked devices disappear from the map at once.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesSheet(
    devices: Loadable<List<TrackDevice>>,
    hiddenDevices: Set<String>,
    /** Whether the map is dark: the checkboxes show the colours as drawn on the map. */
    darkMap: Boolean,
    onVisibleChange: (TrackDevice, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onLogOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmLogOut by remember { mutableStateOf(false) }
    var showingAbout by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Devices", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onRefresh) { Icon(Icons.Filled.Refresh, "Reload") }
            }
            when (devices) {
                Loadable.Loading -> CircularProgressIndicator(
                    Modifier.align(Alignment.CenterHorizontally).padding(24.dp),
                )
                is Loadable.Failed -> Text(devices.message, Modifier.padding(24.dp))
                is Loadable.Loaded -> {
                    if (devices.value.isEmpty()) {
                        Text("No PhoneTrack devices found on the server.", Modifier.padding(24.dp))
                    }
                    for (device in devices.value) {
                        DeviceRow(device, visible = device.key !in hiddenDevices, darkMap, onVisibleChange)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp)) {
                TextButton(onClick = { showingAbout = true }) {
                    Icon(Icons.Outlined.Info, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("About")
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { confirmLogOut = true }) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Log out")
                }
            }
        }
    }

    if (showingAbout) AboutDialog(onDismiss = { showingAbout = false })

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
private fun DeviceRow(
    device: TrackDevice,
    visible: Boolean,
    darkMap: Boolean,
    onVisibleChange: (TrackDevice, Boolean) -> Unit,
) {
    val color = deviceColor(device, darkMap)
    ListItem(
        onClick = { onVisibleChange(device, !visible) },
        leadingContent = {
            // The checkbox in the device's colour doubles as its colour legend. A tap
            // anywhere on the row toggles it, so the checkbox itself needs no handler.
            Checkbox(
                checked = visible,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(
                    checkedColor = color,
                    uncheckedColor = color,
                    checkmarkColor = if (color.luminance() > 0.5f) Color.Black else Color.White,
                ),
            )
        },
        supportingContent = {
            Text(device.lastSeen?.let { "Last position: ${formatDateTime(it)}" } ?: "No positions yet")
        },
    ) {
        Text(device.name)
    }
}
