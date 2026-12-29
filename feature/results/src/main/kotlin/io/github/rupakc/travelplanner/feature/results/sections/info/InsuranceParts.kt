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
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.section.InsuranceContact
import io.github.rupakc.travelplanner.core.model.section.InsuranceData
import io.github.rupakc.travelplanner.core.model.section.InsurancePlan
import io.github.rupakc.travelplanner.core.model.section.InsuranceSource
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.core.ui.AddToPlanButton
import io.github.rupakc.travelplanner.core.ui.watch.currentLocale
import io.github.rupakc.travelplanner.feature.results.R
import io.github.rupakc.travelplanner.feature.results.sections.ViewDetailsButton
import io.github.rupakc.travelplanner.feature.results.sections.detailFacts
import io.github.rupakc.travelplanner.feature.results.ui.DetailContent
import io.github.rupakc.travelplanner.feature.results.ui.DetailLink
import io.github.rupakc.travelplanner.feature.results.ui.DetailRow
import io.github.rupakc.travelplanner.feature.results.ui.ItemDetailSheet
import io.github.rupakc.travelplanner.feature.results.ui.aboutText
import java.text.NumberFormat

/**
 * Travel-insurance options, ranked best-first (most relevant/personalized plan first); each card carries the
 * same pills, +Add, View details and provider links as the other Logistics & Wallet sections. The section only
 * renders when there are plans (optional, additive), so the empty state is a safety net for direct render/tests.
 */
@Composable
internal fun InsuranceBody(
    data: InsuranceData,
    isSelected: (PlanItem) -> Boolean,
    onToggle: (PlanItem) -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (data.results.isEmpty()) {
        EmptyState(stringResource(R.string.insurance_empty), modifier)
        return
    }
    val top = data.results.first()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.lg)) {
        AdaptiveGrid(data.results) { plan, cell ->
            val item = PlanItem.InsuranceItem(plan)
            // The backend already ranks best-first: the lead card is the top personalization match.
            InsuranceCard(plan, topMatch = plan === top, selected = isSelected(item), onToggle = { onToggle(item) }, onOpenLink = onOpenLink, modifier = cell)
        }
        data.notes?.takeIf { it.isNotBlank() }?.let { Callout(it, tone = Tone.Info) }
    }
}

@Composable
private fun InsuranceCard(
    plan: InsurancePlan,
    topMatch: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier,
) {
    val accent = TravelTheme.sectionAccents[SectionId.INSURANCE]
    var detail by remember { mutableStateOf<DetailContent?>(null) }
    val detailContent = insuranceDetail(plan)
    TpCard(modifier.fillMaxWidth(), selected = selected, accent = accent.bar) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            // No bare price in the header: price_usd is a model estimate, so (matching the web insurance card,
            // which shows no unlabelled price) we rely on the already-labelled price_info line below.
            Text(plan.name.orEmpty(), style = TravelTheme.typography.titleMedium)
            plan.provider?.takeIf { it.isNotBlank() }?.let { MetaText(it) }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (topMatch) InfoPill(stringResource(R.string.insurance_best_match), tone = Tone.Accent, section = SectionId.EVENTS)
                plan.planType?.takeIf { it.isNotBlank() }?.let { InfoPill(it, tone = Tone.Accent, section = SectionId.INSURANCE) }
                plan.rating?.let { RatingText(it, plan.reviewCount) }
                if (plan.familyCoverage == true) InfoPill(stringResource(R.string.insurance_family), tone = Tone.Success)
                if (plan.seniorCoverage == true) InfoPill(stringResource(R.string.insurance_senior), tone = Tone.Success)
            }
            plan.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = TravelTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            LabeledLine(stringResource(R.string.insurance_price), plan.priceInfo?.takeIf { it.isNotBlank() })
            LabeledLine(stringResource(R.string.insurance_deductible), plan.deductible?.takeIf { it.isNotBlank() })
            LabeledLine(stringResource(R.string.insurance_reputation), plan.reputation?.takeIf { it.isNotBlank() }, valueColor = accent.text)
            LabeledLine(stringResource(R.string.insurance_ease), plan.easeOfUse?.takeIf { it.isNotBlank() })
            CoverageHighlights(plan.coverageHighlights)
            InsuranceSourcesRow(plan.sources, onOpenLink)
            InsuranceContactRow(plan.contact, onOpenLink)
            ViewDetailsButton(plan.name.orEmpty(), "insurance_details", onClick = { detail = detailContent })
            LinkAndAddRow(
                link = { InsuranceBookLink(plan, onOpenLink) },
                add = { AddToPlanButton(selected, plan.name.orEmpty(), onToggle) },
            )
        }
    }
    detail?.let { ItemDetailSheet(content = it, isSelected = selected, onAddToPlan = onToggle, onDismiss = { detail = null }) }
}

