package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.EmptyJsonObject
import io.github.rupakc.travelplanner.core.model.json.LenientBoolean
import io.github.rupakc.travelplanner.core.model.json.LenientDouble
import io.github.rupakc.travelplanner.core.model.json.LenientInt
import io.github.rupakc.travelplanner.core.model.json.LenientString
import io.github.rupakc.travelplanner.core.model.json.RawBacked
import io.github.rupakc.travelplanner.core.model.json.RawBackedListSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonObject

/** §3.4.14 search itinerary (slots[]; different from the chat itinerary). */
@Serializable
data class ItineraryData(
    val days: List<ItineraryDay> = emptyList(),
    @SerialName("total_estimated_cost_usd") val totalEstimatedCostUsd: LenientDouble = null,
    /** "template" for the client-side fallback itinerary (web `buildClientItinerary`); absent from the server. */
    val source: String? = null,
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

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
)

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
) : SectionData

@Serializable
data class StressFinding(
    val severity: String? = null,
    val category: String? = null,
    @SerialName("day_number") val dayNumber: LenientInt = null,
    val issue: String? = null,
    val suggestion: String? = null,
)

/** A section whose payload could not be decoded at all; the raw JSON is kept. */
data class UndecodedSection(
    val raw: JsonObject,
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData
