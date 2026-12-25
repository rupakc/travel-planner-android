package io.github.rupakc.travelplanner.core.designsystem.component

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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

/**
 * The height of the current screen's own bottom bar (e.g. the results "My Plan" bar) — its full height including the
 * navigation-bar inset it already clears, measured and published by that bar, or `0.dp` when the screen has none.
 *
 * The app shell provides one shared holder around both the screen content and its floating launchers (the co-pilot and
 * feedback FABs). A screen's bottom bar writes its measured height into [MutableState.value]; the launchers read it and
 * sit ABOVE the bar instead of floating over its content (which hid the My Plan count/total). The holder flows down to
 * the launchers through this local even though the bar is not their ancestor — they are siblings under the shell.
 *
 * The default is an inert holder (writes ignored, reads `0.dp`) so a bar previewed or tested outside the shell is a
 * no-op. A bar must reset the value to `0.dp` when it leaves composition so a later screen without a bar reads zero.
 */
val LocalContentBottomBarHeight: androidx.compose.runtime.ProvidableCompositionLocal<MutableState<Dp>> =
    staticCompositionLocalOf { mutableStateOf(0.dp) }
