package io.github.rupakc.travelplanner.feature.nearby

import androidx.compose.runtime.Immutable

/**
 * The detail-sheet content for one [NearbyCard], assembled purely so it can be unit-tested
 * (mirrors the web `nearbyModalContent`). Every field is feature-detected: a row appears only
 * when the card actually carries it — nothing is invented. Dynamic, locale-formatted values
 * ([NearbyFactValues]) are resolved by the composable and passed in; this function only decides
 * which rows exist and in what order.
 */
@Immutable
sealed interface NearbyDetailRow {
    /** Label/value pairs (rating, price, distance, status, address). */
    data class Facts(val items: List<Pair<String, String>>) : NearbyDetailRow

    /** Free text under an optional bold heading (About / Why go / a review). */
    data class Paragraph(val title: String?, val text: String) : NearbyDetailRow

    /** A titled bullet list (opening hours). */
    data class Bullets(val title: String, val items: List<String>) : NearbyDetailRow

    /** One muted sentence about the block above (a review's author · when). */
    data class Note(val text: String) : NearbyDetailRow
}

/** Everything the sheet renders for a card: text [rows] plus the two footer links (Maps, website). */
@Immutable
data class NearbyDetailContent(
    val title: String,
    val subtitle: String?,
    val rows: List<NearbyDetailRow>,
    val mapsUri: String?,
    val website: String?,
)

/** Static, already-localized labels for the detail sheet. */
@Immutable
data class NearbyDetailStrings(
    val rating: String,
    val price: String,
    val distance: String,
    val status: String,
    val address: String,
    val about: String,
    val why: String,
    val hours: String,
    val reviews: String,
)

/** Locale-formatted dynamic fact values, each null when the card has no such value. */
@Immutable
data class NearbyFactValues(
    val rating: String? = null,
    val price: String? = null,
    val distance: String? = null,
    val status: String? = null,
)

/** Max review quotes shown (parity with web). */
private const val MAX_REVIEWS = 3

/** Assembles the detail rows for [card]. Pure: no Android, no formatting, no I/O. */
fun nearbyDetailRows(card: NearbyCard, labels: NearbyDetailStrings, facts: NearbyFactValues): List<NearbyDetailRow> {
    val rows = mutableListOf<NearbyDetailRow>()

    val factItems =
        buildList {
            facts.rating?.let { add(labels.rating to it) }
            facts.price?.let { add(labels.price to it) }
            facts.distance?.let { add(labels.distance to it) }
            facts.status?.let { add(labels.status to it) }
            card.address?.let { add(labels.address to it) }
        }
    if (factItems.isNotEmpty()) rows += NearbyDetailRow.Facts(factItems)

    val about = card.description ?: card.summary
    if (!about.isNullOrBlank()) rows += NearbyDetailRow.Paragraph(labels.about, about)
    // When Google gives a fuller description AND the model's one-liner differs, keep the one-liner as "why go".
    if (!card.description.isNullOrBlank() && !card.summary.isNullOrBlank() && card.summary != card.description) {
        rows += NearbyDetailRow.Paragraph(labels.why, card.summary)
    }

    if (card.hours.isNotEmpty()) rows += NearbyDetailRow.Bullets(labels.hours, card.hours)

    card.reviews.take(MAX_REVIEWS).forEachIndexed { i, review ->
        rows += NearbyDetailRow.Paragraph(if (i == 0) labels.reviews else null, review.text)
        val attribution = listOfNotNull(review.author, review.whenText).joinToString(" · ")
        if (attribution.isNotEmpty()) rows += NearbyDetailRow.Note("— $attribution")
    }

    return rows
}

/** Builds the full [NearbyDetailContent] from a card. */
fun nearbyDetailContent(card: NearbyCard, labels: NearbyDetailStrings, facts: NearbyFactValues): NearbyDetailContent =
    NearbyDetailContent(
        title = card.name,
        subtitle = card.primaryType,
        rows = nearbyDetailRows(card, labels, facts),
        mapsUri = card.mapsUri,
        website = card.website,
    )
