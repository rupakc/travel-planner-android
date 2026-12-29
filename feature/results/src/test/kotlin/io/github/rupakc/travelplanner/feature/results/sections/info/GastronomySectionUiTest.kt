package io.github.rupakc.travelplanner.feature.results.sections.info

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.DeliveryApp
import io.github.rupakc.travelplanner.core.model.section.Dish
import io.github.rupakc.travelplanner.core.model.section.Eatery
import io.github.rupakc.travelplanner.core.model.section.FoodMarket
import io.github.rupakc.travelplanner.core.model.section.GastronomyData
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.sections.GastronomySectionContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Gastronomy: eatery cards with pills, the conditional Michelin highlight, sub-sections and add-to-plan. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class GastronomySectionUiTest {
    @get:Rule val compose = createComposeRule()

    private var screen by mutableStateOf<(@Composable () -> Unit)?>(null)

    private fun show(content: @Composable () -> Unit) {
        val first = screen == null
        screen = content
        if (first) {
            compose.setContent {
                TravelTheme(themeMode = ThemeMode.LIGHT) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { screen?.invoke() }
                }
            }
        }
        compose.waitForIdle()
    }

    private val ramen =
        Eatery(
            name = "Ramen House",
            cuisine = "Ramen",
            kind = "restaurant",
            description = "A beloved tonkotsu ramen counter.",
            dietary = listOf("Mixed"),
            calorieLevel = "high",
            carbonLevel = "medium",
            priceTier = "$$",
            rating = 4.5,
            reviewCount = 980,
            mustTry = listOf("Tonkotsu ramen"),
            infoUrl = "https://example.org/ramen",
        )
    private val jiro =
        Eatery(
            name = "Sukiyabashi Jiro",
            cuisine = "Sushi",
            kind = "fine_dining",
            description = "The three-Michelin-star sushi counter.",
            michelinStars = 3,
            worldRenowned = true,
            mustTry = listOf("Omakase"),
            reservationUrl = "https://example.org/jiro",
        )

    private fun data(withMichelin: Boolean) =
        GastronomyData(
            results = if (withMichelin) listOf(jiro, ramen) else listOf(ramen),
            streetFoodMarkets = listOf(FoodMarket(name = "Ameyoko", location = "Ueno", specialties = listOf("Takoyaki"))),
            mustTryDishes = listOf(Dish(name = "Takoyaki", whereToTry = "Ameyoko", exotic = true)),
            deliveryApps = listOf(DeliveryApp(name = "Uber Eats", websiteUrl = "https://ubereats.com")),
        )

    @Test
    fun `renders eatery cards, pills, sub-sections and toggles add to plan`() {
        val actions = FakeSectionActions()
        show { GastronomySectionContent(data(withMichelin = true), actions) }
        compose.onNodeWithText("Ramen House").assertExists()
        compose.onNodeWithText("Sukiyabashi Jiro").assertExists()
        compose.onNodeWithText("Ramen").assertExists()
        compose.onNodeWithText("Mixed").assertExists()
        // The Michelin / world-renowned highlight and the dining group both head their sub-sections.
        compose.onNodeWithText("Michelin & world-renowned").performScrollTo().assertExists()
        compose.onNodeWithText("Restaurants & eateries").performScrollTo().assertExists()
        compose.onNodeWithText("Street-food markets").performScrollTo().assertExists()
        compose.onNodeWithText("Must-try local dishes").performScrollTo().assertExists()
        compose.onNodeWithText("Food delivery apps").performScrollTo().assertExists()

        compose.onNodeWithContentDescription("Add Ramen House to My Plan").performScrollTo().performClick()
        assertEquals(listOf("Ramen House"), actions.value.eateries.map { it.name })
        compose.onNodeWithContentDescription("Remove Ramen House from My Plan").assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
    }

    @Test
    fun `the michelin highlight is hidden when no eatery is celebrated`() {
        show { GastronomySectionContent(data(withMichelin = false), FakeSectionActions()) }
        compose.onNodeWithText("Ramen House").assertExists()
        compose.onNodeWithText("Michelin & world-renowned").assertDoesNotExist()
    }

    @Test
    fun `view details opens a sheet with the must-try dishes`() {
        show { GastronomySectionContent(data(withMichelin = false), FakeSectionActions()) }
        compose.onNodeWithContentDescription("View details for Ramen House").performScrollTo().performClick()
        compose.waitForIdle()
        // "Must-try dishes" is the detail-sheet row title; the card shows the dish as a plain bullet elsewhere.
        compose.onNodeWithText("Must-try dishes").assertExists()
        compose.onNodeWithText("• Tonkotsu ramen", substring = true).assertExists()
    }

    @Test
    fun `empty copy`() {
        show { GastronomySectionContent(GastronomyData(), FakeSectionActions()) }
        compose.onNodeWithText("No dining options found").assertExists()
    }

    @Test
    fun `shows the missing-cities coverage note at the top when a stop came back empty`() {
        show { GastronomySectionContent(data(withMichelin = false).copy(missingCities = listOf("Singapore")), FakeSectionActions()) }
        compose.onNodeWithText("No results found for Singapore").assertExists()
        compose.onNodeWithText("Ramen House").assertExists()
    }

    @Test
    fun `no coverage note when nothing is missing`() {
        show { GastronomySectionContent(data(withMichelin = false), FakeSectionActions()) }
        compose.onNodeWithText("No results found for", substring = true).assertDoesNotExist()
    }
}
