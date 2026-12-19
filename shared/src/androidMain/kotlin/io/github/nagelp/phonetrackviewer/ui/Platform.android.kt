package io.github.nagelp.phonetrackviewer.ui

import android.Manifest
import android.icu.text.DateFormat as IcuDateFormat
import android.icu.text.DateIntervalFormat
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.icu.util.DateInterval
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import org.maplibre.compose.map.RenderBackend
import org.maplibre.compose.map.RenderOptions
import java.text.AttributedCharacterIterator
import java.text.FieldPosition
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale

@Composable
actual fun platformColorScheme(darkTheme: Boolean): ColorScheme? {
    // Dynamic colour ("Material You") exists since Android 12 (API level 31, "S").
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    return if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
}

@Composable
actual fun rememberLocalNetworkPermissionRequest(onResult: (granted: Boolean) -> Unit): () -> Unit {
    // Permission dialogs are run by the system; the "launcher" delivers the answer back
    // to us, even if the Activity was recreated in between.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    return { launcher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK) }
}

@Composable
actual fun appVersion(): String {
    val context = LocalContext.current
    return context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
}

// By default the library uses Vulkan if the phone claims to support it, and shows no map at
// all if that then fails, as it does with incomplete drivers. OpenGL works everywhere.
actual val mapRenderOptions: RenderOptions =
    RenderOptions(RenderOptions.Standard) { renderBackend = RenderBackend.OpenGl }

private val dateTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

actual fun formatDateTime(epochSeconds: Long): String =
    Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()).format(dateTime)

actual fun formatDays(first: LocalDate, last: LocalDate): DateLabel {
    // ICU (built into Android) formats dates in the user's language and also tells which
    // characters are the month and which the year, whatever the word order or grammar.
    val start = localMidnight(first)
    if (first == last) {
        val format = IcuDateFormat.getDateInstance(IcuDateFormat.FULL)
        return DateLabel(format.format(start), monthAndYear(format.formatToCharacterIterator(start)))
    }
    // A range is written without repeating what both ends share: "Mon, 3 – Sat, 8 Jun 2024".
    val format = DateIntervalFormat.getInstance("yMMMEd")
    val interval = DateInterval(start.time, localMidnight(last).time)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) { // field positions need Android 12
        return DateLabel(format.format(interval, StringBuffer(), FieldPosition(0)).toString(), emptyList())
    }
    val formatted = format.formatToValue(interval)
    return DateLabel(formatted.toString(), monthAndYear(formatted.toCharacterIterator()))
}

private fun localMidnight(date: LocalDate): Date =
    Date.from(date.toJavaLocalDate().atStartOfDay(ZoneId.systemDefault()).toInstant())

/** Where the month and year fields are in a formatted date. */
private fun monthAndYear(chars: AttributedCharacterIterator): List<IntRange> {
    val ranges = mutableListOf<IntRange>()
    var i = chars.beginIndex
    while (i < chars.endIndex) {
        chars.index = i
        val runEnd = chars.runLimit // end of the stretch with the same fields
        val fields = chars.attributes.keys
        if (IcuDateFormat.Field.MONTH in fields || IcuDateFormat.Field.YEAR in fields) ranges += i until runEnd
        i = runEnd
    }
    return ranges
}

// Skeletons list the fields wanted; ICU orders and punctuates them for the user's language.
// "j" is the hour in the user's 12- or 24-hour style.
private const val TIME = "jm"
private const val DATE_TIME = "MMMEdjm"

actual fun formatTime(epochSeconds: Long, withDate: Boolean): String =
    IcuDateFormat.getInstanceForSkeleton(if (withDate) DATE_TIME else TIME).format(Date(epochSeconds * 1000))

actual fun formatTimeRange(fromSeconds: Long, untilSeconds: Long): String =
    DateIntervalFormat.getInstance(DATE_TIME)
        .format(DateInterval(fromSeconds * 1000, untilSeconds * 1000), StringBuffer(), FieldPosition(0))
        .toString()

actual fun formatDuration(seconds: Long): String {
    val minutes = (seconds + 30) / 60
    val days = minutes / (24 * 60)
    val hours = minutes / 60 % 24
    // The two largest units that matter: "2 days, 3 hr", "1 hr, 48 min", "25 min".
    val measures = when {
        days > 0 -> listOf(Measure(days, MeasureUnit.DAY), Measure(hours, MeasureUnit.HOUR))
        hours > 0 -> listOf(Measure(hours, MeasureUnit.HOUR), Measure(minutes % 60, MeasureUnit.MINUTE))
        else -> listOf(Measure(minutes, MeasureUnit.MINUTE))
    }.filterIndexed { i, measure -> i == 0 || measure.number.toLong() != 0L } // "2 hr", not "2 hr, 0 min"
    return MeasureFormat.getInstance(Locale.getDefault(), MeasureFormat.FormatWidth.SHORT)
        .formatMeasures(*measures.toTypedArray())
}
