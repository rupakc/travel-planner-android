package io.github.rupakc.travelplanner.core.model.carbon

import io.github.rupakc.travelplanner.core.model.json.LenientDouble
import io.github.rupakc.travelplanner.core.model.json.LenientString
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject

/**
 * `targets_hint` of `POST /api/carbon/trip` (Carbon planner, additive; absent on an older backend): per category the
 * current kg, a realistic floor (every published lever at once) and each lever on its own. Worked out on the server
 * from the same lines and factors as the answer, so nothing here is a new number. Whole-trip kg CO2e, estimates.
 */
@Serializable
data class CarbonTargetsHint(
    @Serializable(with = CarbonTargetCategoryList::class) val categories: List<CarbonTargetCategory> = emptyList(),
    @SerialName("current_kg") val currentKg: LenientDouble = null,
    @SerialName("floor_kg") val floorKg: LenientDouble = null,
    /** Always `estimate` today. */
    val method: LenientString = null,
)

/**
 * One category of [CarbonTargetsHint]. [key] is the footprint category (`flights`, `stays`, `ground`, `food`,
 * `activities`); [targetKey] is the search request's `carbon_targets` key (`ground` → `transport`).
 * [noteCode] is e.g. `hotel_country_average` (no published lever for the hotel class).
 */
@Serializable
data class CarbonTargetCategory(
    val key: LenientString = null,
    @SerialName("target_key") val targetKey: LenientString = null,
    @SerialName("current_kg") val currentKg: LenientDouble = null,
    @SerialName("floor_kg") val floorKg: LenientDouble = null,
    @Serializable(with = CarbonLeverList::class) val levers: List<CarbonLever> = emptyList(),
    @SerialName("note_code") val noteCode: LenientString = null,
)

/** One lever: [code] (stable, e.g. `economy_cabin`, `rail`, `share_rooms`), English [label], the kg after it alone. */
@Serializable
data class CarbonLever(
    val code: LenientString = null,
    val label: LenientString = null,
    @SerialName("kg_after") val kgAfter: LenientDouble = null,
    @SerialName("saving_kg") val savingKg: LenientDouble = null,
    val params: JsonObject? = null,
)

object CarbonTargetCategoryList : TolerantObjectListSerializer<CarbonTargetCategory>(CarbonTargetCategory.serializer())

object CarbonLeverList : TolerantObjectListSerializer<CarbonLever>(CarbonLever.serializer())

/** A [CarbonTargetsHint] when the element is an object that decodes, else null (one odd value never hides the card). */
object CarbonTargetsHintOrNull : KSerializer<CarbonTargetsHint?> {
    private val delegate = CarbonTargetsHint.serializer()
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): CarbonTargetsHint? {
        if (decoder !is JsonDecoder) return delegate.deserialize(decoder)
        val obj = decoder.decodeJsonElement() as? JsonObject ?: return null
        return runCatching { decoder.json.decodeFromJsonElement(delegate, obj) }.getOrNull()
    }

    override fun serialize(encoder: Encoder, value: CarbonTargetsHint?) {
        if (value == null) encoder.encodeNull() else encoder.encodeSerializableValue(delegate, value)
    }
}
