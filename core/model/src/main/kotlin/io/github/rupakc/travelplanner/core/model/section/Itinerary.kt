package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.EmptyJsonObject
import io.github.rupakc.travelplanner.core.model.json.LenientBoolean
import io.github.rupakc.travelplanner.core.model.json.LenientDouble
import io.github.rupakc.travelplanner.core.model.json.LenientInt
import io.github.rupakc.travelplanner.core.model.json.LenientString
import io.github.rupakc.travelplanner.core.model.json.RawBacked
import io.github.rupakc.travelplanner.core.model.json.RawBackedListSerializer
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject

/** §3.4.14 search itinerary (slots[]; different from the chat itinerary). */
@Serializable
data class ItineraryData(
    val days: List<ItineraryDay> = emptyList(),
    @SerialName("total_estimated_cost_usd") val totalEstimatedCostUsd: LenientDouble = null,
    /** Sum of the days' [ItineraryDay.carbon] kg CO2e (estimate; additive, absent on an older backend). */
    @SerialName("carbon_total_kg") val carbonTotalKg: LenientDouble = null,
    /** "template" for the client-side fallback itinerary (web `buildClientItinerary`); absent from the server. */
    val source: String? = null,
    override val error: String? = null,
    override val verification: Verification? = null,
    /** "placeholder" on the server's own template itinerary: its slot costs are fixed fillers, never shown or counted as a cost. */
    @SerialName("price_basis") val priceBasis: String? = null,
) : SectionData {
    /** True when the slot costs are a template's fixed fillers, from this app ([source]) or the server ([priceBasis]). */
    val hasPlaceholderCosts: Boolean get() = source == "template" || priceBasis == "placeholder"
}

@Serializable
data class ItineraryDay(
    @SerialName("day_number") val dayNumber: LenientInt = null,
    val date: String? = null,
    val theme: String? = null,
    val city: String? = null,
    @Serializable(with = ItinerarySlotListSerializer::class) val slots: List<ItinerarySlot> = emptyList(),
    @SerialName("daily_estimated_cost_usd") val dailyEstimatedCostUsd: LenientDouble = null,
    /** Places from an imported link that could not be scheduled (`services/must_include.py`). */
    @SerialName("link_extras") val linkExtras: List<LinkExtra> = emptyList(),
    /** Estimated daily footprint (`services/carbon_daily.py`, additive); null on an older backend or when unreadable. */
    @Serializable(with = DayCarbonOrNull::class) val carbon: DayCarbon? = null,
)

/**
 * A day's `carbon`: `{kg, breakdown: {transport, activities, stay, flights}, method: "estimate", basis}`. Deterministic
 * server estimate from the published factors; [kg] is kg CO2e for the whole party that day.
 */
@Serializable
data class DayCarbon(
    val kg: LenientDouble = null,
    val breakdown: Map<String, LenientDouble> = emptyMap(),
    val method: LenientString = null,
    val basis: LenientString = null,
)

/** A [DayCarbon] when the value is an object that decodes, else null, so an odd `carbon` never fails the whole day. */
object DayCarbonOrNull : KSerializer<DayCarbon?> {
    private val delegate = DayCarbon.serializer()
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): DayCarbon? {
        if (decoder !is JsonDecoder) return delegate.deserialize(decoder)
        val obj = decoder.decodeJsonElement() as? JsonObject ?: return null
        return runCatching { decoder.json.decodeFromJsonElement(delegate, obj) }.getOrNull()
    }

    override fun serialize(encoder: Encoder, value: DayCarbon?) {
        if (value == null) encoder.encodeNull() else encoder.encodeSerializableValue(delegate, value)
    }
}

/** One `link_extras` entry: `{name, note, quote}`. */
@Serializable
data class LinkExtra(val name: String? = null, val note: LenientString = null, val quote: LenientString = null)

/**
 * One itinerary slot. Also the element of `selections.itinerary_slots`, where
 * the web adds [key] (`"<day>-<time_of_day>"`), [dayNumber] and [date].
 */
