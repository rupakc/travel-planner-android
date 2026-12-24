package io.github.rupakc.travelplanner.core.model.section

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject

/**
 * A REAL image of a hotel, activity, place to see or event (batch-3 contract C5).
 *
 * The backend sends it only when it found an actual image: the item page's
 * og:image ([source] `og`), a Wikimedia/Wikipedia page image (`wikimedia`, with
 * [license] and [attribution] that must be shown), a provider image
 * (`provider`), a SerpAPI thumbnail (`serp`) or a checked web image-search result
 * (`search`). No image → the field is absent (never a fake photo).
 */
@Serializable
data class ItemImage(
    val url: String? = null,
    /** og | wikimedia | provider | serp | search (batch-4 #1: a web image-search result) */
    val source: String? = null,
    val alt: String? = null,
    val attribution: String? = null,
    val license: String? = null,
    @SerialName("page_url") val pageUrl: String? = null,
    /**
     * The page the image was found on (batch-4 #1 web image search: `source_url`); used as the credit's
     * link-back when [pageUrl] is absent. Older backends omit it.
     */
    @SerialName("source_url") val sourceUrl: String? = null,
    /** The same photo at another address, for when [url] doesn't load. */
    @SerialName("fallback_url") val fallbackUrl: String? = null,
    /** Set when the photo is not of the item itself: what it shows ("Alfama, Lisbon"). Labelled "Illustrative photo". */
    val depicts: String? = null,
) {
    /** The best page to link the credit back to: the item's own page, else the search result's source page. */
    val creditPageUrl: String? get() = pageUrl?.takeIf { it.isNotBlank() } ?: sourceUrl?.takeIf { it.isNotBlank() }
}

/**
 * Tolerant decoder for an item's `image`: anything that is not a decodable JSON
 * object (a bare string, an array, a malformed object) becomes null, so a bad
 * image never drops the whole item from its list.
 */
object LenientItemImageSerializer : KSerializer<ItemImage?> {
    override val descriptor: SerialDescriptor = ItemImage.serializer().descriptor.nullable

    override fun deserialize(decoder: Decoder): ItemImage? {
        if (decoder !is JsonDecoder) return runCatching { ItemImage.serializer().deserialize(decoder) }.getOrNull()
        val obj = decoder.decodeJsonElement() as? JsonObject ?: return null
        return runCatching { decoder.json.decodeFromJsonElement(ItemImage.serializer(), obj) }.getOrNull()
    }

    override fun serialize(encoder: Encoder, value: ItemImage?) {
        if (value == null) encoder.encodeNull() else ItemImage.serializer().serialize(encoder, value)
    }
}
