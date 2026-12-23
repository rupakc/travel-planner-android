package io.github.rupakc.travelplanner.feature.results.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.EventsData
import io.github.rupakc.travelplanner.core.model.section.ItemVerification
import io.github.rupakc.travelplanner.core.model.section.ItemVerifier
import io.github.rupakc.travelplanner.core.model.section.TravelEvent
import io.github.rupakc.travelplanner.core.model.section.WalkingTour
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.core.ui.items.ItemHeroTags
import io.github.rupakc.travelplanner.feature.results.sections.info.EventsBody
import io.github.rupakc.travelplanner.feature.results.sections.info.TourAbout
import io.github.rupakc.travelplanner.feature.results.sections.info.tourAbout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** C4 About text (complete, precedence, paragraphs), C2 provider links, C5 hero and C3 badge on event cards. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w360dp-h2400dp-xxhdpi")
class ItemDetailAboutTest {
    @get:Rule val compose = createComposeRule()

    private val longText = (1..30).joinToString(" ") { "Sentence number $it about the old quarter and its history." }

    @Test
    fun `about precedence - event about before description, tour about then description then reason`() {
        assertEquals("Rich about.", aboutText("Rich about.", "Short."))
        assertEquals("Short.", aboutText(null, "Short."))
        assertEquals("Short.", aboutText("   ", "Short."))
        assertNull(aboutText(null, " ", ""))
        assertEquals(TourAbout("Full page text.", isSummary = false), tourAbout(WalkingTour(about = "Full page text.", description = "Desc", reason = "Why")))
        assertEquals(TourAbout("Desc", isSummary = false), tourAbout(WalkingTour(description = "Desc", reason = "Why")))
        assertEquals(TourAbout("Why", isSummary = true), tourAbout(WalkingTour(reason = "Why")))
        assertNull(tourAbout(WalkingTour()))
    }

    @Test
    fun `about text is never shortened and keeps paragraph breaks`() {
        val raw = "$longText\n\n  Second   paragraph.\r\n  \r\nThird."
        val text = requireNotNull(aboutText(raw))
        assertEquals("$longText\n\nSecond paragraph.\n\nThird.", text)
        assertTrue(text.length >= longText.length)
    }

    @Test
    fun `provider links - http only, deduplicated, without the primary booking url`() {
        val links =
            listOf(
                DetailLink("Google Flights", "https://www.google.com/travel/flights?q=x"),
                DetailLink("Skyscanner", "https://www.skyscanner.com/transport/flights/lis/jfk/270501/"),
                DetailLink("Skyscanner again", "https://www.skyscanner.com/transport/flights/lis/jfk/270501/"),
                DetailLink("Bad", "javascript:alert(1)"),
                DetailLink(" ", "https://www.kayak.com/flights/LIS-JFK/2027-05-01"),
            )
        assertEquals(listOf("Skyscanner"), detailLinks(links, exclude = "https://www.google.com/travel/flights?q=x").map { it.label })
    }

    @Test
    fun `the about row shows the whole long text without ellipsis`() {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                Box(Modifier.width(320.dp)) { DetailRowView(DetailRow.About("About", "$longText\n\nLast paragraph.")) }
            }
        }
        val node = compose.onNodeWithText(longText, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Last paragraph.", useUnmergedTree = true).assertExists()
        val results = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val layout = results.single()
        // The whole text is shown (no maxLines/overflow on the About row): it isn't clamped or
        // ellipsized. Robolectric's stub font metrics don't wrap text realistically, so the exact
        // line count isn't assertable here (the on-device smoke test covers real layout).
        assertFalse("About text must not be clamped", layout.hasVisualOverflow)
        assertFalse(layout.isLineEllipsized(layout.lineCount - 1))
    }

    @Test
    fun `event cards show no hero without a real image, and a positive chip only on a verified event`() {
        // batch-4 #1: no image → no hero area at all (no illustration, no placeholder).
        // Verified badges: a positive-only per-item chip now shows on a verified event ("Verified");
        // an unverified event shows no chip (this supersedes batch-4 #2's per-item rule for positive signals).
        val twoSites = listOf(ItemVerifier(id = "link", status = "pass"), ItemVerifier(id = "web_search", status = "pass"))
        val data =
            EventsData(
                results =
                    listOf(
                        TravelEvent(name = "Festa", category = "festival", verification = ItemVerification(status = "verified", verifiers = twoSites)),
                        TravelEvent(name = "Market", category = "market"),
                    ),
            )
        compose.setContent { TravelTheme(themeMode = ThemeMode.LIGHT) { EventsBody(data, { false }, {}) } }
        assertEquals(0, compose.onAllNodesWithTag(ItemHeroTags.PHOTO, useUnmergedTree = true).fetchSemanticsNodes().size)
        // Exactly one card (the verified "Festa") shows the positive chip; the unverified "Market" shows none.
        assertEquals(1, compose.onAllNodesWithText("Verified", useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
