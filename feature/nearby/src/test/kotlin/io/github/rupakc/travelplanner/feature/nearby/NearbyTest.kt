package io.github.rupakc.travelplanner.feature.nearby

import android.app.Application
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.live.LiveFailure
import io.github.rupakc.travelplanner.core.model.grounding.GroundingSource
import io.github.rupakc.travelplanner.core.model.nearby.NearbyPlace
import io.github.rupakc.travelplanner.core.model.nearby.NearbyPlaceItem
import io.github.rupakc.travelplanner.core.model.nearby.NearbyResponse
import io.github.rupakc.travelplanner.core.model.nearby.NearbyReviewQuote
import io.github.rupakc.travelplanner.core.model.nearby.NearbySection
import io.github.rupakc.travelplanner.core.model.settings.AppSettings
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.core.testing.MainDispatcherRule
import io.github.rupakc.travelplanner.core.testing.fake.FakeNearbyRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeSettingsRepository
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class NearbyTest {
    @get:Rule val main = MainDispatcherRule()

    @get:Rule val compose = createComposeRule()

    private class FakeLocation(var permitted: Boolean, var fix: LocationFix = LocationFix.Found(38.72, -9.14)) : LocationClient {
        /** When set, [current] waits for it (to observe the Locating phase). */
        var gate: CompletableDeferred<Unit>? = null

        /** How many times a location fix was requested (a toggle must not add one). */
        var currentCalls = 0

        override fun hasPermission() = permitted

        override suspend fun current(): LocationFix {
            currentCalls++
            gate?.await()
            return if (permitted) fix else LocationFix.NoPermission
        }
    }

    private val nearbyOn = FakeSettingsRepository(AppSettings(nearbyNotifications = true))

    private val lisbon = NearbyPlace(name = "Lisbon", country = "Portugal", distanceKm = 0.4)
    private val market =
        NearbyPlaceItem(
            name = "Time Out Market",
            summary = "Food hall with local chefs",
            mapsUri = "https://maps.google.com/?cid=1",
            placeId = "ChIJ1",
            category = "eat",
            bucket = "popular",
            description = "A landmark food hall gathering Lisbon's best chefs.",
            rating = 4.6,
            reviewCount = 12000,
            priceLevel = 2,
            distanceM = 350,
            openNow = true,
            address = "Av. 24 de Julho 49",
            reviewQuotes = listOf(NearbyReviewQuote(text = "Great variety of stalls.", author = "Ana", whenText = "a month ago")),
        )
    private val v2 =
        NearbyResponse(
            place = lisbon,
            sections =
                listOf(
                    NearbySection(
                        "eat",
                        "Places to eat",
                        listOf(
                            market,
                            NearbyPlaceItem(name = " "),
                            market.copy(summary = null),
                            NearbyPlaceItem("Mercado da Ribeira", null, "https://maps.google.com/?cid=3", "ChIJ3"),
                            NearbyPlaceItem("Unlinked", null, null, null),
                        ),
                    ),
                    NearbySection(
                        "see",
                        "Places to see",
                        listOf(
                            NearbyPlaceItem("Castelo", null, "javascript:alert(1)", null),
                            // Also listed under "eat" below: shown once, here (see comes first).
                            NearbyPlaceItem("Mercado da Ribeira", "Market hall", "https://maps.google.com/?cid=3", "ChIJ3"),
                        ),
                    ),
                    NearbySection("shop", "Places to shop", listOf(NearbyPlaceItem("Ribeira again", null, "https://maps.google.com/?cid=3", null))),
                    NearbySection("nightlife", "Bars", listOf(NearbyPlaceItem("Bar", null, "https://maps.google.com/?cid=9"))),
                ),
            attribution = "Google Maps",
            sources = listOf(GroundingSource("Time Out Market", "https://maps.google.com/?cid=1"), GroundingSource("bad", "intent://x")),
        )

    @Test
    fun `sections are always the four, in order, with checked links and unique keys`() {
        val sections = sectionsOf(v2)
        assertEquals(listOf("see", "eat", "shop", "stay"), sections.map { it.id })
        assertEquals(listOf("Castelo", "Mercado da Ribeira"), sections[0].cards.map { it.name })
        assertNull(sections[0].cards.first().mapsUri)
        // Deduped by place_id within the section and across sections (first wins); kept without an identity.
        val eat = sections[1].cards
        assertEquals(listOf("Time Out Market", "Unlinked"), eat.map { it.name })
        assertEquals("https://maps.google.com/?cid=1", eat.first().mapsUri)
        // Same Maps link as a place already shown (no place_id): dropped.
        assertTrue(sections[2].cards.isEmpty() && sections[3].cards.isEmpty())
        val keys = sections.flatMap { s -> s.cards.map { it.key } }
        assertEquals(keys.size, keys.toSet().size)
        // A v1-shaped answer (no sections) gives four empty sections.
        assertTrue(sectionsOf(NearbyResponse(place = lisbon)).all { it.cards.isEmpty() })
        assertEquals("Lisbon, Portugal", placeLabel(lisbon))
        assertEquals("Portland, Maine, United States", placeLabel(NearbyPlace(name = "Portland", region = "Maine", country = "United States")))
        assertEquals("Castelo, Lisbon, Portugal", mapsQuery("Castelo", lisbon))
    }

    @Test
    fun `without permission it asks, and a grant loads v2 sections into memory`() =
        runTest(timeout = 30.seconds) {
            val location = FakeLocation(permitted = false)
            val repo = FakeNearbyRepository(AppResult.Success(v2))
            val vm = nearbyVm(location, repo, nearbyOn)
            assertEquals(NearbyPhase.NeedsPermission, vm.state.value.phase)
            vm.onEvent(NearbyEvent.PermissionResult(granted = false))
            assertEquals(NearbyPhase.Denied, vm.state.value.phase)
            location.permitted = true
            vm.onEvent(NearbyEvent.PermissionResult(granted = true))
            advanceUntilIdle()
            val s = vm.state.value
            assertEquals(NearbyPhase.Loaded, s.phase)
            assertEquals(1, repo.requests.size)
            assertEquals(38.72, repo.requests.single().lat, 0.0)
            assertEquals(6, repo.requests.single().limit)
            // Default (no switches) asks for the popular & trending set.
            assertEquals(false, repo.requests.single().personalize)
            assertEquals(false, repo.requests.single().serendipity)
            assertEquals(lisbon, s.place)
            assertEquals("Google Maps", s.attribution)
            // Only http(s) sources are listed.
            assertEquals(listOf("https://maps.google.com/?cid=1"), s.sources.map { it.uri })
            // The foreground fix is remembered (as a cell) only for the background invitation.
            assertTrue(repo.last != null)
        }

    @Test
    fun `refresh always asks the server again (no cache)`() =
        runTest(timeout = 30.seconds) {
            val repo = FakeNearbyRepository(AppResult.Success(v2))
            val vm = nearbyVm(FakeLocation(true), repo, FakeSettingsRepository())
            advanceUntilIdle()
            vm.onEvent(NearbyEvent.Refresh)
            advanceUntilIdle()
            assertEquals(2, repo.requests.size)
            // Not remembered while nearby suggestions are off.
            assertNull(repo.last)
        }

    @Test
    fun `toggling a switch re-runs the search with the flag and no new location fix`() =
        runTest(timeout = 30.seconds) {
            val location = FakeLocation(true)
            val repo = FakeNearbyRepository(AppResult.Success(v2))
            val vm = nearbyVm(location, repo, FakeSettingsRepository())
            advanceUntilIdle()
            assertEquals(1, repo.requests.size)
            assertEquals(1, location.currentCalls)

            vm.onEvent(NearbyEvent.TogglePersonalize)
            advanceUntilIdle()
            assertTrue(vm.state.value.personalize)
            assertEquals(2, repo.requests.size)
            assertEquals(true, repo.requests.last().personalize)
            assertEquals(false, repo.requests.last().serendipity)
            // No second location prompt: the same remembered spot is reused.
            assertEquals(1, location.currentCalls)

            vm.onEvent(NearbyEvent.ToggleSerendipity)
            advanceUntilIdle()
            assertTrue(vm.state.value.personalize && vm.state.value.serendipity)
            assertEquals(3, repo.requests.size)
            assertEquals(true, repo.requests.last().personalize)
            assertEquals(true, repo.requests.last().serendipity)
            assertEquals(1, location.currentCalls)

            // Turning it back off re-runs again and the flag clears.
            vm.onEvent(NearbyEvent.TogglePersonalize)
            advanceUntilIdle()
            assertEquals(4, repo.requests.size)
            assertEquals(false, repo.requests.last().personalize)
            assertTrue(!vm.state.value.personalize && vm.state.value.serendipity)
        }

    @Test
    fun `phases follow with Turbine`() =
        runTest(timeout = 30.seconds) {
            val gate = CompletableDeferred<Unit>()
            val location = FakeLocation(false).apply { this.gate = gate }
            val vm = nearbyVm(location, FakeNearbyRepository(AppResult.Success(v2)), FakeSettingsRepository())
            vm.state.test {
                assertEquals(NearbyPhase.NeedsPermission, awaitItem().phase)
                location.permitted = true
                vm.onEvent(NearbyEvent.PermissionResult(granted = true))
                assertEquals(NearbyPhase.Locating, awaitItem().phase)
                gate.complete(Unit)
                var next = awaitItem()
                if (next.phase == NearbyPhase.Loading) next = awaitItem()
                assertEquals(NearbyPhase.Loaded, next.phase)
                assertEquals(4, next.sections.size)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `no place, rate limit, AI limit, offline and location off map to their states`() =
        runTest(timeout = 30.seconds) {
            val repo = FakeNearbyRepository(AppResult.Failure(AppError.NotFound("We don't know a town or city near you yet.", "no_place")))
            val location = FakeLocation(true)
            val vm = nearbyVm(location, repo, FakeSettingsRepository())
            advanceUntilIdle()
            assertEquals(NearbyPhase.NoPlace("We don't know a town or city near you yet."), vm.state.value.phase)
            repo.result = AppResult.Failure(AppError.RateLimited("Too many requests — please wait 30 seconds and try again.", 30))
            vm.onEvent(NearbyEvent.Refresh)
            advanceUntilIdle()
            assertEquals(NearbyPhase.Failed("Too many requests — please wait 30 seconds and try again.", LiveFailure.RATE_LIMITED), vm.state.value.phase)
            repo.result = AppResult.Failure(AppError.Server(503, "AI limit reached for this month — try again on the 1st.", "ai_limit"))
            vm.onEvent(NearbyEvent.Refresh)
            advanceUntilIdle()
            assertEquals(LiveFailure.AI_LIMIT, (vm.state.value.phase as NearbyPhase.Failed).failure)
            repo.result = AppResult.Failure(AppError.Server(503, null, "grounding_unavailable"))
            vm.onEvent(NearbyEvent.Refresh)
            advanceUntilIdle()
            assertEquals(NearbyPhase.Failed(null, LiveFailure.GROUNDING_UNAVAILABLE), vm.state.value.phase)
            repo.result = AppResult.Failure(AppError.Network("Unable to resolve host"))
            vm.onEvent(NearbyEvent.Refresh)
            advanceUntilIdle()
            assertEquals(NearbyPhase.Failed(null, LiveFailure.OFFLINE), vm.state.value.phase)
            assertTrue(vm.state.value.sections.isEmpty())
            location.fix = LocationFix.Off
            vm.onEvent(NearbyEvent.Refresh)
            advanceUntilIdle()
            assertEquals(NearbyPhase.LocationOff, vm.state.value.phase)
        }

    private fun show(
        state: NearbyUiState,
        onEvent: (NearbyEvent) -> Unit = {},
        onPermission: () -> Unit = {},
        onSettings: () -> Unit = {},
        onMaps: (NearbyCard) -> Unit = {},
        onLink: (String) -> Unit = {},
    ) = compose.setContent {
        TravelTheme(themeMode = ThemeMode.LIGHT) { NearbyScreen(state, onEvent, {}, onPermission, onSettings, {}, onMaps, onLink) }
    }

    @Test
    fun `permission rationale asks in context`() {
        var asked = false
        show(NearbyUiState(NearbyPhase.NeedsPermission), onPermission = { asked = true })
        compose.onNodeWithText("See what’s near you").assertIsDisplayed()
        compose.onNodeWithText("Allow location").performScrollTo().performClick()
        assertTrue(asked)
    }

    @Test
    fun `denied state offers settings`() {
        var settings = false
        show(NearbyUiState(NearbyPhase.Denied), onSettings = { settings = true })
        compose.onNodeWithText("Location is off for Argonaut").assertIsDisplayed()
        compose.onNodeWithText("Open settings").performScrollTo().performClick()
        assertTrue(settings)
    }

    @Test
    fun `loaded screen shows switches, sections, pills, maps button and no Sources block`() {
        var opened: NearbyCard? = null
        val state = NearbyUiState(NearbyPhase.Loaded, lisbon, sectionsOf(v2), "Google Maps")
        show(state, onMaps = { opened = it })
        compose.onNodeWithText("Lisbon, Portugal").assertIsDisplayed()
        compose.onNodeWithText("0.4 km from you").assertIsDisplayed()
        compose.onNodeWithText("Places from Google Maps").assertIsDisplayed()
        // The two result switches are at the top.
        compose.onNodeWithText("Personalize").assertIsDisplayed()
        compose.onNodeWithText("Serendipity").assertIsDisplayed()
        // Section headers carry a count now.
        compose.onNodeWithText("Places to see", substring = true).assertIsDisplayed()
        // Pills from the enriched item.
        scrollTo(hasText("12,000 reviews"))
        scrollTo(hasText("Open now"))
        scrollTo(hasContentDescription("Open Time Out Market in Google Maps"))
        compose.onAllNodes(hasContentDescription("Open Time Out Market in Google Maps"))[0].performClick()
        assertEquals("Time Out Market", opened?.name)
        assertEquals("https://maps.google.com/?cid=1", opened?.mapsUri)
        scrollTo(hasText("Places to stay", substring = true))
        compose.onAllNodesWithText("Nothing found nearby for this one.")[0].assertExists()
        // The Sources block was removed — each card already links to Maps.
        compose.onAllNodesWithText("Sources").assertCountEquals(0)
    }

    @Test
    fun `view details opens a rich sheet with facts, about and a review`() {
        show(NearbyUiState(NearbyPhase.Loaded, lisbon, sectionsOf(v2), "Google Maps"))
        scrollTo(hasContentDescription("View details for Time Out Market"))
        compose.onAllNodes(hasContentDescription("View details for Time Out Market"))[0].performClick()
        // The detail sheet is a ModalBottomSheet (a popup): assert its rich content composed,
        // not pixel-visibility, which is unreliable for popups under Robolectric.
        compose.onNodeWithText("A landmark food hall gathering Lisbon's best chefs.").assertExists()
        compose.onNodeWithText("Av. 24 de Julho 49").assertExists()
        compose.onNodeWithText("Great variety of stalls.").assertExists()
    }

    @Test
    fun `all sections empty shows only the page-level empty state`() {
        show(NearbyUiState(NearbyPhase.Loaded, lisbon, sectionsOf(NearbyResponse(place = lisbon)), "Google Maps"))
        // Page-level empty state is present (it sits below the tuner, off the short test viewport).
        compose.onNodeWithText("Nothing found nearby").assertExists()
        compose.onNodeWithText("Places to see").assertDoesNotExist()
        compose.onAllNodesWithText("Nothing found nearby for this one.").assertCountEquals(0)
    }

    @Test
    fun `failures show the backend words, or our copy when there are none`() {
        show(NearbyUiState(NearbyPhase.Failed(null, LiveFailure.OFFLINE)))
        compose.onNodeWithText("You’re offline. Check your connection and try again.").assertIsDisplayed()
    }

    @Test
    fun `ai limit shows our copy even when the backend sent text`() {
        show(NearbyUiState(NearbyPhase.Failed("Backend English text", LiveFailure.AI_LIMIT)))
        compose.onNodeWithText("AI limit reached for this month — try again on the 1st.").assertIsDisplayed()
        compose.onNodeWithText("Backend English text").assertDoesNotExist()
    }

    @Test
    fun `a 429 keeps the backend words with the wait time`() {
        show(NearbyUiState(NearbyPhase.Failed("Too many requests — please wait 30 seconds and try again.", LiveFailure.RATE_LIMITED)))
        compose.onNodeWithText("Too many requests — please wait 30 seconds and try again.").assertIsDisplayed()
    }

    @Test
    fun `no place and server errors use our copy`() {
        show(NearbyUiState(NearbyPhase.NoPlace("We don't know a town or city near you yet (backend).")))
        compose.onNodeWithText("We don’t know a town or city near you yet.").assertIsDisplayed()
    }

    @Test
    fun `a 502 with backend text shows our copy`() {
        show(NearbyUiState(NearbyPhase.Failed("agent exploded", LiveFailure.SERVER)))
        compose.onNodeWithText("We couldn’t find places near you. Try again.").assertIsDisplayed()
    }

    private fun scrollTo(matcher: SemanticsMatcher) {
        compose.onNode(hasScrollAction()).performScrollToNode(matcher)
    }
}
