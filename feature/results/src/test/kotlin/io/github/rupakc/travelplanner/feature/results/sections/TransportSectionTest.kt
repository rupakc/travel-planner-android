package io.github.rupakc.travelplanner.feature.results.sections

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.section.TransportData
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.sections.info.FakeSectionActions
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The "How to get there" card renders the leg, option summary, operators, nearest station and a labelled price. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w411dp-h1700dp")
class TransportSectionTest {
    @get:Rule val compose = createComposeRule()

    private val actions = FakeSectionActions()

    private fun render(json: String) {
        val data = TravelJson.decodeFromString(TransportData.serializer(), json)
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                Column(Modifier.verticalScroll(rememberScrollState())) { TransportSectionContent(data, actions) }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `a train option shows its summary, operators, station hint and a live price`() {
        render(
            """
            {"modes":["train"],"source":"ai",
             "legs":[{"from":"Paris","to":"Lyon",
               "access_points":{"train":{"from":[{"name":"Gare de Lyon"}],"to":[]}},
               "options":[{"mode":"train","summary":"TGV direct","duration":"1h 57m","transfers":0,
                 "operators":["SNCF"],"price":{"amount":45,"currency":"EUR","per":"person","basis":"live"}}]}]}
            """.trimIndent(),
        )
        compose.onNodeWithText("Paris → Lyon").assertIsDisplayed()
        compose.onNodeWithText("TGV direct").assertIsDisplayed()
        compose.onNodeWithText("SNCF").assertIsDisplayed()
        compose.onNodeWithText("Gare de Lyon", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Live", substring = true).assertIsDisplayed()
    }

    @Test
    fun `an estimated fare is labelled as an estimate`() {
        render(
            """{"legs":[{"from":"A","to":"B","options":[{"mode":"bus","summary":"Coach",
               "price":{"amount":20,"currency":"USD","per":"person","basis":"estimate"}}]}]}""",
        )
        compose.onNodeWithText("Estimated", substring = true).assertIsDisplayed()
    }

    @Test
    fun `an amount with no currency shows a label-only chip, never a bare number`() {
        render(
            """{"legs":[{"from":"A","to":"B","options":[{"mode":"train","summary":"Rail",
               "price":{"amount":45,"per":"person","basis":"estimate"}}]}]}""",
        )
        compose.onNodeWithText("Estimated", substring = true).assertIsDisplayed()
        // The figure must not appear without a currency (never invent one).
        compose.onAllNodesWithText("45", substring = true).assertCountEquals(0)
    }

    @Test
    fun `adding a journey to the plan stores it with its leg endpoints`() {
        render(
            """{"legs":[{"from":"Paris","to":"Lyon","options":[{"mode":"train","summary":"TGV direct",
               "price":{"amount":45,"currency":"EUR","per":"person","basis":"live"}}]}]}""",
        )
        compose.onNodeWithText("Add to plan").performClick()
        compose.waitForIdle()

        val pick = actions.value.transport.single()
        assertEquals("Paris", pick.from)
        assertEquals("Lyon", pick.to)
        assertEquals("train", pick.mode)
        assertEquals("TGV direct", pick.summary)
        // The button now reflects that it is in the plan.
        compose.onNodeWithText("In your plan").assertIsDisplayed()
    }
}
