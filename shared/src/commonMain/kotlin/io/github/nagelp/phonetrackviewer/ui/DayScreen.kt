package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nagelp.phonetrackviewer.DaysState
import io.github.nagelp.phonetrackviewer.api.TrackDevice
import io.github.nagelp.phonetrackviewer.api.TrackPoint
import io.github.nagelp.phonetrackviewer.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.camera.DpPadding
import org.maplibre.compose.expression.dsl.const
import org.maplibre.compose.expression.value.LineCap
import org.maplibre.compose.expression.value.LineJoin
import org.maplibre.compose.layer.CircleLayer
import org.maplibre.compose.layer.LineLayer
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.overlay.AttributionDefaults
import org.maplibre.compose.overlay.BasicAttributionLinks
import org.maplibre.compose.overlay.BasicDisappearingCompassButton
import org.maplibre.compose.overlay.BasicExpandingAttributionButton
import org.maplibre.compose.overlay.BasicScaleBar
import org.maplibre.compose.overlay.MapOverlay
import org.maplibre.compose.overlay.MaplibreLogo
import org.maplibre.compose.source.GeoJsonData
import org.maplibre.compose.source.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.BoundingBox
import org.maplibre.spatialk.geojson.LineString
import org.maplibre.spatialk.geojson.MultiPoint
import org.maplibre.spatialk.geojson.Position
import kotlin.time.Instant

// Free vector map tiles from OpenStreetMap data, no API key. Will become a setting.
private const val MAP_STYLE_LIGHT = "https://tiles.openfreemap.org/styles/liberty"
private const val MAP_STYLE_DARK = "https://tiles.openfreemap.org/styles/fiord"

// Ranges longer than this many months ask for confirmation first: with about 1,000 points
// per day, loading them takes a while.
private const val LARGE_RANGE_MONTHS = 3

