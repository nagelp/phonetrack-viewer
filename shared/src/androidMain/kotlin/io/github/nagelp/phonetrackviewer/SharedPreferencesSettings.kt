package io.github.nagelp.phonetrackviewer

import android.content.Context
import kotlinx.datetime.LocalDate

class SharedPreferencesSettings(context: Context) : Settings {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    override var darkMap: Boolean?
        get() = if (prefs.contains(DARK_MAP)) prefs.getBoolean(DARK_MAP, false) else null
        set(value) {
            val editor = prefs.edit()
            if (value == null) editor.remove(DARK_MAP) else editor.putBoolean(DARK_MAP, value)
            editor.apply()
        }

    override var hiddenDevices: Set<String>
        // Copy: Android forbids changing the set that getStringSet returns.
        get() = prefs.getStringSet(HIDDEN_DEVICES, null)?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(HIDDEN_DEVICES, value).apply()

    override var lastDays: SavedDays?
        get() {
            val first = prefs.getString(FIRST_DAY, null) ?: return null
            val last = prefs.getString(LAST_DAY, null) ?: return null
            return SavedDays(LocalDate.parse(first), LocalDate.parse(last), prefs.getBoolean(ENDED_TODAY, false))
        }
        set(value) {
            val editor = prefs.edit()
            if (value == null) {
                editor.remove(FIRST_DAY).remove(LAST_DAY).remove(ENDED_TODAY)
            } else {
                editor.putString(FIRST_DAY, value.first.toString()) // ISO format, e.g. 2026-12-18
                    .putString(LAST_DAY, value.last.toString())
                    .putBoolean(ENDED_TODAY, value.endedToday)
            }
            editor.apply()
        }

    private companion object {
        const val DARK_MAP = "dark_map"
        const val HIDDEN_DEVICES = "hidden_devices"
        const val FIRST_DAY = "first_day"
        const val LAST_DAY = "last_day"
        const val ENDED_TODAY = "ended_today"
    }
}
