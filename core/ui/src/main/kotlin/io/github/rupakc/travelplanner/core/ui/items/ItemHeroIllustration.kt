package io.github.rupakc.travelplanner.core.ui.items

import io.github.rupakc.travelplanner.core.model.section.ItemImage
import java.net.URI
import java.text.Normalizer
import kotlin.math.floor
import kotlin.math.min

/*
 * Pure helpers behind [ItemHero] — a byte-for-byte port of the web's
 * `frontend/src/utils/illustration.js` (`buildIllustration`, `initialsOf`, `safeImageUrl`),
 * so one item draws the same illustration (seed, hues, shapes, pattern, initials) on both clients.
 *
 * The illustration is deliberately abstract (gradient + soft circles + a pattern + initials + a
 * category icon): it must never look like a photo of the real place. Same inputs → same spec
 * (no randomness, no clock), so a card never "flickers" between recompositions. No network.
 */

/** Item kinds that get a hero (contract A / C5). */
enum class ItemHeroCategory {
    Hotel,
    Activity,
    Place,
    Event,
    ;

    /** The web's normalised category key (`hotel`, `activity`, `place`, `event`), part of the seed. */
    val key: String get() = name.lowercase()
}

/** An HSL colour in the web's units: hue 0..359 degrees, saturation and lightness 0..100 %. */
data class Hsl(val hue: Int, val saturation: Int, val lightness: Int)

/** The repeating low-opacity pattern laid over the gradient. */
enum class IllustrationPattern { Dots, Grid, Diagonal, Waves }

/** One soft circle, in the 320×180 design box. */
data class IllustrationShape(val cx: Double, val cy: Double, val r: Double, val opacity: Double)

/**
 * Everything needed to draw one illustration, in a [width]×[height] (320×180) design box
 * scaled to cover the hero. [angle] is the web's gradient angle (135 = top-left → bottom-right).
 * The bottom wave is `M0 waveY0 C 96 waveC1, 208 waveC2, 320 waveY0 L 320 180 L 0 180 Z`.
 */
data class IllustrationSpec(
    val seed: Long,
    val category: ItemHeroCategory,
    val initials: String,
    val from: Hsl,
    val to: Hsl,
    val glow: Hsl,
    val angle: Int,
    val pattern: IllustrationPattern,
    val shapes: List<IllustrationShape>,
    val waveY0: Double,
    val waveC1: Double,
    val waveC2: Double,
) {
    val width: Int get() = DESIGN_WIDTH
    val height: Int get() = DESIGN_HEIGHT
}

private const val DESIGN_WIDTH = 320
private const val DESIGN_HEIGHT = 180
private const val FNV_OFFSET = -2128831035 // 0x811c9dc5 as a signed Int
private const val FNV_PRIME = 0x01000193
private const val GOLDEN = -1640531535 // 0x9e3779b1 as a signed Int
private const val MULBERRY_STEP = 0x6d2b79f5
private const val TWO_POW_32 = 4294967296.0
private const val UINT_MASK = 0xffffffffL
private const val HUE_TURN = 360
private const val NAME_HUE_SPAN = 49
private const val NAME_HUE_SHIFT = 24
private const val HUE2_OFFSET = 28
private const val HUE2_SPAN = 30
private const val SAT_BASE = 58
private const val SAT_SPAN = 16
private const val SAT_TO_BOOST = 8
private const val SAT_TO_MAX = 80
private const val LIGHT_FROM = 42
private const val LIGHT_TO = 28
private const val GLOW_SAT = 85
private const val GLOW_LIGHT = 70
private const val SHAPE_COUNT = 3
private const val SHAPE_R_BASE = 36.0
private const val SHAPE_R_SPAN = 64.0
private const val SHAPE_R_STEP = 6.0
private const val SHAPE_OPACITY_BASE = 0.08
private const val SHAPE_OPACITY_SPAN = 0.14
private const val WAVE_Y0_BASE = 0.62
private const val WAVE_Y0_SPAN = 0.16
private const val WAVE_C1_BASE = 0.45
private const val WAVE_C1_SPAN = 0.35
private const val WAVE_C2_BASE = 0.5
private const val WAVE_C2_SPAN = 0.35
private const val PATTERN_SHIFT = 3
private const val TEN = 10.0
private const val HALF = 0.5
private const val MAX_INITIALS = 2
private val ANGLES = intArrayOf(120, 135, 150, 160)
private val WHITESPACE = Regex("(?U)\\s+")
private val WORD = Regex("[\\p{L}\\p{N}]+")

// Words skipped for initials when the name has other words ("The Louvre" → "L", "Museo del Prado" → "MP").
private val STOPWORDS: Set<String> =
    (
        "the a an of and at in on for to " +
            "la le les l d el los las de del des du da do di della " +
            "der die das den und et y e à au aux al il lo"
    )
        .split(" ")
        .toSet()

/** 32-bit FNV-1a over UTF-16 code units (the web's `hashString`), as an unsigned value. */
fun illustrationHash(text: String): Long {
    var h = FNV_OFFSET
    for (ch in text) {
        h = h xor ch.code
        h *= FNV_PRIME
    }
    return h.toLong() and UINT_MASK
}

/** mulberry32 seeded PRNG (the web's `prng`): reproducible doubles in [0, 1). */
private class Mulberry32(seed: Long) {
    private var a: Int = seed.toInt()

    @Suppress("MagicNumber") // The mulberry32 shift/mix constants, verbatim from the web port.
    fun next(): Double {
        a += MULBERRY_STEP
        var t = a
        t = (t xor (t ushr 15)) * (t or 1)
        t = t xor (t + (t xor (t ushr 7)) * (t or 61))
        return ((t xor (t ushr 14)).toLong() and UINT_MASK) / TWO_POW_32
    }
}

private fun norm(text: String?): String =
    Normalizer.normalize(text.orEmpty(), Normalizer.Form.NFKC).trim().lowercase().replace(WHITESPACE, " ")

private fun round(value: Double, digits: Int = 1): Double {
    var factor = 1.0
    repeat(digits) { factor *= TEN }
    return floor(value * factor + HALF) / factor
}

/** Up to two initials from a name, Unicode-aware ("Musée d'Orsay" → "MO", "The Louvre" → "L"). */
fun illustrationInitials(name: String?): String {
    val words = WORD.findAll(Normalizer.normalize(name.orEmpty(), Normalizer.Form.NFKC)).map { it.value }.toList()
    val kept = words.filterNot { it.lowercase() in STOPWORDS }
    return (kept.ifEmpty { words }).take(MAX_INITIALS).joinToString("") { word ->
        String(Character.toChars(word.codePointAt(0))).uppercase()
    }
}

/**
 * The deterministic illustration for an item without a photo. The destination sets the palette
 * family (cards of one trip feel related); the item [title] nudges the hue and lays out the shapes
 * and pattern, so items in one destination still differ. Colours are dark enough for light text.
 */
fun illustrationSpec(category: ItemHeroCategory, destination: String?, title: String?): IllustrationSpec {
    val destHash = illustrationHash("dest:${norm(destination)}")
    val nameHash = illustrationHash("item:${category.key}:${norm(title)}")
    val seed = (destHash.toInt() xor (nameHash.toInt() * GOLDEN)).toLong() and UINT_MASK
    val rand = Mulberry32(seed)

    val baseHue = (destHash % HUE_TURN).toInt()
    val hue = (baseHue + (nameHash % NAME_HUE_SPAN).toInt() - NAME_HUE_SHIFT + HUE_TURN) % HUE_TURN
    val hue2 = (hue + HUE2_OFFSET + floor(rand.next() * HUE2_SPAN).toInt()) % HUE_TURN
    val sat = SAT_BASE + floor(rand.next() * SAT_SPAN).toInt()

    val w = DESIGN_WIDTH.toDouble()
    val h = DESIGN_HEIGHT.toDouble()
    val shapes =
        List(SHAPE_COUNT) { i ->
            val cx = round(rand.next() * w)
            val cy = round(rand.next() * h)
            val r = round(SHAPE_R_BASE + rand.next() * SHAPE_R_SPAN + i * SHAPE_R_STEP)
            val opacity = round(SHAPE_OPACITY_BASE + rand.next() * SHAPE_OPACITY_SPAN, 2)
            IllustrationShape(cx, cy, r, opacity)
        }
    val y0 = round(h * (WAVE_Y0_BASE + rand.next() * WAVE_Y0_SPAN))
    val c1 = round(h * (WAVE_C1_BASE + rand.next() * WAVE_C1_SPAN))
    val c2 = round(h * (WAVE_C2_BASE + rand.next() * WAVE_C2_SPAN))

    val patterns = IllustrationPattern.entries
    return IllustrationSpec(
        seed = seed,
        category = category,
        initials = illustrationInitials(title).ifEmpty { illustrationInitials(destination) },
        from = Hsl(hue, sat, LIGHT_FROM),
        to = Hsl(hue2, min(sat + SAT_TO_BOOST, SAT_TO_MAX), LIGHT_TO),
        glow = Hsl((hue + HUE_TURN / 2) % HUE_TURN, GLOW_SAT, GLOW_LIGHT),
        angle = ANGLES[(nameHash % ANGLES.size).toInt()],
        pattern = patterns[((nameHash ushr PATTERN_SHIFT) % patterns.size).toInt()],
        shapes = shapes,
        waveY0 = y0,
        waveC1 = c1,
        waveC2 = c2,
    )
}

/**
 * The image's URL when it is an absolute http(s) URL with a host (the web's `safeImageUrl`);
 * `javascript:`, `data:`, `file:`, `content:`, relative or malformed values → null, so the
 * hero falls back to the illustration and never hands such a URL to the image loader.
 */
fun heroPhotoUrl(image: ItemImage?): String? = heroSafeUrl(image?.url)

/** [value] when it is an absolute http(s) URL with a host (spaces percent-encoded), else null. */
fun heroSafeUrl(value: String?): String? {
    val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    // Spaces are percent-encoded first (a browser's URL parser does the same); anything else unparseable → null.
    val candidate = raw.replace(" ", "%20")
    val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return null
    if (uri.host.isNullOrBlank()) return null
    return candidate
}

/** "Wikimedia user · CC BY-SA 4.0": the credit an image source asks for, or null when it gives none. */
fun heroCredit(image: ItemImage?): String? =
    listOfNotNull(image?.attribution?.trim()?.takeIf { it.isNotEmpty() }, image?.license?.trim()?.takeIf { it.isNotEmpty() })
        .joinToString(" · ")
        .ifEmpty { null }
