package io.github.rupakc.travelplanner.feature.results.sections.info

import androidx.annotation.StringRes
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
import io.github.rupakc.travelplanner.core.model.section.DeliveryApp
import io.github.rupakc.travelplanner.core.model.section.Dish
import io.github.rupakc.travelplanner.core.model.section.Eatery
import io.github.rupakc.travelplanner.core.model.section.FoodMarket
import io.github.rupakc.travelplanner.core.model.section.GastronomyData
import io.github.rupakc.travelplanner.core.model.section.ItemPhotoSubject
import io.github.rupakc.travelplanner.core.model.section.SectionId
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

/** The dining sub-sections in web order, keyed by [Eatery.kind]; each title heads a group of eatery cards. */
private val EATERY_GROUPS: List<Pair<Int, String>> =
    listOf(
        R.string.gastronomy_group_fine_dining to "fine_dining",
        R.string.gastronomy_group_restaurants to "restaurant",
        R.string.gastronomy_group_local to "local_chain",
        R.string.gastronomy_group_international to "international_chain",
        R.string.gastronomy_group_street_food to "street_food",
    )

/** Groups the non-celebrated eateries by kind, in web order; a kind the backend did not use is left out. */
private fun eateryGroups(eateries: List<Eatery>): List<Pair<Int, List<Eatery>>> {
    val known = EATERY_GROUPS.map { it.second }.toSet()
    val grouped =
        EATERY_GROUPS.map { (title, kind) -> title to eateries.filter { it.kind?.trim()?.lowercase() == kind } }
    // Anything with an unknown or missing kind rides in the generic Restaurants group so nothing is dropped.
    val other = eateries.filter { it.kind?.trim()?.lowercase() !in known }
    return grouped
        .map { (title, list) -> if (title == R.string.gastronomy_group_restaurants) title to (list + other) else title to list }
        .filter { it.second.isNotEmpty() }
}

@Composable
internal fun GastronomyBody(
    data: GastronomyData,
    isSelected: (PlanItem) -> Boolean,
    onToggle: (PlanItem) -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val celebrated = data.results.filter { it.isCelebrated }
    val everyday = data.results.filterNot { it.isCelebrated }
    val nothing =
        data.results.isEmpty() && data.streetFoodMarkets.isEmpty() && data.mustTryDishes.isEmpty() && data.deliveryApps.isEmpty()
    if (nothing) {
        EmptyState(stringResource(R.string.gastronomy_empty), modifier)
        return
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.lg)) {
        MissingCitiesNote(data.missingCities)
        // Michelin / world-renowned highlight: shown only when there is such a place, else nothing at all.
        if (celebrated.isNotEmpty()) {
            EaterySubsection(stringResource(R.string.gastronomy_michelin_title), celebrated, isSelected, onToggle, onOpenLink)
        }
        eateryGroups(everyday).forEach { (title, list) ->
            EaterySubsection(stringResource(title), list, isSelected, onToggle, onOpenLink)
        }
        if (data.streetFoodMarkets.isNotEmpty()) MarketsSubsection(data.streetFoodMarkets, onOpenLink)
        if (data.mustTryDishes.isNotEmpty()) DishesSubsection(data.mustTryDishes)
        if (data.deliveryApps.isNotEmpty()) DeliveryAppsSubsection(data.deliveryApps, onOpenLink)
    }
}

@Composable
private fun EaterySubsection(
    title: String,
    eateries: List<Eatery>,
    isSelected: (PlanItem) -> Boolean,
    onToggle: (PlanItem) -> Unit,
    onOpenLink: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        SubHeading(title)
        AdaptiveGrid(eateries) { eatery, cell ->
            val item = PlanItem.EateryItem(eatery)
            EateryCard(eatery, isSelected(item), { onToggle(item) }, onOpenLink, cell)
        }
    }
}