/** Short coverage-highlight pills (e.g. "COVID cover", "Adventure sports"); feature-detected, blanks dropped. */
@Composable
private fun CoverageHighlights(highlights: List<String>) {
    val shown = highlights.map { it.trim() }.filter { it.isNotEmpty() }
    if (shown.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
    ) {
        shown.forEach { InfoPill(it, tone = Tone.Info) }
    }
}

/**
 * One source affordance per plan's book/explore control (constitution: every line item links somewhere real):
 * the plan's booking page when present, otherwise its info page. [LinkButton] drops any non-http(s) value.
 */
@Composable
private fun InsuranceBookLink(plan: InsurancePlan, onOpenLink: (String) -> Unit) {
    val booking = safeHttpUrl(plan.bookingUrl)
    if (booking != null) {
        LinkButton(stringResource(R.string.insurance_book), booking, onOpenLink)
    } else {
        LinkButton(stringResource(R.string.insurance_explore), plan.infoUrl, onOpenLink)
    }
}

/** Grounded provenance for a plan's claims. Feature-detected: absent or non-http sources render nothing. */
@Composable
private fun InsuranceSourcesRow(sources: List<InsuranceSource>, onOpenLink: (String) -> Unit) {
    val valid = sources.filter { safeHttpUrl(it.url) != null }
    if (valid.isEmpty()) return
    SubHeading(stringResource(R.string.insurance_sources))
    valid.forEach { source ->
        val label =
            source.publisher?.takeIf { it.isNotBlank() }
                ?: source.title?.takeIf { it.isNotBlank() }
                ?: source.url.orEmpty()
        LinkButton(label, source.url, onOpenLink)
    }
}

/**
 * Grounded provider contact, mirroring the transfer card's [TransferContactRow]. Feature-detected: shows nothing
 * unless at least one of website (http), phone or email is present. Website is a tappable link; phone/email are
 * shown only when the backend grounded them (never fabricated).
 */
@Composable
private fun InsuranceContactRow(contact: InsuranceContact?, onOpenLink: (String) -> Unit) {
    if (contact == null) return
    val website = safeHttpUrl(contact.website)
    val phone = contact.phone?.takeIf { it.isNotBlank() }
    val email = contact.email?.takeIf { it.isNotBlank() }
    if (website == null && phone == null && email == null) return
    SubHeading(stringResource(R.string.transport_transfers_contact))
    if (website != null) LinkButton(stringResource(R.string.transport_transfers_website), website, onOpenLink)
    LabeledLine(stringResource(R.string.transport_transfers_phone), phone)
    LabeledLine(stringResource(R.string.transport_transfers_email), email)
}

/** Builds the [DetailContent] for a plan's detail sheet (fields are feature-detected; blanks dropped). */
@Composable
internal fun insuranceDetail(plan: InsurancePlan): DetailContent {
    val covered = stringResource(R.string.insurance_covered)
    val coverageBullets = plan.coverage.map { (key, value) -> "${prettyCoverageKey(key)}: $value" }
    return DetailContent(
        title = plan.name.orEmpty(),
        // Subtitle mirrors web (provider · price_info); plan_type is already a facts row, so it is not repeated here.
        subtitle = listOfNotNull(plan.provider, plan.priceInfo).joinToString(" · ").ifBlank { null },
        accent = TravelTheme.sectionAccents[SectionId.INSURANCE].bar,
        rows =
            listOf(
                detailFacts(
                    listOf(
                        stringResource(R.string.detail_f_provider) to plan.provider,
                        stringResource(R.string.detail_f_plan_type) to plan.planType,
                        stringResource(R.string.detail_f_price) to plan.priceInfo,
                        stringResource(R.string.detail_f_deductible) to plan.deductible,
                        stringResource(R.string.detail_f_rating) to insuranceRatingText(plan.rating, plan.reviewCount),
                        stringResource(R.string.detail_f_reputation) to plan.reputation,
                        stringResource(R.string.detail_f_ease_of_use) to plan.easeOfUse,
                        stringResource(R.string.detail_f_family) to (covered.takeIf { plan.familyCoverage == true }),
                        stringResource(R.string.detail_f_senior) to (covered.takeIf { plan.seniorCoverage == true }),
                    ),
                ),
                DetailRow.Bullets(stringResource(R.string.detail_t_coverage), coverageBullets),
                DetailRow.Chips(stringResource(R.string.detail_t_highlights), plan.coverageHighlights),
                DetailRow.Bullets(stringResource(R.string.detail_t_included), plan.inclusions),
                DetailRow.Bullets(stringResource(R.string.detail_t_exclusions), plan.exclusions),
                DetailRow.About(stringResource(R.string.detail_about), aboutText(plan.description).orEmpty()),
            ),
        // Prefer a real booking page; otherwise the plan's info page (non-http values are dropped by the sheet).
        bookingUrl = plan.bookingUrl ?: plan.infoUrl,
        bookingLabel = stringResource(if (plan.bookingUrl != null) R.string.insurance_book else R.string.insurance_explore),
        bookingLinks =
            buildList {
                plan.infoUrl?.takeIf { it != plan.bookingUrl }?.let { add(DetailLink(stringResource(R.string.insurance_explore), it)) }
                // Grounded provider website as a tappable link (the detail sheet drops any non-http value).
                plan.contact?.website?.takeIf { it != plan.bookingUrl && it != plan.infoUrl }
                    ?.let { add(DetailLink(stringResource(R.string.transport_transfers_website), it)) }
                plan.sources.forEach { source ->
                    val url = source.url
                    val label = source.publisher?.takeIf { it.isNotBlank() } ?: source.title?.takeIf { it.isNotBlank() }
                    if (url != null && label != null) add(DetailLink(label, url))
                }
            },
    )
}

