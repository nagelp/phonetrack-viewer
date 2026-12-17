package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nagelp.phonetrackviewer.DayState
import io.github.nagelp.phonetrackviewer.api.TrackDevice
import io.github.nagelp.phonetrackviewer.api.TrackPoint
import io.github.nagelp.phonetrackviewer.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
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
import org.maplibre.compose.overlay.AttributionDefaults
import org.maplibre.compose.overlay.BasicAttributionLinks
import org.maplibre.compose.overlay.BasicDisappearingCompassButton
import org.maplibre.compose.overlay.BasicExpandingAttributionButton
import org.maplibre.compose.overlay.BasicScaleBar
import org.maplibre.compose.overlay.MapOverlay
import org.maplibre.compose.overlay.MaplibreLogo
import org.maplibre.compose.map.rememberMapState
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

/** One device's track for one day, with day navigation at the bottom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayScreen(
    device: TrackDevice,
    /** Not the user's current phone: then old dates get a subtle hint, see below. */
    isOlderDevice: Boolean,
    state: DayState,
    darkMap: Boolean,
    onDarkMapChange: (Boolean) -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onBack: () -> Unit,
) {
    var pickingDate by remember { mutableStateOf(false) }
    val isToday = state.date >= today()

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
                IconButton(onClick = { onDateChange(state.date.minus(1, DateTimeUnit.DAY)) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous day")
                }
                TextButton(onClick = { pickingDate = true }, modifier = Modifier.weight(1f)) {
                    // For an older device, mark month and year of a day in an earlier month.
                    // That hints that the user may have picked an old phone by mistake.
                    val label = formatDate(state.date)
                    val now = today()
                    val earlierMonth = state.date.year != now.year || state.date.month != now.month
                    val mark = isOlderDevice && earlierMonth
                    Text(if (mark) highlightMonthAndYear(label) else AnnotatedString(label.text))
                }
                IconButton(
                    onClick = { onDateChange(state.date.plus(1, DateTimeUnit.DAY)) },
                    enabled = !isToday,
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next day")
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
                !state.loading && state.points.isEmpty() -> "No points on this day."
                else -> null
            }
            if (message != null) {
                Card(Modifier.align(Alignment.TopCenter).padding(16.dp)) {
                    Text(message, Modifier.padding(16.dp))
                }
            }
        }
    }

    if (pickingDate) {
        DatePickerDialogFor(
            date = state.date,
            onPicked = { pickingDate = false; onDateChange(it) },
            onDismiss = { pickingDate = false },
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
    for (part in listOfNotNull(label.month, label.year).sortedBy { it.first }) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerDialogFor(date: LocalDate, onPicked: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // Material's date picker counts in milliseconds at midnight UTC.
    val todayMillis = today().atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = pickerState.selectedDateMillis
                if (millis == null) onDismiss()
                else onPicked(Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date)
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(pickerState)
    }
}
