package io.github.rupakc.travelplanner.core.ui.verification

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.ItemVerification
import io.github.rupakc.travelplanner.core.model.section.ItemVerifier
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.core.ui.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Positive-only per-item badge (verified-badges, web `itemSignal`): one chip for a genuine positive signal,
 * nothing at all for `partial` / `unverified` / `conflict` / `pending` / absent payloads.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ItemVerificationBadgeTest {
    @get:Rule val compose = createComposeRule()

    private val twoSites = listOf(ItemVerifier(id = "link", status = "pass"), ItemVerifier(id = "web_search", status = "pass"))
    private val verified = ItemVerification(status = "verified", verifiers = twoSites)

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                Column {
                    Text("anchor")
                    content()
                }
            }
        }
    }

    @Test
    fun `each positive signal shows its label`() {
        show {
            ItemVerificationBadge(verified, ItemVerificationKind.Activity, subject = "Tour")
            ItemVerificationBadge(null, ItemVerificationKind.Flight, liveFare = true, subject = "JAL 1")
            ItemVerificationBadge(null, ItemVerificationKind.Hotel, linkVerified = true, subject = "Park Hyatt")
        }
        listOf("Verified", "Live fare", "Found online").forEach {
            compose.onNodeWithText(it, useUnmergedTree = true).assertExists()
        }
    }

    @Test
    fun `non-positive and absent payloads render nothing`() {
        show {
            ItemVerificationBadge(null, ItemVerificationKind.Activity, subject = "A")
            ItemVerificationBadge(ItemVerification(status = "partial"), ItemVerificationKind.Activity)
            ItemVerificationBadge(ItemVerification(status = "unverified"), ItemVerificationKind.Activity)
            ItemVerificationBadge(ItemVerification(status = "conflict"), ItemVerificationKind.Activity, linkVerified = true)
            ItemVerificationBadge(verified.copy(pending = true), ItemVerificationKind.Activity)
            // A stored claim without two websites behind it
            ItemVerificationBadge(ItemVerification(status = "verified", authority = "official"), ItemVerificationKind.Event)
        }
        compose.onNodeWithText("anchor").assertExists()
        assertEquals(0, compose.onAllNodesWithText("Verified", substring = true, useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Found online", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun `itemSignalOf applies the positive-only priority and flight-only live fare`() {
        assertEquals(ItemVerificationSignal.Verified, itemSignalOf(verified, ItemVerificationKind.Activity, false, false))
        // A page on a government host is one website: items never show Official
        assertEquals(ItemVerificationSignal.Verified, itemSignalOf(verified.copy(authority = "official"), ItemVerificationKind.Event, false, false))
        assertNull(itemSignalOf(ItemVerification(status = "conflict"), ItemVerificationKind.Activity, liveFare = false, linkVerified = true))
        assertNull(itemSignalOf(verified.copy(pending = true), ItemVerificationKind.Activity, false, false))
        assertNull(itemSignalOf(ItemVerification(status = "partial"), ItemVerificationKind.Activity, false, false))
        // live_fare is a flight-only signal.
        assertEquals(ItemVerificationSignal.Live, itemSignalOf(null, ItemVerificationKind.Flight, liveFare = true, linkVerified = false))
        assertNull(itemSignalOf(null, ItemVerificationKind.Activity, liveFare = true, linkVerified = false))
        assertEquals(ItemVerificationSignal.Found, itemSignalOf(null, ItemVerificationKind.Hotel, liveFare = false, linkVerified = true))
        // Priority: verified > live > found.
        assertEquals(
            ItemVerificationSignal.Verified,
            itemSignalOf(verified, ItemVerificationKind.Flight, liveFare = true, linkVerified = true),
        )
        assertEquals(ItemVerificationSignal.Live, itemSignalOf(null, ItemVerificationKind.Flight, liveFare = true, linkVerified = true))
    }

    @Test
    fun `labels, verifier names and notes`() {
        assertEquals(R.string.item_verify_status_official, itemSignalLabelRes(ItemVerificationSignal.Official))
        assertEquals(R.string.item_verify_found, itemSignalLabelRes(ItemVerificationSignal.Found))
        assertEquals(R.string.item_verify_v_web_search, itemVerifierLabelRes("web_search"))
        assertEquals(R.string.item_verify_v_other, itemVerifierLabelRes("brand_new"))
        assertEquals(
            listOf(R.string.item_verify_official_note, R.string.item_verify_flight_note_live, R.string.item_verify_independent_note),
            itemSignalNotes(ItemVerificationSignal.Official, ItemVerificationKind.Flight, liveFare = true),
        )
        assertEquals(
            listOf(R.string.item_verify_flight_note, R.string.item_verify_independent_note),
            itemSignalNotes(ItemVerificationSignal.Verified, ItemVerificationKind.Flight),
        )
        assertEquals(listOf(R.string.item_verify_independent_note), itemSignalNotes(ItemVerificationSignal.Verified, ItemVerificationKind.Activity))
        assertEquals(listOf(R.string.item_verify_live_note), itemSignalNotes(ItemVerificationSignal.Live, ItemVerificationKind.Flight))
        assertEquals(listOf(R.string.item_verify_found_note), itemSignalNotes(ItemVerificationSignal.Found, ItemVerificationKind.Hotel))
    }

    @Test
    fun `only http and https evidence links are offered`() {
        assertEquals("https://gov.example/x", safeEvidenceUrl(" https://gov.example/x "))
        assertNull(safeEvidenceUrl("javascript:alert(1)"))
        assertNull(safeEvidenceUrl("intent://x"))
        assertNull(safeEvidenceUrl(ItemVerifier().url))
    }
}
