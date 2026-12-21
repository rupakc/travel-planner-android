package io.github.rupakc.travelplanner.core.ui.items

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import io.github.rupakc.travelplanner.core.designsystem.component.rememberReduceMotion
import io.github.rupakc.travelplanner.core.designsystem.component.shimmer
import io.github.rupakc.travelplanner.core.designsystem.component.tpClickable
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.ItemImage
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.core.ui.R
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** Test tags (stable; tests and the results feature may look for them). */
object ItemHeroTags {
    const val PHOTO = "item_hero_photo"
    const val ILLUSTRATION = "item_hero_illustration"
    const val CREDIT = "item_hero_credit"
}

private const val CARD_RATIO = 16f / 9f
private const val LARGE_RATIO = 21f / 9f

/**
 * Hero / preview image for a hotel, activity, place-to-see or event card (card: 16:9) or its detail
 * sheet ([large]: 21:9) — batch-3 contract C5, web `components/items/ItemHero.jsx`.
 *
 * With a REAL image (an http(s) [ItemImage.url]) it is loaded with Coil behind a shimmer, cropped,
 * described by its alt text (else [title]), and credited ("Photo: author · licence") when the source
 * gives an attribution or licence (Wikimedia requires it). Without a usable image — none, an unsafe
 * scheme, or one that fails to load — a GENERATED, clearly labelled illustration is drawn instead
 * ([illustrationSpec]: deterministic gradient, soft shapes, category icon, initials, an
 * "Illustration" tag; accessibility label "Illustration — no photo available"). It never poses as a
 * photo of the place and needs no network.
 *
 * [destination] is the trip destination (it sets the illustration's palette family, as on the web).
 * [onOpenSource], when given, makes the credit a link to the image's source page ([ItemImage.pageUrl],
 * http(s) only) — meant for the detail sheet ([large]); cards leave it null so the whole card stays one target.
 */
@Composable
fun ItemHero(
    image: ItemImage?,
    category: ItemHeroCategory,
    title: String,
    destination: String?,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    onOpenSource: ((String) -> Unit)? = null,
) {
    val url = remember(image?.url) { heroPhotoUrl(image) }
    var failedUrl by remember { mutableStateOf<String?>(null) }
    val shape: Shape = if (large) TravelShape.ItemCard else TravelShape.Input
    val frame = modifier.fillMaxWidth().aspectRatio(if (large) LARGE_RATIO else CARD_RATIO).clip(shape)
    if (url == null || url == failedUrl) {
        HeroIllustration(category = category, title = title, destination = destination, large = large, modifier = frame)
    } else {
        HeroPhoto(
            url = url,
            image = image,
            title = title,
            large = large,
            onFailed = { failedUrl = url },
            onOpenSource = onOpenSource,
            modifier = frame,
        )
    }
}

@Composable
private fun HeroPhoto(
    url: String,
    image: ItemImage?,
    title: String,
    large: Boolean,
    onFailed: () -> Unit,
    onOpenSource: ((String) -> Unit)?,
    modifier: Modifier,
) {
    var loaded by remember(url) { mutableStateOf(false) }
    val context = LocalContext.current
    val reduceMotion = rememberReduceMotion()
    val request = remember(url, reduceMotion) { ImageRequest.Builder(context).data(url).crossfade(!reduceMotion).build() }
    // On a card the title sits right beside the photo, so echoing it as the photo's description
    // makes TalkBack read the name twice: describe the photo only with real alt text there, and
    // treat it as decorative (null) otherwise. The detail hero (large) keeps a spoken description.
    val description =
        image?.alt?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (large) {
                title.trim().takeIf { it.isNotEmpty() } ?: stringResource(R.string.core_ui_item_hero_photo_alt)
            } else {
                null
            }
    Box(modifier.background(TravelTheme.extendedColors.skeletonBase).testTag(ItemHeroTags.PHOTO)) {
        if (!loaded) Box(Modifier.matchParentSize().shimmer())
        AsyncImage(
            model = request,
            contentDescription = description,
            contentScale = ContentScale.Crop,
            onSuccess = { loaded = true },
            onError = { onFailed() },
            modifier = Modifier.matchParentSize(),
        )
        heroCredit(image)?.let { credit ->
            val source = heroSafeUrl(image?.pageUrl)?.takeIf { onOpenSource != null }
            CreditCaption(credit, large, source, onOpenSource, Modifier.align(Alignment.BottomStart))
        }
    }
}