/** One device's track for one day or a range of days, with day navigation at the bottom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayScreen(
    device: TrackDevice,
    /** Not the user's current phone: then old dates get a subtle hint, see below. */
    isOlderDevice: Boolean,
    state: DaysState,
    darkMap: Boolean,
    onDarkMapChange: (Boolean) -> Unit,
    onDaysChange: (first: LocalDate, last: LocalDate) -> Unit,
    onBack: () -> Unit,
) {
    var pickingDays by remember { mutableStateOf(false) }
    // A large range waiting for the user's OK: (first, last).
    var largeRange by remember { mutableStateOf<Pair<LocalDate, LocalDate>?>(null) }
    val reachesToday = state.last >= today()
    // The arrows move by the shown number of days: one day, or the whole range.
    val length = state.first.daysUntil(state.last) + 1
    fun shift(days: Int) = onDaysChange(
        state.first.plus(days, DateTimeUnit.DAY),
        state.last.plus(days, DateTimeUnit.DAY),
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(device.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    // The icon shows what a tap switches to.
                    IconButton(onClick = { onDarkMapChange(!darkMap) }) {
                        if (darkMap) Icon(LightModeIcon, "Light map") else Icon(DarkModeIcon, "Dark map")
                    }
                },
            )
        },
        bottomBar = {
            BottomAppBar {
                IconButton(onClick = { shift(-length) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Earlier")
                }
                TextButton(onClick = { pickingDays = true }, modifier = Modifier.weight(1f)) {
                    // For an older device, mark month and year of days in an earlier month.
                    // That hints that the user may have picked an old phone by mistake.
                    val label = formatDays(state.first, state.last)
                    val now = today()
                    val earlierMonth = state.last.year != now.year || state.last.month != now.month
                    val mark = isOlderDevice && earlierMonth
                    Text(
                        if (mark) highlightMonthAndYear(label) else AnnotatedString(label.text),
                        textAlign = TextAlign.Center,
                    )
                }
                IconButton(onClick = { shift(length) }, enabled = !reachesToday) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Later")
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            TrackMap(state.points, deviceColor(device), darkMap, Modifier.fillMaxSize())
            if (state.loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
            val message = when {
                state.error != null -> state.error
                !state.loading && state.points.isEmpty() ->
                    if (length == 1) "No points on this day." else "No points on these days."
                else -> null
            }
            if (message != null) {
                Card(Modifier.align(Alignment.TopCenter).padding(16.dp)) {
                    Text(message, Modifier.padding(16.dp))
                }
            }
        }
    }

    if (pickingDays) {
        DaysPickerDialog(
            first = state.first,
            last = state.last,
            onPicked = { first, last ->
                pickingDays = false
                if (isLargeRange(first, last)) largeRange = first to last else onDaysChange(first, last)
            },
            onDismiss = { pickingDays = false },
        )
    }

    largeRange?.let { (first, last) ->
        AlertDialog(
            onDismissRequest = { largeRange = null },
            title = { Text("Large time range") },
            text = {
                Text(
                    "You have selected ${first.daysUntil(last) + 1} days. " +
                        "Loading the data will take a while.",
                )
            },
            confirmButton = {
                TextButton(onClick = { largeRange = null; onDaysChange(first, last) }) { Text("Load") }
            },
            dismissButton = { TextButton(onClick = { largeRange = null }) { Text("Cancel") } },
        )
    }
}

/**
 * Marks month and year in [label] like a marker pen. When only a space separates them
 * ("December 2021"), they get one continuous mark.
 */
private fun highlightMonthAndYear(label: DateLabel) = buildAnnotatedString {
    append(label.text)
    val marks = mutableListOf<IntRange>()
    for (part in label.monthAndYear.sortedBy { it.first }) {
        val previous = marks.lastOrNull()
        if (previous != null && label.text.substring(previous.last + 1, part.first).isBlank()) {
            marks[marks.lastIndex] = previous.first..part.last
        } else {
            marks += part
        }
    }
    for (mark in marks) {
        addStyle(SpanStyle(background = Color(0xFFFFA726), color = Color.Black), mark.first, mark.last + 1)
    }
}

@Composable
private fun TrackMap(points: List<TrackPoint>, color: Color, dark: Boolean, modifier: Modifier) {
    // GeoJSON geometry for the map, rebuilt only when the points change.
    val positions = remember(points) { points.map { Position(longitude = it.lon, latitude = it.lat) } }
    val lineData = remember(positions) {
        if (positions.size >= 2) GeoJsonData.Features(LineString(positions)) else null
    }
    val pointData = remember(positions) {
        if (positions.isNotEmpty()) GeoJsonData.Features(MultiPoint(positions)) else null
    }

    val mapState = rememberMapState(
        baseStyle = BaseStyle.Uri(if (dark) MAP_STYLE_DARK else MAP_STYLE_LIGHT),
        initialCameraPosition = CameraPosition(center = Position(10.0, 50.0), zoom = 3.0),
    ) {
        // Our own layers, drawn on top of the base map.
        if (lineData != null) {
            LineLayer(id = "track-line", source = rememberGeoJsonSource(lineData)) {
                this.color = const(color)
                width = const(4.dp)
                cap = const(LineCap.Round)
                join = const(LineJoin.Round)
            }
        }
        if (pointData != null) {
            CircleLayer(id = "track-points", source = rememberGeoJsonSource(pointData)) {
                minZoom = 14f // single points only when zoomed in
                this.color = const(color)
                radius = const(3.dp)
                strokeColor = const(Color.White)
                strokeWidth = const(1.dp)
            }
        }
    }

    // Move the camera to show the whole day whenever new points arrive. The first time
    // it jumps; after that it flies, so the user sees where the new day is.
    var firstFit by remember { mutableStateOf(true) }
    LaunchedEffect(positions) {
        if (positions.isEmpty()) return@LaunchedEffect
        val bounds = boundsOf(positions)
        val tiny = bounds.east - bounds.west < 0.0005 && bounds.north - bounds.south < 0.0005
        val fit = CameraFit(margin = DpPadding(48.dp, 48.dp, 48.dp, 48.dp))
        when {
            tiny -> mapState.moveCamera(CameraUpdate(center = positions.last(), zoom = 16.0))
            firstFit -> mapState.fitCameraToBounds(bounds, fit)
            else -> mapState.animateCameraToBounds(bounds, fit)
        }
        firstFit = false
    }

    MaplibreMap(modifier = modifier, state = mapState, overlay = { MapControls(mapState, dark) })
}

/**
 * The library's default controls (scale bar, compass, MapLibre logo, attribution), adjusted:
 * - the scale bar is always shown, in colours that suit the [dark] or light map, with a thin
 *   outline so the small numbers stay crisp;
 * - the attribution takes at most half the width and wraps, so it doesn't cover the logo.
 * The attribution (© OpenStreetMap etc.) is required by the map data licence: keep it.
 */
@Composable
private fun MapControls(mapState: MapState, dark: Boolean) {
    Box(Modifier.fillMaxSize().padding(MapOverlay.Spacing)) {
        val scaleColor = if (dark) Color.White else Color.Black
        val outlineColor = if (dark) Color.Black.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.8f)
        BasicScaleBar(
            metersPerDp = { mapState.viewport?.metersPerDpAtCenter() ?: 0.0 },
            color = scaleColor,
            haloColor = outlineColor,
            haloWidth = 0.5.dp,
            textStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = scaleColor),
            modifier = Modifier.align(Alignment.TopStart),
        )
        BasicDisappearingCompassButton(Modifier.align(Alignment.TopEnd))
        MaplibreLogo(Modifier.align(Alignment.BottomStart))
        Box(
            Modifier.align(Alignment.BottomEnd).fillMaxWidth(0.5f),
            contentAlignment = Alignment.BottomEnd,
        ) {
            BasicExpandingAttributionButton(
                expandedContent = { attributions, textStyle ->
                    BasicAttributionLinks(attributions, textStyle = textStyle, breakWithinAttribution = true)
                },
                expandedStyle = AttributionDefaults.expandedStyle().copy(shape = RoundedCornerShape(16.dp)),
            )
        }
    }
}

