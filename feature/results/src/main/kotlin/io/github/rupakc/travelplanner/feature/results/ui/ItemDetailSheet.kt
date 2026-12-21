package io.github.rupakc.travelplanner.feature.results.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.component.readsWithoutEmoji
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.ItemImage
import io.github.rupakc.travelplanner.core.model.section.ItemVerification
import io.github.rupakc.travelplanner.core.ui.AddToPlanButton
import io.github.rupakc.travelplanner.core.ui.BookingLinkButton
import io.github.rupakc.travelplanner.core.ui.items.ItemHero
import io.github.rupakc.travelplanner.core.ui.items.ItemHeroCategory
import io.github.rupakc.travelplanner.core.ui.rememberLinkOpener
import io.github.rupakc.travelplanner.core.ui.verification.ItemVerificationBadge
import io.github.rupakc.travelplanner.core.ui.verification.ItemVerificationKind
import io.github.rupakc.travelplanner.feature.results.R

/** One block of a detail sheet body. The wiring agent builds these from a section item. */
sealed interface DetailRow {
    /** Label/value pairs (e.g. "Duration" → "3 hours"). */
    data class Facts(val items: List<Pair<String, String>>) : DetailRow

    /** Free text with an optional bold heading (e.g. a description). */
    data class Paragraph(val title: String?, val text: String) : DetailRow

    /** A titled bullet list (e.g. highlights, what's included). */
    data class Bullets(val title: String?, val items: List<String>) : DetailRow

    /** A titled flow of pill chips (e.g. amenities, languages). */
    data class Chips(val title: String?, val items: List<String>) : DetailRow

    /**
     * The item's complete long-form text (walking tour / event "About"): never clamped or ellipsized,
     * paragraph breaks kept, larger reading type, selectable so it can be copied.
     */
    data class About(val title: String?, val text: String) : DetailRow
}

/** The large hero at the top of the sheet: the item's real [image], else the labelled illustration (C5). */
data class DetailHero(val image: ItemImage?, val category: ItemHeroCategory, val destination: String? = null)

/** One provider deep link listed in the sheet (e.g. a flight's Google Flights / Skyscanner / Kayak search). */
data class DetailLink(val label: String, val url: String)

private val PARAGRAPH_GAP = Regex("\\n[ \\t]*\\n[\\s]*")
private val SPACE_RUN = Regex("[ \\t]+")

/**
 * The text for an "About" block: the first non-blank candidate (e.g. `about` before `description`), whitespace tidied
 * (runs of spaces collapsed, paragraph breaks kept as one blank line), NEVER shortened. Null when all are blank.
 */
internal fun aboutText(vararg candidates: String?): String? {
    val raw = candidates.firstOrNull { !it.isNullOrBlank() } ?: return null
    return raw
        .replace("\r\n", "\n")
        .split(PARAGRAPH_GAP)
        .map { para -> para.lines().map { it.replace(SPACE_RUN, " ").trim() }.filter(String::isNotEmpty).joinToString("\n") }
        .filter(String::isNotEmpty)
        .joinToString("\n\n")
        .ifEmpty { null }
}

/** The provider links worth a button: http(s) only, each URL once, without the one the primary Book button opens. */
internal fun detailLinks(links: List<DetailLink>, exclude: String? = null): List<DetailLink> =
    links
        .map { it.copy(label = it.label.trim(), url = it.url.trim()) }
        .filter { it.label.isNotEmpty() && (it.url.startsWith("https://", ignoreCase = true) || it.url.startsWith("http://", ignoreCase = true)) }
        .filter { it.url != exclude?.trim() }
        .distinctBy { it.url }

/**
 * Everything [ItemDetailSheet] renders for one line item. [accent] tints the header
 * marker so each section keeps its colour. [bookingUrl] is a raw URL from the API; the
 * sheet shows the Book control only when it is a non-blank http(s) link. [bookingLabel]
 * is the caller-supplied, already-localized label for that control ("Book" / "Visit site").
 */
data class DetailContent(
    val title: String,
    val subtitle: String? = null,
    val accent: Color,
    val rows: List<DetailRow>,
    val bookingUrl: String? = null,
    val bookingLabel: String,
    /** Large hero image / illustration at the top (C5); null keeps the sheet as before. */
    val hero: DetailHero? = null,
    /** Per-item verification chip under the title (C3); null renders nothing. */
    val verification: ItemVerification? = null,
    val verificationKind: ItemVerificationKind = ItemVerificationKind.Item,
    /** Extra provider links (http/https only), each a [BookingLinkButton] (C2 flight `booking_links`). */
    val bookingLinks: List<DetailLink> = emptyList(),
)

