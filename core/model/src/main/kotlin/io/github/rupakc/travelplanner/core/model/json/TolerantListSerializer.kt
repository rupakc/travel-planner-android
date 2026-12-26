package io.github.rupakc.travelplanner.core.model.json

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject

/**
 * Tolerant list decoding for a plain `@Serializable` element (one that does not need [RawBacked]):
 * a malformed entry (not an object, or field types even coercion cannot repair) is skipped, and a
 * non-array value decodes to an empty list, so one bad element never drops the enclosing section.
 * Mirrors the flight-link tolerance of `BookingLinkListSerializer` for reuse by other sections.
 */
abstract class TolerantListSerializer<T : Any>(private val element: KSerializer<T>) : KSerializer<List<T>> {
    private val delegate = ListSerializer(element)

    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): List<T> {
        val json = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        val array = json.decodeJsonElement() as? JsonArray ?: return emptyList()
        return array.mapNotNull { el ->
            (el as? JsonObject)?.let { obj -> runCatching { json.json.decodeFromJsonElement(element, obj) }.getOrNull() }
        }
    }

    override fun serialize(encoder: Encoder, value: List<T>) = delegate.serialize(encoder, value)
}
