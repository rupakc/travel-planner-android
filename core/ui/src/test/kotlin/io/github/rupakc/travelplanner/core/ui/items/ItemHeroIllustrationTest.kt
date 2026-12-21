package io.github.rupakc.travelplanner.core.ui.items

import io.github.rupakc.travelplanner.core.model.section.ItemImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The illustration is deterministic, distinct per item, and identical to the web's
 * `utils/illustration.js` (the golden values below were produced by the web module itself).
 */
class ItemHeroIllustrationTest {
    @Test
    fun `same inputs always give the same spec`() {
        val a = illustrationSpec(ItemHeroCategory.Hotel, "Lisbon", "Hotel Avenida Palace")
        val b = illustrationSpec(ItemHeroCategory.Hotel, "Lisbon", "Hotel Avenida Palace")
        assertEquals(a, b)
        // Normalisation: case and extra whitespace do not change the picture.
        assertEquals(a, illustrationSpec(ItemHeroCategory.Hotel, "  LISBON ", "hotel   avenida PALACE"))
    }

    @Test
    fun `different items, categories and destinations differ`() {
        val base = illustrationSpec(ItemHeroCategory.Place, "Lisbon", "Belém Tower")
        val otherItem = illustrationSpec(ItemHeroCategory.Place, "Lisbon", "Jerónimos Monastery")
        val otherCategory = illustrationSpec(ItemHeroCategory.Event, "Lisbon", "Belém Tower")
        val otherDestination = illustrationSpec(ItemHeroCategory.Place, "Porto", "Belém Tower")
        listOf(otherItem, otherCategory, otherDestination).forEach { assertNotEquals(base.seed, it.seed) }
        val seeds = (1..200).map { illustrationSpec(ItemHeroCategory.Activity, "Rome", "Tour $it").seed }.toSet()
        assertTrue("seeds should be (almost) unique, got ${seeds.size}", seeds.size >= 199)
        val hues = (1..200).map { illustrationSpec(ItemHeroCategory.Activity, "City $it", "Tour").from.hue }.toSet()
        assertTrue("destinations spread over the colour wheel, got ${hues.size}", hues.size > 60)
    }

    @Test
    fun `matches the web golden values byte for byte`() {
        val hotel = illustrationSpec(ItemHeroCategory.Hotel, "Lisbon", "Hotel Avenida Palace")
        assertEquals(2869401624L, hotel.seed)
        assertEquals("HA", hotel.initials)
        assertEquals(Hsl(151, 64, 42), hotel.from)
        assertEquals(Hsl(181, 72, 28), hotel.to)
        assertEquals(Hsl(331, 85, 70), hotel.glow)
        assertEquals(150, hotel.angle)
        assertEquals(IllustrationPattern.Diagonal, hotel.pattern)
        assertEquals(
            listOf(
                IllustrationShape(296.6, 66.9, 59.2, 0.22),
                IllustrationShape(115.0, 54.0, 53.7, 0.11),
                IllustrationShape(14.1, 23.8, 101.8, 0.16),
            ),
            hotel.shapes,
        )
        assertEquals(134.3, hotel.waveY0, 0.0)
        assertEquals(94.7, hotel.waveC1, 0.0)
        assertEquals(100.5, hotel.waveC2, 0.0)

        val event = illustrationSpec(ItemHeroCategory.Event, "Tokyo, Japan", "Sumida River Fireworks")
        assertEquals(2473877044L, event.seed)
        assertEquals(Hsl(281, 61, 42), event.from)
        assertEquals(Hsl(334, 69, 28), event.to)
        assertEquals(160, event.angle)
        assertEquals(IllustrationPattern.Grid, event.pattern)

        val orsay = illustrationSpec(ItemHeroCategory.Place, "Paris", "Musée d'Orsay")
        assertEquals(3780936931L, orsay.seed)
        assertEquals("MO", orsay.initials)
        assertEquals(Hsl(1, 59, 42), orsay.from)

        val prado = illustrationSpec(ItemHeroCategory.Place, "Madrid", "Museo del Prado")
        assertEquals(1635663559L, prado.seed)
        assertEquals("MP", prado.initials)
        assertEquals(IllustrationPattern.Dots, prado.pattern)
        assertEquals(125.1, prado.waveY0, 0.0)

        val blank = illustrationSpec(ItemHeroCategory.Activity, "", "")
        assertEquals(1499629796L, blank.seed)
        assertEquals("", blank.initials)
        assertEquals(Hsl(96, 73, 42), blank.from)
    }

    @Test
    fun `hash matches FNV-1a`() {
        assertEquals(2166136261L, illustrationHash(""))
        assertEquals(719229738L, illustrationHash("dest:lisbon"))
    }

    @Test
    fun `initials skip stopwords and fall back to the destination`() {
        assertEquals("L", illustrationInitials("The Louvre"))
        assertEquals("MO", illustrationInitials("Musée d'Orsay"))
        assertEquals("東タ", illustrationInitials("東京 タワー"))
        assertEquals("", illustrationInitials("  "))
        assertEquals("L", illustrationSpec(ItemHeroCategory.Hotel, "Lisbon", "").initials)
    }

    @Test
    fun `only absolute http and https image urls are used`() {
        assertEquals("https://upload.wikimedia.org/a.jpg", heroPhotoUrl(ItemImage(url = " https://upload.wikimedia.org/a.jpg ")))
        assertEquals("http://example.com/x.png", heroPhotoUrl(ItemImage(url = "http://example.com/x.png")))
        assertEquals("HTTPS://EXAMPLE.COM/a%20b.jpg", heroPhotoUrl(ItemImage(url = "HTTPS://EXAMPLE.COM/a b.jpg")))
        listOf(
            null,
            "",
            "   ",
            "javascript:alert(1)",
            "data:image/png;base64,AAAA",
            "file:///sdcard/a.jpg",
            "content://media/1",
            "//cdn.example.com/a.jpg",
            "/images/a.jpg",
            "https://",
            "ftp://example.com/a.jpg",
        ).forEach { assertNull("rejects $it", heroPhotoUrl(ItemImage(url = it))) }
        assertNull(heroPhotoUrl(null))
    }

    @Test
    fun `credit joins attribution and licence`() {
        assertEquals("Jane Doe · CC BY-SA 4.0", heroCredit(ItemImage(attribution = " Jane Doe ", license = "CC BY-SA 4.0")))
        assertEquals("CC0", heroCredit(ItemImage(license = "CC0", attribution = " ")))
        assertNull(heroCredit(ItemImage(url = "https://x.org/a.jpg")))
        assertNull(heroCredit(null))
    }
}