private fun boundsOf(positions: List<Position>) = BoundingBox(
    west = positions.minOf { it.longitude },
    south = positions.minOf { it.latitude },
    east = positions.maxOf { it.longitude },
    north = positions.maxOf { it.latitude },
)

/** True if the days [first] to [last] span more than [LARGE_RANGE_MONTHS] months. */
private fun isLargeRange(first: LocalDate, last: LocalDate) =
    last.plus(1, DateTimeUnit.DAY) > first.plus(LARGE_RANGE_MONTHS, DateTimeUnit.MONTH)

/**
 * Picks one day or a range of days. A switch at the top chooses between Material's day
 * picker (the common case: one tap) and its range picker (tap the first and the last day).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaysPickerDialog(
    first: LocalDate,
    last: LocalDate,
    onPicked: (first: LocalDate, last: LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    // Opens in the mode of what is shown now.
    var rangeMode by rememberSaveable { mutableStateOf(first != last) }
    // Material's date pickers count in milliseconds at midnight UTC.
    val todayMillis = today().utcMillis()
    val notInFuture = object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
    }
    val dayState = rememberDatePickerState(
        initialSelectedDateMillis = first.utcMillis(),
        selectableDates = notInFuture,
    )
    // A range starts empty when coming from a single day: just tap the first and the last day.
    val rangeState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = if (first != last) first.utcMillis() else null,
        initialSelectedEndDateMillis = if (first != last) last.utcMillis() else null,
        initialDisplayedMonthMillis = first.utcMillis(), // open at the shown month, not today's
        selectableDates = notInFuture,
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                if (rangeMode) {
                    val start = rangeState.selectedStartDateMillis?.toLocalDate()
                    // Only a start picked: that's a single day.
                    val end = rangeState.selectedEndDateMillis?.toLocalDate() ?: start
                    if (start != null && end != null) onPicked(start, end) else onDismiss()
                } else {
                    val day = dayState.selectedDateMillis?.toLocalDate()
                    if (day != null) onPicked(day, day) else onDismiss()
                }
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        // The dialog stacks its content in a Box, so arrange ours in a Column ourselves.
        Column {
            SingleChoiceSegmentedButtonRow(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp),
            ) {
                SegmentedButton(
                    selected = !rangeMode,
                    onClick = { rangeMode = false },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) { Text("Day") }
                SegmentedButton(
                    selected = rangeMode,
                    onClick = { rangeMode = true },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) { Text("Range") }
            }
            if (rangeMode) {
                // Scrolls through the months; takes the rest of the dialog's height. The
                // headline says what to tap next, then shows the picked range.
                val start = rangeState.selectedStartDateMillis?.toLocalDate()
                val end = rangeState.selectedEndDateMillis?.toLocalDate()
                DateRangePicker(
                    rangeState,
                    modifier = Modifier.weight(1f),
                    title = null,
                    headline = {
                        Text(
                            when {
                                start == null -> "Tap the first day"
                                end == null -> "Tap the last day"
                                else -> formatDays(start, end).text
                            },
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 12.dp),
                        )
                    },
                    showModeToggle = false,
                )
            } else {
                // Without title and headline: the dialog has a fixed maximum height, and the
                // calendar needs the room below the switch.
                DatePicker(dayState, title = null, headline = null, showModeToggle = false)
            }
        }
    }
}

private fun LocalDate.utcMillis() = atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

private fun Long.toLocalDate() = Instant.fromEpochMilliseconds(this).toLocalDateTime(TimeZone.UTC).date
