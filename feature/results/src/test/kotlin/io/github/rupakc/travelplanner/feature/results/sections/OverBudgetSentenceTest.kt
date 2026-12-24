package io.github.rupakc.travelplanner.feature.results.sections

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.OverBudgetNote
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The one sentence on what costs more than the whole trip budget, and its show / hide text button (web `WithinBudget`). */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w411dp-h891dp")
class OverBudgetSentenceTest {
    @get:Rule val compose = createComposeRule()

    private var note by mutableStateOf(OverBudgetNote(hidden = 2, over = 2, allOver = false, revealed = false, budgetUsd = 1500.0))
    private var section by mutableStateOf(SectionId.HOTELS)
    private val asked = mutableListOf<Boolean>()

    private fun show() {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) { OverBudgetSentence(section, note, onShow = { asked += it }) }
        }
        compose.waitForIdle()
    }

    @Test
    fun `says how many hotels are hidden and why, and offers to show them`() {
        show()
        compose.onNodeWithText("2 hotels cost more for the whole stay than your whole trip budget of \$1,500 and are hidden.").assertIsDisplayed()
        compose.onNodeWithText("Show them").performClick()
        assertEquals(listOf(true), asked)
    }

    @Test
    fun `uses the singular and the section's own words`() {
        note = OverBudgetNote(hidden = 1, over = 1, allOver = false, revealed = false, budgetUsd = 1500.0)
        section = SectionId.PLACES_TO_SEE
        show()
        compose.onNodeWithText("1 place costs more to enter for your party than your whole trip budget of \$1,500 and is hidden.").assertIsDisplayed()
    }

    @Test
    fun `once shown it says how many are over and offers to hide them`() {
        note = OverBudgetNote(hidden = 0, over = 2, allOver = false, revealed = true, budgetUsd = 1500.0)
        show()
        compose.onNodeWithText("2 hotels in this list cost more for the whole stay than your whole trip budget of \$1,500.").assertIsDisplayed()
        compose.onNodeWithText("Hide them").performClick()
        assertEquals(listOf(false), asked)
    }

    @Test
    fun `says that nothing fits and that the cheapest are shown`() {
        note = OverBudgetNote(hidden = 1, over = 4, allOver = true, revealed = false, budgetUsd = 1500.0)
        show()
        compose.onNodeWithText("Nothing found here fits your whole trip budget of \$1,500. These are the cheapest options.").assertIsDisplayed()
        compose.onNodeWithText("Show all").performClick()
        assertEquals(listOf(true), asked)
    }

    @Test
    fun `offers no button when nothing fits and everything is already on screen`() {
        note = OverBudgetNote(hidden = 0, over = 2, allOver = true, revealed = false, budgetUsd = 1500.0)
        show()
        compose.onNodeWithText("Nothing found here fits your whole trip budget of \$1,500.").assertIsDisplayed()
        compose.onNodeWithText("Show all").assertDoesNotExist()
        compose.onNodeWithText("Show them").assertDoesNotExist()
        compose.onNodeWithText("Hide them").assertDoesNotExist()
    }
}
