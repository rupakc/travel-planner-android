package io.github.rupakc.travelplanner.core.model.config

import io.github.rupakc.travelplanner.core.model.json.LenientInt
import io.github.rupakc.travelplanner.core.model.json.LenientString
import io.github.rupakc.travelplanner.core.model.json.LenientStringList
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
 * `map` of `GET /api/config` (additive): the tile provider every map should draw, chosen server-side for English labels and a
 * Google-Maps-like look. Everything here is untrusted input; `core:ui`'s `MapTileTemplate.from` validates it (https-only
 * Leaflet template, non-empty attribution) and falls back to OpenStreetMap when it is unusable.
 *
 * - [tileUrl]: Leaflet-style template, e.g. `https://{s}.example.com/{z}/{x}/{y}{r}.png` (any placeholder order).
 * - [attribution]: the provider's licence attribution, possibly HTML with links; it must be shown on the map.
 * - [subdomains]: values for `{s}`; null/empty means Leaflet's default `a`, `b`, `c`.
 * - [maxZoom]: the provider's maximum zoom level.
 * - [labels]: the label language the tiles promise (`en`).
 */
@Serializable
data class MapTilesConfig(
    val provider: LenientString = null,
    @SerialName("tile_url") val tileUrl: LenientString = null,
    val attribution: LenientString = null,
    val subdomains: LenientStringList = emptyList(),
    @SerialName("max_zoom") val maxZoom: LenientInt = null,
    val labels: LenientString = null,
)

/**
 * Decodes [MapTilesConfig] leniently: anything other than a JSON object (a string, a list, `null`) or an object that fails to
 * decode becomes null, so one bad block can never take the feature flags of the whole config down with it.
 */
object MapTilesConfigSerializer : KSerializer<MapTilesConfig?> {
    private val delegate = MapTilesConfig.serializer()

    override val descriptor: SerialDescriptor = delegate.descriptor.nullable

    override fun deserialize(decoder: Decoder): MapTilesConfig? {
        if (decoder !is JsonDecoder) return delegate.deserialize(decoder)
        val element = decoder.decodeJsonElement() as? JsonObject ?: return null
        return try {
            decoder.json.decodeFromJsonElement(delegate, element)
        } catch (
            @Suppress("SwallowedException") e: IllegalArgumentException,
        ) {
            // SerializationException is an IllegalArgumentException: a wrongly typed field inside the block.
            null
        }
    }

    override fun serialize(encoder: Encoder, value: MapTilesConfig?) {
        if (value == null) encoder.encodeNull() else encoder.encodeSerializableValue(delegate, value)
    }
}
