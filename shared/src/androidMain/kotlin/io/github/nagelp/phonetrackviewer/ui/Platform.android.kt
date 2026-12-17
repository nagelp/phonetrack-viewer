package io.github.nagelp.phonetrackviewer.ui

import android.Manifest
import android.icu.text.DateFormat as IcuDateFormat
import android.icu.util.TimeZone as IcuTimeZone
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date

@Composable
actual fun platformColorScheme(darkTheme: Boolean): ColorScheme? {
    // Dynamic colour ("Material You") exists since Android 12 (API level 31, "S").
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    return if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
}

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) =
    androidx.activity.compose.BackHandler(enabled, onBack)

@Composable
actual fun rememberLocalNetworkPermissionRequest(onResult: (granted: Boolean) -> Unit): () -> Unit {
    // Permission dialogs are run by the system; the "launcher" delivers the answer back
    // to us, even if the Activity was recreated in between.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    return { launcher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK) }
}

private val dateTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

actual fun formatDateTime(epochSeconds: Long): String =
    Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()).format(dateTime)

actual fun formatDate(date: LocalDate): DateLabel {
    val format = IcuDateFormat.getDateInstance(IcuDateFormat.FULL)
    format.timeZone = IcuTimeZone.GMT_ZONE
    val day = Date(date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds())
    // Besides the text, ICU (built into Android) can tell which characters are the month
    // and which the year, whatever the language's word order or grammar.
    val chars = format.formatToCharacterIterator(day)
    var month: IntRange? = null
    var year: IntRange? = null
    var i = chars.beginIndex
    while (i < chars.endIndex) {
        chars.index = i
        val runEnd = chars.runLimit // end of the stretch belonging to the same field
        val fields = chars.attributes.keys
        if (IcuDateFormat.Field.MONTH in fields) month = i until runEnd
        if (IcuDateFormat.Field.YEAR in fields) year = i until runEnd
        i = runEnd
    }
    return DateLabel(format.format(day), month, year)
}
