package io.github.rupakc.travelplanner.core.ui.map

import android.annotation.SuppressLint
import android.graphics.Paint
import android.view.MotionEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.rupakc.travelplanner.core.designsystem.component.tpClickable
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.itinerary.MapStop
import io.github.rupakc.travelplanner.core.model.config.MapTilesConfig
import io.github.rupakc.travelplanner.core.ui.R
import io.github.rupakc.travelplanner.core.ui.rememberLinkOpener
import org.osmdroid.config.Configuration
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

/**
 * Whether [ItineraryMap] may build a native osmdroid map. False by default so Robolectric screen tests render a placeholder;
 * the app shell provides true.
 */
val LocalInAppMapsEnabled = staticCompositionLocalOf { false }

/**
 * The `map` block of `GET /api/config` (English labels, Google-Maps-like tiles). Null by default and against an older backend:
 * the map then draws today's OpenStreetMap tiles. The app shell provides the latest config answer.
 */
val LocalMapTiles = staticCompositionLocalOf<MapTilesConfig?> { null }

private const val OSM_COPYRIGHT_URL = "https://www.openstreetmap.org/copyright"

/** Border kept around the stops when framing them: taller than a pin, so the top pins' heads are never cut off. */
private const val FIT_PADDING_DP = 48f
private const val SINGLE_STOP_ZOOM = 14.0

/**
 * Trip map (web `TripMap.jsx`), styled like Google Maps: the backend's English-label tiles ([LocalMapTiles], else OpenStreetMap),
 * a blue route with a white casing through red numbered teardrop pins for the [stops], and the provider's attribution (a licence
 * requirement) under the map, linked to its copyright page. Renders nothing when there are no stops. Without
 * [LocalInAppMapsEnabled] it shows a fixed-height placeholder instead of the native map.
 */
@Composable
fun ItineraryMap(stops: List<MapStop>, modifier: Modifier = Modifier, height: Dp = 280.dp) {
    if (stops.isEmpty()) return
    val description = stringResource(R.string.core_ui_map_content_description)
    val tilesConfig = LocalMapTiles.current
    // Validated once per config answer; null (absent or unusable block) means OpenStreetMap.
    val tiles = remember(tilesConfig) { MapTileTemplate.from(tilesConfig) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        if (LocalInAppMapsEnabled.current) {
            NativeMap(stops, tiles, height, description)
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(height)
                    .clip(TravelTheme.shapes.medium)
                    .semantics { contentDescription = description }
                    .testTag("results_studio_map_placeholder"),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.core_ui_map_unavailable), style = TravelTheme.typography.bodySmall)
            }
        }
        MapAttributionLine(tiles, Modifier.align(Alignment.End))
    }
}

/**
 * The tile provider's attribution (OpenStreetMap's by default), compact and right-aligned like Google's, linked to the provider's
 * copyright page when it gave an https link. Always shown: every tile licence we use requires it.
 */
@Composable
private fun MapAttributionLine(tiles: MapTileTemplate?, modifier: Modifier = Modifier) {
    val text = tiles?.attributionText ?: stringResource(R.string.core_ui_map_attribution)
    val url = if (tiles == null) OSM_COPYRIGHT_URL else tiles.attributionUrl
    val open = rememberLinkOpener()
    val base =
        modifier
            .heightIn(min = TravelTheme.spacing.minTouchTarget)
            .testTag("core_ui_map_attribution")
    Box(
        if (url == null) base else base.tpClickable(tid = "ui.map_attribution", role = Role.Button) { open(url) },
        contentAlignment = Alignment.CenterEnd,
    ) {
        Text(
            text,
            style = TravelTheme.typography.labelSmall.copy(textDecoration = if (url == null) TextDecoration.None else TextDecoration.Underline),
            color = TravelTheme.colors.onSurfaceVariant,
        )
    }
}

/** What the route overlay is drawn from. Equal keys ⇒ the drawn overlays are already correct, so [NativeMap] skips the rebuild. */
private data class RouteRenderKey(
    val coords: List<Pair<Double, Double>>,
    val links: List<Boolean>,
    val ring: Int,
    val density: Float,
)

/**
 * View-side (non-Compose) memo of what has already been drawn onto the [MapView]. Deliberately NOT snapshot state:
 * `AndroidView.update` must read no Compose state, so that it re-runs only on recomposition (never via the snapshot
 * observer) and each run is a cheap guarded no-op.
 */
