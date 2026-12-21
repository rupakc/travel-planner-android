package io.github.rupakc.travelplanner.core.ui.items

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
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

/** Test tags (stable; tests and the results feature may look for them). */
object ItemHeroTags {
    const val PHOTO = "item_hero_photo"
    const val CREDIT = "item_hero_credit"
}

/** Item kinds that get a hero image (contract A / C5). */
enum class ItemHeroCategory {
    Hotel,
    Activity,
    Place,
    Event,
    ;

    /** The web's normalised category key (`hotel`, `activity`, `place`, `event`). */
    val key: String get() = name.lowercase()
}

private const val CARD_RATIO = 16f / 9f
private const val LARGE_RATIO = 21f / 9f

/**
 * Hero / preview photo for a hotel, activity, place-to-see or event card (card: 16:9) or its detail
 * sheet ([large]: 21:9) — batch-4 contract #1, web `components/items/ItemHero.jsx`.
 *
 * It shows only a REAL image: an http(s) [ItemImage.url] loaded with Coil behind a shimmer, cropped,
 * described by its alt text (else [title] when [large]), and credited ("Photo: author · licence") when the
 * source gives an attribution or licence (Wikimedia requires it). Without a usable image — none, an unsafe
 * scheme, or one that fails to load — it renders **nothing at all** (no box, no placeholder, no illustration):
 * never a generated or fake photo of the place (Constitution: never invent data).
 *
 * [onOpenSource], when given, makes the credit a link to the image's source page ([ItemImage.creditPageUrl],
 * http(s) only) — meant for pages that credit the licence back; cards leave it null so the whole card stays one target.
 */
@Suppress("UnusedParameter") // category/destination are reserved below; see the note in the body.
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
    // [category] and [destination] are kept for call-site parity with the web and the previous illustration
    // fallback; the real-photo-only hero no longer needs them to draw anything.
    val url = remember(image?.url) { heroPhotoUrl(image) }
    var failedUrl by remember { mutableStateOf<String?>(null) }
    if (url == null || url == failedUrl) return
    val shape: Shape = if (large) TravelShape.ItemCard else TravelShape.Input
    val frame = modifier.fillMaxWidth().aspectRatio(if (large) LARGE_RATIO else CARD_RATIO).clip(shape)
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
            val source = heroSafeUrl(image?.creditPageUrl)?.takeIf { onOpenSource != null }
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

/**
 * The image's URL when it is an absolute http(s) URL with a host (the web's `safeImageUrl`);
 * `javascript:`, `data:`, `file:`, `content:`, relative or malformed values → null, so the
 * hero renders nothing and never hands such a URL to the image loader.
 */
fun heroPhotoUrl(image: ItemImage?): String? = heroSafeUrl(image?.url)

/** [value] when it is an absolute http(s) URL with a host (spaces percent-encoded), else null. */
fun heroSafeUrl(value: String?): String? {
    val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    // Spaces are percent-encoded first (a browser's URL parser does the same); anything else unparseable → null.
    val candidate = raw.replace(" ", "%20")
    val uri = runCatching { java.net.URI(candidate) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return null
    if (uri.host.isNullOrBlank()) return null
    return candidate
}

/** "Wikimedia user · CC BY-SA 4.0": the credit an image source asks for, or null when it gives none. */
fun heroCredit(image: ItemImage?): String? =
    listOfNotNull(image?.attribution?.trim()?.takeIf { it.isNotEmpty() }, image?.license?.trim()?.takeIf { it.isNotEmpty() })
        .joinToString(" · ")
        .ifEmpty { null }

@Preview(name = "ItemHero – photo")
@Composable
private fun ItemHeroPreview() {
    TravelTheme(themeMode = ThemeMode.LIGHT) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(8.dp)) {
            ItemHero(
                ItemImage(url = "https://upload.wikimedia.org/x.jpg", attribution = "Jane Doe", license = "CC BY-SA 4.0"),
                ItemHeroCategory.Hotel,
                "Hotel Avenida Palace",
                "Lisbon",
            )
            // No image → renders nothing (no placeholder).
            ItemHero(null, ItemHeroCategory.Event, "Festas de Lisboa", "Lisbon", large = true)
        }
    }
}