@Composable
private fun CreditCaption(credit: String, large: Boolean, source: String?, onOpenSource: ((String) -> Unit)?, modifier: Modifier) {
    val label = stringResource(R.string.core_ui_item_hero_credit, credit)
    val link =
        if (source != null && onOpenSource != null) {
            Modifier
                .minimumInteractiveComponentSize()
                .tpClickable(tid = "item_hero.credit", role = Role.Button) { onOpenSource(source) }
        } else {
            Modifier
        }
    Row(
        modifier
            .then(link)
            .padding(TravelTheme.spacing.xs + TravelTheme.spacing.xxs)
            .clip(TravelShape.Input)
            .background(TravelTheme.colors.inverseSurface.copy(alpha = 0.72f))
            .padding(horizontal = TravelTheme.spacing.xs + TravelTheme.spacing.xxs, vertical = TravelTheme.spacing.xxs)
            .testTag(ItemHeroTags.CREDIT),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
    ) {
        Icon(Icons.Filled.Info, contentDescription = null, tint = TravelTheme.colors.inverseOnSurface, modifier = Modifier.size(12.dp))
        Text(
            label,
            style = TravelTheme.typography.labelSmall,
            color = TravelTheme.colors.inverseOnSurface,
            maxLines = if (large) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun ItemHeroCategory.icon(): ImageVector =
    when (this) {
        ItemHeroCategory.Hotel -> Icons.Filled.Home
        ItemHeroCategory.Activity -> Icons.Filled.Star
        ItemHeroCategory.Place -> Icons.Filled.Place
        ItemHeroCategory.Event -> Icons.Filled.DateRange
    }

private const val PERCENT = 100f

private fun Hsl.color(alpha: Float = 1f): Color = Color.hsl(hue.toFloat(), saturation / PERCENT, lightness / PERCENT, alpha)

@Composable
private fun HeroIllustration(category: ItemHeroCategory, title: String, destination: String?, large: Boolean, modifier: Modifier) {
    val spec = remember(category, title, destination) { illustrationSpec(category, destination, title) }
    // A near-white tinted with the item's own hue: readable on the dark gradient in light and dark themes.
    val ink = remember(spec) { Hsl(spec.from.hue, 30, 97).color() }
    val a11y = stringResource(R.string.core_ui_item_hero_illustration_a11y)
    Box(
        modifier
            .background(spec.to.color())
            .clearAndSetSemantics {
                contentDescription = a11y
                role = Role.Image
                testTag = ItemHeroTags.ILLUSTRATION
            },
    ) {
        Canvas(Modifier.matchParentSize()) { drawIllustration(spec, ink) }
        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs + TravelTheme.spacing.xxs),
        ) {
            val badge = if (large) 64.dp else 48.dp
            Box(
                Modifier
                    .size(badge)
                    .clip(CircleShape)
                    .background(ink.copy(alpha = 0.2f))
                    .border(1.dp, ink.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(category.icon(), contentDescription = null, tint = ink, modifier = Modifier.size(if (large) 30.dp else 22.dp))
            }
            if (spec.initials.isNotEmpty()) {
                Text(
                    spec.initials,
                    style = if (large) TravelTheme.typography.titleMedium else TravelTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 3.sp,
                    color = ink,
                )
            }
        }
        IllustrationTag(ink, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun IllustrationTag(ink: Color, modifier: Modifier) {
    Row(
        modifier
            .padding(TravelTheme.spacing.xs + TravelTheme.spacing.xxs)
            .clip(TravelShape.Pill)
            .background(TravelTheme.colors.scrim.copy(alpha = 0.4f))
            .padding(horizontal = TravelTheme.spacing.xs + TravelTheme.spacing.xxs, vertical = TravelTheme.spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xxs),
    ) {
        Icon(Icons.Filled.Create, contentDescription = null, tint = ink, modifier = Modifier.size(10.dp))
        Text(stringResource(R.string.core_ui_item_hero_illustration), style = TravelTheme.typography.labelSmall, color = ink)
    }
}

/** Draws the gradient, glow, soft circles, pattern and bottom wave, covering the frame like SVG `slice`. */
@Suppress("MagicNumber") // Geometry and opacities mirror the web SVG (ItemHero.jsx / utils/illustration.js) one-to-one.
private fun DrawScope.drawIllustration(spec: IllustrationSpec, ink: Color) {
    val w = size.width
    val h = size.height
    val scale = max(w / spec.width, h / spec.height)
    val ox = (w - spec.width * scale) / 2f
    val oy = (h - spec.height * scale) / 2f

    fun at(x: Double, y: Double) = Offset(ox + x.toFloat() * scale, oy + y.toFloat() * scale)

    // Web angle 135 = top-left → bottom-right; the direction is (angle − 90)° in y-down screen space.
    val rad = Math.toRadians(spec.angle - 90.0)
    val half = hypot(w, h) / 2f
    val dx = (cos(rad) * half).toFloat()
    val dy = (sin(rad) * half).toFloat()
    val mid = Offset(w / 2f, h / 2f)
    drawRect(Brush.linearGradient(listOf(spec.from.color(), spec.to.color()), start = mid - Offset(dx, dy), end = mid + Offset(dx, dy)))
    drawRect(
        Brush.radialGradient(
            listOf(spec.glow.color(0.45f), spec.glow.color(0f)),
            center = Offset(w * 0.78f, h * 0.18f),
            radius = max(w, h) * 0.6f,
        ),
    )
    spec.shapes.forEach { s -> drawCircle(ink.copy(alpha = s.opacity.toFloat()), radius = s.r.toFloat() * scale, center = at(s.cx, s.cy)) }
    drawPattern(spec.pattern, ink.copy(alpha = 0.12f), scale, ox, oy, spec)
    val wave =
        Path().apply {
            val start = at(0.0, spec.waveY0)
            moveTo(start.x, start.y)
            val c1 = at(spec.width * 0.3, spec.waveC1)
            val c2 = at(spec.width * 0.65, spec.waveC2)
            val end = at(spec.width.toDouble(), spec.waveY0)
            cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
            val br = at(spec.width.toDouble(), spec.height.toDouble())
            val bl = at(0.0, spec.height.toDouble())
            lineTo(br.x, br.y)
            lineTo(bl.x, bl.y)
            close()
        }
    drawPath(wave, Hsl(spec.to.hue, 40, 6).color(0.14f))
}

@Suppress("MagicNumber") // Pattern tiles mirror the web SVG <pattern>s (dots 12, grid 16, diagonal 10 at 45°, waves 24×12).
private fun DrawScope.drawPattern(pattern: IllustrationPattern, color: Color, scale: Float, ox: Float, oy: Float, spec: IllustrationSpec) {
    val w = spec.width.toFloat()
    val h = spec.height.toFloat()

    fun x(v: Float) = ox + v * scale

    fun y(v: Float) = oy + v * scale
    val stroke = Stroke(width = max(1f, 0.9f * scale))
    when (pattern) {
        IllustrationPattern.Dots -> {
            var py = 2f
            while (py < h) {
                var px = 2f
                while (px < w) {
                    drawCircle(color, radius = 1.1f * scale, center = Offset(x(px), y(py)))
                    px += 12f
                }
                py += 12f
            }
        }

        IllustrationPattern.Grid -> {
            var p = 0f
            while (p <= w) {
                drawLine(color, Offset(x(p), y(0f)), Offset(x(p), y(h)), strokeWidth = stroke.width)
                p += 16f
            }
            p = 0f
            while (p <= h) {
                drawLine(color, Offset(x(0f), y(p)), Offset(x(w), y(p)), strokeWidth = stroke.width)
                p += 16f
            }
        }

        IllustrationPattern.Diagonal -> {
            val step = 10f * 1.4142135f
            var p = -h
            while (p <= w) {
                drawLine(color, Offset(x(p), y(h)), Offset(x(p + h), y(0f)), strokeWidth = 1.2f * scale)
                p += step
            }
        }

        IllustrationPattern.Waves -> {
            var py = 6f
            while (py < h + 6f) {
                val path = Path()
                path.moveTo(x(0f), y(py))
                var px = 0f
                while (px < w) {
                    path.quadraticTo(x(px + 6f), y(py - 6f), x(px + 12f), y(py))
                    path.quadraticTo(x(px + 18f), y(py + 6f), x(px + 24f), y(py))
                    px += 24f
                }
                drawPath(path, color, style = stroke)
                py += 12f
            }
        }
    }
}

@Preview(name = "ItemHero – illustrations")
@Composable
private fun ItemHeroIllustrationPreview() {
    TravelTheme(themeMode = ThemeMode.LIGHT) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(8.dp)) {
            ItemHero(null, ItemHeroCategory.Hotel, "Hotel Avenida Palace", "Lisbon")
            ItemHero(null, ItemHeroCategory.Event, "Festas de Lisboa", "Lisbon", large = true)
        }
    }
}
