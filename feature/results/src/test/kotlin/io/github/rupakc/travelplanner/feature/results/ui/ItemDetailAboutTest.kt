package io.github.rupakc.travelplanner.feature.results.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import io.github.rupakc.travelplanner.feature.results.sections.info.TourAboutNote
import io.github.rupakc.travelplanner.feature.results.sections.info.TourAboutParts
import io.github.rupakc.travelplanner.feature.results.sections.info.eventDetail
import io.github.rupakc.travelplanner.feature.results.sections.info.tourAbout
import io.github.rupakc.travelplanner.feature.results.sections.info.tourAboutParts
import io.github.rupakc.travelplanner.feature.results.sections.info.tourAboutRows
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
    fun `tour about parts - provider text first, AI text apart, one sentence that fits`() {
        val snippet = "Discover the Gothic Quarter on a relaxed stroll led by a local historian."
        val ai = "A fuller text written from the record."
        // An older backend's record (no new fields): the provider text alone, no sentence.
        assertEquals(TourAboutParts(snippet, null, null), tourAboutParts(WalkingTour(description = snippet)))
        // The tour page's full text wins over the listing description; complete text gets no sentence.
        assertEquals(TourAboutParts(longText, null, null), tourAboutParts(WalkingTour(about = longText, description = snippet)))
        // Cut-off provider text with an AI text: both shown, and the AI sentence (never the "beginning" one as well).
        assertEquals(
            TourAboutParts(snippet, ai, TourAboutNote.AI),
            tourAboutParts(WalkingTour(description = snippet, aboutTruncated = true, aboutAi = ai)),
        )
        // The AI sentence shows only with the AI field.
        assertEquals(TourAboutParts(snippet, null, TourAboutNote.PARTIAL), tourAboutParts(WalkingTour(description = snippet, aboutTruncated = true)))
        assertEquals(TourAboutParts(snippet, null, null), tourAboutParts(WalkingTour(description = snippet, aboutTruncated = false, aboutAi = "   ")))
        // A lone AI text is still labelled; nothing at all gives nothing.
        assertEquals(TourAboutParts(null, ai, TourAboutNote.AI), tourAboutParts(WalkingTour(aboutAi = ai, aboutTruncated = true)))
        assertEquals(TourAboutParts(null, null, null), tourAboutParts(WalkingTour(aboutTruncated = true, reason = "Why")))
        // Never shortened.
        assertEquals(longText, tourAboutParts(WalkingTour(about = longText)).provider)
    }

    @Test
    fun `tour sheet shows the whole provider text, the AI text under it and the plain AI sentence`() {
        val snippet = "Discover the Gothic Quarter on a relaxed stroll led by a local historian."
        val ai = "A fuller text written from the record.\n\nIts second paragraph."
        val tour = WalkingTour(name = "Gothic Quarter Free Tour", description = snippet, aboutTruncated = true, aboutAi = ai)
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                Column(Modifier.width(320.dp)) { tourAboutRows(tour).forEach { DetailRowView(it) } }
            }
        }
        compose.onNodeWithText(snippet, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("A fuller text written from the record.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Its second paragraph.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Written by AI from the details above; check the provider's page.", useUnmergedTree = true).assertExists()
        // One "About" heading (the AI block has none of its own) and no "beginning of" sentence beside the AI one.
        assertEquals(1, compose.onAllNodesWithText("About", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(
            0,
            compose
                .onAllNodesWithText("This is only the beginning of the provider's description. The rest is on their page.", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .size,
        )
    }

    @Test
    fun `MIN4 - the AI label row comes before the AI text row`() {
        val tour = WalkingTour(description = "Snippet of the walk.", aboutTruncated = true, aboutAi = "Fuller AI text.")
        var kinds: List<String> = emptyList()
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                kinds =
                    tourAboutRows(tour).map {
                        when (it) {
                            is DetailRow.About -> "about"
                            is DetailRow.Note -> "note"
                            else -> "other"
                        }
                    }
            }
        }
        compose.runOnIdle {
            // provider About, then the AI label (note), then the AI About.
            assertEquals(listOf("about", "note", "about"), kinds)
        }
    }

    @Test
    fun `tour sheet without the AI field shows no AI sentence`() {
        val snippet = "Discover the Gothic Quarter on a relaxed stroll led by a local historian."
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                Column(Modifier.width(320.dp)) {
                    tourAboutRows(WalkingTour(description = snippet, aboutTruncated = true)).forEach { DetailRowView(it) }
                    tourAboutRows(WalkingTour(about = longText)).forEach { DetailRowView(it) }
                }
            }
        }
        assertEquals(
            0,
            compose.onAllNodesWithText("Written by AI from the details above; check the provider's page.", useUnmergedTree = true).fetchSemanticsNodes().size,
        )
        // Only the cut-off one says where the rest is; the complete text has no sentence at all.
        assertEquals(
            1,
            compose
                .onAllNodesWithText("This is only the beginning of the provider's description. The rest is on their page.", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .size,
        )
        compose.onNodeWithText(longText, useUnmergedTree = true).assertExists()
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
    fun `event detail links the real page, then source_url, else a find-online search`() {
        var withUrl: DetailContent? = null
        var withSource: DetailContent? = null
        var neither: DetailContent? = null
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                withUrl = eventDetail(TravelEvent(name = "Festa", url = "https://tickets.example/festa"))
                withSource = eventDetail(TravelEvent(name = "Fair", sourceUrl = "https://city.example/fair"))
                neither = eventDetail(TravelEvent(name = "Parade"))
            }
        }
        compose.runOnIdle {
            // A model url wins and keeps the "Book" label.
            assertEquals("https://tickets.example/festa", withUrl?.bookingUrl)
            assertEquals("Book", withUrl?.bookingLabel)
            // No model url: the verifier-found source_url is linked next (still "Book").
            assertEquals("https://city.example/fair", withSource?.bookingUrl)
            assertEquals("Book", withSource?.bookingLabel)
            // Neither: a labelled "Find online" web search, never an empty or fabricated link.
            assertEquals("Find online", neither?.bookingLabel)
            assertTrue(neither?.bookingUrl.orEmpty().startsWith("https://www.google.com/search?q="))
            assertTrue(neither?.bookingUrl.orEmpty().contains("Parade"))
        }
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