/** "medical_expenses" → "Medical expenses"; a coverage map key tidied for display. */
private fun prettyCoverageKey(key: String): String = key.trim().replace('_', ' ').replaceFirstChar { it.uppercase() }

/** "4.6 (1,234)" or "4.6" for a detail fact (plain string, not the composable rating badge). Null when unrated. */
@Composable
private fun insuranceRatingText(rating: Double?, reviews: Int?): String? {
    val value = rating ?: return null
    val formatted = String.format(currentLocale(), "%.1f", value)
    val count = reviews?.takeIf { it > 0 }?.let { NumberFormat.getIntegerInstance().format(it) }
    return if (count != null) "$formatted ($count)" else formatted
}

private val previewInsurance =
    InsuranceData(
        results =
            listOf(
                InsurancePlan(
                    name = "Nomad Explorer",
                    provider = "SafetyWing",
                    planType = "Comprehensive",
                    description = "Flexible cover for long trips with medical, evacuation and gear protection, billed monthly.",
                    priceInfo = "≈$48 for the trip",
                    priceUsd = 48.0,
                    coverage = mapOf("medical" to "$250,000", "trip_cancellation" to "$2,500", "baggage" to "$1,000"),
                    coverageHighlights = listOf("COVID cover", "Adventure sports"),
                    deductible = "$250",
                    inclusions = listOf("Emergency medical", "Trip interruption", "Lost baggage"),
                    exclusions = listOf("Pre-existing conditions", "Extreme altitude climbing"),
                    familyCoverage = true,
                    seniorCoverage = false,
                    easeOfUse = "App-based claims, 24/7 support",
                    reputation = "Well-established, strong reviews",
                    rating = 4.6,
                    reviewCount = 1243,
                    bookingUrl = "https://example.org/safetywing",
                    sources =
                        listOf(InsuranceSource(title = "SafetyWing coverage", url = "https://example.org/sw", publisher = "SafetyWing", asOf = "2026")),
                    contact = InsuranceContact(website = "https://example.org/sw", phone = "+1 555 0100", email = "help@example.org"),
                ),
                InsurancePlan(
                    name = "TravelCare Plus",
                    provider = "Allianz",
                    planType = "Single trip",
                    description = "Classic single-trip cover with high medical limits and senior-friendly terms.",
                    priceInfo = "≈$72 for the trip",
                    priceUsd = 72.0,
                    deductible = "$0",
                    coverageHighlights = listOf("No deductible"),
                    seniorCoverage = true,
                    rating = 4.2,
                    reviewCount = 8800,
                    reputation = "Global insurer",
                    infoUrl = "https://example.org/allianz",
                ),
            ),
        notes = "Buy before departure; most trip-cancellation cover must start before any disruption is known.",
    )

@Preview(name = "Insurance – light")
@Composable
private fun InsuranceLightPreview() = PreviewSurface(ThemeMode.LIGHT) { InsuranceBody(previewInsurance, { false }, {}, {}) }

@Preview(name = "Insurance – dark")
@Composable
private fun InsuranceDarkPreview() =
    PreviewSurface(ThemeMode.DARK) {
        // The lead card is shown selected, to preview the in-plan styling.
        InsuranceBody(previewInsurance, { it is PlanItem.InsuranceItem && it.plan.name == "Nomad Explorer" }, {}, {})
    }
