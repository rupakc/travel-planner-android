package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.EmptyJsonObject
import io.github.rupakc.travelplanner.core.model.json.LenientBoolean
import io.github.rupakc.travelplanner.core.model.json.LenientDouble
import io.github.rupakc.travelplanner.core.model.json.LenientInt
import io.github.rupakc.travelplanner.core.model.json.LenientString
import io.github.rupakc.travelplanner.core.model.json.LenientStringList
import io.github.rupakc.travelplanner.core.model.json.RawBacked
import io.github.rupakc.travelplanner.core.model.json.RawBackedListSerializer
import io.github.rupakc.travelplanner.core.model.json.TolerantListSerializer
import io.github.rupakc.travelplanner.core.model.json.lenientString
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject

/**
 * §3.4.x insurance. Destination-specific travel-insurance options for the trip, ranked best-first by
 * the backend (most relevant/personalized plan first). Additive and optional: an older backend never
 * sends this section (it is left out of the progress count and shown only when it has plans). Every
 * field is nullable/defaulted (LLM output); numbers that may arrive as strings use the `Lenient*`
 * types so an unparseable value becomes null, never an invented 0.
 */
@Serializable
data class InsuranceData(
    @SerialName("results")
    @Serializable(with = InsurancePlanListSerializer::class) val results: List<InsurancePlan> = emptyList(),
    val notes: String? = null,
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

/**
 * One ranked travel-insurance plan. [relevanceScore] is the backend's personalization match (higher =
 * a better fit for the itinerary/destination/preferences); the list already arrives best-first, so the
 * UI keeps that order. [raw] round-trips the original JSON losslessly into My Plan (api-contract §5).
 */
@Serializable
data class InsurancePlan(
    val name: String? = null,
    val provider: String? = null,
    @SerialName("plan_type") val planType: String? = null,
    val description: String? = null,
    /** Labelled price estimate as sent, e.g. "≈$48 for the trip" / "from $4.20/day". */
    @SerialName("price_info") val priceInfo: LenientString = null,
    @SerialName("price_usd") val priceUsd: LenientDouble = null,
    val currency: LenientString = null,
    /** Coverage area → amount/limit (e.g. "medical" → "$100,000"); tolerant of numeric values. */
    @Serializable(with = InsuranceCoverageSerializer::class) val coverage: Map<String, String> = emptyMap(),
    @SerialName("coverage_highlights") val coverageHighlights: LenientStringList = emptyList(),
    val deductible: LenientString = null,
    val inclusions: LenientStringList = emptyList(),
    val exclusions: LenientStringList = emptyList(),
    @SerialName("family_coverage") val familyCoverage: LenientBoolean = null,
    @SerialName("senior_coverage") val seniorCoverage: LenientBoolean = null,
    @SerialName("ease_of_use") val easeOfUse: LenientString = null,
    val reputation: LenientString = null,
    val rating: LenientDouble = null,
    @SerialName("review_count") val reviewCount: LenientInt = null,
    @SerialName("relevance_score") val relevanceScore: LenientDouble = null,
    /** Only a real enriched http(s) URL to book the plan; the model never fabricates one (often null). */
    @SerialName("booking_url") val bookingUrl: String? = null,
    /** A page to explore the plan further (http(s) only); null otherwise. */
    @SerialName("info_url") val infoUrl: String? = null,
    /**
     * Grounded provenance for the plan's claims (provider page, review aggregator, …), shown as tappable
     * http/https links. Empty on older backends; malformed entries are skipped.
     */
    @Serializable(with = InsuranceSourceListSerializer::class) val sources: List<InsuranceSource> = emptyList(),
    /** Grounded provider contact. Absent on older backends; phone/email present only when grounded. */
    val contact: InsuranceContact? = null,
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<InsurancePlan> {
    override fun withRaw(raw: JsonObject): InsurancePlan = copy(raw = raw)
}

object InsurancePlanListSerializer : RawBackedListSerializer<InsurancePlan>(InsurancePlan.serializer())

/**
 * A grounded source behind an insurance plan's claim (the provider's page, a review aggregator), shown as a
 * tappable http/https link. Mirrors the SIM/transfer source shape ({title,url,publisher,as_of}) on the wire,
 * kept insurance-local so this module stays decoupled. Additive/optional; the UI drops any non-http [url].
 */
@Serializable
data class InsuranceSource(
    val title: String? = null,
    val url: String? = null,
    val publisher: LenientString = null,
    @SerialName("as_of") val asOf: LenientString = null,
)

object InsuranceSourceListSerializer : TolerantListSerializer<InsuranceSource>(InsuranceSource.serializer())

/**
 * Grounded contact for an insurance provider. [website] is the provider's official site (grounded/verified via
 * search, like [InsurancePlan.bookingUrl]); [phone]/[email] are present ONLY when the backend grounded them from
 * a cited source and are null otherwise — the model never fabricates them.
 */
@Serializable
data class InsuranceContact(
    val website: String? = null,
    val phone: LenientString = null,
    val email: LenientString = null,
)

/**
 * Tolerant decoder for the `coverage` map: keys map to a short amount/limit string. Values that arrive as
 * numbers or booleans are coerced to their string form (via [lenientString]); a value coercion cannot repair
 * (an object/array) is dropped rather than dropping the whole plan. Older/absent → empty map. Encodes plainly.
 */
object InsuranceCoverageSerializer : KSerializer<Map<String, String>> {
    private val delegate = MapSerializer(String.serializer(), String.serializer())
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): Map<String, String> {
        val json = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        val obj = json.decodeJsonElement() as? JsonObject ?: return emptyMap()
        return obj.mapNotNull { (key, value) -> lenientString(value)?.takeIf { it.isNotBlank() }?.let { key to it } }.toMap()
    }

    override fun serialize(encoder: Encoder, value: Map<String, String>) = delegate.serialize(encoder, value)
}
