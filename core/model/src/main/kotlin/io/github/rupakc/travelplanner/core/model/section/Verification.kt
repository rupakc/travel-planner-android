package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.LenientBoolean
import io.github.rupakc.travelplanner.core.model.json.LenientDouble
import io.github.rupakc.travelplanner.core.model.json.LenientInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `data.verification` on /api/search sections (api-contract §3.3). Not used by chat. */
@Serializable
data class Verification(
    /** verified | partial | unverified | conflict */
    val level: String? = null,
    val label: String? = null,
    val summary: String? = null,
    val checks: List<VerificationCheck> = emptyList(),
    @SerialName("items_verified") val itemsVerified: LenientInt = null,
    @SerialName("items_total") val itemsTotal: LenientInt = null,
    val pending: LenientBoolean = null,
    /**
     * A hand-made score from older backends (null since rule set 2). It was never a measured probability, so it is
     * decoded but never shown.
     */
    val confidence: LenientDouble = null,
    /**
     * Verified-badges Official tier: `"official"` when a section's facts come from a government, embassy or
     * tourism-board source (visa / emergency numbers / forex). Additive and back-compatible — older backends omit
     * it, so the chip stays the generic level. See `docs/Verification-Badges.md`.
     */
    val authority: String? = null,
    /** The official source's "as of" date (ISO `yyyy-MM-dd`, possibly with a time suffix); only with [authority]. */
    @SerialName("as_of") val asOf: String? = null,
    /**
     * The rule set that judged the section. From 2, "verified" needs two outside websites or the authority's own
     * record. Missing on results saved before that, whose "verified" could rest on one source or on AI text.
     */
    val rules: LenientInt = null,
) {
    val levelKind: VerificationLevel? get() = VerificationLevel.fromWire(level)

    /** [confidence] clamped to 0.0–1.0 when the backend sent a usable number, else null. */
    val confidenceFraction: Double? get() = confidence?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)

    private val isCurrent: Boolean get() = pending != true && (rules ?: 0) >= CURRENT_RULES

    /** The section may be shown as verified (web `isSectionVerified`). */
    val isVerified: Boolean get() = isCurrent && levelKind == VerificationLevel.VERIFIED

    /** The section rests on the authority's own dated record (web `isSectionOfficial`). */
    val isOfficial: Boolean get() = isCurrent && authority == "official"

    companion object {
        private const val CURRENT_RULES = 2

        /** The same question for raw stored JSON (web `isSectionOfficial`). */
        fun isOfficial(rules: Int?, authority: String?, pending: Boolean?): Boolean =
            Verification(authority = authority, pending = pending, rules = rules).isOfficial
    }
}

@Serializable
data class VerificationCheck(
    val label: String? = null,
    /** "pass" seen; full enum UNVERIFIED. */
    val status: String? = null,
    val detail: String? = null,
    val url: String? = null,
)

enum class VerificationLevel(val wire: String) {
    VERIFIED("verified"),
    PARTIAL("partial"),
    UNVERIFIED("unverified"),
    CONFLICT("conflict"),
    ;

    companion object {
        fun fromWire(value: String?): VerificationLevel? = entries.firstOrNull { it.wire == value }
    }
}