private class MapRenderState {
    var renderKey: RouteRenderKey? = null
    var fittedFor: List<Pair<Double, Double>>? = null
    var tilesApplied: Boolean = false
    var tiles: MapTileTemplate? = null
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun NativeMap(stops: List<MapStop>, tiles: MapTileTemplate?, height: Dp, description: String) {
    // Theme values are resolved here: the View callbacks below must not read Compose state. Pins and route keep their
    // Google-Maps colours in both themes ([MapStyle]); only the link-import ring comes from the app palette.
    val ring = TravelTheme.extendedColors.warning.toArgb()
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapView by remember { mutableStateOf<MapView?>(null) }
    val fitKey = remember(stops) { stops.map { it.lat to it.lng } }
    // Numbered pin bitmaps are expensive (one Bitmap + Canvas each): build them once per data/colour change and
    // reuse across every recomposition, instead of reallocating N bitmaps inside `update` on every frame.
    val markerIcons =
        remember(stops, ring, density) {
            stops.mapIndexed { index, stop -> teardropPin(context, index + 1, if (stop.fromLink) ring else null) }
        }
    // The single source of truth for "what should be drawn"; recomputed only when the inputs actually change.
    val renderKey = remember(fitKey, stops, ring, density) { RouteRenderKey(fitKey, stops.map { it.fromLink }, ring, density) }
    val renderState = remember { MapRenderState() }
    DisposableEffect(lifecycleOwner, mapView) {
        val view = mapView
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> view?.onResume()
                    Lifecycle.Event.ON_PAUSE -> view?.onPause()
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    AndroidView(
        factory = { ctx ->
            // OSM blocks the default user agent: without this the tiles stay blank.
            Configuration.getInstance().apply {
                userAgentValue = ctx.packageName
                osmdroidTileCache = java.io.File(ctx.cacheDir, "osmdroid")
            }
            // The tile source is applied in `update` (below), so a config refresh can swap providers on a live map.
            MapView(ctx).apply {
                setMultiTouchControls(true)
                isTilesScaledToDpi = true
                zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                // The map pans on drag; keep the parent list from stealing the gesture.
                setOnTouchListener { v, event ->
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) v.parent?.requestDisallowInterceptTouchEvent(true)
                    false
                }
                mapView = this
            }
        },
        // Runs on every recomposition of the host (My Plan selections, tab/animation state, …). It MUST be idempotent
        // and cheap: rebuild the overlays only when [renderKey] changed, so an unchanged map does O(1) work and
        // allocates nothing — the GC thrash from rebuilding N markers/bitmaps per frame was the Studio ANR/hang.
        update = { map ->
            // Tiles: the backend's provider (English labels, Google-like look) or OpenStreetMap. Swapped only when the
            // validated config changed, so an unchanged map does no work here either. Never colour-inverted: the map content
            // stays a light Google-style map in dark theme; only the chrome around it follows the theme.
            if (!renderState.tilesApplied || renderState.tiles != tiles) {
                renderState.tilesApplied = true
                renderState.tiles = tiles
                // The source's max zoom (the provider's) also caps pinch-zoom: osmdroid reads it from the tile provider.
                map.setTileSource(ConfigTileSource.of(tiles))
            }
            if (renderState.renderKey != renderKey) {
                renderState.renderKey = renderKey
                val points = stops.map { GeoPoint(it.lat, it.lng) }
                map.overlays.clear()
                // Google-style route: a white casing under a blue line, round caps and joins.
                map.overlays.add(routeLine(map, points, MapStyle.ROUTE_CASING, MapStyle.ROUTE_CASING_WIDTH_DP * density))
                map.overlays.add(routeLine(map, points, MapStyle.ROUTE, MapStyle.ROUTE_WIDTH_DP * density))
                stops.forEachIndexed { index, stop ->
                    map.overlays.add(
                        Marker(map).apply {
                            position = points[index]
                            title = map.context.getString(R.string.core_ui_map_marker_a11y, index + 1, stop.activity ?: stop.location.orEmpty())
                            snippet = stop.location
                            // The teardrop's tip sits on the stop.
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            icon = markerIcons[index]
                        },
                    )
                }
                if (renderState.fittedFor != fitKey) {
                    renderState.fittedFor = fitKey
                    // Default viewport: frame every stop (all destinations/stopovers). A box needs ≥ 2 distinct
                    // points; one (or coincident) stops centre at a sensible zoom. Never animated, so reduced motion holds.
                    val fit = {
                        if (points.distinct().size >= 2) {
                            map.zoomToBoundingBox(BoundingBox.fromGeoPoints(points), false, (FIT_PADDING_DP * density).toInt())
                        } else {
                            map.controller.setZoom(SINGLE_STOP_ZOOM)
                            map.controller.setCenter(points.first())
                        }
                    }
                    // zoomToBoundingBox needs a laid-out map (non-zero size); before first layout it silently no-ops and
                    // the map would open on the whole world. Fit once the map has bounds, never again (manual pan/zoom is kept).
                    if (map.width > 0 && map.height > 0) map.post { fit() } else map.addOnFirstLayoutListener { _, _, _, _, _ -> fit() }
                }
                map.invalidate()
            }
        },
        onRelease = { it.onDetach() },
        modifier =
            Modifier
                .fillMaxWidth()
                .height(height)
                .clip(TravelTheme.shapes.medium)
                .semantics { contentDescription = description }
                .testTag("results_studio_map_native"),
    )
}

/** One stroke of the route (casing or line) through [points]. */
private fun routeLine(map: MapView, points: List<GeoPoint>, color: Int, widthPx: Float): Polyline =
    Polyline(map).apply {
        setPoints(points)
        outlinePaint.color = color
        outlinePaint.strokeWidth = widthPx
        outlinePaint.strokeCap = Paint.Cap.ROUND
        outlinePaint.strokeJoin = Paint.Join.ROUND
        outlinePaint.isAntiAlias = true
    }
