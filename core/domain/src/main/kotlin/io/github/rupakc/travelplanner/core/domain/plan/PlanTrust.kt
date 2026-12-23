package io.github.rupakc.travelplanner.core.domain.plan

import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.section.ItemVerification
import io.github.rupakc.travelplanner.core.model.section.Verification
import io.github.rupakc.travelplanner.core.model.section.VerificationLevel
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/*
 * Trust/verification tally for a My Plan — port of `frontend/src/utils/planTrust.js` (`computePlanTrust`).
 * Pure and defensive: every bucket may be empty, items may miss fields, and the per-item verification may be
 * absent or malformed. Never throws, never invents data.
 *
 * Signals come from the same evidence the backend attaches to each item:
 *   verification.isVerified                two different websites confirm it: the only "independently confirmed"
 *   flight live_fare == true               a live SerpAPI fare, not an estimate (flights only)
 *   link_verified == true                  the listing was found online (hotels / activities / places / events)
 *
 * Hotel/activity prices are always AI estimates; a flight price is an estimate unless it has a live fare;
 * places/events carry no price.
 */

/** The official-source facts that back whole sections (visa / emergency card / forex). */
data class OfficialFacts(
    val visa: Boolean = false,
    val emergency: Boolean = false,
    val forex: Boolean = false,
) {
    /** At least one official-source fact (web `anyOfficial`). */
    val any: Boolean get() = visa || emergency || forex

    /** Both facts named by "Visa & emergency info from official sources"; one of them is not enough. */
    val visaAndEmergency: Boolean get() = visa && emergency
}

/** Result of [computePlanTrust]; counts across the plan's verifiable items. */
data class PlanTrust(
    val total: Int = 0,
    val confirmed: Int = 0,
    val verified: Int = 0,
    val official: Int = 0,
    val live: Int = 0,
    val foundOnline: Int = 0,
    val estimatedPrices: Int = 0,
    val officialFacts: OfficialFacts = OfficialFacts(),
)

private enum class TrustKind { FLIGHT, HOTEL, ACTIVITY, PLACE, EVENT }

/** One verifiable selected item, reduced to the flags the tally reads. */
private data class Verifiable(
    val verification: ItemVerification?,
    val kind: TrustKind,
    val liveFare: Boolean,
    val linkVerified: Boolean,
)

private fun rawLinkVerified(raw: JsonObject): Boolean = (raw["link_verified"] as? JsonPrimitive)?.booleanOrNull == true

/** An official fact backs a whole section (web `sectionIsOfficial`), judged by the current rules. */
private fun sectionIsOfficial(sections: JsonObject?, key: String): Boolean {
    val section = sections?.get(key) as? JsonObject ?: return false
    val verification = section["verification"] as? JsonObject ?: return false
    return Verification.isOfficial(
        rules = (verification["rules"] as? JsonPrimitive)?.intOrNull,
        authority = (verification["authority"] as? JsonPrimitive)?.contentOrNull,
        pending = (verification["pending"] as? JsonPrimitive)?.booleanOrNull,
    )
}

private fun officialFactsOf(sections: JsonObject?): OfficialFacts =
    OfficialFacts(
        visa = sectionIsOfficial(sections, "visa"),
        emergency = sectionIsOfficial(sections, "emergency_card"),
        forex = sectionIsOfficial(sections, "forex"),
    )

/**
 * Tally the verification/trust signals across a plan's selectable items (web `computePlanTrust`).
 *
 * @param selections the My Plan selections (null → an empty tally, still with [sections]' official facts).
 * @param sections   the search results keyed by section name (Android `searchData`), read for the official-source
 *                   facts on `visa` / `emergency_card` / `forex`; null when unavailable.
 *
 * Android stores a single (non-multi-city) flight in `selections.flight` and multi-city legs in
 * `selections.flights`; both feed the flights bucket here so the tally matches the cost breakdown and the web's
 * effective behaviour (the web keeps the single flight in its `flights` array).
 */
fun computePlanTrust(selections: PlanSelections?, sections: JsonObject? = null): PlanTrust {
    val officialFacts = officialFactsOf(sections)
    if (selections == null) return PlanTrust(officialFacts = officialFacts)

    val items =
        buildList {
            (listOfNotNull(selections.flight) + selections.flights).forEach {
                add(Verifiable(it.verification, TrustKind.FLIGHT, it.liveFare == true, rawLinkVerified(it.raw)))
            }
            selections.hotel?.let { add(Verifiable(null, TrustKind.HOTEL, liveFare = false, linkVerified = it.linkVerified == true)) }
            selections.activities.forEach { add(Verifiable(it.verification, TrustKind.ACTIVITY, liveFare = false, rawLinkVerified(it.raw))) }
            selections.placesToSee.forEach { add(Verifiable(it.verification, TrustKind.PLACE, liveFare = false, rawLinkVerified(it.raw))) }
            selections.events.forEach { add(Verifiable(it.verification, TrustKind.EVENT, liveFare = false, rawLinkVerified(it.raw))) }
        }

    var total = 0
    var confirmed = 0
    var verified = 0
    var official = 0
    var live = 0
    var foundOnline = 0
    var estimatedPrices = 0

    for (item in items) {
        total += 1
        // "Independently confirmed" is verified only: a live fare and a name found online are each one source
        val isVerified = item.verification?.isVerified == true
        val isOfficial = isVerified && item.verification?.isOfficial == true
        val link = item.linkVerified && item.verification?.levelKind != VerificationLevel.CONFLICT
        val fare = item.kind == TrustKind.FLIGHT && item.liveFare

        if (isVerified) verified += 1
        if (isOfficial) official += 1
        if (fare) live += 1
        if (link && !isVerified) foundOnline += 1
        if (isVerified) confirmed += 1

        when (item.kind) {
            TrustKind.FLIGHT -> if (!fare) estimatedPrices += 1
            TrustKind.HOTEL, TrustKind.ACTIVITY -> estimatedPrices += 1
            TrustKind.PLACE, TrustKind.EVENT -> Unit
        }
    }

    return PlanTrust(
        total = total,
        confirmed = confirmed,
        verified = verified,
        official = official,
        live = live,
        foundOnline = foundOnline,
        estimatedPrices = estimatedPrices,
        officialFacts = officialFacts,
    )
}
