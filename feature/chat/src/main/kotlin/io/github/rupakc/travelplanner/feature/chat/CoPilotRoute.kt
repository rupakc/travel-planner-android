package io.github.rupakc.travelplanner.feature.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rupakc.travelplanner.core.ui.rememberLinkOpener
import io.github.rupakc.travelplanner.feature.chat.ui.CoPilotScreen

/** Co-pilot route: wires [CoPilotViewModel] to [CoPilotScreen]; "Open in full chat" leaves through [onOpenFullChat]. */
@Composable
fun CoPilotRoute(
    onBack: () -> Unit,
    onOpenFullChat: () -> Unit,
    modifier: Modifier = Modifier,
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
    CoPilotScreen(state = state, onEvent = viewModel::onEvent, onOpenLink = openLink, onClose = onBack, modifier = modifier)
}
