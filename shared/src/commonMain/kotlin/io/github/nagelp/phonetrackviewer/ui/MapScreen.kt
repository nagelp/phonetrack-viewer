package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import io.github.nagelp.phonetrackviewer.DeviceTrack
import io.github.nagelp.phonetrackviewer.LastKnown
import io.github.nagelp.phonetrackviewer.Loadable
import io.github.nagelp.phonetrackviewer.Replay
import io.github.nagelp.phonetrackviewer.api.TrackDevice
import io.github.nagelp.phonetrackviewer.buildReplay
import io.github.nagelp.phonetrackviewer.today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.maplibre.compose.MaplibreComposable
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.camera.DpPadding
import org.maplibre.compose.expression.dsl.const
import org.maplibre.compose.expression.value.LineCap
import org.maplibre.compose.expression.value.LineJoin
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.MapInteractions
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

/**
 * The main screen: the tracks of all checked devices for one day or a range of days, each
 * in its device's colour, with day navigation at the bottom.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    devices: Loadable<List<TrackDevice>>,
    hiddenDevices: Set<String>,
    /** The user's current phone, most likely. */
    newestDevice: TrackDevice?,
    onDeviceVisibleChange: (TrackDevice, Boolean) -> Unit,
    state: DaysState,
    darkMap: Boolean,
    onDarkMapChange: (Boolean) -> Unit,
    onDaysChange: (first: LocalDate, last: LocalDate) -> Unit,
    onRandomDay: () -> Unit,
    onRefresh: () -> Unit,
    onLogOut: () -> Unit,
) {
    var showingDevices by remember { mutableStateOf(false) }
    var pickingDays by remember { mutableStateOf(false) }
    // A large range waiting for the user's OK: (first, last).
    var largeRange by remember { mutableStateOf<Pair<LocalDate, LocalDate>?>(null) }
    // The tapped stop, forgotten when other days are loaded.
    var selectedStop by remember(state.tracks) { mutableStateOf<SelectedStop?>(null) }
    // Whether the replay runs. Other days or devices end it.
    var replaying by remember(state.tracks, hiddenDevices) { mutableStateOf(false) }
    var replayTime by remember(replaying) { mutableStateOf<Long?>(null) }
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
                title = {
                    // During a replay, the time it is at: here it doesn't cover the track.
                    Text(replayTime?.let { formatTime(it, withDate = length > 1) } ?: "PhoneTrack Viewer")
                },
                actions = {
                    val canReplay = state.tracks.any { it.device.key !in hiddenDevices && it.points.size > 1 }
                    IconButton(onClick = { selectedStop = null; replaying = !replaying }, enabled = canReplay) {
                        if (replaying) Icon(StopIcon, "Stop replay") else Icon(Icons.Filled.PlayArrow, "Replay")
                    }
                    // The icon shows what a tap switches to.
                    IconButton(onClick = { onDarkMapChange(!darkMap) }) {
                        if (darkMap) Icon(LightModeIcon, "Light map") else Icon(DarkModeIcon, "Dark map")
                    }
                    IconButton(onClick = { showingDevices = true }) { Icon(SmartphoneIcon, "Devices") }
                },
            )
        },
        bottomBar = {
            BottomAppBar {
                IconButton(onClick = { shift(-length) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Earlier")
                }
                TextButton(onClick = { pickingDays = true }, modifier = Modifier.weight(1f)) {
                    // If the current phone is unchecked, mark month and year of days in an
                    // earlier month: a hint that the map may show only old phones.
                    val label = formatDays(state.first, state.last)
                    val now = today()
                    val earlierMonth = state.last.year != now.year || state.last.month != now.month
                    val mark = newestDevice != null && newestDevice.key in hiddenDevices && earlierMonth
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
            TrackMap(
                state.tracks,
                state.lastKnown,
                state.reloaded,
                hiddenDevices,
                darkMap,
                replaying = replaying,
                onReplayTimeChange = { replayTime = it },
                onReplayFinished = { replaying = false },
                onStopClick = { if (!replaying) selectedStop = it },
                Modifier.fillMaxSize(),
            )
            val loading = state.loading && devices !is Loadable.Failed
            if (loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
            val message = when {
                devices is Loadable.Failed -> devices.message
                state.error != null -> state.error
                loading -> null
                state.tracks.isEmpty() -> if (length == 1) "No points on this day." else "No points on these days."
                state.tracks.all { it.device.key in hiddenDevices } -> "Only unchecked devices have points here."
                else -> null
            }
            if (message != null) {
                Card(Modifier.align(Alignment.TopCenter).padding(16.dp)) {
                    Text(message, Modifier.padding(16.dp))
                }
            }
            selectedStop?.takeIf { it.device.key !in hiddenDevices }?.let {
                StopCard(it, deviceColor(it.device, darkMap), Modifier.align(Alignment.TopCenter).padding(16.dp))
            }
        }
    }

    if (showingDevices) {
        DevicesSheet(
            devices = devices,
            hiddenDevices = hiddenDevices,
            darkMap = darkMap,
            onVisibleChange = onDeviceVisibleChange,
            onRefresh = onRefresh,
            onLogOut = { showingDevices = false; onLogOut() },
            onDismiss = { showingDevices = false },
        )
    }

    if (pickingDays) {
        DaysPickerDialog(
            first = state.first,
            last = state.last,
            onPicked = { first, last ->
                pickingDays = false
                if (isLargeRange(first, last)) largeRange = first to last else onDaysChange(first, last)
            },
            onRandomDay = { pickingDays = false; onRandomDay() },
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

/**
 * One device's track, ready for the map. Each stop becomes a single position at the stop's
 * centre, so the GPS jitter while standing still doesn't scribble over the map.
 */
private class MapTrack(track: DeviceTrack, val color: Color) {
    val device = track.device
    val key = device.key
    val stops = track.stops

    /** The line through moving points and stops. */
    val positions: List<Position>

    /** The single points (shown when zoomed in), without those of stops: they have a marker. */
    private val movingPositions: List<Position>

    init {
        val line = ArrayList<Position>()
        val moving = ArrayList<Position>()
        val points = track.points
        var nextStop = 0
        var i = 0
        while (i < points.size) {
            val stop = stops.getOrNull(nextStop)
            if (stop != null && i == stop.firstIndex) {
                line += Position(longitude = stop.lon, latitude = stop.lat)
                i = stop.lastIndex + 1
                nextStop++
            } else {
                val position = Position(longitude = points[i].lon, latitude = points[i].lat)
                line += position
                moving += position
                i++
            }
        }
        positions = line
        movingPositions = moving
    }

    // GeoJSON for MapLibre. A line needs at least two points.
    val line = if (positions.size >= 2) GeoJsonData.Features(LineString(positions)) else null
    val dots = if (movingPositions.isNotEmpty()) GeoJsonData.Features(MultiPoint(movingPositions)) else null
    val stopMarkers = stopFeatures(stops)
}

@Composable
private fun TrackMap(
    tracks: List<DeviceTrack>,
    lastKnown: LastKnown?,
    /** The same days with new data: see [DaysState.reloaded]. */
    reloaded: Boolean,
    hiddenDevices: Set<String>,
    dark: Boolean,
    replaying: Boolean,
    onReplayTimeChange: (Long) -> Unit,
    onReplayFinished: () -> Unit,
    /** Called with the stop the user tapped, or null for a tap elsewhere on the map. */
    onStopClick: (SelectedStop?) -> Unit,
    modifier: Modifier,
) {
    // Converted only when new points arrive, not when a device is (un)checked.
    val fallbackColor = MaterialTheme.colorScheme.primary
    val mapTracks = remember(tracks, fallbackColor) {
        tracks.map { track -> MapTrack(track, color = parseHexColor(track.device.color) ?: fallbackColor) }
    }
    val visible = mapTracks.filter { it.key !in hiddenDevices }

    val mapState = rememberMapState(
        baseStyle = BaseStyle.Uri(if (dark) MAP_STYLE_DARK else MAP_STYLE_LIGHT),
        initialCameraPosition = CameraPosition(center = Position(10.0, 50.0), zoom = 3.0),
    ) {
        // Our own layers, drawn on top of the base map. The list starts with the newest
        // device; drawing it last puts it on top. key() keeps each device's layers apart.
        for (track in visible.asReversed()) {
            key(track.key) {
                TrackLayers(track, dark, onStopClick = { index -> onStopClick(SelectedStop(track.device, track.stops[index])) })
            }
        }
        if (lastKnown != null && lastKnown.device.key !in hiddenDevices) {
            val color = parseHexColor(lastKnown.device.color) ?: fallbackColor
            LastKnownLayers(lastKnown.point, onMap(color, dark), dark)
        }
    }

    // Move the camera to show all visible tracks whenever new points arrive (not when a
    // device is checked or unchecked). The first time it jumps; after that it flies, so
    // the user sees where the new days are. If the same days were just reloaded, it stays,
    // unless the last known position would be off the screen.
    var firstFit by remember { mutableStateOf(true) }
    LaunchedEffect(mapTracks, lastKnown) {
        if (mapState.isClosed) return@LaunchedEffect // the map couldn't start, see below
        val lastPosition = lastKnown?.takeIf { it.device.key !in hiddenDevices }?.point
            ?.let { Position(longitude = it.lon, latitude = it.lat) }
        val positions = visible.flatMap { it.positions } + listOfNotNull(lastPosition)
        if (positions.isEmpty()) return@LaunchedEffect
        if (reloaded && !firstFit && (lastPosition == null || mapState.shows(lastPosition))) return@LaunchedEffect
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

    // Prepared on a background thread when the replay starts: a long range has many points.
    val replay by produceState<Replay?>(null, replaying, tracks, hiddenDevices) {
        value = null
        if (replaying) {
            value = withContext(Dispatchers.Default) { buildReplay(tracks.filter { it.device.key !in hiddenDevices }) }
            if (value == null) onReplayFinished() // nothing to show
        }
    }

    // The map library closes the map if it can't draw, for example because of a faulty
    // graphics driver. Moving the camera would then crash the app.
    if (mapState.isClosed) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text("The map can't be shown on this device.", Modifier.padding(24.dp))
        }
        return
    }

    // A tap that hits no stop marker closes the stop's card.
    val interactions = remember(onStopClick) {
        MapInteractions {
            onUnhandledClick {
                onStopClick(null)
                ClickResult.Pass
            }
        }
    }
    MaplibreMap(
        modifier = modifier,
        state = mapState,
        renderOptions = mapRenderOptions,
        interactions = interactions,
        overlay = {
            MapControls(mapState, dark)
            // `replaying` ends at once when the devices change, `replay` a moment later: without
            // this check, an old replay could be drawn with the new list of colours.
            replay?.takeIf { replaying }?.let {
                val colors = visible.map { track -> onMap(track.color, dark) }
                ReplayOverlay(it, colors, mapState, onReplayTimeChange, onReplayFinished)
            }
        },
    )
}

/**
 * The line, the stops and, when zoomed in, the single points of one device's track, in its
 * colour adjusted to stand out on the [dark] or light map.
 */
@Composable
@MaplibreComposable
private fun TrackLayers(track: MapTrack, dark: Boolean, onStopClick: (index: Int) -> Unit) {
    val lineColor = onMap(track.color, dark)
    if (track.line != null) {
        LineLayer(id = "line-${track.key}", source = rememberGeoJsonSource(track.line)) {
            color = const(lineColor)
            width = const(4.dp)
            cap = const(LineCap.Round)
            join = const(LineJoin.Round)
        }
    }
    if (track.dots != null) {
        CircleLayer(id = "points-${track.key}", source = rememberGeoJsonSource(track.dots)) {
            minZoom = 14f // single points only when zoomed in
            color = const(lineColor)
            radius = const(3.dp)
            strokeColor = const(Color.White)
            strokeWidth = const(1.dp)
        }
    }
    if (track.stopMarkers != null) {
        StopLayers(track.key, track.stopMarkers, lineColor, dark, onStopClick)
    }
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

/** Whether [position] is inside the visible part of the map. */
private fun MapState.shows(position: Position): Boolean {
    val viewport = viewport ?: return false
    val at = viewport.screenLocationFromPosition(position) ?: return false
    return at.x in 0.dp..viewport.size.width && at.y in 0.dp..viewport.size.height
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
 * In day mode, "Yesterday", "Today" and "Random" pick a day and close the dialog right away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaysPickerDialog(
    first: LocalDate,
    last: LocalDate,
    onPicked: (first: LocalDate, last: LocalDate) -> Unit,
    onRandomDay: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Opens in the mode of what is shown now.
    var rangeMode by rememberSaveable { mutableStateOf(first != last) }
    // Material's date pickers count in milliseconds at midnight UTC.
    val today = today()
    val todayMillis = today.utcMillis()
    val notInFuture = object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
        override fun isSelectableYear(year: Int) = year <= today.year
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
                Row(
                    Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SuggestionChip(
                        onClick = { today.minus(1, DateTimeUnit.DAY).let { onPicked(it, it) } },
                        label = { Text("Yesterday") },
                    )
                    SuggestionChip(onClick = { onPicked(today, today) }, label = { Text("Today") })
                    // A day on which the device went somewhere: see AppViewModel.showRandomDay.
                    SuggestionChip(onClick = onRandomDay, label = { Text("Random") })
                }
                // Without title and headline: the dialog has a fixed maximum height, and the
                // calendar needs the room below the switch and the chips.
                DatePicker(dayState, title = null, headline = null, showModeToggle = false)
            }
        }
    }
}

private fun LocalDate.utcMillis() = atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

private fun Long.toLocalDate() = Instant.fromEpochMilliseconds(this).toLocalDateTime(TimeZone.UTC).date
