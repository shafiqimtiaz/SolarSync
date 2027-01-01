package com.solarsync.app.ui.components

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.solarsync.app.domain.TrackPoint
import com.solarsync.app.domain.routeRuns
import com.solarsync.app.domain.routeShape
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.SpotlightPalette
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.toColor
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.max
import kotlin.math.min

/** Off by default because MapLibre's native code can't load in previews and screenshot tests. */
val LocalStreetMaps = staticCompositionLocalOf { false }

/** A track to draw, at least two points long, with the heart rate at each point when it should colour the line. */
data class MapRoute(val points: List<TrackPoint>, val bpm: List<Int?> = emptyList())

private data class MapLine(val points: List<TrackPoint>, val color: Color)

private val LineWidth = 5.dp
private val DotRadius = 7.dp
private val RingWidth = 4.dp
private val FitInset = 40.dp

/**
 * Routes on a street map, north up. Until the map has drawn, and when there is no connection, it is a plain drawing
 * of the routes. A single route also gets its start, in green, and its end, a ring. [movable] lets it pan and zoom;
 * [foot] is room kept clear of the routes at the bottom.
 */
@Composable
fun RouteMap(routes: List<MapRoute>, modifier: Modifier = Modifier, movable: Boolean = false, foot: Dp = 0.dp) {
    val spot = LocalSpotlight.current
    val lines = remember(routes, spot) {
        routes.flatMap { route ->
            if (route.bpm.isEmpty()) listOf(MapLine(route.points, spot.accentInk))
            else routeRuns(route.bpm).map { run ->
                MapLine(
                    route.points.subList(run.first, run.last + 1),
                    run.heat?.let { lerp(spot.light, spot.heart, it) } ?: spot.accentInk
                )
            }
        }
    }
    val single = routes.size == 1
    Box(modifier.background(spot.card)) {
        PlainRoutes(lines, single, foot, Modifier.matchParentSize())
        if (LocalStreetMaps.current) StreetMap(lines, single, movable, foot, Modifier.matchParentSize())
    }
}

