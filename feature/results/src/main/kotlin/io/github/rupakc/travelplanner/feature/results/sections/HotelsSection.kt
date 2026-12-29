package io.github.rupakc.travelplanner.feature.results.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.rupakc.travelplanner.core.designsystem.component.TpCard
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.section.Hotel
import io.github.rupakc.travelplanner.core.model.section.HotelsData
import io.github.rupakc.travelplanner.core.model.section.ItemPhotoSubject
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.ui.AddToPlanButton
import io.github.rupakc.travelplanner.core.ui.BookingLinkButton
import io.github.rupakc.travelplanner.core.ui.format.localPrice
import io.github.rupakc.travelplanner.core.ui.items.ItemHero
import io.github.rupakc.travelplanner.core.ui.items.ItemHeroCategory
import io.github.rupakc.travelplanner.core.ui.verification.ItemVerificationBadge
import io.github.rupakc.travelplanner.core.ui.verification.ItemVerificationKind
import io.github.rupakc.travelplanner.feature.results.R
import io.github.rupakc.travelplanner.feature.results.ResultsEvent
import io.github.rupakc.travelplanner.feature.results.sections.commerce.BudgetNote
import io.github.rupakc.travelplanner.feature.results.sections.commerce.ChipRow
import io.github.rupakc.travelplanner.feature.results.sections.commerce.CityChip
import io.github.rupakc.travelplanner.feature.results.sections.commerce.LocalCommerceContext
import io.github.rupakc.travelplanner.feature.results.sections.commerce.Pill
import io.github.rupakc.travelplanner.feature.results.sections.commerce.PillTone
import io.github.rupakc.travelplanner.feature.results.sections.info.MissingCitiesNote
import io.github.rupakc.travelplanner.feature.results.ui.DetailContent
import io.github.rupakc.travelplanner.feature.results.ui.DetailRow
import io.github.rupakc.travelplanner.feature.results.ui.ItemDetailSheet
import io.github.rupakc.travelplanner.feature.results.watch.WatchPriceAction

private const val AMENITIES_SHOWN = 4
private const val DIM = 0.6f
private val STAR_SIZE = 14.dp

/** Hotels section body: one card per hotel (luxury → budget tiers come from the backend). */
@Composable
internal fun HotelsSectionContent(data: HotelsData, actions: SectionActions, modifier: Modifier = Modifier) {
    val ctx = LocalCommerceContext.current
    if (data.results.isEmpty()) {
        HotelsEmpty(modifier)
        return
    }
    val rows = commerceRows(SectionId.HOTELS, data, ctx.budget, currentSelections(actions))
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
        MissingCitiesNote(data.missingCities)
        rows.forEach { row -> key(row.key) { CommerceRowContent(row, actions) } }
    }
}

@Composable
internal fun HotelsEmpty(modifier: Modifier = Modifier) {
    Text(stringResource(R.string.results_hotels_empty), modifier, style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.onSurfaceVariant)
}

