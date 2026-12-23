package io.github.rupakc.travelplanner.core.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.Verification
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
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
        compose.setContent { TravelTheme(themeMode = ThemeMode.LIGHT) { VerificationChip(Verification(level = "verified", label = "Verified")) } }
        compose.onNodeWithText("Verificado", substring = true, useUnmergedTree = true).assertExists()
    }

    /**
     * Positive-only (new rule): partial, unverified ("AI-generated"), conflict and the transient pending
     * state show NO chip at all — only a verified or official section gets a header chip.
     */
    @Test
    fun `non-verified sections show no chip`() {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                Column {
                    VerificationChip(Verification(level = "partial", label = "Partly verified", confidence = 0.72))
                    VerificationChip(Verification(level = "unverified", label = "AI-generated", confidence = 0.2))
                    VerificationChip(Verification(level = "conflict", label = "Check details"))
                    VerificationChip(Verification(level = "verified", label = "Verified", pending = true))
                }
            }
        }
        compose.onNodeWithText("Verificado en parte", substring = true, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("0,72", substring = true, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("0,20", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    /** A fully verified chip stays plain (confidence is 1.0 by definition). */
    @Test
    fun `verified stays plain without a confidence number`() {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) { VerificationChip(Verification(level = "verified", label = "Verified", confidence = 1.0)) }
        }
        compose.onNodeWithText("·", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    /** Verified-badges Part 2: an official-source section reads "Official" (es "Oficial") and appends its as-of date. */
    @Test
    fun `an official section shows the official chip with its as-of date`() {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) { VerificationChip(Verification(level = "verified", authority = "official", asOf = "2026-03-01")) }
        }
        compose.onNodeWithText("Oficial", substring = true, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("a fecha de", substring = true, useUnmergedTree = true).assertExists()
    }
}
