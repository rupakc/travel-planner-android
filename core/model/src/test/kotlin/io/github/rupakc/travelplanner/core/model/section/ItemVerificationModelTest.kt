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
    fun `an item authority decodes but proves nothing by itself`() {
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
        assertFalse(v.isVerified)
    }

    @Test
    fun `verification without authority keeps authority and as_of null`() {
        val v = (decode(SectionId.ACTIVITIES, """{"results":[{"name":"A","verification":$verified}]}""") as ActivitiesData).results.single().verification
        requireNotNull(v)
        assertNull(v.authority)
        assertNull(v.asOf)
    }

    private fun judged(vararg verifiers: ItemVerifier) = ItemVerification(status = "verified", verifiers = verifiers.toList()).isVerified

    private fun pass(id: String, vararg sites: String) = ItemVerifier(id = id, status = "pass", sites = sites.toList().takeIf { it.isNotEmpty() })

    /** Same cases as the web's `utils/evidence.test.js`. */
    @Test
    fun `verified needs two different websites`() {
        assertTrue(judged(pass("link", "a.jp"), pass("web_search", "b.org")))
        assertTrue(judged(pass("web_search", "a.jp", "b.org")))
        assertFalse(judged(pass("link", "a.jp"), pass("web_search", "a.jp")))
        assertFalse(judged(pass("web_search", "a.jp")))
        // saved before websites were counted
        assertTrue(judged(pass("link"), pass("web_search")))
        assertFalse(judged(pass("web_search"), pass("ai_crosscheck")))
        assertFalse(judged(pass("reference"), pass("web_search")))
        assertFalse(judged(pass("link"), ItemVerifier(id = "web_search", status = "fail")))
        assertFalse(judged())
    }

    @Test
    fun `the backend must say so too, and sites decode`() {
        val two = listOf(pass("link", "a.jp"), pass("web_search", "b.org"))
        assertFalse(ItemVerification(status = "partial", verifiers = two).isVerified)
        assertFalse(ItemVerification(status = "verified", verifiers = two, pending = true).isVerified)
        val json =
            """{"results":[{"name":"A","verification":{"status":"verified","verifiers":[
               {"id":"web_search","status":"pass","sites":["a.jp","b.org",3]}]}}]}"""
        val v = requireNotNull((decode(SectionId.ACTIVITIES, json) as ActivitiesData).results.single().verification)
        assertEquals(listOf("a.jp", "b.org"), v.verifiers.single().sites)
        assertTrue(v.isVerified)
    }

    @Test
    fun `section-level verification decodes authority and as_of`() {
        val data =
            decode(
                SectionId.ACTIVITIES,
                """{"results":[{"name":"A"}],"verification":{"level":"verified","authority":"official","as_of":"2026-03-01","rules":2}}""",
            ) as ActivitiesData
        val v = requireNotNull(data.verification)
        assertEquals("official", v.authority)
        assertEquals("2026-03-01", v.asOf)
        assertTrue(v.isOfficial)
        assertTrue(v.isVerified)
        // Saved before the honest rules: "verified" could rest on one source or on AI text
        assertFalse(v.copy(rules = null).isOfficial)
        assertFalse(v.copy(rules = null).isVerified)
        assertFalse(v.copy(pending = true).isOfficial)
        assertFalse(Verification(level = "verified", rules = 2).isOfficial)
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
    fun `walking tour AI about and cut-off flag decode, and are absent on an older backend`() {
        val json = """{"results":[{"name":"Old town","description":"Snippet.","about_truncated":true,"about_ai":"Written from the record."}]}"""
        val tour = (decode(SectionId.WALKING_TOURS, json) as WalkingToursData).results.single()
        assertEquals(true, tour.aboutTruncated)
        assertEquals("Written from the record.", tour.aboutAi)
        assertEquals("Snippet.", tour.description)
        val old = (decode(SectionId.WALKING_TOURS, """{"results":[{"name":"Old town","description":"Snippet."}]}""") as WalkingToursData).results.single()
        assertNull(old.aboutTruncated)
        assertNull(old.aboutAi)
    }

    @Test
    fun `emergency verified_by becomes per-number verifications`() {
        val data =
            decode(
                SectionId.EMERGENCY_CARD,
                // verified_by is a SIBLING of emergency_numbers on the card (as the backend sends it)
                """{"emergency_numbers":{"police":"112","ambulance":"112","fire":"112"},
                   "verified_by":{
                     "police":[{"label":"Government sites","status":"pass","url":"https://gov.example","sites":["gov.example","npa.example"]},
                               {"source":"Reference table","ok":true}],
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