@Composable
internal fun HotelCard(hotel: Hotel, selected: Boolean, over: Boolean, actions: SectionActions, modifier: Modifier = Modifier) {
    val ctx = LocalCommerceContext.current
    val name = hotel.name.orEmpty()
    val toggle = { actions.onToggle(PlanItem.HotelItem(hotel)) }
    var detail by remember { mutableStateOf<DetailContent?>(null) }
    val destination = hotel.city ?: ctx.request?.destination
    val detailContent = hotelDetail(hotel)
    TpCard(modifier, selected = selected, accent = TravelTheme.sectionAccents[SectionId.HOTELS].bar, onClick = toggle) {
        if (over) {
            Pill(stringResource(R.string.results_budget_over_stay), tone = PillTone.Warning)
            // The pill keeps its short words; a hotel rate is AI-written, and this sentence says so
            BudgetNote(stringResource(R.string.results_wording_note_est))
        }
        Column(Modifier.alpha(if (over && !selected) DIM else 1f), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            ItemHero(
                image = hotel.image,
                category = ItemHeroCategory.Hotel,
                title = name,
                destination = destination,
                modifier = Modifier.fillMaxWidth(),
                subject = ItemPhotoSubject(name, city = hotel.city, location = hotel.location, neighborhood = hotel.neighborhood),
            )
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = TravelTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    ChipRow {
                        hotel.location?.let { Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant) }
                        CityChip(hotel.city)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    hotel.pricePerNightUsd?.let {
                        Text(
                            stringResource(R.string.results_hotel_per_night, localPrice(it)),
                            style = TravelTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TravelTheme.sectionAccents[SectionId.HOTELS].text,
                        )
                    }
                    hotel.totalPriceUsd?.let {
                        Text(
                            stringResource(R.string.results_hotel_total, localPrice(it)),
                            style = TravelTheme.typography.labelSmall,
                            color = TravelTheme.colors.onSurfaceVariant,
                        )
                    }
                }
            }
            Stars(hotel.starRating, hotel.reviewScore)
            if (hotel.amenities.isNotEmpty()) {
                ChipRow {
                    hotel.amenities.take(AMENITIES_SHOWN).forEach { Pill(it) }
                    if (hotel.amenities.size > AMENITIES_SHOWN) Pill(stringResource(R.string.results_more_count, hotel.amenities.size - AMENITIES_SHOWN))
                }
            }
            ChipRow {
                hotel.source?.let { Pill(it) }
                // Positive-only trust chip. Hotels carry no per-item verification, so only the
                // "Found online" (link_verified) signal can show (web ItemVerifiedBadge kind="hotel").
                ItemVerificationBadge(
                    verification = null,
                    kind = ItemVerificationKind.Hotel,
                    subject = name,
                    linkVerified = hotel.linkVerified == true,
                )
            }
            ChipRow {
                ViewDetailsButton(itemName = name, tag = "hotel_details", onClick = { detail = detailContent })
                BookingLinkButton(hotel.bookingUrl, accessibilityLabel = stringResource(R.string.results_book_a11y, name))
                WatchPriceAction(
                    available = ctx.watches.priceAvailable && ctx.request?.returnDate != null,
                    itemName = name,
                    state = ctx.watches.hotels[name],
                    onWatch = { actions.onWatchHotel(hotel) },
                )
                AddToPlanButton(selected = selected, itemName = name, onToggle = toggle)
            }
        }
    }
    detail?.let { ItemDetailSheet(content = it, isSelected = selected, onAddToPlan = toggle, onDismiss = { detail = null }) }
}

/** Builds the [DetailContent] for a hotel's detail sheet (fields are feature-detected; blanks dropped). */
@Composable
internal fun hotelDetail(hotel: Hotel): DetailContent {
    val price = hotel.pricePerNightUsd?.let { stringResource(R.string.results_hotel_per_night, localPrice(it)) }
    val rating = hotel.reviewScore?.let { stringResource(R.string.results_hotel_review, formatScore(it)) }
    val neighbourhood = hotel.neighborhood?.takeIf { it.isNotBlank() } ?: hotel.location
    return DetailContent(
        title = hotel.name.orEmpty(),
        subtitle = listOfNotNull(price, rating, neighbourhood).joinToString(" · ").ifBlank { null },
        accent = TravelTheme.sectionAccents[SectionId.HOTELS].bar,
        rows =
            listOf(
                detailFacts(
                    listOf(
                        stringResource(R.string.detail_f_price) to price,
                        stringResource(R.string.detail_f_rating) to rating,
                        stringResource(R.string.detail_f_neighbourhood) to neighbourhood,
                    ),
                ),
                DetailRow.Chips(stringResource(R.string.detail_t_amenities), hotel.amenities),
                DetailRow.Paragraph(stringResource(R.string.detail_t_why_pick), hotel.whyPick.orEmpty()),
            ),
        bookingUrl = hotel.bookingUrl,
        bookingLabel = stringResource(R.string.detail_book),
    )
}

/** Star icons + "{score}/10"; announced as one phrase. */
@Composable
private fun Stars(stars: Double?, review: Double?) {
    val count = stars?.let { Math.round(it).toInt() }?.coerceIn(0, MAX_STARS) ?: 0
    if (count == 0 && review == null) return
    val a11y =
        listOfNotNull(
            if (count > 0) pluralStringResource(R.plurals.results_hotel_stars_a11y, count, count) else null,
            review?.let { stringResource(R.string.results_hotel_review, formatScore(it)) },
        ).joinToString(", ")
    Row(Modifier.clearAndSetSemantics { contentDescription = a11y }, verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { Icon(Icons.Filled.Star, contentDescription = null, tint = TravelTheme.extendedColors.warning, modifier = Modifier.size(STAR_SIZE)) }
        review?.let {
            Text(
                " " + stringResource(R.string.results_hotel_review, formatScore(it)),
                style = TravelTheme.typography.labelMedium,
                color = TravelTheme.colors.onSurfaceVariant,
            )
        }
    }
}

private const val MAX_STARS = 5

/** "8.6" / "9" as the API sent it. */
internal fun formatScore(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
