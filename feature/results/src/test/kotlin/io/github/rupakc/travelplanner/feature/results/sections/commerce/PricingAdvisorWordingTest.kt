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
import org.junit.Assert.assertNull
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

    private fun advisor(status: String? = "above_average", label: String? = "~15% above 90-day historical average for this route") =
        PricingAdvisorData(
            priceStatus = status,
            priceStatusLabel = label,
            recommendation = "wait",
            trendData = listOf(PriceTrendPoint(daysBefore = 90, relativePrice = 0.95), PriceTrendPoint(daysBefore = 0, relativePrice = 1.5)),
            confidence = "medium",
            // what a result made before the change still carries
            disclaimer = "Based on historical pricing patterns from training data.",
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
    fun `no verdict is stated that nobody made - no fare or an unknown status shows no status`() {
        show(advisor(status = null, label = null))
        compose.onAllNodesWithText("the usual level", substring = true).assertCountEquals(0)
        // the rest of the banner is still there
        compose.onNodeWithText("AI tip: consider waiting", substring = true).assertExists()
    }

    @Test
    fun `an unknown status shows nothing, and a known one is drawn from the status even without the model's label`() {
        show(advisor(status = "weird"))
        compose.onAllNodesWithText("the usual level", substring = true).assertCountEquals(0)
    }

    @Test
    fun `a known status needs no label from the model - the app words it, as on the web`() {
        show(advisor(status = "below_average", label = null))
        compose.onNodeWithText("AI estimate: below the usual level").assertExists()
    }

    @Test
    fun `a tip is given only for the two recommendations the app knows`() {
        // any value but "book_now" used to read "consider waiting"
        show(advisor().copy(recommendation = "hold"))
        compose.onAllNodesWithText("AI tip", substring = true).assertCountEquals(0)
        compose.onNodeWithText("AI estimate: above the usual level").assertExists()
    }

    @Test
    fun `no recommendation, no tip`() {
        show(advisor().copy(recommendation = null))
        compose.onAllNodesWithText("AI tip", substring = true).assertCountEquals(0)
    }

    @Test
    fun `the chart is captioned as a sketch, the tip and confidence are the AI's own, and only the app's footer is shown`() {
        show(advisor())
        compose.onNodeWithText("AI sketch of how fares usually move before departure. Not this route's price history.").assertExists()
        compose.onNode(hasContentDescription("Not measured prices", substring = true)).assertExists()
        compose.onNodeWithText("AI tip: consider waiting", substring = true).assertExists()
        // the level is a translated word, not the raw wire value
        compose.onNodeWithText("AI's own confidence: medium").assertExists()
        compose.onNodeWithText("not this route's price history and not a live price", substring = true).assertExists()
        compose.onAllNodesWithText("Historical pattern", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("historical pricing patterns", substring = true).assertCountEquals(0)
    }

    @Test
    fun `only the three known verdicts and levels have words`() {
        assertEquals(R.string.results_wording_advisor_above, advisorStatusRes("above_average"))
        assertEquals(R.string.results_wording_advisor_below, advisorStatusRes("below_average"))
        assertEquals(R.string.results_wording_advisor_average, advisorStatusRes("average"))
        assertNull(advisorStatusRes("weird"))
        assertNull(advisorStatusRes(null))
        assertEquals(R.string.results_wording_level_medium, advisorLevelRes("Medium"))
        assertEquals(R.string.results_wording_level_high, advisorLevelRes("high"))
        assertEquals(R.string.results_wording_level_low, advisorLevelRes("low"))
        assertNull(advisorLevelRes("certain"))
    }
}
