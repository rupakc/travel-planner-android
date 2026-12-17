package io.github.rupakc.travelplanner.core.ui.itinerary

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/**
 * The co-pilot content shown in the docked sheet over Results (web `CoPilotDrawer`). [seed] is a prompt to ask once per
 * [seedNonce] value (null = just open); [onOpenFullChat] leaves for the full chat and [onClose] dismisses the sheet.
 * Features never depend on each other, so the app shell supplies this through [LocalCoPilotPanel].
 */
typealias CoPilotPanel =
    @Composable (
        seed: String?,
        seedNonce: Int,
        onOpenFullChat: () -> Unit,
        onClose: () -> Unit,
        modifier: Modifier,
    ) -> Unit

/** The co-pilot panel of the current screen, or null: Results then never opens the docked sheet. */
val LocalCoPilotPanel = staticCompositionLocalOf<CoPilotPanel?> { null }
