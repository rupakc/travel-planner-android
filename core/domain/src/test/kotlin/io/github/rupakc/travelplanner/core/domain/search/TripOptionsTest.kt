package io.github.rupakc.travelplanner.core.domain.search

import io.github.rupakc.travelplanner.core.model.preferences.Preferences
import io.github.rupakc.travelplanner.core.model.preferences.RecentSearchIn
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Trip type (#2) and the Carbon footprint dial (#14) through the form, request, preferences and recent searches. */
class TripOptionsTest {
    private val today = LocalDate.parse("2026-11-05")
    private val filled = SearchForm.initial(today).copy(origin = "JFK", destination = "Tokyo", nationality = "American")

    @Test
    fun `carbon bands match the backend's thresholds`() {
        assertEquals(CarbonAppetiteBand.LOW, carbonAppetiteBand(0.0))
        assertEquals(CarbonAppetiteBand.LOW, carbonAppetiteBand(0.33))
        assertEquals(CarbonAppetiteBand.BALANCED, carbonAppetiteBand(0.34))
        assertEquals(CarbonAppetiteBand.BALANCED, carbonAppetiteBand(0.5))
        assertEquals(CarbonAppetiteBand.BALANCED, carbonAppetiteBand(0.66))
        assertEquals(CarbonAppetiteBand.FLEXIBLE, carbonAppetiteBand(0.67))
        assertEquals(CarbonAppetiteBand.FLEXIBLE, carbonAppetiteBand(1.0))
    }

    @Test
    fun `values are normalised like the web`() {
        assertEquals(0.5, normalizeCarbonAppetite(null), 0.0)
        assertEquals(0.5, normalizeCarbonAppetite(Double.NaN), 0.0)
        assertEquals(0.0, normalizeCarbonAppetite(-3.0), 0.0)
        assertEquals(1.0, normalizeCarbonAppetite(7.0), 0.0)
        assertEquals("one_way", normalizeTripType("one_way"))
        assertEquals("round_trip", normalizeTripType("multi_city"))
        assertEquals("round_trip", normalizeTripType(null))
    }

    @Test
    fun `the request carries the trip type and the dial`() {
        val round = buildSearchRequest(filled, emptyList(), Locale.US)
        assertEquals("round_trip", round.tripType)
        assertEquals(0.5, round.carbonAppetite, 0.0)
        val oneWay = buildSearchRequest(filled.copy(tripType = TravelSearchRequest.TRIP_ONE_WAY, carbonAppetite = 0.1), emptyList(), Locale.US)
        assertEquals("one_way", oneWay.tripType)
        assertEquals("2026-11-19", oneWay.returnDate)
        assertEquals(0.1, oneWay.carbonAppetite, 0.0)
        // No return date: no return flight can be searched, so the request says one way.
        assertEquals("one_way", buildSearchRequest(filled.copy(returnDate = ""), emptyList(), Locale.US).tripType)
    }

    @Test
    fun `the request carries transport modes only when some are picked`() {
        assertNull(buildSearchRequest(filled, emptyList(), Locale.US).transportModes)
        assertNull(buildSearchRequest(filled.copy(transportModes = emptyList()), emptyList(), Locale.US).transportModes)
        assertEquals(
            listOf("train", "bus"),
            buildSearchRequest(filled.copy(transportModes = listOf("train", "bus")), emptyList(), Locale.US).transportModes,
        )
    }

    @Test
    fun `a round trip without a return date is an issue, one way is not`() {
        assertEquals(listOf(SearchFormIssue.RETURN_REQUIRED), validateSearchForm(filled.copy(returnDate = ""), emptyList(), today, Locale.US))
        assertTrue(validateSearchForm(filled.copy(returnDate = "", tripType = TravelSearchRequest.TRIP_ONE_WAY), emptyList(), today, Locale.US).isEmpty())
        assertTrue(validateSearchForm(filled.copy(tripType = TravelSearchRequest.TRIP_ONE_WAY), emptyList(), today, Locale.US).isEmpty())
    }

    @Test
    fun `preferences pre-fill the options and a search writes them back`() {
        val prefs = Preferences(tripType = "one_way", carbonAppetite = 0.2)
        val form = applyPreferences(filled, prefs)
        assertTrue(form.isOneWay)
        assertEquals(0.2, form.carbonAppetite, 0.0)
        val written = preferencesFromForm(prefs, form.copy(tripType = TravelSearchRequest.TRIP_ROUND, carbonAppetite = 0.9))
        assertEquals("round_trip", written.tripType)
        assertEquals(0.9, written.carbonAppetite!!, 0.0)
    }

    @Test
    fun `an older backend's preferences keep the form's options and see no change at the defaults`() {
        val old = Preferences(nationality = "American", budgetCategory = "medium")
        val form = applyPreferences(filled.copy(tripType = TravelSearchRequest.TRIP_ONE_WAY), old)
        assertTrue(form.isOneWay)
        val atDefaults = applyPreferences(filled, old)
        assertFalse(preferencesChanged(old, atDefaults.copy(budgetUsd = "3000")))
        assertNull(preferencesFromForm(old, atDefaults).tripType)
        assertEquals("one_way", preferencesFromForm(old, form).tripType)
    }

    @Test
    fun `recent searches save and restore the options`() {
        val request = buildSearchRequest(filled.copy(tripType = TravelSearchRequest.TRIP_ONE_WAY, carbonAppetite = 0.3), emptyList(), Locale.US)
        val saved = toRecentSearch(request)
        assertEquals("one_way", saved.tripType)
        assertEquals(0.3, saved.carbonAppetite!!, 0.0)
        val restored = recentSearchToForm(saved, today).form
        assertTrue(restored.isOneWay)
        assertEquals(0.3, restored.carbonAppetite, 0.0)
    }

    @Test
    fun `a recent search saved before trip options reopens like the web`() {
        val withReturn = recentSearchToForm(RecentSearchIn("A", "B", "2026-12-01", "2026-12-08"), today).form
        assertEquals("round_trip", withReturn.tripType)
        assertEquals(0.5, withReturn.carbonAppetite, 0.0)
        val withoutReturn = recentSearchToForm(RecentSearchIn("A", "B", "2026-12-01"), today).form
        assertEquals("one_way", withoutReturn.tripType)
        assertEquals("one_way", tripTypeForSaved("one_way", "2026-12-08"))
        assertEquals("round_trip", tripTypeForSaved("junk", "2026-12-08"))
    }
}