/**
 * Material3 bottom sheet that shows an item's full details. Header shows [DetailContent.title],
 * an optional muted subtitle and an accent marker; the scrollable body renders
 * [DetailContent.rows] in order; the footer offers Add to plan, Book/Visit and Close.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemDetailSheet(
    content: DetailContent,
    isSelected: Boolean,
    onAddToPlan: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TravelTheme.spacing.gutter)
                .padding(bottom = TravelTheme.spacing.xl)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md),
        ) {
            content.hero?.let { hero ->
                // Pass the link opener so the photo's source/licence (e.g. Wikimedia, CC BY-SA)
                // is reachable — the licence asks for a link back where practicable.
                val openSource = rememberLinkOpener()
                ItemHero(
                    image = hero.image,
                    category = hero.category,
                    title = content.title,
                    destination = hero.destination,
                    modifier = Modifier.fillMaxWidth(),
                    large = true,
                    onOpenSource = openSource,
                )
            }
            DetailHeader(content.title, content.subtitle, content.accent)
            ItemVerificationBadge(content.verification, subject = content.title, kind = content.verificationKind)
            content.rows.forEach { DetailRowView(it) }
            DetailFooter(content, isSelected, onAddToPlan, onDismiss)
        }
    }
}

@Composable
private fun DetailHeader(title: String, subtitle: String?, accent: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        Surface(
            shape = TravelShape.Pill,
            color = accent,
            modifier = Modifier.size(width = TravelTheme.spacing.xl, height = TravelTheme.spacing.accentBar),
        ) {}
        Text(
            title,
            style = TravelTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() }.readsWithoutEmoji(title),
        )
        subtitle?.takeIf(String::isNotBlank)?.let {
            Text(it, style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun DetailRowView(row: DetailRow) {
    when (row) {
        is DetailRow.Facts -> FactsRow(row.items)
        is DetailRow.Paragraph -> ParagraphRow(row.title, row.text)
        is DetailRow.Bullets -> BulletsRow(row.title, row.items)
        is DetailRow.Chips -> ChipsRow(row.title, row.items)
        is DetailRow.About -> AboutRow(row.title, row.text)
    }
}

@Composable
private fun AboutRow(title: String?, text: String) {
    val paragraphs = text.split("\n\n").filter(String::isNotBlank)
    if (paragraphs.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        RowTitle(title)
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
                // No maxLines / overflow on purpose: the whole text is always shown (C4); the sheet scrolls.
                paragraphs.forEach { Text(it, style = TravelTheme.typography.bodyLarge, color = TravelTheme.colors.onSurface) }
            }
        }
    }
}

@Composable
private fun FactsRow(items: List<Pair<String, String>>) {
    if (items.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        items.forEach { (label, value) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
                Text(
                    label,
                    style = TravelTheme.typography.labelMedium,
                    color = TravelTheme.colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(value, style = TravelTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ParagraphRow(title: String?, text: String) {
    if (text.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        RowTitle(title)
        Text(text, style = TravelTheme.typography.bodyMedium)
    }
}

@Composable
private fun BulletsRow(title: String?, items: List<String>) {
    val shown = items.filter(String::isNotBlank)
    if (shown.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        RowTitle(title)
        shown.forEach { Text("• $it", style = TravelTheme.typography.bodyMedium) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipsRow(title: String?, items: List<String>) {
    val shown = items.filter(String::isNotBlank)
    if (shown.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        RowTitle(title)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
        ) {
            shown.forEach { chip ->
                Surface(
                    shape = TravelShape.Pill,
                    color = TravelTheme.colors.surfaceVariant,
                    contentColor = TravelTheme.colors.onSurfaceVariant,
                ) {
                    Text(
                        chip,
                        style = TravelTheme.typography.labelMedium,
                        modifier =
                            Modifier
                                .padding(horizontal = TravelTheme.spacing.sm, vertical = TravelTheme.spacing.xxs)
                                .readsWithoutEmoji(chip),
                    )
                }
            }
        }
    }
}

@Composable
private fun RowTitle(title: String?) {
    title?.takeIf(String::isNotBlank)?.let {
        Text(it, style = TravelTheme.typography.titleSmall, modifier = Modifier.readsWithoutEmoji(it))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailFooter(
    content: DetailContent,
    isSelected: Boolean,
    onAddToPlan: () -> Unit,
    onDismiss: () -> Unit,
) {
    val bookable =
        content.bookingUrl?.trim()?.takeIf {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        AddToPlanButton(
            selected = isSelected,
            itemName = content.title,
            onToggle = onAddToPlan,
            tid = "results.detail_add_to_plan",
        )
        if (bookable != null) {
            val open = rememberLinkOpener()
            TpButton(
                text = content.bookingLabel,
                onClick = { open(bookable) },
                variant = TpButtonVariant.Primary,
                tid = "results.detail_book",
            )
        }
        detailLinks(content.bookingLinks, exclude = bookable).forEach { link ->
            BookingLinkButton(link.url, providerName = link.label, accessibilityLabel = stringResource(R.string.detail_link_a11y, link.label, content.title))
        }
        TpButton(
            text = stringResource(R.string.detail_close),
            onClick = onDismiss,
            variant = TpButtonVariant.Text,
            tid = "results.detail_close",
        )
    }
}
