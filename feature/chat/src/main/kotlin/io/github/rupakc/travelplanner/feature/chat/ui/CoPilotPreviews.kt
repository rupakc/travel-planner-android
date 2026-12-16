package io.github.rupakc.travelplanner.feature.chat.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.feature.chat.CoPilotUiState
import io.github.rupakc.travelplanner.feature.chat.model.ChatTurn
import io.github.rupakc.travelplanner.feature.chat.model.TurnError

// Preview-only sample content (never shown at runtime).

private val previewTranscript =
    listOf(
        ChatTurn(1, "user", "What should I do if it rains?"),
        ChatTurn(2, "assistant", "Head indoors: the **museums** and covered markets are close to your hotel.\n\n- Morning: museum\n- Afternoon: market"),
    )

@Composable
private fun CoPilotPreviewHost(state: CoPilotUiState) {
    TravelTheme { CoPilotScreen(state = state, onEvent = {}, onOpenLink = {}, onClose = {}) }
}

@Preview(name = "Co-pilot empty", showBackground = true)
@Preview(name = "Co-pilot empty dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CoPilotEmptyPreview() = CoPilotPreviewHost(CoPilotUiState())

@Preview(name = "Co-pilot conversation", showBackground = true)
@Preview(name = "Co-pilot conversation dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CoPilotConversationPreview() = CoPilotPreviewHost(CoPilotUiState(messages = previewTranscript))

@Preview(name = "Co-pilot streaming", showBackground = true)
@Composable
private fun CoPilotStreamingPreview() =
    CoPilotPreviewHost(
        CoPilotUiState(
            messages = previewTranscript.take(1) + ChatTurn(3, "assistant", "Head indoors:", streaming = true),
            streaming = true,
        ),
    )

@Preview(name = "Co-pilot error", showBackground = true)
@Preview(name = "Co-pilot error dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CoPilotErrorPreview() =
    CoPilotPreviewHost(CoPilotUiState(messages = listOf(ChatTurn(1, "user", "hi"), ChatTurn(2, "assistant", error = TurnError.REQUEST))))
