package io.github.rupakc.travelplanner.feature.results.sections.info

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import io.github.rupakc.travelplanner.core.designsystem.component.EmptyState
import io.github.rupakc.travelplanner.core.designsystem.component.TpCard
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.json.EmptyJsonObject
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.section.ItemPhotoSubject
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.ShoppingData
import io.github.rupakc.travelplanner.core.model.section.ShoppingPlace
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.core.ui.AddToPlanButton
import io.github.rupakc.travelplanner.core.ui.items.ItemHero
import io.github.rupakc.travelplanner.core.ui.items.ItemHeroCategory
import io.github.rupakc.travelplanner.core.ui.verification.ItemVerificationBadge
import io.github.rupakc.travelplanner.core.ui.verification.ItemVerificationKind
import io.github.rupakc.travelplanner.feature.results.R
import io.github.rupakc.travelplanner.feature.results.sections.ViewDetailsButton
import io.github.rupakc.travelplanner.feature.results.sections.commerce.LocalCommerceContext
import io.github.rupakc.travelplanner.feature.results.sections.detailFacts
import io.github.rupakc.travelplanner.feature.results.ui.DetailContent
import io.github.rupakc.travelplanner.feature.results.ui.DetailLink
import io.github.rupakc.travelplanner.feature.results.ui.DetailRow
import io.github.rupakc.travelplanner.feature.results.ui.ItemDetailSheet
import io.github.rupakc.travelplanner.feature.results.ui.aboutText

/** True when the item is a thing to buy (web `kind === "item"`); any other value is a shopping spot. */
internal fun ShoppingPlace.isBuyItem(): Boolean = kind?.trim()?.equals("item", ignoreCase = true) == true

@Composable
internal fun ShoppingBody(
    data: ShoppingData,
    isSelected: (PlanItem) -> Boolean,
    onToggle: (PlanItem) -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (data.results.isEmpty()) {
        EmptyState(stringResource(R.string.shopping_empty), modifier)
        return
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
        MissingCitiesNote(data.missingCities)
        AdaptiveGrid(data.results) { place, cell ->
            val item = PlanItem.ShoppingItem(place)
            ShoppingCard(place, isSelected(item), { onToggle(item) }, onOpenLink, cell)
        }
    }
}

@Composable
private fun ShoppingCard(
    place: ShoppingPlace,
    selected: Boolean,
    onToggle: () -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier,
) {
    val accent = TravelTheme.sectionAccents[SectionId.SHOPPING]
    var detail by remember { mutableStateOf<DetailContent?>(null) }
    val destination = cityOf(place.raw) ?: LocalCommerceContext.current.request?.destination
    val detailContent = shoppingDetail(place)
    // Spots show what to buy there; things to buy show where to find them.
    val buyChips = if (place.isBuyItem()) place.whereToBuy else place.thingsToBuy
    TpCard(modifier.fillMaxWidth(), selected = selected, accent = accent.bar) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            ItemHero(
                image = place.image,
                category = ItemHeroCategory.Place,
                title = place.name.orEmpty(),
                destination = destination,
                modifier = Modifier.fillMaxWidth(),
                subject =
                    ItemPhotoSubject(
                        place.name.orEmpty(),
                        city = cityOf(place.raw),
                        neighbourhood = place.neighbourhood,
                        category = place.category,
                    ),
            )
            // No rating cluster: the contract sends rating/review_count as null for shopping (never a rating pill).
            InfoPill(place.category ?: stringResource(R.string.shopping_default_category), tone = Tone.Accent, section = SectionId.SHOPPING)
            Text(place.name.orEmpty(), style = TravelTheme.typography.titleMedium)
            (place.neighbourhood ?: place.address)?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
            }
            place.description?.let { Text(it, style = TravelTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
                place.priceNote?.takeIf { it.isNotBlank() }?.let { MetaText(it) }
                place.openingHours?.takeIf { it.isNotBlank() }?.let { MetaText(it) }
                place.bestTime?.takeIf { it.isNotBlank() }?.let { MetaText(it) }
            }
            if (buyChips.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
                ) {
                    buyChips.forEach { InfoPill(it) }
                }
            }
            if (place.highlights.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
                ) {
                    place.highlights.forEach { InfoPill(it) }
                }
            }
            ShoppingBadges(place)
            ViewDetailsButton(place.name.orEmpty(), "shopping_details", onClick = { detail = detailContent })
            LinkAndAddRow(
                link = { LinkButton(stringResource(R.string.detail_visit), place.infoUrl, onOpenLink) },
                add = { AddToPlanButton(selected, place.name.orEmpty(), onToggle) },
            )
        }
    }
    detail?.let { ItemDetailSheet(content = it, isSelected = selected, onAddToPlan = onToggle, onDismiss = { detail = null }) }
}