@Composable
private fun EateryCard(
    eatery: Eatery,
    selected: Boolean,
    onToggle: () -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier,
) {
    val accent = TravelTheme.sectionAccents[SectionId.GASTRONOMY]
    var detail by remember { mutableStateOf<DetailContent?>(null) }
    val destination = (eatery.city ?: cityOf(eatery.raw)) ?: LocalCommerceContext.current.request?.destination
    val detailContent = eateryDetail(eatery)
    TpCard(modifier.fillMaxWidth(), selected = selected, accent = accent.bar) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            ItemHero(
                image = eatery.image,
                category = ItemHeroCategory.Restaurant,
                title = eatery.name.orEmpty(),
                destination = destination,
                modifier = Modifier.fillMaxWidth(),
                subject =
                    ItemPhotoSubject(
                        eatery.name.orEmpty(),
                        city = eatery.city ?: cityOf(eatery.raw),
                        neighbourhood = eatery.neighbourhood,
                        category = eatery.cuisine ?: eatery.category,
                    ),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                val cuisineLabel = eatery.cuisine ?: eatery.category ?: stringResource(R.string.gastronomy_default_category)
                InfoPill(cuisineLabel, tone = Tone.Accent, section = SectionId.GASTRONOMY)
                eatery.rating?.let { RatingText(it, eatery.reviewCount) }
            }
            Text(eatery.name.orEmpty(), style = TravelTheme.typography.titleMedium)
            (eatery.neighbourhood ?: eatery.address)?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
            }
            eatery.description?.let { Text(it, style = TravelTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
                eatery.priceTier?.takeIf { it.isNotBlank() }?.let { MetaText(it) }
                eatery.priceNote?.takeIf { it.isNotBlank() }?.let { MetaText(it) }
                eatery.openingHours?.takeIf { it.isNotBlank() }?.let { MetaText(it) }
                eatery.bestTime?.takeIf { it.isNotBlank() }?.let { MetaText(it) }
            }
            EateryDietRow(eatery)
            EateryBadges(eatery)
            ViewDetailsButton(eatery.name.orEmpty(), "gastronomy_details", onClick = { detail = detailContent })
            LinkAndAddRow(
                link = { LinkButton(stringResource(R.string.detail_visit), eatery.infoUrl, onOpenLink) },
                add = { AddToPlanButton(selected, eatery.name.orEmpty(), onToggle) },
            )
        }
    }
    detail?.let { ItemDetailSheet(content = it, isSelected = selected, onAddToPlan = onToggle, onDismiss = { detail = null }) }
}

/** Diet, calorie and carbon pills (feature-detected; blanks dropped). */
@Composable
private fun EateryDietRow(eatery: Eatery) {
    val calorie = calorieLabel(eatery.calorieLevel)
    val carbon = carbonLabel(eatery.carbonLevel)
    if (eatery.dietary.isEmpty() && calorie == null && carbon == null) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
    ) {
        eatery.dietary.forEach { InfoPill(it, tone = Tone.Success) }
        calorie?.let { InfoPill(it, tone = Tone.Warning) }
        carbon?.let { InfoPill(it, tone = Tone.Info) }
    }
}

/** City chip, trust badge and the Michelin / world-renowned / exotic / hidden-gem pills for an eatery card. */
@Composable
private fun EateryBadges(eatery: Eatery) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        CityChip(eatery.city?.let(::cityName)?.takeIf { it.isNotEmpty() } ?: cityOf(eatery.raw))
        ItemVerificationBadge(
            verification = eatery.verification,
            kind = ItemVerificationKind.Eatery,
            subject = eatery.name.orEmpty(),
            linkVerified = eatery.raw.linkVerified(),
        )
        eatery.michelinStars?.takeIf { it > 0 }?.let {
            InfoPill(stringResource(R.string.gastronomy_michelin, it), tone = Tone.Accent, section = SectionId.GASTRONOMY)
        }
        if (eatery.worldRenowned == true) InfoPill(stringResource(R.string.gastronomy_world_renowned), tone = Tone.Accent, section = SectionId.EVENTS)
        if (eatery.exotic == true) InfoPill(stringResource(R.string.gastronomy_exotic), tone = Tone.Violet)
        if (eatery.hiddenGem == true) InfoPill(stringResource(R.string.info_hidden_gem), tone = Tone.Accent, section = SectionId.EVENTS)
    }
}

