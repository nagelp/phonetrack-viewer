package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.nagelp.phonetrackviewer.Stop
import io.github.nagelp.phonetrackviewer.api.TrackDevice
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.maplibre.compose.MaplibreComposable
import org.maplibre.compose.expression.dsl.asString
import org.maplibre.compose.expression.dsl.const
import org.maplibre.compose.expression.dsl.eq
import org.maplibre.compose.expression.dsl.feature
import org.maplibre.compose.expression.dsl.format
import org.maplibre.compose.expression.dsl.span
import org.maplibre.compose.expression.dsl.textOffset
import org.maplibre.compose.expression.value.SymbolAnchor
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.layer.CircleLayer
import org.maplibre.compose.layer.SymbolLayer
import org.maplibre.compose.source.GeoJsonData
import org.maplibre.compose.source.rememberGeoJsonSource
import org.maplibre.spatialk.geojson.Feature
import org.maplibre.spatialk.geojson.FeatureCollection
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position

/** A stop the user tapped on the map. */
class SelectedStop(val device: TrackDevice, val stop: Stop)

/**
 * Longer stops get bigger markers and stay visible when zoomed out; short ones appear
 * only when zoomed in, so a long range doesn't drown in dots.
 */
private enum class StopSize(val radius: Dp, val minZoom: Float) {
    Short(5.dp, 11f), // under 30 minutes
    Medium(7.dp, 8f), // under 2 hours
    Long(9.dp, 0f),
}

private fun sizeOf(stop: Stop) = when {
    // Cut off at the start or end of the shown days: probably home overnight.
    stop.beginsBefore || stop.endsAfter -> StopSize.Long
    stop.seconds >= 2 * 60 * 60 -> StopSize.Long
    stop.seconds >= 30 * 60 -> StopSize.Medium
    else -> StopSize.Short
}

/** The short text next to a stop on the map: "1h 48min", "until 07:45", "from 19:30". */
private fun labelOf(stop: Stop) = when {
    stop.beginsBefore && stop.endsAfter -> "all day"
    stop.beginsBefore -> "until ${formatTime(stop.departure, withDate = false)}"
    stop.endsAfter -> "from ${formatTime(stop.arrival, withDate = false)}"
    else -> shortDuration(stop.seconds)
}

/**
 * A duration for the map, rounded to minutes: "8min", "1h 48min", "2d 3h". Not "8m", which
 * looks like 8 meters on a map. The unit symbols are international: no translation needed.
 */
internal fun shortDuration(seconds: Long): String {
    val minutes = (seconds + 30) / 60
    val days = minutes / (24 * 60)
    val hours = minutes / 60 % 24
    return when {
        days > 0 -> if (hours > 0) "${days}d ${hours}h" else "${days}d"
        hours > 0 -> if (minutes % 60 > 0) "${hours}h ${minutes % 60}min" else "${hours}h"
        else -> "${minutes}min"
    }
}

/**
 * A device's stops for the map: a GeoJSON point each, with properties that the layers
 * read: its index in [stops], its size and its label.
 */
fun stopFeatures(stops: List<Stop>): GeoJsonData.Features? {
    if (stops.isEmpty()) return null
    return GeoJsonData.Features(
        FeatureCollection(
            stops.mapIndexed { index, stop ->
                Feature(
                    geometry = Point(Position(longitude = stop.lon, latitude = stop.lat)),
                    properties = buildJsonObject {
                        put("stop", index)
                        put("size", sizeOf(stop).name)
                        put("label", labelOf(stop))
                    },
                )
            },
        ),
    )
}

/**
 * Markers for one device's stops, and their labels when zoomed in. [onClick] gets the
 * index of a tapped stop.
 */
@Composable
@MaplibreComposable
fun StopLayers(key: String, features: GeoJsonData.Features, color: Color, dark: Boolean, onClick: (Int) -> Unit) {
    val source = rememberGeoJsonSource(features)
    // One layer per size, as each has its own minimum zoom. Long stops are drawn last: on top.
    for (size in StopSize.entries) {
        CircleLayer(id = "stops-${size.name}-$key", source = source) {
            filter = feature["size"].asString() eq const(size.name)
            minZoom = size.minZoom
            this.color = const(color)
            radius = const(size.radius)
            strokeColor = const(Color.White)
            strokeWidth = const(2.dp)
            interactions {
                hitPadding = 8.dp // markers are small: accept taps next to them too
                onClick { event ->
                    event.hits.firstNotNullOfOrNull { it.feature.properties?.get("stop")?.jsonPrimitive?.intOrNull }
                        ?.let(onClick)
                    ClickResult.Consume
                }
            }
        }
    }
    SymbolLayer(id = "stop-labels-$key", source = source) {
        minZoom = 13f
        textField = format(span(feature["label"].asString()))
        textFont = const(listOf("Noto Sans Regular")) // a font both OpenFreeMap styles provide
        textSize = const(12.sp)
        textAnchor = const(SymbolAnchor.Left)
        textOffset = textOffset(1.em, 0.em) // to the right of the marker
        textColor = const(if (dark) Color.White else Color(0xFF202020))
        textHaloColor = const(if (dark) Color(0xFF2A3245) else Color.White)
        textHaloWidth = const(1.5.dp)
    }
}

/** Details of a tapped stop: how long, when, and which device. */
@Composable
fun StopCard(selected: SelectedStop, color: Color, modifier: Modifier = Modifier) {
    val stop = selected.stop
    val open = stop.beginsBefore || stop.endsAfter
    Card(modifier) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.size(16.dp).background(color, CircleShape))
            Column {
                Text(
                    (if (open) "At least " else "") + formatDuration(stop.seconds),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    when {
                        stop.beginsBefore && !stop.endsAfter -> "Until ${formatTime(stop.departure, withDate = true)}"
                        stop.endsAfter && !stop.beginsBefore -> "From ${formatTime(stop.arrival, withDate = true)}"
                        else -> formatTimeRange(stop.arrival, stop.departure)
                    },
                )
                Text(
                    selected.device.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