/** City chip, trust badge and the local-impact / hidden-gem / family / accessibility pills for a shopping card. */
@Composable
private fun ShoppingBadges(place: ShoppingPlace) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        CityChip(cityOf(place.raw))
        ItemVerificationBadge(
            verification = place.verification,
            kind = ItemVerificationKind.Place,
            subject = place.name.orEmpty(),
            linkVerified = place.raw.linkVerified(),
        )
        if (place.localImpact == true) InfoPill(stringResource(R.string.shopping_local_impact), tone = Tone.Success)
        if (place.hiddenGem == true) InfoPill(stringResource(R.string.info_hidden_gem), tone = Tone.Accent, section = SectionId.EVENTS)
        if (place.familyFriendly == true) InfoPill(stringResource(R.string.info_family), tone = Tone.Info)
        if (place.wheelchairAccessible == true || place.accessibilityFeatures.isNotEmpty()) {
            InfoPill(stringResource(R.string.info_accessible), tone = Tone.Violet)
        }
    }
}

/** Builds the [DetailContent] for a shopping item's detail sheet (fields are feature-detected; blanks dropped). */
@Composable
internal fun shoppingDetail(place: ShoppingPlace): DetailContent {
    val isItem = place.isBuyItem()
    val buyTitle = stringResource(if (isItem) R.string.detail_t_where_to_buy else R.string.detail_t_things_to_buy)
    val buyList = if (isItem) place.whereToBuy else place.thingsToBuy
    val description = place.description.orEmpty()
    val whyVisit = place.whyVisit
    return DetailContent(
        title = place.name.orEmpty(),
        subtitle = listOfNotNull(place.category, place.priceNote).joinToString(" · ").ifBlank { null },
        accent = TravelTheme.sectionAccents[SectionId.SHOPPING].bar,
        rows =
            listOf(
                detailFacts(
                    listOf(
                        stringResource(R.string.detail_f_category) to place.category,
                        stringResource(R.string.detail_f_price) to place.priceNote,
                        stringResource(R.string.detail_f_neighbourhood) to (place.neighbourhood ?: place.address),
                        stringResource(R.string.shopping_hours) to place.openingHours,
                        stringResource(R.string.detail_f_best_time) to place.bestTime,
                    ),
                ),
                DetailRow.Paragraph(stringResource(R.string.detail_t_why_visit), whyVisit ?: description),
                DetailRow.Bullets(buyTitle, buyList),
                // With a separate "why visit", the full description reads as About (never clamped, unlike the card).
                DetailRow.About(
                    stringResource(R.string.detail_about),
                    place.description.takeIf { !whyVisit.isNullOrBlank() && it?.trim() != whyVisit?.trim() }?.let { aboutText(it) }.orEmpty(),
                ),
                DetailRow.Note(place.localImpactNote?.takeIf { it.isNotBlank() }.orEmpty()),
            ),
        bookingUrl = place.infoUrl,
        bookingLabel = stringResource(R.string.detail_visit),
        // A Google Maps deep link (spots) rides alongside the "Visit site" button; non-http values are dropped by the sheet.
        bookingLinks = listOfNotNull(place.mapsUrl?.let { DetailLink(stringResource(R.string.shopping_maps), it) }),
    )
}

private val previewShopping =
    ShoppingData(
        results =
            listOf(
                ShoppingPlace(
                    kind = "spot",
                    name = "Naschmarkt",
                    category = "Market",
                    description = "Vienna's largest open-air market: stalls of spices, cheeses, antiques and street food.",
                    neighbourhood = "Wieden",
                    thingsToBuy = listOf("Spices", "Local cheese", "Antiques"),
                    priceNote = "~\$5–20 per item (estimate)",
                    openingHours = "Mon–Sat 6:00–21:00",
                    localImpact = true,
                    localImpactNote = "Many stalls are family-run businesses selling regional produce.",
                    infoUrl = "https://example.org/naschmarkt",
                    mapsUrl = "https://maps.google.com/?q=Naschmarkt",
                    hiddenGem = true,
                    raw = EmptyJsonObject,
                ),
                ShoppingPlace(
                    kind = "item",
                    name = "Original Mozartkugel",
                    category = "Souvenir",
                    description = "Pistachio-and-marzipan chocolate balls; the hand-made originals come from Salzburg.",
                    whereToBuy = listOf("Café-Konditorei Fürst", "Confectioneries in the old town"),
                    priceNote = "~\$2 each (estimate)",
                    raw = EmptyJsonObject,
                ),
            ),
    )

@Preview(name = "Shopping – light")
@Composable
private fun ShoppingLightPreview() = PreviewSurface(ThemeMode.LIGHT) { ShoppingBody(previewShopping, { false }, {}, {}) }

@Preview(name = "Shopping – dark")
@Composable
private fun ShoppingDarkPreview() = PreviewSurface(ThemeMode.DARK) { ShoppingBody(previewShopping, { true }, {}, {}) }
