package io.github.rupakc.travelplanner.core.designsystem.component

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Bottom navigation-bar inset for a control that docks or floats at the bottom edge of the screen (a FAB, a docked
 * action bar, the "My Plan" bar, a sticky button row).
 *
 * The app is edge-to-edge, so a bottom-anchored control draws behind the system navigation bar (gesture pill or the
 * 3-button panel — the inset covers both) unless it pads for it. Apply this to the control itself, or — to keep a
 * full-bleed surface colour running behind the bar — to the *content* inside that surface (the pattern the "My Plan"
 * bar and the plan save bar use: a full-width surface, with this on the inner row).
 *
 * It reads the *remaining* navigation-bar inset, so it is safe even where a parent already lifts the control clear of
 * the bar — a Material bottom navigation bar / navigation rail scaffold, a `ModalBottomSheet`, or the app shell when a
 * bottom bar is shown all consume that inset, leaving this to add nothing. It therefore never double-pads, which makes
 * it the single modifier every new bottom-anchored control can apply unconditionally.
 */
@Composable
fun Modifier.bottomBarInsets(): Modifier = windowInsetsPadding(WindowInsets.navigationBars)

/**
 * Bottom inset for a bottom-anchored text-input bar (a chat composer, a comment box): it clears the on-screen keyboard
 * while it is open and the system navigation bar while it is closed, taking the larger of the two so the two insets
 * never stack into a gap. Like [bottomBarInsets] it respects already-consumed insets, so it stays correct inside a
 * `ModalBottomSheet` (which consumes the navigation-bar inset but not the IME inset) and in a full-screen route alike.
 */
@Composable
fun Modifier.bottomInputBarInsets(): Modifier = windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
