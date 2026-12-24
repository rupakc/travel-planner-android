package io.github.rupakc.travelplanner.feature.results.sections.commerce

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.PriceTrendPoint
import io.github.rupakc.travelplanner.core.model.section.PricingAdvisorData
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The pricing advisor is the model's own sketch, never price history (web: open decision 12 of
 * docs/Verification-Architecture.md): the status is our wording, the chart has a caption, and the
 * model's free-text label, which could quote a figure nobody measured, is not shown.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w800dp-h1200dp")
class PricingAdvisorWordingTest {
    @get:Rule val compose = createComposeRule()

    private fun advisor(status: String? = "above_average", recommendation: String = "wait") =
        PricingAdvisorData(
            priceStatus = status,
            priceStatusLabel = "~15% above 90-day historical average for this route",
            recommendation = recommendation,
            trendData = listOf(PriceTrendPoint(daysBefore = 90, relativePrice = 0.95), PriceTrendPoint(daysBefore = 0, relativePrice = 1.5)),
            confidence = "medium",
            disclaimer = "Actual prices vary.",
        )

    private fun show(data: PricingAdvisorData) {
        compose.setContent { TravelTheme(themeMode = ThemeMode.LIGHT) { PricingAdvisorBanner(data, daysUntilDeparture = 30) } }
    }

    @Test
    fun `status is our wording and the model's measured-looking label is never shown`() {
        show(advisor())
        compose.onNodeWithText("AI estimate: above the usual level").assertExists()
        compose.onAllNodesWithText("15%", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("historical average", substring = true).assertCountEquals(0)
    }

    @Test
    fun `chart is captioned as a sketch, and the tip and confidence as the AI's own`() {
        show(advisor())
        compose.onNodeWithText("AI sketch of how fares usually move before departure. Not this route's price history.").assertExists()
        compose.onNode(hasContentDescription("Not measured prices", substring = true)).assertExists()
        compose.onNodeWithText("AI tip: consider waiting", substring = true).assertExists()
        compose.onNodeWithText("AI's own confidence: medium").assertExists()
        compose.onNodeWithText("not this route's price history and not a live price", substring = true).assertExists()
        compose.onAllNodesWithText("Historical pattern", substring = true).assertCountEquals(0)
    }

    @Test
    fun `an unknown status reads as the neutral one`() {
        assertEquals(R.string.results_wording_advisor_above, advisorStatusRes("above_average"))
        assertEquals(R.string.results_wording_advisor_below, advisorStatusRes("below_average"))
        assertEquals(R.string.results_wording_advisor_average, advisorStatusRes("average"))
        assertEquals(R.string.results_wording_advisor_average, advisorStatusRes("weird"))
        assertEquals(R.string.results_wording_advisor_average, advisorStatusRes(null))
    }
}
