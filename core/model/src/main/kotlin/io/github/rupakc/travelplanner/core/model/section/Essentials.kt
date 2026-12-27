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
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** §3.4.8 visa. The static Phase-0 version only has [requirement]. */
@Serializable
data class VisaData(
    val requirement: VisaRequirement? = null,
    val vaccinations: Vaccinations? = null,
    val customs: Customs? = null,
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

@Serializable
data class VisaRequirement(
    /** visa-free | visa-on-arrival | e-visa | visa-required */
    @SerialName("visa_type") val visaType: String? = null,
    @SerialName("max_stay_days") val maxStayDays: LenientInt = null,
    val requirements: LenientStringList = emptyList(),
    @SerialName("processing_time") val processingTime: LenientString = null,
    @SerialName("fee_usd") val feeUsd: LenientDouble = null,
    @SerialName("official_url") val officialUrl: String? = null,
    val confidence: String? = null,
    val notes: LenientString = null,
)

@Serializable
data class Vaccinations(
    val required: LenientStringList = emptyList(),
    val recommended: LenientStringList = emptyList(),
    @SerialName("covid_status") val covidStatus: LenientString = null,
    val notes: LenientString = null,
    @SerialName("source_url") val sourceUrl: String? = null,
)

@Serializable
data class Customs(
    @SerialName("duty_free_allowances") val dutyFreeAllowances: DutyFreeAllowances? = null,
    @SerialName("prohibited_items") val prohibitedItems: LenientStringList = emptyList(),
    @SerialName("declaration_required") val declarationRequired: LenientStringList = emptyList(),
    val notes: LenientString = null,
    @SerialName("source_url") val sourceUrl: String? = null,
)

@Serializable
data class DutyFreeAllowances(
    val alcohol: LenientString = null,
    val tobacco: LenientString = null,
    val currency: LenientString = null,
    val gifts: LenientString = null,
)

/** §3.4.9 SIM / eSIM plans. SIM v2 adds optional [portableWifi] + [starlink] (additive, independent-deploy safe). */
@Serializable
data class SimData(
    @Serializable(with = SimPlanListSerializer::class) val plans: List<SimPlan> = emptyList(),
    @SerialName("portable_wifi") val portableWifi: PortableWifi? = null,
    val starlink: Starlink? = null,
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

/**
 * SIM v2 — portable routers / pocket-WiFi at the destination. Additive and optional: an older backend
 * omits it (then null). Rendered as its own block in the SIM section, never selectable into My Plan.
 */
@Serializable
data class PortableWifi(
    /** Whether portable WiFi is offered at the destination (null when not stated). */
    val available: LenientBoolean = null,
    val items: List<PortableWifiItem> = emptyList(),
    val notes: LenientString = null,
) {
    /** Something worth showing: a real option, or a note explaining availability. */
    val hasContent: Boolean get() = items.any { it.hasContent } || !notes.isNullOrBlank()
}

@Serializable
data class PortableWifiItem(
    val name: String? = null,
    /** rental | purchase */
    val type: String? = null,
    @SerialName("provider_location") val providerLocation: LenientString = null,
    /** Labelled price estimate, e.g. "≈¥900/day". */
    @SerialName("price_info") val priceInfo: LenientString = null,
    val coverage: LenientString = null,
    val device: LenientString = null,
    /** Only a real enriched http(s) URL; the model never writes one, so often null. */
    @SerialName("booking_url") val bookingUrl: String? = null,
    val tips: LenientString = null,
    /** Informational location tags (precise places this option applies), rendered as place chips. */
    val locations: LenientStringList = emptyList(),
    /**
     * SIM v2 (sources) — grounded provenance for this option (official provider page etc.), shown as
     * tappable http/https links. Empty on older backends; malformed entries are skipped.
     */
    @Serializable(with = SimSourceListSerializer::class) val sources: List<SimSource> = emptyList(),
) {
    val hasContent: Boolean
        get() =
            !name.isNullOrBlank() || !providerLocation.isNullOrBlank() || !coverage.isNullOrBlank() ||
                !device.isNullOrBlank() || !priceInfo.isNullOrBlank() || locations.isNotEmpty()
}

/**
 * SIM v2 — whether Starlink is usable at the destination. [available] is `true|false|null`, where null
 * means coverage could not be determined (shown honestly, never guessed). [asOf] is always carried
 * because coverage changes. Additive and optional: an older backend omits the whole object (then null).
 */
@Serializable
data class Starlink(
    val available: LenientBoolean = null,
    /** The Starlink service that applies, e.g. "Roam" / "Mini". */
    val service: LenientString = null,
    /** Informational location tags (precise countries/regions where it is available). */
    val locations: LenientStringList = emptyList(),
    val notes: LenientString = null,
    /** The as-of year of the coverage claim (coverage changes). */
    @SerialName("as_of") val asOf: LenientString = null,
    /**
     * SIM v2 (sources) — grounded provenance for the availability/coverage claim (e.g. the Starlink
     * availability/coverage map), shown as tappable http/https links. Empty on older backends.
     */
    @Serializable(with = SimSourceListSerializer::class) val sources: List<SimSource> = emptyList(),
) {
    val hasContent: Boolean
        get() =
            available != null || !service.isNullOrBlank() || locations.isNotEmpty() ||
                !notes.isNullOrBlank() || !asOf.isNullOrBlank()
}

/**
 * SIM v2 — a grounded source behind a connectivity claim (a portable-WiFi option or the Starlink block),
 * shown as a tappable http/https link. Mirrors the transfer/layover source shape ({title,url,publisher,as_of})
 * on the wire, kept SIM-local so this module does not couple connectivity to the transfer models. Additive and
 * optional: absent on older backends; the UI drops any entry whose [url] is not http(s).
 */
@Serializable
data class SimSource(
    val title: String? = null,
    val url: String? = null,
    val publisher: LenientString = null,
    @SerialName("as_of") val asOf: LenientString = null,
)

object SimSourceListSerializer : TolerantListSerializer<SimSource>(SimSource.serializer())

@Serializable
data class SimPlan(
    val provider: String? = null,
    @SerialName("plan_name") val planName: String? = null,
    @SerialName("data_gb") val dataGb: LenientString = null,
    @SerialName("validity_days") val validityDays: LenientInt = null,
    @SerialName("price_usd") val priceUsd: LenientDouble = null,
    @SerialName("purchase_location") val purchaseLocation: LenientString = null,
    val url: String? = null,
    val snippet: String? = null,
    @SerialName("network_quality") val networkQuality: NetworkQuality? = null,
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<SimPlan> {
    override fun withRaw(raw: JsonObject): SimPlan = copy(raw = raw)
}

@Serializable
data class NetworkQuality(
    val speed: LenientString = null,
    /** excellent | good | moderate | … */
    @SerialName("coverage_rating") val coverageRating: String? = null,
    @SerialName("coverage_description") val coverageDescription: String? = null,
)

object SimPlanListSerializer : RawBackedListSerializer<SimPlan>(SimPlan.serializer())

/** §3.4.10 tips. */
@Serializable
data class TipsData(
    @Serializable(with = TipListSerializer::class) val tips: List<Tip> = emptyList(),
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

@Serializable
data class Tip(
    val title: String? = null,
    val body: String? = null,
    val category: String? = null,
    val severity: String? = null,
    @SerialName("source_url") val sourceUrl: String? = null,
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<Tip> {
    override fun withRaw(raw: JsonObject): Tip = copy(raw = raw)
}

object TipListSerializer : RawBackedListSerializer<Tip>(Tip.serializer())

/** §3.4.11 emergency card. Multi-city uses [cities] with the same keys per city. */
@Serializable
data class EmergencyCardData(
    @SerialName("emergency_numbers") val emergencyNumbers: EmergencyNumbers? = null,
    val embassy: Embassy? = null,
    val hospitals: List<Hospital> = emptyList(),
    @SerialName("local_phrases") val localPhrases: List<LocalPhrase> = emptyList(),
    @SerialName("local_laws") val localLaws: List<LocalLaw> = emptyList(),
    @SerialName("home_country_note") val homeCountryNote: LenientString = null,
    /**
     * Per-number checks (C3 #13), a sibling of [emergencyNumbers] (that is where the backend
     * puts it — see `emergency_verification.py`), keyed by number name (`police`, `ambulance`,
     * `fire`, `tourist_police`, `general`, `embassy`); each value a list of checks or
     * `{status, verifiers|checks}`. Kept raw: read with [numberVerification].
     */
    @SerialName("verified_by") val verifiedBy: JsonElement? = null,
    val cities: List<EmergencyCity> = emptyList(),
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData {
    /** The checks for one number key as an [ItemVerification], or null when absent/unusable. */
    fun numberVerification(key: String): ItemVerification? = numberVerificationOf((verifiedBy as? JsonObject)?.get(key))
}

@Serializable
data class EmergencyCity(
    val city: String? = null,
    @SerialName("emergency_numbers") val emergencyNumbers: EmergencyNumbers? = null,
    val embassy: Embassy? = null,
    val hospitals: List<Hospital> = emptyList(),
    @SerialName("local_phrases") val localPhrases: List<LocalPhrase> = emptyList(),
    @SerialName("local_laws") val localLaws: List<LocalLaw> = emptyList(),
    @SerialName("home_country_note") val homeCountryNote: LenientString = null,
    /** Per-number checks for this city, a sibling of [emergencyNumbers] (see [EmergencyCardData.verifiedBy]). */
    @SerialName("verified_by") val verifiedBy: JsonElement? = null,
) {
    /** The checks for one number key as an [ItemVerification], or null when absent/unusable. */
    fun numberVerification(key: String): ItemVerification? = numberVerificationOf((verifiedBy as? JsonObject)?.get(key))
}

@Serializable
data class EmergencyNumbers(
    val police: LenientString = null,
    val ambulance: LenientString = null,
    val fire: LenientString = null,
    @SerialName("tourist_police") val touristPolice: LenientString = null,
)

@Serializable
data class Embassy(
    val name: String? = null,
    val address: String? = null,
    val phone: LenientString = null,
    @SerialName("emergency_after_hours") val emergencyAfterHours: LenientString = null,
    val website: String? = null,
    val hours: LenientString = null,
    val note: LenientString = null,
)

@Serializable
data class Hospital(
    val name: String? = null,
    val phone: LenientString = null,
    val address: String? = null,
    val notes: LenientString = null,
)

@Serializable
data class LocalPhrase(val english: String? = null, val local: String? = null, val phonetic: String? = null)

@Serializable
data class LocalLaw(
    val law: String? = null,
    val detail: String? = null,
    /** critical | warning */
    val severity: String? = null,
)

/** §3.4.12 getting around. v2 adds additive [rentalCars] + [airportTransfers] (older backends omit both). */
@Serializable
data class GettingAroundData(
    @Serializable(with = TransportOptionListSerializer::class) val options: List<TransportOption> = emptyList(),
    /** Renting a car at the destination: practicality, provider desks and driving notes. Null when the backend omits it. */
    @SerialName("rental_cars") val rentalCars: RentalCars? = null,
    /** Airport↔city-center transfer options, one entry per relevant airport; both directions covered via each entry's note. */
    @Serializable(with = AirportTransferListSerializer::class)
    @SerialName("airport_transfers") val airportTransfers: List<AirportTransfer> = emptyList(),
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

@Serializable
data class TransportOption(
    val name: String? = null,
    val type: String? = null,
    /** intra_city | inter_city */
    val scope: String? = null,
    val description: String? = null,
    val coverage: LenientString = null,
    @SerialName("price_info") val priceInfo: LenientString = null,
    @SerialName("operating_hours") val operatingHours: LenientString = null,
    val tips: LenientString = null,
    @SerialName("booking_url") val bookingUrl: String? = null,
    @SerialName("tourist_pass") val touristPass: LenientString = null,
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<TransportOption> {
    override fun withRaw(raw: JsonObject): TransportOption = copy(raw = raw)
}

object TransportOptionListSerializer : RawBackedListSerializer<TransportOption>(TransportOption.serializer())

/**
 * Getting Around v2 — Rental Cars. [available] says whether renting is practical at the destination
 * (false + a [notes] reason is a valid "don't bother" answer); [items] are provider desks; [notes]
 * carries driving-side/tolls/parking/fuel/seasonal rules. v2.1: each desk is addable to My Plan via the
 * existing `selections.getting_around` path (the UI maps it to a [TransportOption]); the wire shape is unchanged.
 */
@Serializable
data class RentalCars(
    val available: LenientBoolean = null,
    @Serializable(with = RentalCarItemListSerializer::class) val items: List<RentalCarItem> = emptyList(),
    val notes: LenientString = null,
)

@Serializable
data class RentalCarItem(
    val name: String? = null,
    val location: LenientString = null,
    @SerialName("price_info") val priceInfo: LenientString = null,
    val requirements: LenientString = null,
    /** Only a real enriched http(s) URL; the model never writes this (null otherwise). */
    @SerialName("booking_url") val bookingUrl: String? = null,
    val tips: LenientString = null,
) {
    /** True once this item carries anything worth rendering (an empty object is dropped by the UI). */
    val hasContent: Boolean
        get() =
            !name.isNullOrBlank() || !location.isNullOrBlank() || !priceInfo.isNullOrBlank() ||
                !requirements.isNullOrBlank() || !tips.isNullOrBlank() || !bookingUrl.isNullOrBlank()
}

/**
 * Getting Around v2 — one airport's transfer options to/from the city center. Both directions are
 * covered: [options] are listed once and [notes] states they run in reverse plus any asymmetries.
 * Multi-airport/multi-city produces one entry per airport. v2.1: each option is addable to My Plan via the
 * existing `selections.getting_around` path (the UI maps it to an airport-qualified [TransportOption]).
 */
@Serializable
data class AirportTransfer(
    val airport: String? = null,
    @SerialName("airport_name") val airportName: String? = null,
    @Serializable(with = TransferOptionListSerializer::class) val options: List<TransferOption> = emptyList(),
    val notes: LenientString = null,
) {
    /** A human title: the airport name, its code, both, or null when neither is present. */
    val title: String?
        get() =
            when {
                !airportName.isNullOrBlank() && !airport.isNullOrBlank() -> "$airportName ($airport)"
                !airportName.isNullOrBlank() -> airportName
                !airport.isNullOrBlank() -> airport
                else -> null
            }
}

@Serializable
data class TransferOption(
    /** train | metro | bus | shuttle | taxi | rideshare | ferry (others tolerated). */
    val mode: String? = null,
    val name: String? = null,
    val duration: LenientString = null,
    @SerialName("price_info") val priceInfo: LenientString = null,
    val frequency: LenientString = null,
    val hours: LenientString = null,
    @SerialName("how_to") val howTo: LenientString = null,
    /** Only a real enriched http(s) URL; the model never writes this (null otherwise). */
    @SerialName("booking_url") val bookingUrl: String? = null,
    /**
     * Getting Around v2.1 — grounded provenance for the availability/schedule claim. Mirrors the layover
     * source shape ({title,url,publisher,as_of}). Empty on older backends; malformed entries are skipped.
     */
    @Serializable(with = TransferSourceListSerializer::class) val sources: List<TransferSource> = emptyList(),
    /** Getting Around v2.1 — grounded operator contact. Absent on older backends. */
    val contact: TransferContact? = null,
)

/**
 * Getting Around v2.1 — a grounded source behind a transfer option's availability/schedule claim, shown as a
 * tappable http/https link. Kept getting-around-local (byte-identical to the layover source shape on the wire)
 * so this module does not couple to the layover search models.
 */
@Serializable
data class TransferSource(
    val title: String? = null,
    val url: String? = null,
    val publisher: String? = null,
    @SerialName("as_of") val asOf: String? = null,
)

/**
 * Getting Around v2.1 — grounded contact for a transfer operator. [website] is the operator's official site
 * (grounded/verified via search, like [TransferOption.bookingUrl]); [phone]/[email] are present ONLY when the
 * backend grounded them from a cited source and are null otherwise — the model never fabricates them.
 */
@Serializable
data class TransferContact(
    val website: String? = null,
    val phone: LenientString = null,
    val email: LenientString = null,
)

object RentalCarItemListSerializer : TolerantListSerializer<RentalCarItem>(RentalCarItem.serializer())

object AirportTransferListSerializer : TolerantListSerializer<AirportTransfer>(AirportTransfer.serializer())

object TransferOptionListSerializer : TolerantListSerializer<TransferOption>(TransferOption.serializer())

object TransferSourceListSerializer : TolerantListSerializer<TransferSource>(TransferSource.serializer())

/** §3.4.13 forex. */
@Serializable
data class ForexData(
    @SerialName("local_currency") val localCurrency: LocalCurrency? = null,
    @SerialName("exchange_rates") val exchangeRates: List<ExchangeRate> = emptyList(),
    @SerialName("exchange_locations") val exchangeLocations: List<ExchangeLocation> = emptyList(),
    @SerialName("card_acceptance") val cardAcceptance: CardAcceptance? = null,
    @SerialName("cash_advice") val cashAdvice: CashAdvice? = null,
    @SerialName("atm_info") val atmInfo: AtmInfo? = null,
    val tipping: Tipping? = null,
    @SerialName("money_tips") val moneyTips: List<MoneyTip> = emptyList(),
    @SerialName("source_urls") val sourceUrls: LenientStringList = emptyList(),
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

@Serializable
data class LocalCurrency(val name: String? = null, val code: String? = null, val symbol: String? = null)

@Serializable
data class ExchangeRate(
    @SerialName("from_currency") val fromCurrency: String? = null,
    @SerialName("to_currency") val toCurrency: String? = null,
    val rate: LenientDouble = null,
    val description: String? = null,
    val trend: LenientString = null,
)

@Serializable
data class ExchangeLocation(
    val type: String? = null,
    val name: String? = null,
    val description: String? = null,
    val rating: LenientString = null,
    val fees: LenientString = null,
    val tip: LenientString = null,
)

@Serializable
data class CardAcceptance(
    @SerialName("visa_mastercard") val visaMastercard: LenientString = null,
    val amex: LenientString = null,
    val contactless: LenientString = null,
    @SerialName("digital_wallets") val digitalWallets: LenientString = null,
    val surcharges: LenientString = null,
)

@Serializable
data class CashAdvice(
    /** high | medium | low */
    @SerialName("cash_dependency") val cashDependency: String? = null,
    val recommendation: LenientString = null,
    val denominations: LenientString = null,
    @SerialName("bring_usd_eur") val bringUsdEur: LenientString = null,
)

@Serializable
data class AtmInfo(
    val availability: LenientString = null,
    val networks: LenientString = null,
    @SerialName("withdrawal_limit") val withdrawalLimit: LenientString = null,
    val fees: LenientString = null,
    @SerialName("best_option") val bestOption: LenientString = null,
)

@Serializable
data class Tipping(val expected: LenientBoolean = null, val description: String? = null)

@Serializable
data class MoneyTip(val title: String? = null, val body: String? = null)