@Composable
private fun PlainRoutes(lines: List<MapLine>, ends: Boolean, foot: Dp, modifier: Modifier) {
    val spot = LocalSpotlight.current
    val shape = remember(lines) { routeShape(lines.flatMap { it.points }) }
    Box(
        modifier.drawWithCache {
            val inset = FitInset.toPx()
            val left = shape.minOf { it.first }
            val top = shape.minOf { it.second }
            val wide = shape.maxOf { it.first } - left
            val tall = shape.maxOf { it.second } - top
            val height = size.height - foot.toPx()
            val scale = min((size.width - 2 * inset) / max(wide, 1f), (height - 2 * inset) / max(tall, 1f))
            val at = shape.map { (x, y) ->
                Offset(size.width / 2 + (x - left - wide / 2) * scale, height / 2 + (y - top - tall / 2) * scale)
            }
            var next = 0
            val paths = lines.map { line ->
                val path = Path()
                line.points.indices.forEach { i ->
                    val p = at[next++]
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                line.color to path
            }
            val stroke = Stroke(LineWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val ring = Stroke(RingWidth.toPx())
            val dot = DotRadius.toPx()
            val cell = 36.dp.toPx()
            val hair = 1.dp.toPx()
            onDrawBehind {
                // A faint grid, centred, to give the lines a ground.
                var x = size.width / 2 % cell
                while (x < size.width) {
                    drawLine(spot.tile, Offset(x, 0f), Offset(x, size.height), hair)
                    x += cell
                }
                var y = size.height / 2 % cell
                while (y < size.height) {
                    drawLine(spot.tile, Offset(0f, y), Offset(size.width, y), hair)
                    y += cell
                }
                paths.forEach { (color, path) -> drawPath(path, color, style = stroke) }
                if (ends) {
                    drawCircle(spot.card, dot, at.last())
                    drawCircle(spot.text, dot, at.last(), style = ring)
                    drawCircle(spot.live, dot, at.first())
                }
            }
        }
    )
}

/** MapLibre with OpenFreeMap's streets; invisible until it has drawn once, so a map that can't load never covers the plain one. */
@Composable
private fun StreetMap(lines: List<MapLine>, ends: Boolean, movable: Boolean, foot: Dp, modifier: Modifier) {
    val spot = LocalSpotlight.current
    val inset = with(LocalDensity.current) { FitInset.roundToPx() }
    val bottom = with(LocalDensity.current) { (FitInset + foot).roundToPx() }
    var drawn by remember { mutableStateOf(false) }
    var fitted by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf<Pair<MapLibreMap, Style>?>(null) }
    val view = rememberMapView()
    val links = LocalUriHandler.current
    LaunchedEffect(view) {
        view.addOnDidFinishRenderingMapListener { fully -> if (fully && ready != null) drawn = true }
    }
    LaunchedEffect(view, spot) {
        view.getMapAsync { map ->
            map.uiSettings.setAllGesturesEnabled(movable)
            // North stays up, so the map can't be turned into something hard to read.
            map.uiSettings.isRotateGesturesEnabled = false
            map.uiSettings.isTiltGesturesEnabled = false
            map.setMaxZoomPreference(MAX_ZOOM)
            map.setStyle(Style.Builder().fromUri(if (spot.dark) DARK_STYLE else LIGHT_STYLE)) { style ->
                if (spot.dark) style.brighten(spot)
                style.addRoutes(spot)
                ready = map to style
            }
        }
    }
    LaunchedEffect(ready, lines) {
        val (map, style) = ready ?: return@LaunchedEffect
        val points = lines.flatMap { it.points }
        style.getSourceAs<GeoJsonSource>(LINES)?.setGeoJson(lines.toFeatures())
        if (ends) {
            style.getSourceAs<GeoJsonSource>(START)?.setGeoJson(points.first().toPoint())
            style.getSourceAs<GeoJsonSource>(END)?.setGeoJson(points.last().toPoint())
        }
        // A map the user can move stays where they put it while a live route grows.
        if (movable && fitted) return@LaunchedEffect
        val bounds = LatLngBounds.Builder().includes(points.map { LatLng(it.lat, it.lon) }).build()
        map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, inset, inset, inset, bottom))
        fitted = true
    }
    val alpha by animateFloatAsState(if (drawn) 1f else 0f, label = "map")
    Box(modifier.alpha(alpha).clearAndSetSemantics {}) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        Text(
            "© OpenMapTiles © OpenStreetMap",
            style = SpotType.foot,
            color = spot.muted,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .then(if (movable) Modifier.clickable { links.openUri(CREDITS) } else Modifier)
                .background(spot.card.copy(alpha = 0.8f))
                .padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

/** A map view that follows the screen's lifecycle and is destroyed with the composable. */
@Composable
private fun rememberMapView(): MapView {
    val context = LocalContext.current
    val view = remember(context) { newMapView(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(view, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }
    return view
}

private fun newMapView(context: Context): MapView {
    MapLibre.getInstance(context)
    // A texture, unlike the default surface, clips to rounded corners, fades and scrolls with the page.
    val options = MapLibreMapOptions.createFromAttributes(context)
        .textureMode(true).logoEnabled(false).attributionEnabled(false).compassEnabled(false)
    return MapView(context, options).apply { onCreate(null) }
}

/** OpenFreeMap's dark style draws its streets almost black on black and their names in dark grey. */
private fun Style.brighten(spot: SpotlightPalette) = layers.forEach { layer ->
    if (layer is LineLayer && layer.id.startsWith("highway")) layer.setProperties(lineColor(DARK_STREET))
    if (layer is SymbolLayer) layer.setProperties(textColor(spot.muted.toArgb()), textHaloColor(spot.ground.toArgb()))
}

private fun Style.addRoutes(spot: SpotlightPalette) {
    listOf(LINES, START, END).forEach { addSource(GeoJsonSource(it)) }
    val round = arrayOf(lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND))
    // A casing in the map's own ground colour lifts the line off the streets.
    addLayer(LineLayer("casing", LINES).withProperties(*round, lineColor(spot.ground.toArgb()), lineWidth(LineWidth.value + 4)))
    addLayer(LineLayer("line", LINES).withProperties(*round, lineColor(toColor(get(COLOR))), lineWidth(LineWidth.value)))
    addLayer(
        CircleLayer("end", END).withProperties(
            circleColor(spot.card.toArgb()), circleRadius(DotRadius.value - RingWidth.value / 2),
            circleStrokeColor(spot.text.toArgb()), circleStrokeWidth(RingWidth.value)
        )
    )
    addLayer(CircleLayer("start", START).withProperties(circleColor(spot.live.toArgb()), circleRadius(DotRadius.value)))
}

private fun List<MapLine>.toFeatures() = FeatureCollection.fromFeatures(
    map { line ->
        Feature.fromGeometry(LineString.fromLngLats(line.points.map { it.toPoint() }))
            .apply { addStringProperty(COLOR, "#%06X".format(line.color.toArgb() and 0xFFFFFF)) }
    }
)

private fun TrackPoint.toPoint() = Point.fromLngLat(lon, lat)

private const val DARK_STYLE = "https://tiles.openfreemap.org/styles/dark"
private const val LIGHT_STYLE = "https://tiles.openfreemap.org/styles/positron"
private const val DARK_STREET = "#383838"
private const val CREDITS = "https://www.openstreetmap.org/copyright"
private const val LINES = "route-lines"
private const val START = "route-start"
private const val END = "route-end"
private const val COLOR = "color"
private const val MAX_ZOOM = 17.0