@Serializable
data class ItinerarySlot(
    /** morning | afternoon | evening */
    @SerialName("time_of_day") val timeOfDay: String? = null,
    val activity: String? = null,
    val location: String? = null,
    val city: String? = null,
    val lat: LenientDouble = null,
    val lng: LenientDouble = null,
    @SerialName("duration_hours") val durationHours: LenientDouble = null,
    val notes: LenientString = null,
    @SerialName("estimated_cost_usd") val estimatedCostUsd: LenientDouble = null,
    @SerialName("from_link") val fromLink: LenientBoolean = null,
    @SerialName("link_quote") val linkQuote: String? = null,
    @SerialName("link_note") val linkNote: LenientString = null,
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("end_time") val endTime: String? = null,
    val key: String? = null,
    @SerialName("day_number") val dayNumber: LenientInt = null,
    val date: String? = null,
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<ItinerarySlot> {
    override fun withRaw(raw: JsonObject): ItinerarySlot = copy(raw = raw)

    companion object {
        /** Web slot identity: `"<day_number>-<time_of_day>"`, e.g. "1-morning". */
        fun slotKey(dayNumber: Int, timeOfDay: String): String = "$dayNumber-$timeOfDay"
    }
}

object ItinerarySlotListSerializer : RawBackedListSerializer<ItinerarySlot>(ItinerarySlot.serializer())

/** §3.4.15 packing list (`source` may be "static" for the template fallback). */
@Serializable
data class PackingListData(
    val categories: List<PackingCategory> = emptyList(),
    @SerialName("luggage_note") val luggageNote: LenientString = null,
    @SerialName("total_items") val totalItems: LenientInt = null,
    /** Baggage check-in / carry-on guidance for the destinations and airlines (null on old backends). */
    val baggage: PackingBaggage? = null,
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

/**
 * General baggage guidance shown above the packing list: typical [carryOn] and [checked] allowances,
 * free-text [notes], and the [airlines] the guidance is based on. Always presented as guidance to
 * confirm with the airline — never as a verified allowance.
 */
@Serializable
data class PackingBaggage(
    @SerialName("carry_on") val carryOn: String? = null,
    val checked: String? = null,
    val notes: List<String> = emptyList(),
    val airlines: List<String> = emptyList(),
    /**
     * Verified, real baggage-policy links the backend attached deterministically (null/empty on
     * old backends). Never model-invented: render only what the API provides, each via a Custom Tab.
     */
    val sources: List<BaggageSource> = emptyList(),
) {
    /** True when at least one field is present (nothing to render otherwise). */
    val hasContent: Boolean
        get() =
            !carryOn.isNullOrBlank() || !checked.isNullOrBlank() ||
                notes.any { it.isNotBlank() } || airlines.any { it.isNotBlank() } || validSources.isNotEmpty()

    /** Sources with a usable http/https URL — the only ones that may be shown as links. */
    val validSources: List<BaggageSource>
        get() = sources.filter { it.isLinkable }
}

/** One verified baggage-policy source: a tappable [label] opening [url], tagged airline vs authority. */
@Serializable
data class BaggageSource(
    val label: String? = null,
    val url: String? = null,
    /** airline | authority */
    val kind: String? = null,
) {
    /** True when the URL is a real http/https link safe to open in a Custom Tab. */
    val isLinkable: Boolean
        get() = !label.isNullOrBlank() && url?.let { it.startsWith("http://") || it.startsWith("https://") } == true
}

@Serializable
data class PackingCategory(
    val name: String? = null,
    /** An emoji. */
    val icon: String? = null,
    @SerialName("weather_note") val weatherNote: LenientString = null,
    val items: List<PackingItem> = emptyList(),
)

@Serializable
data class PackingItem(val item: String? = null, val essential: LenientBoolean = null, val note: LenientString = null)

/** §3.4.16 trip health check (stress test). */
@Serializable
data class StressTestData(
    /** green | amber | red */
    val overall: String? = null,
    val summary: String? = null,
    val score: LenientInt = null,
    val findings: List<StressFinding> = emptyList(),
    override val error: String? = null,
    override val verification: Verification? = null,
    /**
     * High findings the backend's adversarial itinerary loop already fixed (web Trip Optimization "Resolved
     * automatically"). Null = an older backend (no loop): every finding is shown as before; a list (possibly empty) =
     * [findings] hold only medium/low ones plus any high one marked [StressFinding.unresolved].
     */
    val mitigated: List<MitigatedFinding>? = null,
    /** Plan versions audited by the loop (1 = no revision); null on an older backend. */
    val iterations: LenientInt = null,
    /** Accepted revisions; null on an older backend. */
    val revisions: LenientInt = null,
    /**
     * The rule-based budget check (arithmetic on the server's money ledger, never the agent's); null without a budget
     * on the request, on an older backend, or when the checks are off.
     */
    @SerialName("budget_check") val budgetCheck: BudgetCheck? = null,
    /** Revision rounds the review loop ran; null on an older backend. */
    val rounds: LenientInt = null,
    /** Revision rounds the review loop may run (`ITINERARY_MAX_REVISIONS`); null on an older backend. */
    @SerialName("max_rounds") val maxRounds: LenientInt = null,
    /**
     * The review loop's own account of how it ended: true when no high finding the itinerary can fix is left
     * (advisories may remain), false when one is still open. Null = an older backend, which says neither.
     */
    val resolved: LenientBoolean = null,
) : SectionData

/**
 * `stress_test.budget_check`: how the plan stands against the budget, every amount for the whole party.
 * [verdict] is `over`, `may_be_over`, `cannot_tell`, `within` or `depends`; [lo]..[hi] is the range from the
 * cheapest to the dearest options (null when nothing has a price).
 */
@Serializable
data class BudgetCheck(
    val verdict: LenientString = null,
    val limit: LenientDouble = null,
    val lo: LenientDouble = null,
    val hi: LenientDouble = null,
    val unknown: LenientInt = null,
    /** Which parts have no price, so the sentence can name them; empty on an older backend. */
    @SerialName("unknown_parts") val unknownParts: List<BudgetPart> = emptyList(),
)

/**
 * A part of the trip the budget check could not price: [kind] `flight`, `hotel` or `itinerary`, the ledger's
 * [reason] (`no_hotel`, `no_price`, `no_dates`, `no_results`, ...) and, for a city's stay on a multi-city trip,
 * its [city] ("Rome, Italy") with [stop] and [visit].
 */
@Serializable
data class BudgetPart(
    val kind: LenientString = null,
    val reason: LenientString = null,
    val city: LenientString = null,
    /** The stay's place in `destinations` (from 0), and which visit to its city it is (from 1; only when the trip comes to that city more than once). */
    val stop: LenientInt = null,
    val visit: LenientInt = null,
)

@Serializable
data class StressFinding(
    val severity: String? = null,
    val category: String? = null,
    @SerialName("day_number") val dayNumber: LenientInt = null,
    val issue: String? = null,
    val suggestion: String? = null,
    /** Stable kebab-case slug (`<category>-<what>[-day-N]`); null on an older backend. */
    val id: String? = null,
    /** Short headline (≤ 80 chars); null on an older backend. */
    val title: String? = null,
    /** Full explanation (same text as [issue] on the new backend). */
    val detail: String? = null,
    /** A high finding the itinerary loop could not fix; null/false otherwise. */
    val unresolved: LenientBoolean = null,
    /** `agent` (the reviewing agent) or `engine` (a rule-based check); null on an older backend. */
    val origin: LenientString = null,
    /** Stable code of a rule-based finding (`over_budget`), with [certainty] (`clashes` / `may_clash`) and [params]. */
    val code: LenientString = null,
    val certainty: LenientString = null,
    val params: JsonObject? = null,
    /**
     * A high finding that no change to the itinerary fixes (a visa deadline, a storm season): only the traveller
     * can act on it. Shown as a sentence with what to do, never as a risk in the plan; null/false otherwise.
     */
    val advisory: LenientBoolean = null,
)

/** A high finding fixed by the itinerary loop (`stress_test.mitigated[]`). */
@Serializable
data class MitigatedFinding(
    val id: String? = null,
    val title: String? = null,
    val severity: String? = null,
    /** One sentence: what changed in the plan. */
    val resolution: String? = null,
    /** Set when a rule, not the model, made the change: the fields to say it in the reader's language. */
    val fix: MitigatedFix? = null,
)

/**
 * `stress_test.mitigated[].fix`: a rule-based change to the itinerary. [code] is `moved`, `swapped` or `removed`;
 * [activity] left day [fromDay] (for [toDay], changing places with [withActivity] when swapped).
 */
@Serializable
data class MitigatedFix(
    val code: LenientString = null,
    val activity: LenientString = null,
    @SerialName("with_activity") val withActivity: LenientString = null,
    @SerialName("from_day") val fromDay: LenientInt = null,
    @SerialName("to_day") val toDay: LenientInt = null,
)

/** A section whose payload could not be decoded at all; the raw JSON is kept. */
data class UndecodedSection(
    val raw: JsonObject,
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData
