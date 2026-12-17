package io.github.nagelp.phonetrackviewer

import kotlinx.datetime.LocalDate

/** User choices kept between app starts. The Android version is SharedPreferencesSettings. */
interface Settings {
    /** Dark or light map; null means "follow the phone's theme". */
    var darkMap: Boolean?

    /** Keys ([io.github.nagelp.phonetrackviewer.api.TrackDevice.key]) of unchecked devices. */
    var hiddenDevices: Set<String>

    /** The days shown last, or null before the first use. */
    var lastDays: SavedDays?
}

/** Shown days, and whether [last] was "today" when they were shown. */
data class SavedDays(val first: LocalDate, val last: LocalDate, val endedToday: Boolean)
