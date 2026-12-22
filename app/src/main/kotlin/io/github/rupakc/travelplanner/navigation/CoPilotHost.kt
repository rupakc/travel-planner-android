package io.github.rupakc.travelplanner.navigation

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import io.github.rupakc.travelplanner.R
import io.github.rupakc.travelplanner.core.designsystem.component.TpSmallFloatingActionButton
import io.github.rupakc.travelplanner.core.ui.R as CoreUiR
import io.github.rupakc.travelplanner.core.ui.itinerary.CoPilotAsker
import io.github.rupakc.travelplanner.core.ui.itinerary.LocalCoPilotAsker
import io.github.rupakc.travelplanner.core.ui.itinerary.LocalCoPilotOpen
import io.github.rupakc.travelplanner.core.ui.itinerary.LocalCoPilotPanel

/**
 * The app-wide trip co-pilot (web `CoPilotProvider` + `CoPilotDrawer`): one docked sheet available on every signed-in
 * screen, not just Results. Holds the sheet state, offers [LocalCoPilotOpen] (a plain "open") and [LocalCoPilotAsker]
 * (open with a seeded question, used by itinerary slots) to [content], and renders `LocalCoPilotPanel` in a modal
 * bottom sheet. The panel is composed with the shell's ViewModelStoreOwner (the activity), so its ViewModel — and the
 * transcript — persist across navigation for a single ongoing conversation. Inert (both locals null, no sheet) while
 * [available] is false (`features.workspace_v2` off). [onOpenFullChat] is the panel's "Open in full chat" exit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CoPilotHost(
    available: Boolean,
    onOpenFullChat: () -> Unit,
    content: @Composable () -> Unit,
) {
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    var seed by rememberSaveable { mutableStateOf<String?>(null) }
    var seedIntent by rememberSaveable { mutableStateOf<String?>(null) }
    var seedNonce by rememberSaveable { mutableIntStateOf(0) }
    val open: (() -> Unit)? =
        remember(available) {
            if (available) {
                {
                    seed = null
                    seedIntent = null
                    seedNonce++
                    sheetOpen = true
                }
            } else {
                null
            }
        }
    val asker =
        remember(available) {
            if (available) {
                CoPilotAsker { prompt, intent ->
                    seed = prompt
                    seedIntent = intent
                    seedNonce++
                    sheetOpen = true
                }
            } else {
                null
            }
        }
    CompositionLocalProvider(LocalCoPilotAsker provides asker, LocalCoPilotOpen provides open) {
        content()
    }
    val owner = LocalViewModelStoreOwner.current
    val panel = LocalCoPilotPanel.current
    val showSheet = available && sheetOpen
    if (showSheet && owner != null && panel != null) {
        ModalBottomSheet(onDismissRequest = { sheetOpen = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            // The sheet renders in its own window, whose default owner is not the shell entry: re-provide ours so the
            // panel's CoPilotViewModel is the app-scoped instance (one persistent conversation).
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                panel(
                    seed,
                    seedNonce,
                    seedIntent,
                    {
                        sheetOpen = false
                        onOpenFullChat()
                    },
                    { sheetOpen = false },
                    Modifier,
                )
            }
        }
    }
}

/**
 * The global "open the trip co-pilot" launcher (web's floating button): a small FAB that opens the docked sheet via
 * [LocalCoPilotOpen]. Renders nothing when no opener is provided (co-pilot off), so callers can place it unconditionally.
 */
@Composable
internal fun CoPilotLauncherFab(modifier: Modifier = Modifier) {
    val open = LocalCoPilotOpen.current ?: return
    val label = stringResource(R.string.copilot_open)
    TpSmallFloatingActionButton(
        onClick = open,
        modifier = modifier.semantics { contentDescription = label },
        tid = "page.copilot_open",
    ) {
        Icon(painterResource(CoreUiR.drawable.ic_copilot), contentDescription = null)
    }
}
