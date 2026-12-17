package io.github.nagelp.phonetrackviewer

import android.content.Context

class SharedPreferencesSettings(context: Context) : Settings {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    override var darkMap: Boolean?
        get() = if (prefs.contains(DARK_MAP)) prefs.getBoolean(DARK_MAP, false) else null
        set(value) {
            val editor = prefs.edit()
            if (value == null) editor.remove(DARK_MAP) else editor.putBoolean(DARK_MAP, value)
            editor.apply()
        }

    private companion object {
        const val DARK_MAP = "dark_map"
    }
}
