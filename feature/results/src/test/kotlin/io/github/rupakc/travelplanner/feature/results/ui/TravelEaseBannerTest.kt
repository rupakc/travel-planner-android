package io.github.rupakc.travelplanner.feature.results.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.ConfidenceData
import io.github.rupakc.travelplanner.core.model.section.ConfidenceDestination
import io.github.rupakc.travelplanner.core.model.section.ConfidenceMethodology
import io.github.rupakc.travelplanner.core.model.section.ConfidenceOverall
import io.github.rupakc.travelplanner.core.model.section.ConfidenceSubScore
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Travel Ease render: single vs multi-destination, the explainable fields, and old-backend feature-detection. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w411dp-h891dp")
class TravelEaseBannerTest {
    @get:Rule val compose = createComposeRule()

    private var data by mutableStateOf(ConfidenceData())

    private fun show() {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                Column(Modifier.verticalScroll(rememberScrollState())) { TravelEaseBanner(data) }
            }
        }
        compose.waitForIdle()
    }

    private fun sub(label: String, score: Int, weight: Double, note: String, why: String, tip: String? = null) =
        ConfidenceSubScore(score = score, max = 20, label = label, note = note, weight = weight, why = why, tip = tip)

    private val fullSingle =
        ConfidenceData(
            total = 82,
            grade = "green",
            destination = "Lisbon, Portugal",
            subScores =
                mapOf(
                    "safety" to sub("Safety", 18, 0.30, "Very safe for visitors.", "Safety is the biggest driver.", "Keep copies of documents."),
                    "visa_ease" to sub("Visa Ease", 16, 0.25, "Visa-free for 90 days.", "Entry friction can block a trip."),
                ),
            destinations =
                listOf(
                    ConfidenceDestination(
                        destination = "Lisbon, Portugal",
                        total = 82,
                        grade = "green",
                        subScores = mapOf("safety" to sub("Safety", 18, 0.30, "Very safe.", "Safety dominates.")),
                    ),
                ),
            overall = ConfidenceOverall(total = 82, grade = "green"),
            methodology =
                ConfidenceMethodology(
                    summary = "Travel Ease is a 0 to 100 score.",
                    formula = "total = round(100 * sum(share))",
                    grades = mapOf("green" to "total >= 71", "amber" to "41 to 70", "red" to "total < 41"),
                ),
            unknownDestinations = listOf("Shangri-La"),
        )

    @Test
    fun `single destination shows the score, grade and sub-scores`() {
        data = fullSingle
        show()
        compose.onNodeWithText("Travel Ease Score").assertIsDisplayed()
        // The ring number is decorative for TalkBack; the score is announced on its own line.
        compose.onNodeWithText("Score: 82/100").assertIsDisplayed()
        // Grade badge uses the human label, not the raw colour name.
        compose.onNodeWithText("Easy").assertIsDisplayed()
        compose.onNodeWithText("Safety 18/20").assertExists()
    }

    @Test
    fun `expanding a single destination reveals weight, why, tip, methodology and unknown destinations`() {
        data = fullSingle
        show()
        compose.onNodeWithText("Details").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("30% of score").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Safety is the biggest driver.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Keep copies of documents.", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("How this score works").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Travel Ease is a 0 to 100 score.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Not yet rated: Shangri-La", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `a Hide details button at the foot collapses the expanded panel`() {
        data = fullSingle
        show()
        compose.onNodeWithText("Hide details").assertDoesNotExist() // only once expanded
        compose.onNodeWithText("Details").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Hide details").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("How this score works").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Hide details").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("How this score works").assertDoesNotExist() // collapsed again
        compose.onNodeWithText("Hide details").assertDoesNotExist()
    }

    @Test
    fun `multi-destination shows the overall title and a per-destination breakdown`() {
        data =
            ConfidenceData(
                total = 68,
                grade = "amber",
                destination = "2 destinations",
                subScores = mapOf("safety" to sub("Safety", 14, 0.30, "Combined across your 2 destinations.", "Safety dominates.")),
                destinations =
                    listOf(
                        ConfidenceDestination(
                            "Tokyo, Japan",
                            total = 84,
                            grade = "green",
                            subScores =
                                mapOf("safety" to sub("Safety", 19, 0.30, "Very safe.", "x")),
                        ),
                        ConfidenceDestination(
                            "Cairo, Egypt",
                            total = 52,
                            grade = "amber",
                            subScores =
                                mapOf("safety" to sub("Safety", 10, 0.30, "Exercise caution.", "x")),
                        ),
                    ),
                overall = ConfidenceOverall(total = 68, grade = "amber"),
            )
        show()
        compose.onNodeWithText("Overall trip ease").assertIsDisplayed()
        compose.onNodeWithText("Moderate").assertIsDisplayed()
        compose.onNodeWithText("Details").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("By destination").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Tokyo, Japan").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Cairo, Egypt").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Score: 84/100").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `an old backend without the new fields keeps the single view and does not crash`() {
        data =
            ConfidenceData(
                total = 75,
                grade = "green",
                destination = "Rome, Italy",
                subScores = mapOf("safety" to ConfidenceSubScore(score = 15, max = 20, label = "Safety", note = "Generally safe.")),
            )
        show()
        compose.onNodeWithText("Travel Ease Score").assertIsDisplayed()
        // No overall / destinations → the multi title never appears.
        compose.onNodeWithText("Overall trip ease").assertDoesNotExist()
        compose.onNodeWithText("Details").performClick()
        compose.waitForIdle()
        // No methodology, no per-destination section, no weight chip — but the note still renders.
        compose.onNodeWithText("How this score works").assertDoesNotExist()
        compose.onNodeWithText("By destination").assertDoesNotExist()
        compose.onNodeWithText("Generally safe.").performScrollTo().assertIsDisplayed()
    }
}
