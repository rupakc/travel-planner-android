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
import io.github.rupakc.travelplanner.core.model.section.ShoppingData
import io.github.rupakc.travelplanner.core.model.section.ShoppingPlace
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.sections.ShoppingSectionContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Shopping Avenue: two card kinds (spot + item), add-to-plan and the View-details sheet. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ShoppingSectionUiTest {
    @get:Rule val compose = createComposeRule()

    private var screen by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var darkTheme by mutableStateOf(false)

    private fun show(dark: Boolean = false, content: @Composable () -> Unit) {
        val first = screen == null
        darkTheme = dark
        screen = content
        if (first) {
            compose.setContent {
                TravelTheme(themeMode = if (darkTheme) ThemeMode.DARK else ThemeMode.LIGHT) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { screen?.invoke() }
                }
            }
        }
        compose.waitForIdle()
    }

    private val data =
        ShoppingData(
            results =
                listOf(
                    ShoppingPlace(
                        kind = "spot",
                        name = "Naschmarkt",
                        category = "Market",
                        description = "Vienna's largest open-air market with spices, cheeses and antiques.",
                        neighbourhood = "Wieden",
                        thingsToBuy = listOf("Spices", "Local cheese"),
                        priceNote = "~\$5–20 per item (estimate)",
                        openingHours = "Mon–Sat 6:00–21:00",
                        localImpact = true,
                        localImpactNote = "Many stalls are family-run businesses selling regional produce.",
                        infoUrl = "https://example.org/naschmarkt",
                        mapsUrl = "https://maps.google.com/?q=Naschmarkt",
                    ),
                    ShoppingPlace(
                        kind = "item",
                        name = "Original Mozartkugel",
                        category = "Souvenir",
                        description = "Hand-made pistachio-and-marzipan chocolate balls from Salzburg.",
                        whereToBuy = listOf("Café-Konditorei Fürst"),
                        priceNote = "~\$2 each (estimate)",
                    ),
                ),
        )

    @Test
    fun `shopping renders both card kinds, the local-impact pill and toggles add to plan`() {
        val actions = FakeSectionActions()
        show { ShoppingSectionContent(data, actions) }
        compose.onNodeWithText("Naschmarkt").assertExists()
        compose.onNodeWithText("Original Mozartkugel").assertExists()
        compose.onNodeWithText("Market").assertExists()
        compose.onNodeWithText("Spices").assertExists()
        compose.onNodeWithText("🤝 Supports locals").performScrollTo().assertExists()

        compose.onNodeWithContentDescription("Add Naschmarkt to My Plan").performScrollTo().performClick()
        assertEquals(listOf("Naschmarkt"), actions.value.shopping.map { it.name })
        compose.onNodeWithContentDescription("Remove Naschmarkt from My Plan").assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
    }

    @Test
    fun `shopping view details opens a sheet with buy guidance`() {
        show { ShoppingSectionContent(data, FakeSectionActions()) }
        compose.onNodeWithContentDescription("View details for Original Mozartkugel").performScrollTo().performClick()
        compose.waitForIdle()
        // "Where to buy" is the detail-sheet row title (never shown on the card), proving the sheet opened.
        compose.onNodeWithText("Where to buy").assertExists()
        // The bulleted form is unique to the sheet's Bullets row; the card shows the same shop as a plain
        // "where to buy" chip (no "• " prefix), so matching the bullet avoids an ambiguous two-node match.
        compose.onNodeWithText("• Café-Konditorei Fürst", substring = true).assertExists()
    }

    @Test
    fun `shopping empty copy`() {
        show { ShoppingSectionContent(ShoppingData(), FakeSectionActions()) }
        compose.onNodeWithText("No shopping spots found").assertExists()
    }
}
