package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate
import org.maplibre.compose.map.RenderOptions

// Small things each platform does its own way. The `actual` versions are in androidMain.

/** Material You colours from the wallpaper, or null where the platform has none. */
@Composable
expect fun platformColorScheme(darkTheme: Boolean): ColorScheme?

/**
 * Returns a function that shows Android's "local network access" permission dialog and
 * then calls [onResult] with whether the user allowed it.
 */
@Composable
expect fun rememberLocalNetworkPermissionRequest(onResult: (granted: Boolean) -> Unit): () -> Unit

/** The app's version, e.g. "0.1.0-beta". */
@Composable
expect fun appVersion(): String

/** How the map is drawn: the graphics interface to use. */
expect val mapRenderOptions: RenderOptions

/** Date and time of a Unix timestamp (seconds) in the user's language and time zone. */
expect fun formatDateTime(epochSeconds: Long): String

/** A formatted date or date range, and where in [text] month and year names are. */
class DateLabel(val text: String, val monthAndYear: List<IntRange>)

/**
 * The days [first] to [last] in the user's language: one day in full ("Wednesday,
 * 17 December 2026"), a range compactly ("Mon, 3 – Sat, 8 Jun 2024").
 */
expect fun formatDays(first: LocalDate, last: LocalDate): DateLabel

/** Time of day of a Unix timestamp, "07:45", with [withDate] "Sat, 6 Apr, 07:45". */
expect fun formatTime(epochSeconds: Long, withDate: Boolean): String

/** Two times, without repeating what they share: "Sat, 6 Apr, 09:14 – 11:02". */
expect fun formatTimeRange(fromSeconds: Long, untilSeconds: Long): String

/** A duration in the user's language, rounded to minutes: "1 hr, 48 min". */
expect fun formatDuration(seconds: Long): String
