package io.github.rupakc.travelplanner.smoke

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.itinerary.MapStop
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.core.ui.map.ItineraryMap
import io.github.rupakc.travelplanner.core.ui.map.LocalInAppMapsEnabled
import io.github.rupakc.travelplanner.e2e.Screenshots
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device smoke test for the Itinerary Studio map (Phase 2). Robolectric renders a placeholder for
 * [ItineraryMap] because [LocalInAppMapsEnabled] defaults to false and osmdroid needs a real view/GL surface and
 * the network, so this is the only place the native osmdroid `MapView` — tile fetch, dashed route, numbered
 * markers — is exercised on a device. It is deliberately NOT an `@E2eTest`: it needs no backend, so a plain
 * `connectedLocalDebugAndroidTest` runs it (the e2e classes are filtered out by `notAnnotation`). Tiles come from
 * a public server over the network, so the assertion is that the view is present and displayed; tile pixels are
 * left to the screenshot (run with `-Pandroid.testInstrumentationRunnerArguments.e2eScreenshots=true`).
 */
@RunWith(AndroidJUnit4::class)
class ItineraryMapSmokeTest {
    @get:Rule
    val compose = createComposeRule()

    // A short Lisbon day: valid coordinates so ItineraryMapRoute keeps every stop and draws a route between them.
    private val stops =
        listOf(
            MapStop(38.6916, -9.2160, "Belém Tower", "Belém", "morning", 1, "Lisbon", false),
            MapStop(38.7139, -9.1333, "Alfama walk", "Alfama", "afternoon", 1, "Lisbon", false),
            MapStop(38.7223, -9.1393, "Praça do Comércio", "Baixa", "evening", 1, "Lisbon", false),
        )

    @Test
    fun nativeMap_rendersAndFetchesTiles() {
        compose.setContent {
            CompositionLocalProvider(LocalInAppMapsEnabled provides true) {
                TravelTheme(themeMode = ThemeMode.LIGHT) {
                    ItineraryMap(stops = stops)
                }
            }
        }
        // The native osmdroid AndroidView composes synchronously; tiles then load asynchronously over the network.
        compose.waitForIdle()
        compose.onNodeWithTag("results_studio_map_native").assertIsDisplayed()
        compose.onNodeWithTag("core_ui_map_attribution").assertIsDisplayed()
        // No reliable idle signal for osmdroid tile loading, so wait before the screenshot.
        Thread.sleep(TILE_WAIT_MS)
        Screenshots.capture("itinerary_map_native")
    }

    @Test
    fun disabled_rendersPlaceholder() {
        compose.setContent {
            CompositionLocalProvider(LocalInAppMapsEnabled provides false) {
                TravelTheme(themeMode = ThemeMode.LIGHT) {
                    ItineraryMap(stops = stops)
                }
            }
        }
        compose.onNodeWithTag("results_studio_map_placeholder").assertIsDisplayed()
        Screenshots.capture("itinerary_map_placeholder")
    }

    private companion object {
        const val TILE_WAIT_MS = 8_000L
    }
}
