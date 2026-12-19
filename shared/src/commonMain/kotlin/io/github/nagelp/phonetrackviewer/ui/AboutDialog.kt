package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp

private const val REPOSITORY = "https://github.com/nagelp/phonetrack-viewer"

/** What this app is, which version, and where to report bugs or help. */
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    fun open(url: String) {
        try {
            uriHandler.openUri(url)
        } catch (e: IllegalArgumentException) {
            // No browser installed: nothing to open it with.
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("PhoneTrack Viewer") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Version ${appVersion()}")
                Text(
                    "Free and open source (MIT license). Found a bug, have an idea, or want to " +
                        "help? Please open an issue or a PR on GitHub!",
                )
                FilledTonalButton(onClick = { open("$REPOSITORY/issues") }, Modifier.fillMaxWidth()) {
                    Text("Report a bug")
                }
                FilledTonalButton(onClick = { open(REPOSITORY) }, Modifier.fillMaxWidth()) {
                    Text("Open on GitHub")
                }
                Text(
                    "Reports on GitHub are public: before you share a screenshot, check that it does not " +
                        "show any location data you want to keep private.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "This app is not part of PhoneTrack or Nextcloud. It just aims to provide an " +
                        "easy-to-use way to look at your phone tracks.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
