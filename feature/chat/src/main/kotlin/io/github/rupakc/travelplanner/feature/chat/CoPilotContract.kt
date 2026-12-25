package io.github.rupakc.travelplanner.feature.chat

import androidx.compose.runtime.Immutable
import io.github.rupakc.travelplanner.core.model.chat.CopilotAction
import io.github.rupakc.travelplanner.feature.chat.model.ChatTurn

/**
 * Co-pilot screen state. [messages] is the in-memory transcript (never saved); while a reply streams, its turn is the
 * last element with [ChatTurn.streaming] set, so only that bubble recomposes on a token.
 */
@Immutable
data class CoPilotUiState(
    val messages: List<ChatTurn> = emptyList(),
    val streaming: Boolean = false,
    val announcement: ReplyAnnouncement? = null,
) {
    val isStreaming: Boolean get() = streaming

    val isEmpty: Boolean get() = messages.isEmpty()
}

/** Everything the co-pilot UI can ask for. */
sealed interface CoPilotEvent {
    /** Send [text] (composer). */
    data class Send(val text: String) : CoPilotEvent

    /** Send the localized prompt of quick action [key] (one of [CoPilotQuickActions.ALL]). */
    data class QuickAction(val key: String) : CoPilotEvent

    /** A question chip was tapped: send its prompt as a new message (Co-pilot v2). */
    data class AskChip(val prompt: String) : CoPilotEvent

    /**
     * An action chip was run (Co-pilot v2): a read-only tool, or a side-effect the user already confirmed in the
     * inline two-step (then [CopilotAction.confirmToken] is set). Re-posts `/api/chat` with `action{}`.
     */
    data class RunAction(val action: CopilotAction) : CoPilotEvent

    data object Stop : CoPilotEvent

    data object OpenFullChat : CoPilotEvent

    /** The live region has read announcement [seq]; it is not announced again. */
    data class AnnouncementShown(val seq: Int) : CoPilotEvent
}

/** One-shot effects for the route. */
sealed interface CoPilotEffect {
    /** Leave the co-pilot for the full chat. */
    data object OpenFullChat : CoPilotEffect
}

/** The quick-action keys (web `page.copilot.quick.*`). */
object CoPilotQuickActions {
    const val LIGHTER = "lighter"
    const val RAIN = "rain"
    const val FOOD = "food"
    const val HIDDEN = "hidden"

    /** In display order. */
    val ALL: List<String> = listOf(LIGHTER, RAIN, FOOD, HIDDEN)
}

/** Maps a quick-action key to the localized prompt it sends (null for an unknown key). */
interface CoPilotPrompts {
    fun forKey(key: String): String?
}
