package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.nagelp.phonetrackviewer.api.TrackPoint
import io.github.nagelp.phonetrackviewer.today
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.maplibre.compose.MaplibreComposable
import org.maplibre.compose.expression.dsl.const
import org.maplibre.compose.expression.dsl.format
import org.maplibre.compose.expression.dsl.span
import org.maplibre.compose.expression.dsl.textOffset
import org.maplibre.compose.expression.value.SymbolAnchor
import org.maplibre.compose.layer.CircleLayer
import org.maplibre.compose.layer.SymbolLayer
import org.maplibre.compose.source.GeoJsonData
import org.maplibre.compose.source.rememberGeoJsonSource
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position
import kotlin.time.Instant

/**
 * Highlights the last known position: a dot in a wide halo, at every zoom level, and the
 * time it is from. The time matters: the phone may have sent nothing for hours.
 */
@Composable
@MaplibreComposable
fun LastKnownLayers(point: TrackPoint, color: Color, dark: Boolean) {
    val source = rememberGeoJsonSource(
        GeoJsonData.Features(Point(Position(longitude = point.lon, latitude = point.lat))),
    )
    CircleLayer(id = "last-known-halo", source = source) {
        this.color = const(color)
        opacity = const(0.25f)
        radius = const(22.dp)
        strokeColor = const(color)
        strokeWidth = const(2.dp)
    }
    // Same look as the marker of a long stop: if the phone is at a stop, they are one.
    CircleLayer(id = "last-known-dot", source = source) {
        this.color = const(color)
        radius = const(9.dp)
        strokeColor = const(Color.White)
        strokeWidth = const(2.dp)
    }
    val sentToday = Instant.fromEpochSeconds(point.time)
        .toLocalDateTime(TimeZone.currentSystemDefault()).date == today()
    SymbolLayer(id = "last-known-label", source = source) {
        textField = format(span("last seen ${formatTime(point.time, withDate = !sentToday)}"))
        textFont = const(listOf("Noto Sans Regular")) // a font both OpenFreeMap styles provide
        textSize = const(12.sp)
        textAnchor = const(SymbolAnchor.Top)
        textOffset = textOffset(0.em, 2.2.em) // below the halo; stop labels are on the right
        textAllowOverlap = const(true) // never dropped in favour of place names
        textColor = const(if (dark) Color.White else Color(0xFF202020))
        textHaloColor = const(if (dark) Color(0xFF2A3245) else Color.White)
        textHaloWidth = const(1.5.dp)
    }
}
