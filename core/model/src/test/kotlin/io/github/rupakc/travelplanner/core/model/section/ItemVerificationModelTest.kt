package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Batch-3 C3/C4 fields: per-item `verification`, event / walking-tour `about`, emergency `verified_by`; old payloads still decode. */
class ItemVerificationModelTest {
    private fun decode(id: SectionId, json: String): SectionData = SectionDecoder.decode(id, TravelJson.parseToJsonElement(json).jsonObject)

    private val verified =
        """{"status":"verified","passed":2,"total":3,"verifiers":[
           {"id":"link","label":"Its own website","status":"pass","detail":"HTTP 200, name on page","url":"https://example.org/a"},
           {"id":"web_search","label":"Independent web search","status":"pass","detail":"Official result","url":"https://visit.example/a"},
           {"id":"ai_crosscheck","label":"AI cross-check","status":"info","detail":"Consistent","url":null}]}"""

    @Test
    fun `activity, place and event verification decode`() {
        val activity = (decode(SectionId.ACTIVITIES, """{"results":[{"name":"Food tour","verification":$verified}]}""") as ActivitiesData).results.single()
        val place = (decode(SectionId.PLACES_TO_SEE, """{"results":[{"name":"Castle","verification":$verified}]}""") as PlacesData).results.single()
        val event = (decode(SectionId.EVENTS, """{"results":[{"name":"Fest","verification":$verified}]}""") as EventsData).results.single()
        listOf(activity.verification, place.verification, event.verification).forEach { v ->
            requireNotNull(v)
            assertEquals("verified", v.status)
            assertEquals(VerificationLevel.VERIFIED, v.levelKind)
            assertEquals(2, v.passedCount)
            assertEquals(3, v.totalCount)
            assertEquals(listOf("link", "web_search", "ai_crosscheck"), v.verifiers.map { it.id })
            assertEquals("https://visit.example/a", v.verifiers[1].url)
            assertTrue(v.isRenderable)
        }
    }

    @Test
    fun `official authority and as_of decode, and drive isOfficial`() {
        val v =
            (
                decode(
                    SectionId.EVENTS,
                    """{"results":[{"name":"Visa rule","verification":{"status":"verified","authority":"official","as_of":"2026-03-01"}}]}""",
                ) as EventsData
            ).results.single().verification
        requireNotNull(v)
        assertEquals("official", v.authority)
        assertEquals("2026-03-01", v.asOf)
        assertTrue(v.isOfficial)
    }

    @Test
    fun `verification without authority keeps authority and as_of null and is not official`() {
        val v = (decode(SectionId.ACTIVITIES, """{"results":[{"name":"A","verification":$verified}]}""") as ActivitiesData).results.single().verification
        requireNotNull(v)
        assertNull(v.authority)
        assertNull(v.asOf)
        assertFalse(v.isOfficial)
    }

    @Test
    fun `isOfficial is true from a passing official_source verifier even without authority`() {
        val v = ItemVerification(status = "verified", verifiers = listOf(ItemVerifier(id = "official_source", status = "pass")))
        assertTrue(v.isOfficial)
        assertFalse(ItemVerification(status = "verified").isOfficial)
        assertFalse(ItemVerification(verifiers = listOf(ItemVerifier(id = "official_source", status = "fail"))).isOfficial)
    }

    @Test
    fun `section-level verification decodes authority and as_of`() {
        val data =
            decode(
                SectionId.ACTIVITIES,
                """{"results":[{"name":"A"}],"verification":{"level":"verified","authority":"official","as_of":"2026-03-01"}}""",
            ) as ActivitiesData
        val v = requireNotNull(data.verification)
        assertEquals("official", v.authority)
        assertEquals("2026-03-01", v.asOf)
        assertTrue(v.isOfficial)
        assertFalse(Verification(level = "verified").isOfficial)
    }

    @Test
    fun `old payloads without the new fields still decode to null and empty`() {
        val event = (decode(SectionId.EVENTS, """{"results":[{"name":"Fest","description":"Short."}]}""") as EventsData).results.single()
        assertNull(event.verification)
        assertNull(event.about)
        val tour = (decode(SectionId.WALKING_TOURS, """{"results":[{"name":"Old town"}]}""") as WalkingToursData).results.single()
        assertNull(tour.about)
    }

    @Test
    fun `a malformed verification never drops the item`() {
        val data =
            decode(
                SectionId.ACTIVITIES,
                """{"results":[
                   {"name":"A","verification":"yes"},
                   {"name":"B","verification":[1,2]},
                   {"name":"C","verification":{"status":"partial","passed":"1","total":"2 checks",
                     "verifiers":["x",{"status":"pass"},{"ok":false,"source":"Gov"}]}}]}""",
            ) as ActivitiesData
        assertEquals(listOf("A", "B", "C"), data.results.map { it.name })
        assertNull(data.results[0].verification)
        assertNull(data.results[1].verification)
        val c = requireNotNull(data.results[2].verification)
        assertEquals(1, c.passed)
        assertEquals(2, c.total)
        assertEquals(listOf("pass", "fail"), c.verifiers.map { it.status })
        assertEquals("Gov", c.verifiers[1].label)
    }

    @Test
    fun `counts fall back to the verifier list and unknown statuses are not renderable`() {
        val v =
            ItemVerification(
                status = "brand-new",
                verifiers = listOf(ItemVerifier(status = "pass"), ItemVerifier(status = "fail"), ItemVerifier(status = "info")),
            )
        assertEquals(1, v.passedCount)
        assertEquals(2, v.totalCount)
        assertFalse(v.isRenderable)
        assertTrue(ItemVerification(pending = true).isRenderable)
    }

    @Test
    fun `event and walking tour about keep the complete text`() {
        val long = "First paragraph. ".repeat(40).trim() + "\n\nSecond paragraph with tips."
        val escaped = long.replace("\n", "\\n")
        val event = (decode(SectionId.EVENTS, """{"results":[{"name":"Fest","description":"Short.","about":"$escaped"}]}""") as EventsData).results.single()
        assertEquals(long, event.about)
        val tour = (decode(SectionId.WALKING_TOURS, """{"results":[{"name":"Old town","about":"$escaped"}]}""") as WalkingToursData).results.single()
        assertEquals(long, tour.about)
    }

    @Test
    fun `emergency verified_by becomes per-number verifications`() {
        val data =
            decode(
                SectionId.EMERGENCY_CARD,
                // verified_by is a SIBLING of emergency_numbers on the card (as the backend sends it)
                """{"emergency_numbers":{"police":"112","ambulance":"112","fire":"112"},
                   "verified_by":{
                     "police":[{"label":"Government site","status":"pass","url":"https://gov.example"},{"source":"Reference table","ok":true}],
                     "ambulance":{"status":"partial","checks":[{"label":"Crawler","status":"pass"}]},
                     "fire":[{"label":"Search","status":"pass"},{"label":"Other","status":"fail"}]}}""",
            ) as EmergencyCardData
        assertEquals("112", requireNotNull(data.emergencyNumbers).police)
        val police = requireNotNull(data.numberVerification("police"))
        assertEquals("verified", police.status)
        assertEquals(2, police.passed)
        assertEquals("Reference table", police.verifiers[1].label)
        assertEquals("partial", data.numberVerification("ambulance")?.status)
        assertEquals("conflict", data.numberVerification("fire")?.status)
        assertNull(data.numberVerification("tourist_police"))
        assertNull(EmergencyCardData().numberVerification("police"))
    }
}