/** Builds the [DetailContent] for an eatery's detail sheet (fields are feature-detected; blanks dropped). */
@Composable
internal fun eateryDetail(eatery: Eatery): DetailContent {
    val dietary = eatery.dietary.takeIf { it.isNotEmpty() }?.joinToString(", ")
    val price = listOfNotNull(eatery.priceTier?.takeIf { it.isNotBlank() }, eatery.priceNote?.takeIf { it.isNotBlank() }).joinToString(" · ").ifBlank { null }
    val michelin = eatery.michelinStars?.takeIf { it > 0 }?.let { stringResource(R.string.gastronomy_michelin, it) }
    val whyEat = eatery.whyEat
    return DetailContent(
        title = eatery.name.orEmpty(),
        subtitle = listOfNotNull(eatery.cuisine ?: eatery.category, price).joinToString(" · ").ifBlank { null },
        accent = TravelTheme.sectionAccents[SectionId.GASTRONOMY].bar,
        rows =
            listOf(
                detailFacts(
                    listOf(
                        stringResource(R.string.detail_f_cuisine) to eatery.cuisine,
                        stringResource(R.string.detail_f_category) to eatery.category,
                        stringResource(R.string.detail_f_price) to price,
                        stringResource(R.string.detail_f_dietary) to dietary,
                        stringResource(R.string.detail_f_calories) to calorieLabel(eatery.calorieLevel),
                        stringResource(R.string.detail_f_carbon) to carbonLabel(eatery.carbonLevel),
                        stringResource(R.string.detail_f_michelin) to michelin,
                        stringResource(R.string.detail_f_neighbourhood) to (eatery.neighbourhood ?: eatery.address),
                        stringResource(R.string.shopping_hours) to eatery.openingHours,
                        stringResource(R.string.detail_f_best_time) to eatery.bestTime,
                    ),
                ),
                DetailRow.Paragraph(stringResource(R.string.detail_t_why_visit), whyEat ?: eatery.description.orEmpty()),
                DetailRow.Bullets(stringResource(R.string.detail_t_must_try), eatery.mustTry),
                DetailRow.Bullets(stringResource(R.string.detail_t_highlights), eatery.highlights),
                // With a separate "why eat", the full description reads as About (never clamped, unlike the card).
                DetailRow.About(
                    stringResource(R.string.detail_about),
                    aboutText(eatery.about, eatery.description.takeIf { !whyEat.isNullOrBlank() && it?.trim() != whyEat?.trim() }).orEmpty(),
                ),
            ),
        bookingUrl = eatery.reservationUrl ?: eatery.infoUrl,
        bookingLabel = stringResource(if (eatery.reservationUrl != null) R.string.gastronomy_reserve else R.string.detail_visit),
        // A Google Maps deep link and the learn-more page ride alongside the primary button; non-http values are dropped by the sheet.
        bookingLinks =
            listOfNotNull(
                eatery.mapsUrl?.let { DetailLink(stringResource(R.string.shopping_maps), it) },
                eatery.infoUrl?.takeIf { it != eatery.reservationUrl }?.let { DetailLink(stringResource(R.string.detail_visit), it) },
            ),
    )
}

// ---- Street-food markets ------------------------------------------------------------------

@Composable
private fun MarketsSubsection(markets: List<FoodMarket>, onOpenLink: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        SubHeading(stringResource(R.string.gastronomy_markets_title))
        AdaptiveGrid(markets) { market, cell -> MarketCard(market, onOpenLink, cell) }
    }
}

