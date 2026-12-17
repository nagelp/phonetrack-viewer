package io.github.nagelp.phonetrackviewer

/** User choices kept between app starts. The Android version is SharedPreferencesSettings. */
interface Settings {
    /** Dark or light map; null means "follow the phone's theme". */
    var darkMap: Boolean?
}
