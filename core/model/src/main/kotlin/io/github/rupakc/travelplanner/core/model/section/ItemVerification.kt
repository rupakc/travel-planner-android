package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.LenientBoolean
import io.github.rupakc.travelplanner.core.model.json.LenientInt
import io.github.rupakc.travelplanner.core.model.json.lenientBoolean
import io.github.rupakc.travelplanner.core.model.json.lenientDouble
import kotlin.math.floor
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Per-item verification (batch-3 contract C3) on a flight, activity, place to see or event, and the
 * per-number checks of the emergency card. Independent verifiers (`link`, `web_search`,
 * `ai_crosscheck`, `reference`, `official_source`) each pass, fail or add a note. Whether the item may
 * be shown as verified is [isVerified], never the stored [status] alone. Older backends omit the field.
 */
@Serializable
data class ItemVerification(
    /** verified | partial | unverified | conflict */
    val status: String? = null,
    val passed: LenientInt = null,
    val total: LenientInt = null,
    val verifiers: List<ItemVerifier> = emptyList(),
    /** Background checks still running (additive; the web reads it too). */
    val pending: LenientBoolean = null,
    /**
     * `"official"` on items judged by an older backend, which took it from a web address. A page on a government
     * host is one website, so items no longer show an Official tier; sections do ([Verification.isOfficial]).
     */
    val authority: String? = null,
    /** The official source's "as of" date (ISO), when sent; only meaningful with [authority]. */
    @SerialName("as_of") val asOf: String? = null,
) {
    /** The known level, or null for a status this app does not know. */
    val levelKind: VerificationLevel? get() = VerificationLevel.fromWire(status)

    /** The stored claim only; not shown for items (see [authority]). */
    val isOfficial: Boolean get() = authority == "official"

    /**
     * Two different websites confirm the item, and the backend says so (web `utils/evidence.js`). Saved trips outlive
     * the rules that judged them: older backends said "verified" on one source plus an AI that had read the same
     * search results, so the claim is checked against its evidence instead of being repeated.
     */
    val isVerified: Boolean get() = pending != true && levelKind == VerificationLevel.VERIFIED && websites >= 2

    private val websites: Int
        get() {
            val passed = verifiers.filter { it.status == "pass" && it.id in WEBSITE_CHECKS }
            // Before `sites` existed each check named one website, never the same twice
            return if (passed.any { it.sites != null }) passed.flatMapTo(mutableSetOf()) { it.sites.orEmpty() }.size else passed.distinctBy { it.id }.size
        }

    /** Something to show: a known status, or checks still running. Unknown / empty payloads render nothing. */
    val isRenderable: Boolean get() = levelKind != null || pending == true

    /** Passing checks: the server count when sent, else counted from [verifiers]. */
    val passedCount: Int get() = passed?.takeIf { it >= 0 } ?: verifiers.count { it.status == "pass" }

    /** Decisive checks (notes excluded): the server count when sent, else counted from [verifiers]. */
    val totalCount: Int get() = total?.takeIf { it >= 0 } ?: verifiers.count { it.status != "info" }
}

/** One independent check of an item. [status] is `pass` | `fail` | `info`; [url] is the evidence (http/https only shown). */
@Serializable
data class ItemVerifier(
    /** link | web_search | ai_crosscheck | reference | official_source */
    val id: String? = null,
    val label: String? = null,
    val status: String? = null,
    val detail: String? = null,
    val url: String? = null,
    /** The different websites behind a pass; null on older backends. */
    val sites: List<String>? = null,
)

/** Checks that read an outside website; the AI cross-check judges the same results, `reference` is one named source. */
private val WEBSITE_CHECKS = setOf("link", "web_search", "official_source")

private val CHECK_STATUSES = setOf("pass", "fail", "info")

private fun JsonObject.text(vararg keys: String): String? =
    keys.firstNotNullOfOrNull { key -> (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf(String::isNotBlank) }

private fun count(element: JsonElement?): Int? = lenientDouble(element)?.takeIf { it >= 0 }?.let { floor(it).toInt() }

/** One verifier from a loosely-shaped object (`status` or `ok`/`match` booleans; `source`/`name` as label; `link` as url). */
private fun verifierOf(obj: JsonObject): ItemVerifier {
    val declared = obj.text("status")?.takeIf { it in CHECK_STATUSES }
    val ok = lenientBoolean(obj["ok"]) ?: lenientBoolean(obj["match"])
    val status =
        declared ?: when (ok) {
            true -> "pass"
            false -> "fail"
            null -> "info"
        }
    return ItemVerifier(
        id = obj.text("id"),
        label = obj.text("label", "source", "name"),
        status = status,
        detail = obj.text("detail", "note"),
        url = obj.text("url", "link"),
        sites = (obj["sites"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content },
    )
}

/**
 * Tolerant decoding of an item's `verification` object: a malformed value (string, array, wrong types)
 * becomes null instead of dropping the whole item from its list; malformed verifier entries are skipped.
 */
fun itemVerificationOf(element: JsonElement?): ItemVerification? {
    val obj = element as? JsonObject ?: return null
    val verifiers = (obj["verifiers"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::verifierOf) }
    return ItemVerification(
        status = obj.text("status"),
        passed = count(obj["passed"]),
        total = count(obj["total"]),
        verifiers = verifiers,
        pending = lenientBoolean(obj["pending"]),
        authority = obj.text("authority"),
        asOf = obj.text("as_of"),
    )
}

/**
 * An emergency number's `verified_by` checks as an [ItemVerification] (web `numberVerification`).
 * Accepts a list of checks or an object `{status?, verifiers|checks}`; null when nothing usable.
 * Without a declared status: a pass and a fail → conflict, two different websites → verified, any pass → partial
 * (our own reference table can match, but it is not an outside source).
 */
fun numberVerificationOf(element: JsonElement?): ItemVerification? {
    val obj = element as? JsonObject
    val list = (element as? JsonArray) ?: (obj?.get("verifiers") as? JsonArray) ?: (obj?.get("checks") as? JsonArray) ?: return null
    val verifiers = list.mapNotNull { (it as? JsonObject)?.let(::verifierOf) }
    if (verifiers.isEmpty()) return null
    val passed = verifiers.count { it.status == "pass" }
    val sites = verifiers.filter { it.status == "pass" }.flatMapTo(mutableSetOf()) { it.sites.orEmpty() }.size
    val failed = verifiers.any { it.status == "fail" }
    val declared = obj?.text("status")?.takeIf { VerificationLevel.fromWire(it) != null }
    val status =
        declared ?: when {
            failed && passed > 0 -> VerificationLevel.CONFLICT.wire
            sites >= 2 -> VerificationLevel.VERIFIED.wire
            passed >= 1 -> VerificationLevel.PARTIAL.wire
            else -> VerificationLevel.UNVERIFIED.wire
        }
    return ItemVerification(status = status, passed = passed, total = verifiers.count { it.status != "info" }, verifiers = verifiers)
}

/** `@Serializable(with = …)` for `verification` fields: see [itemVerificationOf]. */
object LenientItemVerificationSerializer : KSerializer<ItemVerification?> {
    override val descriptor: SerialDescriptor = ItemVerification.serializer().descriptor.nullable

    override fun deserialize(decoder: Decoder): ItemVerification? {
        if (decoder !is JsonDecoder) return runCatching { ItemVerification.serializer().deserialize(decoder) }.getOrNull()
        return itemVerificationOf(decoder.decodeJsonElement())
    }

    override fun serialize(encoder: Encoder, value: ItemVerification?) {
        if (value == null) encoder.encodeNull() else ItemVerification.serializer().serialize(encoder, value)
    }
}