@Composable
private fun MarketCard(market: FoodMarket, onOpenLink: (String) -> Unit, modifier: Modifier) {
    val accent = TravelTheme.sectionAccents[SectionId.GASTRONOMY]
    TpCard(modifier.fillMaxWidth(), accent = accent.bar) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
            Text(market.name.orEmpty(), style = TravelTheme.typography.titleSmall)
            CityChip(market.city?.let(::cityName)?.takeIf { it.isNotEmpty() })
            market.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = TravelTheme.typography.bodyMedium) }
            LabeledLine(stringResource(R.string.gastronomy_market_location), market.location)
            LabeledLine(stringResource(R.string.shopping_hours), market.hours)
            if (market.specialties.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
                ) {
                    market.specialties.forEach { InfoPill(it) }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
                LinkButton(stringResource(R.string.detail_visit), market.infoUrl, onOpenLink)
                LinkButton(stringResource(R.string.shopping_maps), market.mapsUrl, onOpenLink)
            }
        }
    }
}

// ---- Must-try dishes ----------------------------------------------------------------------

@Composable
private fun DishesSubsection(dishes: List<Dish>) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        SubHeading(stringResource(R.string.gastronomy_dishes_title))
        AdaptiveGrid(dishes) { dish, cell -> DishCard(dish, cell) }
    }
}

@Composable
private fun DishCard(dish: Dish, modifier: Modifier) {
    val accent = TravelTheme.sectionAccents[SectionId.GASTRONOMY]
    val calorie = calorieLabel(dish.calorieLevel)
    val carbon = carbonLabel(dish.carbonLevel)
    TpCard(modifier.fillMaxWidth(), accent = accent.bar) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
            Text(dish.name.orEmpty(), style = TravelTheme.typography.titleSmall)
            dish.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = TravelTheme.typography.bodyMedium) }
            LabeledLine(stringResource(R.string.gastronomy_dish_where), dish.whereToTry)
            val hasDishMeta = dish.dietary.isNotEmpty() || calorie != null || carbon != null || dish.exotic == true
            if (hasDishMeta) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
                ) {
                    dish.dietary.forEach { InfoPill(it, tone = Tone.Success) }
                    calorie?.let { InfoPill(it, tone = Tone.Warning) }
                    carbon?.let { InfoPill(it, tone = Tone.Info) }
                    if (dish.exotic == true) InfoPill(stringResource(R.string.gastronomy_exotic), tone = Tone.Violet)
                }
            }
        }
    }
}

// ---- Food delivery apps -------------------------------------------------------------------

@Composable
private fun DeliveryAppsSubsection(apps: List<DeliveryApp>, onOpenLink: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        SubHeading(stringResource(R.string.gastronomy_delivery_title))
        AdaptiveGrid(apps) { app, cell -> DeliveryAppCard(app, onOpenLink, cell) }
    }
}

@Composable
private fun DeliveryAppCard(app: DeliveryApp, onOpenLink: (String) -> Unit, modifier: Modifier) {
    val accent = TravelTheme.sectionAccents[SectionId.GASTRONOMY]
    TpCard(modifier.fillMaxWidth(), accent = accent.bar) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
            Text(app.name.orEmpty(), style = TravelTheme.typography.titleSmall)
            app.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = TravelTheme.typography.bodyMedium) }
            LabeledLine(stringResource(R.string.gastronomy_delivery_coverage), app.coverageNote)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
            ) {
                LinkButton(stringResource(R.string.gastronomy_delivery_website), app.websiteUrl, onOpenLink)
                LinkButton(stringResource(R.string.gastronomy_delivery_android), app.androidUrl, onOpenLink)
                LinkButton(stringResource(R.string.gastronomy_delivery_ios), app.iosUrl, onOpenLink)
                LinkButton(stringResource(R.string.gastronomy_delivery_info), app.infoUrl, onOpenLink)
            }
        }
    }
}

// ---- Labels -------------------------------------------------------------------------------

/** The "Low/Medium/High calorie" pill string id, or null for an unknown/absent level. */
@StringRes
private fun calorieRes(level: String?): Int? =
    when (level?.trim()?.lowercase()) {
        "low" -> R.string.gastronomy_cal_low
        "medium" -> R.string.gastronomy_cal_medium
        "high" -> R.string.gastronomy_cal_high
        else -> null
    }

