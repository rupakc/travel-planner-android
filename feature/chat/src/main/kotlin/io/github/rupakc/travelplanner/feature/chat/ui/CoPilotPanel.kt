package io.github.rupakc.travelplanner.feature.chat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rupakc.travelplanner.core.designsystem.component.TpIconButton
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.ui.rememberLinkOpener
import io.github.rupakc.travelplanner.feature.chat.CoPilotEffect
import io.github.rupakc.travelplanner.feature.chat.CoPilotViewModel
import io.github.rupakc.travelplanner.feature.chat.R

/**
 * The trip co-pilot as the content of the docked sheet over Results (web `CoPilotDrawer`): a compact header with a
 * Close button above the shared [CoPilotContent]. Call it inside the Results back stack entry so [viewModel] is shared
 * and the transcript survives closing and reopening the sheet.
 *
 * A non-blank [seed] is asked each time [seedNonce] changes; [onOpenFullChat] leaves for the full chat.
 */
@Composable
fun CoPilotPanel(
    seed: String?,
    seedNonce: Int,
    onOpenFullChat: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    seedIntent: String? = null,
    viewModel: CoPilotViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val openLink = rememberLinkOpener()
    val openFullChat by rememberUpdatedState(onOpenFullChat)
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { effect ->
            when (effect) {
                CoPilotEffect.OpenFullChat -> openFullChat()
            }
        }
    }
    LaunchedEffect(seedNonce) { viewModel.ask(seed, seedIntent) }
    LaunchedEffect(viewModel) { viewModel.onPanelShown() }
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = TravelTheme.spacing.gutter, end = TravelTheme.spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                stringResource(R.string.copilot_title),
                style = TravelTheme.typography.titleLarge,
                color = TravelTheme.colors.onSurface,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            TpIconButton(onClick = onClose, modifier = Modifier.size(TravelTheme.spacing.minTouchTarget), tid = "chat.copilot_close") {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.copilot_close))
            }
        }
        CoPilotContent(state = state, onEvent = viewModel::onEvent, onOpenLink = openLink, modifier = Modifier.weight(1f))
    }
}
