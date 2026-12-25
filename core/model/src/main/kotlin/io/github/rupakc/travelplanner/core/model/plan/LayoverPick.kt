package io.github.rupakc.travelplanner.core.model.plan

import io.github.rupakc.travelplanner.core.model.json.EmptyJsonObject
import io.github.rupakc.travelplanner.core.model.json.LenientStringList
import io.github.rupakc.travelplanner.core.model.json.RawBacked
import io.github.rupakc.travelplanner.core.model.search.LayoverSource
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonObject

/**
 * One layover kept in My Plan (`selections.layovers`): the `plan` object from `POST /api/layover/details`
 * (`title`, `summary`, `bullets`) plus the [airportCode] and a [legKey] used to dedupe one entry per airport+leg,
 * and the [sources] so the drawer and the export can show the same verifiable links as the modal. The original
 * JSON is kept ([raw]) so a plan saved on the web round-trips unchanged, as with every other selection kind.
 */
@Serializable
data class LayoverPick(
    @SerialName("airport_code") val airportCode: String? = null,
    @SerialName("leg_key") val legKey: String? = null,
    val title: String? = null,
    val summary: String? = null,
    val bullets: LenientStringList = emptyList(),
    val sources: List<LayoverSource> = emptyList(),
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<LayoverPick> {
    override fun withRaw(raw: JsonObject): LayoverPick = copy(raw = raw)

    /** Identity for My Plan dedupe: one layover entry per airport + leg. */
    val dedupeKey: String get() = listOf(airportCode, legKey).joinToString("|")
}
