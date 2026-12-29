package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The additive `missing_cities` coverage note (server-side `coverage.py`) decodes into `missingCities` on every
 * per-city list section, defaults to empty on older payloads, and is lenient about shape — mirroring the locked
 * backend contract (multi-city only, in trip order; never on single-city, nothing-missing or an older backend).
 */
class MissingCitiesDecodeTest {
    /** A one-stop-empty multi-city payload for a section whose items live under [listField]. */
    private fun payload(listField: String) =
        """{"$listField":[{"name":"A","city":"Fiji"}],"missing_cities":["Singapore","Bali"]}"""

    @Test
    fun `missing_cities decodes in trip order on all seven per-city sections`() {
        assertEquals(listOf("Singapore", "Bali"), TravelJson.decodeFromString(HotelsData.serializer(), payload("results")).missingCities)
        assertEquals(listOf("Singapore", "Bali"), TravelJson.decodeFromString(ActivitiesData.serializer(), payload("results")).missingCities)
        assertEquals(listOf("Singapore", "Bali"), TravelJson.decodeFromString(PlacesData.serializer(), payload("results")).missingCities)
        assertEquals(listOf("Singapore", "Bali"), TravelJson.decodeFromString(ShoppingData.serializer(), payload("results")).missingCities)
        assertEquals(listOf("Singapore", "Bali"), TravelJson.decodeFromString(GastronomyData.serializer(), payload("results")).missingCities)
        assertEquals(listOf("Singapore", "Bali"), TravelJson.decodeFromString(EventsData.serializer(), payload("results")).missingCities)
        assertEquals(listOf("Singapore", "Bali"), TravelJson.decodeFromString(WalkingToursData.serializer(), payload("results")).missingCities)
    }

    @Test
    fun `an older payload without missing_cities decodes to an empty list on every section`() {
        val older = """{"results":[{"name":"A","city":"Tokyo"}]}"""
        assertTrue(TravelJson.decodeFromString(HotelsData.serializer(), older).missingCities.isEmpty())
        assertTrue(TravelJson.decodeFromString(ActivitiesData.serializer(), older).missingCities.isEmpty())
        assertTrue(TravelJson.decodeFromString(PlacesData.serializer(), older).missingCities.isEmpty())
        assertTrue(TravelJson.decodeFromString(ShoppingData.serializer(), older).missingCities.isEmpty())
        assertTrue(TravelJson.decodeFromString(GastronomyData.serializer(), older).missingCities.isEmpty())
        assertTrue(TravelJson.decodeFromString(EventsData.serializer(), older).missingCities.isEmpty())
        assertTrue(TravelJson.decodeFromString(WalkingToursData.serializer(), older).missingCities.isEmpty())
    }

    @Test
    fun `SectionDecoder maps missing_cities end to end for a multi-city section`() {
        val data =
            SectionDecoder.decode(
                SectionId.GASTRONOMY,
                TravelJson.parseToJsonElement(payload("results")).jsonObject,
            )
        assertEquals(listOf("Singapore", "Bali"), (data as GastronomyData).missingCities)
    }

    @Test
    fun `a bare-string missing_cities coerces to a single-element list and junk becomes empty`() {
        // LenientStringList tolerates the model emitting a single string instead of an array, and ignores
        // non-string shapes rather than dropping the whole section.
        assertEquals(
            listOf("Singapore"),
            TravelJson.decodeFromString(HotelsData.serializer(), """{"results":[],"missing_cities":"Singapore"}""").missingCities,
        )
        assertTrue(
            TravelJson.decodeFromString(HotelsData.serializer(), """{"results":[],"missing_cities":{"x":1}}""").missingCities.isEmpty(),
        )
    }
}
