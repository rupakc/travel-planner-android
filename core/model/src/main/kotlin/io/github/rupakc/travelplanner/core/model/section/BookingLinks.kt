package io.github.rupakc.travelplanner.core.model.section

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject

/**
 * One flight-search deep link that opens a search for this route and these dates (contract C2).
 * [provider] is `google_flights` | `skyscanner` | `kayak` (others tolerated); [label] is the
 * backend's display name ("Skyscanner"). The URL is used only when it is http(s).
 */
@Serializable
data class BookingLink(
    val provider: String? = null,
    val label: String? = null,
    val url: String? = null,
) {
    /** True when [url] is a non-blank http(s) link (anything else is never opened). */
    val isOpenable: Boolean get() = isHttpUrl(url)
}

/** True for a non-blank `http://` or `https://` URL (case-insensitive scheme). */
fun isHttpUrl(url: String?): Boolean {
    val u = url?.trim().orEmpty()
    return u.startsWith("https://", ignoreCase = true) || u.startsWith("http://", ignoreCase = true)
}

/**
 * Tolerant `booking_links` decoding: a malformed entry (not an object, wrong types) is skipped and
 * a non-array value decodes to an empty list, so a bad link never drops the whole flight.
 */
object BookingLinkListSerializer : KSerializer<List<BookingLink>> {
    private val delegate = ListSerializer(BookingLink.serializer())

    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): List<BookingLink> {
        val json = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        val array = json.decodeJsonElement() as? JsonArray ?: return emptyList()
        return array.mapNotNull { el ->
            (el as? JsonObject)?.let { obj -> runCatching { json.json.decodeFromJsonElement(BookingLink.serializer(), obj) }.getOrNull() }
        }
    }

    override fun serialize(encoder: Encoder, value: List<BookingLink>) = delegate.serialize(encoder, value)
}
