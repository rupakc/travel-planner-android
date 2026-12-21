package io.github.rupakc.travelplanner.core.ui.verification

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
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

/** Per-item verification chip (C3): one label per state, nothing for absent / unknown payloads, honest notes. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ItemVerificationBadgeTest {
    @get:Rule val compose = createComposeRule()

    private fun show(vararg items: ItemVerification?) {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                Column {
                    Text("anchor")
                    items.forEach { ItemVerificationBadge(it, subject = "Castle") }
                }
            }
        }
    }

    @Test
    fun `each state shows its label`() {
        show(
            ItemVerification(status = "verified", passed = 2, total = 2),
            ItemVerification(status = "partial"),
            ItemVerification(status = "unverified"),
            ItemVerification(status = "conflict"),
            ItemVerification(status = "verified", pending = true),
        )
        listOf("Verified", "Partly verified", "Unverified", "Check details", "Checking…").forEach {
            compose.onNodeWithText(it, useUnmergedTree = true).assertExists()
        }
    }

    @Test
    fun `null and unknown statuses render nothing`() {
        show(null, ItemVerification(status = "something-new"), ItemVerification())
        compose.onNodeWithText("anchor").assertExists()
        assertEquals(0, compose.onAllNodesWithText("Verified", substring = true, useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Unverified", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun `labels, verifier names and notes`() {
        assertEquals(R.string.item_verify_checking, itemVerificationLabelRes(ItemVerification(status = "conflict", pending = true)))
        assertEquals(R.string.item_verify_unverified, itemVerificationLabelRes(ItemVerification(status = "unverified")))
        assertEquals(R.string.item_verify_v_web_search, itemVerifierLabelRes("web_search"))
        assertEquals(R.string.item_verify_v_other, itemVerifierLabelRes("brand_new"))
        assertEquals(
            listOf(R.string.item_verify_flight_note, R.string.item_verify_independent_note),
            itemVerificationNotes(ItemVerification(status = "verified"), ItemVerificationKind.Flight),
        )
        assertEquals(
            listOf(R.string.item_verify_number_note, R.string.item_verify_conflict_note, R.string.item_verify_independent_note),
            itemVerificationNotes(ItemVerification(status = "conflict"), ItemVerificationKind.EmergencyNumber),
        )
        assertEquals(listOf(R.string.item_verify_unverified_note), itemVerificationNotes(ItemVerification(status = "unverified"), ItemVerificationKind.Item))
        assertEquals(emptyList<Int>(), itemVerificationNotes(ItemVerification(status = "unverified", pending = true), ItemVerificationKind.Item))
    }

    @Test
    fun `only http and https evidence links are offered`() {
        assertEquals("https://gov.example/x", safeEvidenceUrl(" https://gov.example/x "))
        assertNull(safeEvidenceUrl("javascript:alert(1)"))
        assertNull(safeEvidenceUrl("intent://x"))
        assertNull(safeEvidenceUrl(ItemVerifier().url))
    }
}
