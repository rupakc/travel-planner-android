package io.github.rupakc.travelplanner.core.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

/**
 * Google-Maps-like map content (web `TripMap.jsx`, contract C9): red teardrop pins with white numbers and a blue route line with
 * a white casing. These are map-content colours that mimic Google Maps in both themes (only the chrome around the map follows
 * the app theme), so they live here rather than in the app palette.
 */
internal object MapStyle {
    /** Google Maps pin red. */
    const val PIN_FILL = 0xFFEA4335.toInt()

    /** The pin's darker outline. */
    const val PIN_STROKE = 0xFFB31412.toInt()

    /** Number on the pin. */
    const val PIN_TEXT = 0xFFFFFFFF.toInt()

    /** Google Maps route blue. */
    const val ROUTE = 0xFF1A73E8.toInt()

    /** White casing under the route line. */
    const val ROUTE_CASING = 0xFFFFFFFF.toInt()

    /** Soft drop shadow under each pin. */
    const val PIN_SHADOW = 0x55000000

    const val ROUTE_WIDTH_DP = 4.5f
    const val ROUTE_CASING_WIDTH_DP = 7.5f
}

private const val PIN_WIDTH_DP = 30f
private const val PIN_HEIGHT_DP = 42f
private const val PIN_STROKE_DP = 1.25f
private const val LINK_RING_DP = 2.5f
private const val SHADOW_RADIUS_DP = 2f
private const val SHADOW_DY_DP = 1f
private const val TEXT_RATIO = 0.55f
private const val TEXT_MAX_WIDTH_RATIO = 0.78f
private const val HALF_TURN_DEG = 180f
private const val MIN_TAIL_RATIO = 1.01f

/**
 * A teardrop pin (round head, pointed tip at the bottom centre: anchor it at (0.5, 1.0)) with [number] centred in the head.
 * Stops that came from an imported link get a [linkRing] outline (web amber ring) instead of the darker red one. Software
 * bitmap, built once per stop list by the caller and reused across recompositions.
 */
internal fun teardropPin(context: Context, number: Int, linkRing: Int?): Drawable {
    val density = context.resources.displayMetrics.density
    val pad = (SHADOW_RADIUS_DP + SHADOW_DY_DP) * density
    val width = PIN_WIDTH_DP * density
    val height = PIN_HEIGHT_DP * density
    val bitmap = Bitmap.createBitmap((width + 2 * pad).toInt(), (height + pad).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val strokeWidth = (if (linkRing != null) LINK_RING_DP else PIN_STROKE_DP) * density
    val radius = width / 2f - strokeWidth
    val cx = pad + width / 2f
    val cy = strokeWidth + radius
    val tipY = height - strokeWidth / 2f
    val path = teardropPath(cx, cy, radius, tipY)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.style = Paint.Style.FILL
    paint.color = MapStyle.PIN_FILL
    paint.setShadowLayer(SHADOW_RADIUS_DP * density, 0f, SHADOW_DY_DP * density, MapStyle.PIN_SHADOW)
    canvas.drawPath(path, paint)
    paint.clearShadowLayer()
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = strokeWidth
    paint.strokeJoin = Paint.Join.ROUND
    paint.color = linkRing ?: MapStyle.PIN_STROKE
    canvas.drawPath(path, paint)
    paint.style = Paint.Style.FILL
    paint.color = MapStyle.PIN_TEXT
    paint.typeface = Typeface.DEFAULT_BOLD
    paint.textAlign = Paint.Align.CENTER
    val label = number.toString()
    paint.textSize = radius * 2f * TEXT_RATIO
    // Two- and three-digit stops shrink to stay inside the head.
    val maxText = radius * 2f * TEXT_MAX_WIDTH_RATIO
    val measured = paint.measureText(label)
    if (measured > maxText) paint.textSize *= maxText / measured
    val baseline = cy - (paint.descent() + paint.ascent()) / 2f
    canvas.drawText(label, cx, baseline, paint)
    return BitmapDrawable(context.resources, bitmap)
}

/** Circle of [radius] at ([cx], [cy]) joined by its two tangents to the tip at ([cx], [tipY]). */
private fun teardropPath(cx: Float, cy: Float, radius: Float, tipY: Float): Path {
    val distance = (tipY - cy).coerceAtLeast(radius * MIN_TAIL_RATIO)
    // Angle below the horizontal of the tangent points, seen from the circle's centre.
    val phi = asin(radius / distance)
    val phiDeg = Math.toDegrees(phi.toDouble()).toFloat()
    val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
    return Path().apply {
        moveTo(cx, tipY)
        lineTo(cx + radius * cos(phi), cy + radius * sin(phi))
        // From the right tangent point, counter-clockwise over the top, to the left one.
        arcTo(oval, phiDeg, -(HALF_TURN_DEG + 2 * phiDeg))
        close()
    }
}
