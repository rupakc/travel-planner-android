package io.github.rupakc.travelplanner.core.model.carbon

import io.github.rupakc.travelplanner.core.model.json.LenientBoolean
import io.github.rupakc.travelplanner.core.model.json.LenientDouble
import io.github.rupakc.travelplanner.core.model.json.LenientString
import io.github.rupakc.travelplanner.core.model.json.LenientStringList
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject

/**
 * `target_check` of `POST /api/carbon/trip` (additive; absent on an older backend and whenever the request carried
 * no targets): did the trip meet the carbon targets it was re-planned for? Arithmetic on the same figures the card
 * shows. [levers] is the smallest set of changes whose measured savings reach a missed target; null (with
 * [reachable] false) when no combination is enough.
 */
@Serializable
data class CarbonTargetCheck(
    @Serializable(with = CarbonTargetStateOrNull::class) val total: CarbonTargetState? = null,
    @Serializable(with = CarbonTargetStateList::class) val categories: List<CarbonTargetState> = emptyList(),
    val reachable: LenientBoolean = null,
    @Serializable(with = CarbonCheckLeverListOrNull::class) val levers: List<CarbonCheckLever>? = null,
    @SerialName("floor_kg") val floorKg: LenientDouble = null,
    @SerialName("left_out") val leftOut: LenientStringList = emptyList(),
    @SerialName("flight_methods") val flightMethods: LenientStringList = emptyList(),
)

/** One target against the measured figure. [state] is `met`, `missed` or `cannot_tell`; [key] only for a category. */
@Serializable
data class CarbonTargetState(
    val key: LenientString = null,
    @SerialName("target_kg") val targetKg: LenientDouble = null,
    @SerialName("actual_kg") val actualKg: LenientDouble = null,
    @SerialName("over_kg") val overKg: LenientDouble = null,
    val state: LenientString = null,
) {
    companion object {
        const val MET = "met"
        const val MISSED = "missed"
    }
}

/** One change of [CarbonTargetCheck.levers]. A `code` of `all` stands for several [levers] of one category together. */
@Serializable
data class CarbonCheckLever(
    val code: LenientString = null,
    val label: LenientString = null,
    @SerialName("saving_kg") val savingKg: LenientDouble = null,
    val params: JsonObject? = null,
    @Serializable(with = CarbonLeverPartList::class) val levers: List<CarbonLeverPart> = emptyList(),
)

/** One lever inside an `all` entry: just what names it. */
@Serializable
data class CarbonLeverPart(val code: LenientString = null, val params: JsonObject? = null)

object CarbonTargetStateList : TolerantObjectListSerializer<CarbonTargetState>(CarbonTargetState.serializer())

object CarbonCheckLeverList : TolerantObjectListSerializer<CarbonCheckLever>(CarbonCheckLever.serializer())

object CarbonLeverPartList : TolerantObjectListSerializer<CarbonLeverPart>(CarbonLeverPart.serializer())

/** An object that decodes, else null: one odd value never hides the card. */
abstract class ObjectOrNullSerializer<T : Any>(private val delegate: KSerializer<T>) : KSerializer<T?> {
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): T? {
        if (decoder !is JsonDecoder) return delegate.deserialize(decoder)
        val obj = decoder.decodeJsonElement() as? JsonObject ?: return null
        return runCatching { decoder.json.decodeFromJsonElement(delegate, obj) }.getOrNull()
    }

    override fun serialize(encoder: Encoder, value: T?) {
        if (value == null) encoder.encodeNull() else encoder.encodeSerializableValue(delegate, value)
    }
}

object CarbonTargetCheckOrNull : ObjectOrNullSerializer<CarbonTargetCheck>(CarbonTargetCheck.serializer())

object CarbonTargetStateOrNull : ObjectOrNullSerializer<CarbonTargetState>(CarbonTargetState.serializer())

/** The lever list, or null when the server sent null (the target cannot be reached) or anything that is not a list. */
object CarbonCheckLeverListOrNull : KSerializer<List<CarbonCheckLever>?> {
    override val descriptor: SerialDescriptor = CarbonCheckLeverList.descriptor

    override fun deserialize(decoder: Decoder): List<CarbonCheckLever>? {
        if (decoder !is JsonDecoder) return CarbonCheckLeverList.deserialize(decoder)
        val element = decoder.decodeJsonElement()
        if (element !is kotlinx.serialization.json.JsonArray) return null
        return decoder.json.decodeFromJsonElement(CarbonCheckLeverList, element)
    }

    override fun serialize(encoder: Encoder, value: List<CarbonCheckLever>?) {
        if (value == null) encoder.encodeNull() else encoder.encodeSerializableValue(CarbonCheckLeverList, value)
    }
}
