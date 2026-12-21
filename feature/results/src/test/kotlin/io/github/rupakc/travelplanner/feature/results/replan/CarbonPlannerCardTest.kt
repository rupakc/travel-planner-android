package io.github.rupakc.travelplanner.feature.results.replan

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.carbon.CarbonCategory
import io.github.rupakc.travelplanner.core.model.carbon.CarbonFootprint
import io.github.rupakc.travelplanner.core.model.carbon.CarbonTargetCategory
import io.github.rupakc.travelplanner.core.model.carbon.CarbonTargetsHint
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.ReplanPatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The Carbon planner: sliders per adjustable category, the hotel note, live delta and the re-plan patch. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class CarbonPlannerCardTest {
    @get:Rule val compose = createComposeRule()

    private val footprint =
        CarbonFootprint(
            totalKg = 300.0,
            categories = listOf(CarbonCategory("flights", 200.0), CarbonCategory("stays", 60.0), CarbonCategory("ground", 40.0)),
            targetsHint =
                CarbonTargetsHint(
                    categories =
                        listOf(
                            CarbonTargetCategory(key = "flights", targetKey = "flights", currentKg = 200.0, floorKg = 120.0),
                            CarbonTargetCategory(key = "stays", targetKey = "stays", currentKg = 60.0, floorKg = 60.0, noteCode = "hotel_country_average"),
                            CarbonTargetCategory(key = "ground", targetKey = "transport", currentKg = 40.0, floorKg = 10.0),
                        ),
                ),
        )

    private val sent = mutableListOf<ReplanPatch>()

    private fun show() {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    CarbonPlannerCard(footprint, requestAppetite = 0.5, onReplan = { sent += it })
                }
            }
        }
    }

    @Test
    fun `sliders for adjustable categories, a note for hotels, re-plan needs a cut`() {
        show()
        compose.onNodeWithTag(CarbonPlannerTags.slider("flights")).performScrollTo()
        compose.onNodeWithTag(CarbonPlannerTags.slider("ground")).performScrollTo()
        compose.onNodeWithTag(CarbonPlannerTags.slider("total")).performScrollTo()
        compose.onNodeWithTag(CarbonPlannerTags.slider("stays")).assertDoesNotExist()
        compose.onNodeWithText("Hotel factors are country averages", substring = true).performScrollTo()
        compose.onNodeWithText("No change yet").performScrollTo()
        compose.onNodeWithTag(CarbonPlannerTags.REPLAN).performScrollTo().assertIsNotEnabled()
        assertTrue(sent.isEmpty())
    }

    @Test
    fun `moving a slider shows the delta and re-plan sends the targets`() {
        show()
        compose.onNodeWithTag(CarbonPlannerTags.slider("flights")).performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(150f) }
        compose.onNodeWithText("−50 kg (−17%)").performScrollTo()
        compose.onNodeWithTag(CarbonPlannerTags.REPLAN).performScrollTo().assertIsEnabled().performClick()
        val patch = sent.single()
        assertEquals(250.0, patch.carbonTargetKg!!, 0.0)
        assertEquals(mapOf("flights" to 150.0, "stays" to 60.0, "transport" to 40.0), patch.carbonTargets)
        // cut 50/300 = 16.7 % → 1 − 0.1667 / 0.45 = 0.63, under the chosen 0.5 → 0.5
        assertEquals(0.5, patch.carbonAppetite!!, 0.0)
    }
}
