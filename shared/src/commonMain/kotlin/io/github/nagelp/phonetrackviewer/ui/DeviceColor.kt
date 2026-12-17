package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import io.github.nagelp.phonetrackviewer.api.TrackDevice

/** The device's PhoneTrack colour, or the theme's primary colour if it has none. */
@Composable
@ReadOnlyComposable
fun deviceColor(device: TrackDevice): Color =
    parseHexColor(device.color) ?: MaterialTheme.colorScheme.primary

/** Parses `#rrggbb` or `rrggbb`; anything else gives null. */
fun parseHexColor(hex: String?): Color? {
    val digits = hex?.trim()?.removePrefix("#") ?: return null
    if (digits.length != 6) return null
    val rgb = digits.toLongOrNull(16) ?: return null
    return Color(0xFF000000 or rgb)
}
