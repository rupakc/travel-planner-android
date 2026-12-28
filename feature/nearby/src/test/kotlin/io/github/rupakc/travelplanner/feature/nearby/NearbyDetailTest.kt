package io.github.rupakc.travelplanner.feature.nearby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure tests for the nearby pill/detail helpers (no Android, no I/O) — mirrors the web unit tests. */
class NearbyDetailTest {
    @Test
    fun `nearbyDistance reads metres under ~950 m, km above, null when absent`() {
        assertEquals(NearbyDistance(meters = true, value = 0.0), nearbyDistance(0))
        assertEquals(NearbyDistance(meters = true, value = 350.0), nearbyDistance(347))
        assertEquals(NearbyDistance(meters = true, value = 950.0), nearbyDistance(949))
        assertEquals(NearbyDistance(meters = false, value = 1.0), nearbyDistance(950))
        assertEquals(NearbyDistance(meters = false, value = 2.3), nearbyDistance(2340))
        assertNull(nearbyDistance(null))
        assertNull(nearbyDistance(-5))
    }

    @Test
    fun `priceSymbol maps 1 to 4, null otherwise (0 = Free is the caller's job)`() {
        assertEquals("$", priceSymbol(1))
        assertEquals("$$$$", priceSymbol(4))
        assertNull(priceSymbol(0))
        assertNull(priceSymbol(5))
        assertNull(priceSymbol(null))
    }

    private val labels =
        NearbyDetailStrings(
            rating = "Rating",
            price = "Price",
            distance = "Distance",
            status = "Status",
            address = "Address",
            about = "About",
            why = "Why go",
            hours = "Opening hours",
            reviews = "What people say",
        )

    @Test
    fun `detail rows are built only from real fields, in order`() {
        val card =
            NearbyCard(
                key = "see-1",
                name = "Belém Tower",
                summary = "A 16th-century fort.",
                description = "A fortified tower on the Tagus.",
                address = "Av. Brasília",
                hours = listOf("Mon–Sun 10:00–17:30"),
                primaryType = "Historical landmark",
                reviews = listOf(NearbyReviewUi("Stunning.", "Ana", "a month ago"), NearbyReviewUi("Worth it.", null, null)),
                website = "https://torrebelem.pt",
                mapsUri = "https://maps.google.com/?cid=1",
            )
        val facts = NearbyFactValues(rating = "4.7 (12,000)", price = "Free", distance = "350 m", status = "Open now")
        val content = nearbyDetailContent(card, labels, facts)
        assertEquals("Belém Tower", content.title)
        assertEquals("Historical landmark", content.subtitle)
        assertEquals("https://maps.google.com/?cid=1", content.mapsUri)
        assertEquals("https://torrebelem.pt", content.website)

        val factRow = content.rows.filterIsInstance<NearbyDetailRow.Facts>().single()
        assertEquals(
            listOf("Rating" to "4.7 (12,000)", "Price" to "Free", "Distance" to "350 m", "Status" to "Open now", "Address" to "Av. Brasília"),
            factRow.items,
        )
        // Fuller description as About, the model one-liner as "Why go" below it.
        val paragraphs = content.rows.filterIsInstance<NearbyDetailRow.Paragraph>()
        assertEquals("A fortified tower on the Tagus.", paragraphs.first { it.title == "About" }.text)
        assertEquals("A 16th-century fort.", paragraphs.first { it.title == "Why go" }.text)
        assertEquals(listOf("Mon–Sun 10:00–17:30"), content.rows.filterIsInstance<NearbyDetailRow.Bullets>().single().items)
        // First review titled, with an attribution note; second untitled.
        assertEquals("Stunning.", paragraphs.first { it.title == "What people say" }.text)
        assertTrue(content.rows.any { it is NearbyDetailRow.Note && it.text == "— Ana · a month ago" })
        assertTrue(paragraphs.any { it.title == null && it.text == "Worth it." })
    }

    @Test
    fun `a bare card keeps the sheet clean - no facts, no duplicate why`() {
        val content =
            nearbyDetailContent(NearbyCard(key = "eat-1", name = "Quiet spot", summary = "A calm corner.", mapsUri = null), labels, NearbyFactValues())
        assertTrue(content.rows.none { it is NearbyDetailRow.Facts })
        assertEquals("A calm corner.", content.rows.filterIsInstance<NearbyDetailRow.Paragraph>().single { it.title == "About" }.text)
        assertTrue(content.rows.none { it is NearbyDetailRow.Paragraph && it.title == "Why go" })
        assertNull(content.website)
    }

    @Test
    fun `only the first three reviews are shown`() {
        val card =
            NearbyCard(
                key = "see-2",
                name = "Busy place",
                summary = null,
                mapsUri = null,
                reviews = (1..5).map { NearbyReviewUi("Review $it", null, null) },
            )
        val texts = nearbyDetailRows(card, labels, NearbyFactValues()).filterIsInstance<NearbyDetailRow.Paragraph>().map { it.text }
        assertEquals(listOf("Review 1", "Review 2", "Review 3"), texts)
    }
}
