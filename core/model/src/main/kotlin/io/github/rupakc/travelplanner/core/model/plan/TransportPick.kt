package io.github.rupakc.travelplanner.core.model.plan

import io.github.rupakc.travelplanner.core.model.json.EmptyJsonObject
import io.github.rupakc.travelplanner.core.model.json.LenientString
import io.github.rupakc.travelplanner.core.model.json.RawBacked
import io.github.rupakc.travelplanner.core.model.section.TransportPrice
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonObject

/**
 * A transport journey option picked into My Plan. The web stores `{from, to, ...option}` under `selections.transport`,
 * so the leg endpoints sit beside the option's own fields. Only the identity fields and [price] are typed; everything
 * else (duration, operators, carbon, booking_url, …) rides along in [raw] so a plan round-trips losslessly with the web.
 * Identity is `from|to|mode|summary` — the same key the "How to get there" card's add button uses.
 */
@Serializable
data class TransportPick(
    val from: String? = null,
    val to: String? = null,
    val mode: String? = null,
    val summary: LenientString = null,
    val price: TransportPrice? = null,
    @SerialName("booking_url") val bookingUrl: String? = null,
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<TransportPick> {
    override fun withRaw(raw: JsonObject): TransportPick = copy(raw = raw)

    /** The dedupe key, matching the section's add payload (`from|to|mode|summary`). */
    val key: String get() = listOf(from.orEmpty(), to.orEmpty(), mode.orEmpty(), summary.orEmpty()).joinToString("|")
}
