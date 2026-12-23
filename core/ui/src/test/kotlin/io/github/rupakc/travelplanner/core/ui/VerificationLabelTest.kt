package io.github.rupakc.travelplanner.core.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.Verification
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** R4 ui M6: the level reads in the app language even though the server sends an English `label`. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "es")
class VerificationLabelTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `known levels are localized, unknown ones keep the server label`() {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                Text(
                    verificationLabel(Verification(level = "verified", label = "Verified")) + " | " +
                        verificationLabel(Verification(level = "brand-new", label = "Novel")),
                )
            }
        }
        compose.onNodeWithText("Verificado | Novel").assertExists()
    }

    @Test
    fun `a verified chip shows the localized level`() {
        compose.setContent { TravelTheme(themeMode = ThemeMode.LIGHT) { VerificationChip(Verification(level = "verified", rules = 2)) } }
        compose.onNodeWithText("Verificado", substring = true, useUnmergedTree = true).assertExists()
    }

    /**
     * Positive-only: partial, unverified, conflict, the transient pending state and anything judged by the old
     * rules show NO chip at all — only a verified or official section gets a header chip.
     */
    @Test
    fun `non-verified sections show no chip`() {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                Column {
                    Text("anchor")
                    VerificationChip(Verification(level = "partial", rules = 2, confidence = 0.72))
                    VerificationChip(Verification(level = "unverified", rules = 2))
                    VerificationChip(Verification(level = "conflict", rules = 2))
                    VerificationChip(Verification(level = "verified", rules = 2, pending = true))
                    VerificationChip(Verification(level = "verified", confidence = 1.0))
                    VerificationChip(Verification(level = "verified", authority = "official"))
                }
            }
        }
        compose.onNodeWithText("anchor").assertExists()
        assertEquals(0, compose.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    /** The old score was never a measured probability, so it is never printed. */
    @Test
    fun `verified stays plain without a confidence number`() {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) { VerificationChip(Verification(level = "verified", confidence = 0.72, rules = 2)) }
        }
        compose.onNodeWithText("·", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    /** Verified-badges Part 2: an official-source section reads "Official" (es "Oficial") and appends its as-of date. */
    @Test
    fun `an official section shows the official chip with its as-of date`() {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                VerificationChip(Verification(level = "verified", authority = "official", asOf = "2026-03-01", rules = 2))
            }
        }
        compose.onNodeWithText("Oficial", substring = true, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("a fecha de", substring = true, useUnmergedTree = true).assertExists()
    }
}