/** Localised "Low/Medium/High calorie" pill text, or null for an unknown/absent level. */
@Composable
private fun calorieLabel(level: String?): String? = calorieRes(level)?.let { stringResource(it) }

/** The "Low/Medium/High carbon" pill string id, or null for an unknown/absent level. */
@StringRes
private fun carbonRes(level: String?): Int? =
    when (level?.trim()?.lowercase()) {
        "low" -> R.string.gastronomy_carbon_low
        "medium" -> R.string.gastronomy_carbon_medium
        "high" -> R.string.gastronomy_carbon_high
        else -> null
    }

/** Localised "Low/Medium/High carbon" pill text, or null for an unknown/absent level. */
@Composable
private fun carbonLabel(level: String?): String? = carbonRes(level)?.let { stringResource(it) }

// ---- Previews -----------------------------------------------------------------------------

private val previewGastronomy =
    GastronomyData(
        results =
            listOf(
                Eatery(
                    name = "Ichiran Shibuya",
                    cuisine = "Ramen",
                    kind = "restaurant",
                    description = "Famous tonkotsu ramen served in private focus booths; order by vending machine.",
                    neighbourhood = "Shibuya",
                    dietary = listOf("Mixed"),
                    calorieLevel = "high",
                    carbonLevel = "medium",
                    priceTier = "$$",
                    rating = 4.5,
                    reviewCount = 9800,
                    mustTry = listOf("Tonkotsu ramen", "Kaedama"),
                    hiddenGem = true,
                    whyEat = "A Tokyo ramen institution with a cult following.",
                    infoUrl = "https://example.org/ichiran",
                    mapsUrl = "https://maps.google.com/?q=Ichiran+Shibuya",
                    raw = EmptyJsonObject,
                ),
                Eatery(
                    name = "Sukiyabashi Jiro",
                    cuisine = "Sushi",
                    kind = "fine_dining",
                    description = "The three-Michelin-star sushi counter made famous worldwide.",
                    dietary = listOf("Pescatarian"),
                    calorieLevel = "low",
                    carbonLevel = "high",
                    priceTier = "$$$$",
                    michelinStars = 3,
                    worldRenowned = true,
                    mustTry = listOf("Omakase tasting"),
                    reservationUrl = "https://example.org/jiro",
                    raw = EmptyJsonObject,
                ),
            ),
        streetFoodMarkets =
            listOf(
                FoodMarket(
                    name = "Ameyoko Market",
                    description = "A buzzing open-air market under the rail tracks with street-food stalls.",
                    location = "Ueno",
                    hours = "10:00–20:00",
                    specialties = listOf("Takoyaki", "Grilled seafood"),
                    infoUrl = "https://example.org/ameyoko",
                ),
            ),
        mustTryDishes =
            listOf(
                Dish(
                    name = "Takoyaki",
                    description = "Octopus-filled batter balls topped with bonito flakes.",
                    whereToTry = "Street stalls in Ameyoko",
                    dietary = listOf("Pescatarian"),
                    calorieLevel = "medium",
                    carbonLevel = "low",
                    exotic = true,
                ),
            ),
        deliveryApps =
            listOf(
                DeliveryApp(
                    name = "Uber Eats",
                    description = "Wide restaurant coverage across Tokyo with English support.",
                    coverageNote = "Central Tokyo and most wards",
                    websiteUrl = "https://www.ubereats.com",
                    androidUrl = "https://play.google.com/store/apps/details?id=com.ubercab.eats",
                    iosUrl = "https://apps.apple.com/app/uber-eats/id1058959277",
                ),
            ),
    )

@Preview(name = "Gastronomy – light")
@Composable
private fun GastronomyLightPreview() = PreviewSurface(ThemeMode.LIGHT) { GastronomyBody(previewGastronomy, { false }, {}, {}) }

@Preview(name = "Gastronomy – dark")
@Composable
private fun GastronomyDarkPreview() = PreviewSurface(ThemeMode.DARK) { GastronomyBody(previewGastronomy, { true }, {}, {}) }
