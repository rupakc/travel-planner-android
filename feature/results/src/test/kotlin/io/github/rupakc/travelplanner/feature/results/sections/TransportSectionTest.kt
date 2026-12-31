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
import androidx.compose.ui.test.onNodeWithContentDescription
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
    fun `the card shows duration, a direct badge and a carbon badge as pills`() {
        render(
            """{"legs":[{"from":"Paris","to":"Lyon","options":[{"mode":"train","summary":"TGV",
               "duration":"1h 57m","transfers":0,"carbon_kg":9,
               "price":{"amount":45,"currency":"EUR","per":"person","basis":"live"}}]}]}""",
        )
        compose.onNodeWithText("1h 57m").assertIsDisplayed()
        compose.onNodeWithText("Direct").assertIsDisplayed()
        compose.onNodeWithText("CO₂e", substring = true).assertIsDisplayed()
    }

    @Test
    fun `view details opens a sheet with route facts and a view-route source link`() {
        render(
            """
            {"legs":[{"from":"Paris","to":"Lyon",
               "access_points":{"train":{"from":[{"name":"Gare de Lyon"}],"to":[{"name":"Gare Part-Dieu"}]}},
               "options":[{"mode":"train","summary":"TGV direct","duration":"1h 57m","transfers":0,
                 "operators":["SNCF"],"booking_url":"https://www.sncf-connect.com/route/42",
                 "price":{"amount":45,"currency":"EUR","per":"person","basis":"live"}}]}]}
            """.trimIndent(),
        )
        compose.onNodeWithContentDescription("View details for TGV direct").performClick()
        compose.waitForIdle()
        // Sheet-only labels (the card shows values, not these labels):
        compose.onNodeWithText("Mode").assertExists()
        compose.onNodeWithText("Duration").assertExists()
        compose.onNodeWithText("Operators").assertExists()
        // Nearest stations: one "Mode: from → to" line, filtered to the option's own mode (web parity).
        compose.onNodeWithText("Nearest stations").assertExists()
        compose.onNodeWithText("Train: Gare de Lyon → Gare Part-Dieu", substring = true).assertExists()
        // A real booking_url → the source link reads "View route".
        compose.onNodeWithText("View route").assertExists()
    }

    @Test
    fun `the detail sheet shows the step-by-step route, caveats and a maps link`() {
        render(
            """
            {"legs":[{"from":"Paris","to":"Nice",
               "options":[{"mode":"mixed","summary":"Train + coach","duration":"7h","transfers":1,
                 "segments":[
                   {"mode":"train","from":"Paris","to":"Marseille","operator":"SNCF","duration":"3h20m"},
                   {"mode":"bus","from":"Marseille","to":"Nice","operator":"FlixBus","duration":"2h45m"}],
                 "price":{"amount":60,"currency":"EUR","per":"person","basis":"estimate"}}]}],
             "notes":"Book coach seats ahead in summer."}
            """.trimIndent(),
        )
        compose.onNodeWithContentDescription("View details for Train + coach").performClick()
        compose.waitForIdle()
        // The step-by-step route: a "Route" section with one line per segment (mode · from → to · operator · duration).
        compose.onNodeWithText("Route").assertExists()
        compose.onNodeWithText("Paris → Marseille", substring = true).assertExists()
        compose.onNodeWithText("Marseille → Nice", substring = true).assertExists()
        compose.onNodeWithText("FlixBus", substring = true).assertExists()
        // Section caveats are shown under a "Good to know" heading in the sheet (the heading is sheet-only; the
        // caveat text itself also appears in the section body, so it matches twice once the sheet is open).
        compose.onNodeWithText("Good to know").assertExists()
        compose.onAllNodesWithText("Book coach seats ahead in summer.", substring = true).assertCountEquals(2)
        // The sheet footer offers the Maps link via the app's "Open {provider}" convention — never a doubled "Open Open".
        compose.onNodeWithText("Open Google Maps").assertExists()
        compose.onAllNodesWithText("Open Open", substring = true).assertCountEquals(0)
    }

    @Test
    fun `every card carries an Open in Maps directions link`() {
        render(
            """{"legs":[{"from":"Paris","to":"Lyon","options":[{"mode":"train","summary":"TGV direct",
               "price":{"amount":45,"currency":"EUR","per":"person","basis":"live"}}]}]}""",
        )
        // The leg endpoints alone are enough to build the Google Maps directions link (no segments needed).
        compose.onNodeWithText("Open in Maps").assertIsDisplayed()
    }

    @Test
    fun `a malformed segments value does not drop the option`() {
        render(
            """{"legs":[{"from":"A","to":"B","options":[{"mode":"bus","summary":"Coach",
               "segments":{},"price":{"amount":20,"currency":"USD","per":"person","basis":"estimate"}}]}]}""",
        )
        // Tolerant decoding: `segments` as an object (not an array) → empty list, and the option's card still renders.
        compose.onNodeWithText("Coach").assertIsDisplayed()
    }

    @Test
    fun `a leg with no endpoints and no segments shows no maps link`() {
        render("""{"legs":[{"options":[{"mode":"bus","summary":"Coach"}]}]}""")
        // Never a broken/guessed link: with nothing to route between, the Maps link is absent.
        compose.onAllNodesWithText("Open in Maps").assertCountEquals(0)
    }

    @Test
    fun `with no booking url the detail sheet offers a find-routes-online search link`() {
        render(
            """{"legs":[{"from":"A","to":"B","options":[{"mode":"bus","summary":"Coach",
               "price":{"amount":20,"currency":"USD","per":"person","basis":"estimate"}}]}]}""",
        )
        compose.onNodeWithContentDescription("View details for Coach").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Find routes online").assertExists()
    }

    @Test
    fun `the detail sheet shares the card's single plan selection`() {
        render(
            """{"legs":[{"from":"Paris","to":"Lyon","options":[{"mode":"train","summary":"TGV direct",
               "price":{"amount":45,"currency":"EUR","per":"person","basis":"live"}}]}]}""",
        )
        // Select on the card (only one Add-to-plan before the sheet opens).
        compose.onNodeWithText("Add to plan").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("View details for TGV direct").performClick()
        compose.waitForIdle()
        // Card and sheet both reflect the selection, and it is ONE pick, not two.
        compose.onAllNodesWithText("In your plan").assertCountEquals(2)
        assertEquals(1, actions.value.transport.size)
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
