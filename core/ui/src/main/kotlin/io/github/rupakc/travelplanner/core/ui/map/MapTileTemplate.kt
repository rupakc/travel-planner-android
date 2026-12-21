package io.github.rupakc.travelplanner.core.ui.map

import io.github.rupakc.travelplanner.core.model.config.MapTilesConfig
import java.net.URI
import java.net.URISyntaxException
import kotlin.math.abs

/**
 * A validated tile provider from `GET /api/config` `map` (web `utils/mapTiles.js` `resolveMapTiles`, same rules). Pure: no
 * Android or osmdroid types, so every rule is unit-tested on the JVM.
 *
 * Built only through [from], which returns null (the caller then draws OpenStreetMap) unless the template is an absolute
 * `https://` Leaflet template that names `{z}`, `{x}` and `{y}` (or `{-y}`) and uses no placeholder other than
 * `{s} {z} {x} {y} {-y} {r}`, and the provider gave a non-empty attribution (its licence requires one on the map).
 */
class MapTileTemplate private constructor(
    /** The Leaflet template, placeholders in any order. */
    val template: String,
    /** Values for `{s}`; empty when the template has no `{s}`. */
    val subdomains: List<String>,
    /** Highest zoom level the provider serves (1..22). */
    val maxZoom: Int,
    /** Provider id (`[a-z0-9_.-]`), `custom` when the backend sent none. */
    val provider: String,
    /** Attribution as plain text (tags removed, entities decoded); never blank. */
    val attributionText: String,
    /** The first `https` link in the attribution (the licence/copyright page), or null. */
    val attributionUrl: String?,
    /** The tiles promise English place labels (`labels == "en"`). */
    val englishLabels: Boolean,
) {
    /**
     * The tile URL for [zoom]/[x]/[y] (osmdroid/XYZ scheme, y down). `{s}` rotates through [subdomains] by `|x + y|` exactly as
     * Leaflet does, so a tile always comes from the same host (stable HTTP caching); `{-y}` is the TMS row; `{r}` is empty
     * (osmdroid scales 256 px tiles to the screen density itself).
     */
    fun url(zoom: Int, x: Int, y: Int): String =
        PLACEHOLDER.replace(template) { match ->
            when (match.groupValues[1]) {
                "z" -> zoom.toString()
                "x" -> x.toString()
                "y" -> y.toString()
                "-y" -> ((1L shl zoom) - 1 - y).toString()
                "s" -> if (subdomains.isEmpty()) "" else subdomains[abs((x.toLong() + y.toLong()) % subdomains.size).toInt()]
                else -> "" // {r}: no retina suffix
            }
        }

    /** A cache-safe osmdroid tile-source name: one per provider + template, so two providers never share cached tiles. */
    val sourceName: String
        get() = "tp-$provider-${Integer.toHexString(template.hashCode())}"

    override fun equals(other: Any?): Boolean = other is MapTileTemplate && fields() == other.fields()

    override fun hashCode(): Int = fields().hashCode()

    private fun fields(): List<Any?> = listOf(template, subdomains, maxZoom, provider, attributionText, attributionUrl, englishLabels)

    override fun toString(): String = "MapTileTemplate($provider, $template)"

    companion object {
        /** Leaflet's own default zoom ceiling, used when the backend sends none or an out-of-range value. */
        const val DEFAULT_MAX_ZOOM = 19
        private const val MIN_ZOOM_CAP = 1
        private const val MAX_ZOOM_CAP = 22
        private const val MAX_URL_LEN = 2048
        private const val MAX_ATTRIBUTION_LEN = 2000
        private const val MAX_SUBDOMAINS = 16
        private val DEFAULT_SUBDOMAINS = listOf("a", "b", "c")
        private val ALLOWED = setOf("s", "z", "x", "y", "-y", "r")
        private val PLACEHOLDER = Regex("""\{([^}]*)\}""")
        private val FORBIDDEN_CHARS = Regex("""[\s"'<>\\`]""")
        private val SUBDOMAIN = Regex("^[a-z0-9-]{1,16}$", RegexOption.IGNORE_CASE)
        private val PROVIDER = Regex("^[a-z0-9_.-]{1,40}$", RegexOption.IGNORE_CASE)

        /** The validated provider, or null when [config] is absent or unusable (the map then shows OpenStreetMap). */
        fun from(config: MapTilesConfig?): MapTileTemplate? {
            config ?: return null
            val template = config.tileUrl?.trim().orEmpty()
            if (!isSafeTemplate(template)) return null
            val (text, link) = MapAttribution.parse(config.attribution?.take(MAX_ATTRIBUTION_LEN))
            if (text.isBlank()) return null // licence: never unattributed
            val subdomains =
                if ("{s}" !in template) {
                    emptyList()
                } else {
                    config.subdomains.map(String::trim).filter(SUBDOMAIN::matches).take(MAX_SUBDOMAINS).ifEmpty { DEFAULT_SUBDOMAINS }
                }
            return MapTileTemplate(
                template = template,
                subdomains = subdomains,
                maxZoom = config.maxZoom?.takeIf { it in MIN_ZOOM_CAP..MAX_ZOOM_CAP } ?: DEFAULT_MAX_ZOOM,
                provider = config.provider?.trim()?.takeIf(PROVIDER::matches)?.lowercase() ?: "custom",
                attributionText = text,
                attributionUrl = link,
                englishLabels = config.labels?.trim()?.lowercase() == "en",
            )
        }

        /** True for an absolute https Leaflet template with `{z}`, `{x}`, `{y}`/`{-y}` and only placeholders we can fill. */
        fun isSafeTemplate(url: String): Boolean {
            if (url.isEmpty() || url.length > MAX_URL_LEN || !url.startsWith("https://", ignoreCase = true)) return false
            if (FORBIDDEN_CHARS.containsMatchIn(url)) return false
            val names = PLACEHOLDER.findAll(url).map { it.groupValues[1] }.toList()
            // Every brace must belong to a placeholder: unbalanced or stray braces are a broken template.
            val placeholdersOk =
                names.all(ALLOWED::contains) &&
                    "z" in names &&
                    "x" in names &&
                    ("y" in names || "-y" in names) &&
                    url.count { it == '{' || it == '}' } == names.size * 2
            return placeholdersOk && isHttpsUrl(PLACEHOLDER.replace(url, "0"))
        }
    }
}

