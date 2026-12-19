package io.github.nagelp.phonetrackviewer

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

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

/**
 * These days seen from [today]: if they ended "today" when they were saved, they are moved
 * to end today now. Yesterday's "today" becomes today, "the last 7 days" stay the last 7 days.
 */
fun SavedDays.asOf(today: LocalDate): SavedDays {
    if (!endedToday) return this
    val shift = last.daysUntil(today)
    return copy(first = first.plus(shift, DateTimeUnit.DAY), last = today)
}
