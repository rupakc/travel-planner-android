package io.github.rupakc.travelplanner.feature.results.sections.info

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The multi-city coverage note shows its cities when present and renders nothing when the list is empty. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class MissingCitiesNoteTest {
    @get:Rule val compose = createComposeRule()

    private fun show(cities: List<String>) {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) { MissingCitiesNote(cities) }
        }
        compose.waitForIdle()
    }

    @Test
    fun `shows a single missing city`() {
        show(listOf("Singapore"))
        compose.onNodeWithText("No results found for Singapore").assertIsDisplayed()
    }

    @Test
    fun `joins several missing cities with commas in trip order`() {
        show(listOf("Singapore", "Bali"))
        compose.onNodeWithText("No results found for Singapore, Bali").assertIsDisplayed()
    }

    @Test
    fun `renders nothing when the list is empty`() {
        show(emptyList())
        compose.onNodeWithText("No results found for", substring = true).assertDoesNotExist()
    }

    @Test
    fun `ignores blank entries and renders nothing when all are blank`() {
        show(listOf("", "   "))
        compose.onNodeWithText("No results found for", substring = true).assertDoesNotExist()
    }
}
