package io.github.rupakc.travelplanner.core.ui.map

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import androidx.compose.foundation.isSystemInDarkTheme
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
import io.github.rupakc.travelplanner.core.ui.R
import io.github.rupakc.travelplanner.core.ui.rememberLinkOpener
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay

/**
 * Whether [ItineraryMap] may build a native osmdroid map. False by default so Robolectric screen tests render a placeholder;
 * the app shell provides true.
 */
val LocalInAppMapsEnabled = staticCompositionLocalOf { false }

private const val OSM_COPYRIGHT_URL = "https://www.openstreetmap.org/copyright"
private const val FIT_PADDING_PX = 48
private const val SINGLE_STOP_ZOOM = 14.0
private const val DASH_ON = 20f
private const val DASH_OFF = 14f
private const val LINE_WIDTH_PX = 6f
private const val MARKER_DP = 28f
private const val MARKER_TEXT_RATIO = 0.5f
private const val LINK_RING_RATIO = 0.12f

/**
 * Trip map (web `TripMap.jsx`): OpenStreetMap tiles, a dashed route through the numbered [stops] and an attribution line.
 * Renders nothing when there are no stops. Without [LocalInAppMapsEnabled] it shows a fixed-height placeholder instead of the native map.
 */
@Composable
fun ItineraryMap(stops: List<MapStop>, modifier: Modifier = Modifier, height: Dp = 280.dp) {
    if (stops.isEmpty()) return
    val description = stringResource(R.string.core_ui_map_content_description)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        if (LocalInAppMapsEnabled.current) {
            NativeMap(stops, height, description)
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
        val open = rememberLinkOpener()
        Text(
            stringResource(R.string.core_ui_map_attribution),
            style = TravelTheme.typography.labelSmall.copy(textDecoration = TextDecoration.Underline),
            color = TravelTheme.colors.primary,
            modifier =
                Modifier
                    .heightIn(min = TravelTheme.spacing.minTouchTarget)
                    .tpClickable(tid = "ui.map_attribution", role = Role.Button) { open(OSM_COPYRIGHT_URL) }
                    .testTag("core_ui_map_attribution"),
        )
    }
}

/** What the route overlay is drawn from. Equal keys ⇒ the drawn overlays are already correct, so [NativeMap] skips the rebuild. */
private data class RouteRenderKey(
    val coords: List<Pair<Double, Double>>,
    val links: List<Boolean>,
    val accent: Int,
    val onAccent: Int,
    val ring: Int,
)

/**
 * View-side (non-Compose) memo of what has already been drawn onto the [MapView]. Deliberately NOT snapshot state:
 * `AndroidView.update` must read no Compose state, so that it re-runs only on recomposition (never via the snapshot
 * observer) and each run is a cheap guarded no-op.
 */
private class MapRenderState {
    var renderKey: RouteRenderKey? = null
    var fittedFor: List<Pair<Double, Double>>? = null
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun NativeMap(stops: List<MapStop>, height: Dp, description: String) {
    // Theme values are resolved here: the View callbacks below must not read Compose state.
    val accent = TravelTheme.colors.primary.toArgb()
    val onAccent = TravelTheme.colors.onPrimary.toArgb()
    val ring = TravelTheme.extendedColors.warning.toArgb()
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapView by remember { mutableStateOf<MapView?>(null) }
    val fitKey = remember(stops) { stops.map { it.lat to it.lng } }
    // Numbered marker bitmaps are expensive (one Bitmap + Canvas each): build them once per data/colour change and
    // reuse across every recomposition, instead of reallocating N bitmaps inside `update` on every frame.
    val markerIcons =
        remember(stops, accent, onAccent, ring) {
            stops.mapIndexed { index, stop -> numberedIcon(context, index + 1, accent, onAccent, if (stop.fromLink) ring else null) }
        }
    // The single source of truth for "what should be drawn"; recomputed only when the inputs actually change.
    val renderKey = remember(fitKey, stops, accent, onAccent, ring) { RouteRenderKey(fitKey, stops.map { it.fromLink }, accent, onAccent, ring) }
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
            MapView(ctx).apply {
                setTileSource(TileSourceFactory.MAPNIK)
                setMultiTouchControls(true)
                isTilesScaledToDpi = true
                zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                if (dark) overlayManager.tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS)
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
            if (renderState.renderKey != renderKey) {
                renderState.renderKey = renderKey
                val points = stops.map { GeoPoint(it.lat, it.lng) }
                map.overlays.clear()
                map.overlays.add(
                    Polyline(map).apply {
                        setPoints(points)
                        outlinePaint.color = accent
                        outlinePaint.strokeWidth = LINE_WIDTH_PX
                        outlinePaint.pathEffect = DashPathEffect(floatArrayOf(DASH_ON, DASH_OFF), 0f)
                    },
                )
                stops.forEachIndexed { index, stop ->
                    map.overlays.add(
                        Marker(map).apply {
                            position = points[index]
                            title = map.context.getString(R.string.core_ui_map_marker_a11y, index + 1, stop.activity ?: stop.location.orEmpty())
                            snippet = stop.location
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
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
                            map.zoomToBoundingBox(BoundingBox.fromGeoPoints(points), false, FIT_PADDING_PX)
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

/** A filled circle with the stop number; stops that came from an imported link get a ring (web amber ring). */
private fun numberedIcon(context: Context, number: Int, fill: Int, text: Int, linkRing: Int?): Drawable {
    val density = context.resources.displayMetrics.density
    val size = (MARKER_DP * density).toInt()
    val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = size / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    if (linkRing != null) {
        paint.color = linkRing
        canvas.drawCircle(center, center, center, paint)
    }
    paint.color = fill
    canvas.drawCircle(center, center, center * (1f - if (linkRing != null) LINK_RING_RATIO * 2 else LINK_RING_RATIO), paint)
    paint.color = text
    paint.textSize = size * MARKER_TEXT_RATIO
    paint.textAlign = Paint.Align.CENTER
    val baseline = center - (paint.descent() + paint.ascent()) / 2f
    canvas.drawText(number.toString(), center, baseline, paint)
    return BitmapDrawable(context.resources, bitmap)
}
