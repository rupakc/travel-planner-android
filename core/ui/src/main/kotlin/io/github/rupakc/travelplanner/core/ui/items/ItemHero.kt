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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import io.github.rupakc.travelplanner.core.model.section.ItemPhotoSubject
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.core.ui.R

/** Test tags (stable; tests and the results feature may look for them). */
object ItemHeroTags {
    const val PHOTO = "item_hero_photo"
    const val CREDIT = "item_hero_credit"
    const val LOADING = "item_hero_loading"
}

/** Item kinds that get a hero image (contract A / C5). */
enum class ItemHeroCategory {
    Hotel,
    Activity,
    Place,
    Event,
    Restaurant,
    ;

    /** The web's normalised category key (`hotel`, `activity`, `place`, `event`, `restaurant`). */
    val key: String get() = name.lowercase()

    /** The section the backend finds photos for. */
    val section: String
        get() =
            when (this) {
                Hotel -> "hotels"

                Activity -> "activities"

                Place -> "places_to_see"

                Event -> "events"

                // A dining place is matched like a place-to-see for the backend photo finder (a named spot in the city).
                Restaurant -> "places_to_see"
            }
}

private const val CARD_RATIO = 16f / 9f
private const val LARGE_RATIO = 21f / 9f

/** An answer that doesn't load either is asked for once more, not for ever. */
private const val MAX_ASKS = 2

/**
 * Hero / preview photo for a hotel, activity, place-to-see or event card (card: 16:9) or its detail
 * sheet ([large]: 21:9) — batch-4 contract #1, web `components/items/ItemHero.jsx`.
 *
 * It shows only a REAL image: an http(s) [ItemImage.url] loaded with Coil behind a shimmer, cropped,
 * described by its alt text (else [title] when [large]), and credited ("Photo: author · licence") when the
 * source gives an attribution or licence (Wikimedia requires it). A photo of the area instead of the item is
 * labelled "Illustrative photo" and says what it shows ([ItemImage.depicts]).
 *
 * Every card should have a photo: when the item has none, or it doesn't load, its [ItemImage.fallbackUrl] is tried
 * and then, where [LocalItemPhotos] is provided, the backend is asked for another one behind a shimmer ([subject]
 * says what for). When even that finds nothing it renders **nothing at all** (no box, no placeholder): never a
 * generated or fake photo of the place (Constitution: never invent data), and never a stock library's watermarked one.
 *
 * [onOpenSource], when given, makes the credit a link to the image's source page ([ItemImage.creditPageUrl],
 * http(s) only) — meant for pages that credit the licence back; cards leave it null so the whole card stays one target.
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
    subject: ItemPhotoSubject = ItemPhotoSubject(title),
) {
    val photos = LocalItemPhotos.current
    val hero = remember(category, destination, title) { HeroState() }
    val shown = heroChoice(listOf(image, hero.found), hero.failed)
    // Nothing (left) to show, and somewhere to ask: a photo is on its way
    val wanted = shown == null && photos != null && title.isNotBlank() && hero.asks < MAX_ASKS && (hero.asks == 0 || hero.found != null)
    if (photos != null && wanted && photos.ready) {
        LaunchedEffect(hero, hero.asks, photos) {
            hero.found = photos.find(category.section, destination.orEmpty(), subject, hero.failed)
            hero.asks++
        }
    }
    if (shown == null && !wanted) return
    val shape: Shape = if (large) TravelShape.ItemCard else TravelShape.Input
    val frame = modifier.fillMaxWidth().aspectRatio(if (large) LARGE_RATIO else CARD_RATIO).clip(shape)
    if (shown == null) {
        Box(frame.background(TravelTheme.extendedColors.skeletonBase).testTag(ItemHeroTags.LOADING)) { Box(Modifier.matchParentSize().shimmer()) }
        return
    }
    HeroPhoto(
        url = shown.second,
        image = shown.first,
        title = title,
        large = large,
        onFailed = { hero.failed += shown.second },
        onOpenSource = onOpenSource,
        modifier = frame,
    )
}

/** What one card knows about its photo: the backend's answer after [asks] requests, and the addresses that didn't load. */
@Stable
private class HeroState {
    var found by mutableStateOf<ItemImage?>(null)
    var asks by mutableIntStateOf(0)
    var failed by mutableStateOf(emptyList<String>())
}

/** The first image and address of [images] that may still load. */
internal fun heroChoice(images: List<ItemImage?>, failed: List<String>): Pair<ItemImage, String>? =
    images.filterNotNull().firstNotNullOfOrNull { image -> heroPhotoUrls(image).firstOrNull { it !in failed }?.let { image to it } }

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
            CreditCaption(credit, image?.depicts?.isNotBlank() == true, large, source, onOpenSource, Modifier.align(Alignment.BottomStart))
        }
    }
}

@Composable
private fun CreditCaption(
    credit: String,
    illustrative: Boolean,
    large: Boolean,
    source: String?,
    onOpenSource: ((String) -> Unit)?,
    modifier: Modifier,
) {
    val label = stringResource(if (illustrative) R.string.core_ui_item_hero_illustrative else R.string.core_ui_item_hero_credit, credit)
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
 * a stock library's (watermarked) picture, `javascript:`, `data:`, `file:`, `content:`, relative or malformed values → null, so the
 * hero renders nothing and never hands such a URL to the image loader.
 */
fun heroPhotoUrl(image: ItemImage?): String? =
    heroSafeUrl(image?.url)?.takeUnless { isStockPhotoUrl(it) || isStockPhotoUrl(image?.pageUrl) || isStockPhotoUrl(image?.sourceUrl) }

/** [heroPhotoUrl], then the same photo's spare address. */
internal fun heroPhotoUrls(image: ItemImage): List<String> {
    val url = heroPhotoUrl(image) ?: return emptyList()
    return listOfNotNull(url, heroSafeUrl(image.fallbackUrl)?.takeUnless { isStockPhotoUrl(it) }).distinct()
}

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
