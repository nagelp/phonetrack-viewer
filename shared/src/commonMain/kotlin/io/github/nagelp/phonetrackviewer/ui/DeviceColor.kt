package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import io.github.nagelp.phonetrackviewer.api.TrackDevice
import kotlin.math.max
import kotlin.math.min

/** Background colours of the two map styles (MAP_STYLE_LIGHT and MAP_STYLE_DARK). */
private val LIGHT_MAP_BACKGROUND = Color(0xFFF8F4F0)
private val DARK_MAP_BACKGROUND = Color(0xFF45516E)

/** The contrast WCAG asks for lines and other graphics (text needs 4.5). */
private const val MIN_CONTRAST = 3f

/**
 * The device's colour as drawn on the map: its PhoneTrack colour (or the theme's primary
 * colour if it has none), made to stand out on the [darkMap] or light map.
 */
@Composable
@ReadOnlyComposable
fun deviceColor(device: TrackDevice, darkMap: Boolean): Color =
    onMap(parseHexColor(device.color) ?: MaterialTheme.colorScheme.primary, darkMap)

/**
 * [color], darkened on the light map or lightened on the [darkMap] just enough to reach
 * [MIN_CONTRAST] against the map's background. Colours with enough contrast stay as
 * they are. No colour works on both maps: light blue is fine on the dark map but faint on
 * the light one, and navy the other way round.
 */
fun onMap(color: Color, darkMap: Boolean): Color {
    val background = if (darkMap) DARK_MAP_BACKGROUND else LIGHT_MAP_BACKGROUND
    val towards = if (darkMap) Color.White else Color.Black
    // Mix in a little more black (or white) each step. lerp mixes in a colour space that
    // follows how we see colour, so the hue stays recognisable.
    for (step in 0..20) {
        val mixed = lerp(color, towards, step / 20f)
        if (contrast(mixed, background) >= MIN_CONTRAST) return mixed
    }
    return towards
}

/** WCAG contrast ratio, from 1 (same brightness) to 21 (black on white). */
fun contrast(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
}

/** Parses `#rrggbb` or `rrggbb`; anything else gives null. */
fun parseHexColor(hex: String?): Color? {
    val digits = hex?.trim()?.removePrefix("#") ?: return null
    if (digits.length != 6) return null
    val rgb = digits.toLongOrNull(16) ?: return null
    return Color(0xFF000000 or rgb)
}