/** An absolute `https` URL with a host and no user-info. Never throws. */
internal fun isHttpsUrl(url: String): Boolean =
    try {
        val uri = URI(url)
        uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.rawUserInfo == null
    } catch (
        @Suppress("SwallowedException") e: URISyntaxException,
    ) {
        false
    }

/** Turns provider attribution HTML into plain text plus its first https link (web `sanitizeAttribution`, text-only). */
internal object MapAttribution {
    private val TAG = Regex("""<!--[\s\S]*?-->|<[^>]*>""")
    private val HREF = Regex("""<a\b[^>]*?\shref\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE)
    private val ENTITY = Regex("""&(#x[0-9a-fA-F]{1,6}|#\d{1,7}|[a-zA-Z][a-zA-Z0-9]{1,31});""")
    private val SPACES = Regex("""\s+""")
    private val BREAK = Regex("""<(br|p|div|li)\b[^>]*>|</(p|div|li)>""", RegexOption.IGNORE_CASE)
    private val NAMED =
        mapOf(
            "amp" to "&",
            "lt" to "<",
            "gt" to ">",
            "quot" to "\"",
            "apos" to "'",
            "nbsp" to " ",
            "copy" to "©",
            "reg" to "®",
            "trade" to "™",
            "middot" to "·",
            "ndash" to "–",
            "mdash" to "—",
        )
    private const val HEX_RADIX = 16
    private const val DEC_RADIX = 10

    /** (plain text, first https link or null). Never throws. */
    fun parse(html: String?): Pair<String, String?> {
        if (html.isNullOrBlank()) return "" to null
        val link =
            HREF.findAll(html)
                .map { m -> m.groupValues.drop(1).firstOrNull(String::isNotEmpty).orEmpty() }
                .map { decode(it).trim() }
                .firstOrNull(::isHttpsUrl)
        // Inline tags (<a>, <span>, <b>) vanish without a gap; a line break becomes a space.
        val text = decode(TAG.replace(html) { if (BREAK.matches(it.value)) " " else "" }).replace(SPACES, " ").trim()
        return text to link
    }

    private fun decode(s: String): String =
        ENTITY.replace(s) { m ->
            val name = m.groupValues[1]
            val code =
                when {
                    name.startsWith("#x", ignoreCase = true) -> name.substring(2).toIntOrNull(HEX_RADIX)
                    name.startsWith("#") -> name.substring(1).toIntOrNull(DEC_RADIX)
                    else -> null
                }
            when {
                code != null && Character.isValidCodePoint(code) && code >= ' '.code -> String(Character.toChars(code))
                code != null -> ""
                else -> NAMED[name.lowercase()] ?: m.value
            }
        }
}
