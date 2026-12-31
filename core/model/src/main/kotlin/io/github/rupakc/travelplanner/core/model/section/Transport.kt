package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.EmptyJsonObject
import io.github.rupakc.travelplanner.core.model.json.LenientDouble
import io.github.rupakc.travelplanner.core.model.json.LenientInt
import io.github.rupakc.travelplanner.core.model.json.LenientString
import io.github.rupakc.travelplanner.core.model.json.LenientStringList
import io.github.rupakc.travelplanner.core.model.json.RawBacked
import io.github.rupakc.travelplanner.core.model.json.RawBackedListSerializer
import io.github.rupakc.travelplanner.core.model.json.TolerantListSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonObject

/**
 * "How to get there" section (web `TransportSection`). Present only when the search picked a non-flight mode, so an
 * off/older backend never sends it. Every field is optional/lenient (LLM + mixed static/AI output). A journey option
 * is [RawBacked] so My Plan round-trips it losslessly with the web.
 */
@Serializable
data class TransportData(
    val modes: LenientStringList = emptyList(),
    /** `static` (Phase-0 estimate) or `ai`; informational. */
    val source: String? = null,
    val notes: LenientString = null,
    @Serializable(with = TransportLegListSerializer::class) val legs: List<TransportLeg> = emptyList(),
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData {
    /** True when there is at least one journey leg and no error (web `hasTransport`). */
    val hasJourneys: Boolean get() = !isError && legs.isNotEmpty()
}

/** One leg of the journey (from → to) with its options and nearest-station hints. */
@Serializable
data class TransportLeg(
    val from: String? = null,
    val to: String? = null,
    /** Nearest stations keyed by mode (`train`, `bus`); each has `from`/`to` station lists. */
    @SerialName("access_points") val accessPoints: Map<String, TransportAccessEnds> = emptyMap(),
    @Serializable(with = TransportJourneyOptionListSerializer::class) val options: List<TransportJourneyOption> = emptyList(),
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<TransportLeg> {
    override fun withRaw(raw: JsonObject): TransportLeg = copy(raw = raw)
}

object TransportLegListSerializer : RawBackedListSerializer<TransportLeg>(TransportLeg.serializer())

/** The from/to ends of an access-point mode; only station names are rendered (web shows the first of each). */
@Serializable
data class TransportAccessEnds(
    val from: List<Station> = emptyList(),
    val to: List<Station> = emptyList(),
)

/** A rail/bus station near a leg endpoint; tolerant of extra keys (only [name] is shown). */
@Serializable
data class Station(val name: String? = null)

/**
 * One way to travel a leg. [mode] is `train|bus|car|mixed`; [price] is a labelled estimate or a live quote (never an
 * unlabelled guess). [bookingUrl] is surfaced as the "View route" source link in the View-Details sheet (a labelled
 * web search is used when it is absent); any segments ride along in [raw].
 */
@Serializable
data class TransportJourneyOption(
    val mode: String? = null,
    val summary: LenientString = null,
    val duration: LenientString = null,
    @SerialName("duration_minutes") val durationMinutes: LenientInt = null,
    val transfers: LenientInt = null,
    /**
     * Per-hop breakdown of a journey (the "Route" steps in the View-Details sheet); empty for a single-mode direct
     * leg. Tolerantly decoded: a non-array value or a malformed entry yields an empty/shorter list rather than
     * dropping the whole option, so this stays as resilient to odd LLM output as an ignored unknown key was.
     */
    @Serializable(with = TransportSegmentListSerializer::class) val segments: List<TransportSegment> = emptyList(),
    val operators: LenientStringList = emptyList(),
    val price: TransportPrice? = null,
    @SerialName("booking_url") val bookingUrl: String? = null,
    val source: String? = null,
    @SerialName("carbon_kg") val carbonKg: LenientDouble = null,
    @SerialName("carbon_basis") val carbonBasis: String? = null,
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<TransportJourneyOption> {
    override fun withRaw(raw: JsonObject): TransportJourneyOption = copy(raw = raw)
}

object TransportJourneyOptionListSerializer : RawBackedListSerializer<TransportJourneyOption>(TransportJourneyOption.serializer())

/**
 * One hop of a journey option's route — a single [mode] ride from [from] to [to], optionally with the [operator]
 * running it and its [duration]. Every field is optional (LLM output); a segment with no usable text is dropped by
 * the renderer. Extra keys are tolerated.
 */
@Serializable
data class TransportSegment(
    val mode: String? = null,
    val from: String? = null,
    val to: String? = null,
    val operator: String? = null,
    val duration: LenientString = null,
)

object TransportSegmentListSerializer : TolerantListSerializer<TransportSegment>(TransportSegment.serializer())

/**
 * A journey option's price. [per] is `person` or `party`; [basis] is `estimate` or `live`. The money ledger reads
 * these: live → published, estimate → agent; a missing [amount] or non-USD [currency] is unknown, never counted.
 */
@Serializable
data class TransportPrice(
    val amount: LenientDouble = null,
    val currency: String? = null,
    val per: String? = null,
    val basis: String? = null,
)
