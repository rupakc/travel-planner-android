package io.github.rupakc.travelplanner.feature.results

import android.app.Application
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.search.StreamPhase
import io.github.rupakc.travelplanner.core.model.section.FlightsData
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.SectionStatus
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.sections.NoOpSectionActions
import io.github.rupakc.travelplanner.feature.results.sections.ResultsSection
import io.github.rupakc.travelplanner.feature.results.sections.info.TestRequest
import io.github.rupakc.travelplanner.feature.results.sections.info.fixture
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The co-pilot entry in the Results top bar: a plain navigation lambda, shown only with results and the flag. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w411dp-h891dp")
class ResultsCoPilotEntryTest {
    @get:Rule val compose = createComposeRule()

    private var opened = 0

    private val withResults =
        ResultsUiState(
            request = TestRequest,
            phase = StreamPhase.DONE,
            sections =
                listOf(
                    SectionUi(
                        ResultsSection.Flights,
                        SectionStatus.DONE,
                        fixture<FlightsData>(SectionId.FLIGHTS),
                        relevant = true,
                        expanded = false,
                    ),
                ),
        )

    private fun show(state: ResultsUiState, available: Boolean) {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                ResultsScreen(
                    state = state,
                    onEvent = {},
                    actions = NoOpSectionActions,
                    onBack = {},
                    onOpenMyPlan = {},
                    coPilotAvailable = available,
                    onOpenCoPilot = { opened++ },
                )
            }
        }
    }

    @Test
    fun `the action shows with results and the flag, is 48 dp and opens the co-pilot`() {
        show(withResults, available = true)
        compose.onNodeWithContentDescription("Trip co-pilot").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, opened)
    }

    @Test
    fun `the action is hidden without the flag`() {
        show(withResults, available = false)
        compose.onNodeWithContentDescription("Trip co-pilot").assertDoesNotExist()
    }

    @Test
    fun `the action is hidden while there are no results`() {
        show(withResults.copy(sections = emptyList()), available = true)
        compose.onNodeWithContentDescription("Trip co-pilot").assertDoesNotExist()
    }

    @Test
    fun `the action is hidden without a search`() {
        show(withResults.copy(request = null), available = true)
        compose.onNodeWithContentDescription("Trip co-pilot").assertDoesNotExist()
    }
}
