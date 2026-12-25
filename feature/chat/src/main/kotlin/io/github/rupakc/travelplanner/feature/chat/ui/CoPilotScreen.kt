package io.github.rupakc.travelplanner.feature.chat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.component.TpChip
import io.github.rupakc.travelplanner.core.designsystem.component.TpFilledIconButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpIconButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpOutlinedTextField
import io.github.rupakc.travelplanner.core.designsystem.component.TpTopBar
import io.github.rupakc.travelplanner.core.designsystem.component.bottomInputBarInsets
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.feature.chat.CoPilotEvent
import io.github.rupakc.travelplanner.feature.chat.CoPilotQuickActions
import io.github.rupakc.travelplanner.feature.chat.CoPilotUiState
import io.github.rupakc.travelplanner.feature.chat.R
import io.github.rupakc.travelplanner.feature.chat.model.ChatTurn
import io.github.rupakc.travelplanner.feature.chat.model.TurnError
import io.github.rupakc.travelplanner.feature.chat.showsErrorCopy

/** Test tags used by the Compose tests. */
internal object CoPilotTags {
    const val MESSAGES = "copilot_messages"
    const val INPUT = "copilot_input"
    const val SEND = "copilot_send"
}

/**
 * The trip co-pilot (web `CoPilotDrawer`): a compact transcript about the search on screen, four quick actions while
 * it is empty, a composer and a way into the full chat. Stateless; [onClose] leaves the screen.
 */
@Composable
fun CoPilotScreen(
    state: CoPilotUiState,
    onEvent: (CoPilotEvent) -> Unit,
    onOpenLink: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        TpTopBar(
            title = stringResource(R.string.copilot_title),
            actions = {
                TpIconButton(onClick = onClose, tid = "chat.copilot_close") {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.copilot_close))
                }
            },
        )
        CoPilotContent(state = state, onEvent = onEvent, onOpenLink = onOpenLink, modifier = Modifier.weight(1f))
    }
}

/**
 * Everything below the title: transcript or intro, reply announcer, "Open in full chat" and the composer. Shared by
 * the full-screen [CoPilotScreen] and the docked [CoPilotPanel]; it lifts itself above the keyboard.
 */
@Composable
internal fun CoPilotContent(
    state: CoPilotUiState,
    onEvent: (CoPilotEvent) -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The composer carries the keyboard + navigation-bar inset itself (bottomInputBarInsets), so this content need
    // not lift wholesale; inside the docked ModalBottomSheet the nav-bar inset is already consumed, leaving just IME.
    Column(modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.isEmpty) {
                CoPilotIntro(enabled = !state.isStreaming, onQuickAction = { onEvent(CoPilotEvent.QuickAction(it)) })
            } else {
                CoPilotMessages(state, onOpenLink, onEvent)
            }
        }
        ReplyAnnouncer(state.announcement, onShown = { onEvent(CoPilotEvent.AnnouncementShown(it)) })
        HorizontalDivider()
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            TpButton(
                text = stringResource(R.string.copilot_open_full),
                onClick = { onEvent(CoPilotEvent.OpenFullChat) },
                variant = TpButtonVariant.Text,
                modifier = Modifier.padding(horizontal = TravelTheme.spacing.xs),
                tid = "chat.copilot_open_full",
            )
        }
        CoPilotComposer(
            streaming = state.isStreaming,
            onSend = { onEvent(CoPilotEvent.Send(it)) },
            onStop = { onEvent(CoPilotEvent.Stop) },
        )
    }
}

/** Empty state: the intro line and the four quick actions. */
@Composable
private fun CoPilotIntro(enabled: Boolean, onQuickAction: (String) -> Unit) {
    val labels =
        mapOf(
            CoPilotQuickActions.LIGHTER to stringResource(R.string.copilot_quick_lighter),
            CoPilotQuickActions.RAIN to stringResource(R.string.copilot_quick_rain),
            CoPilotQuickActions.FOOD to stringResource(R.string.copilot_quick_food),
            CoPilotQuickActions.HIDDEN to stringResource(R.string.copilot_quick_hidden),
        )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(TravelTheme.spacing.gutter),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.copilot_intro),
            style = TravelTheme.typography.bodyLarge,
            color = TravelTheme.colors.onSurfaceVariant,
            modifier = Modifier.widthIn(max = ChatDimens.StarterMaxWidth).semantics { heading() },
        )
        FlowRow(
            Modifier.widthIn(max = ChatDimens.StarterMaxWidth),
            horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
        ) {
            CoPilotQuickActions.ALL.forEach { key ->
                TpChip(label = labels.getValue(key), selected = false, onClick = { onQuickAction(key) }, enabled = enabled, tid = "chat.copilot_quick_$key")
            }
        }
    }
}

@Composable
private fun CoPilotMessages(state: CoPilotUiState, onOpenLink: (String) -> Unit, onEvent: (CoPilotEvent) -> Unit) {
    val listState = rememberLazyListState()
    // Reverse layout: index 0 is the newest message, so a growing reply stays anchored at the bottom.
    val reversed = remember(state.messages) { state.messages.asReversed() }
    LaunchedEffect(state.messages.size) { listState.scrollToItem(0) }
    LazyColumn(
        state = listState,
        reverseLayout = true,
        modifier = Modifier.fillMaxSize().testTag(CoPilotTags.MESSAGES),
        contentPadding = PaddingValues(horizontal = TravelTheme.spacing.gutter, vertical = TravelTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.lg, Alignment.Bottom),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(reversed, key = { it.id }, contentType = { if (it.isUser) "user" else "assistant" }) { turn ->
            val width = Modifier.widthIn(max = ChatDimens.MaxConversationWidth).fillMaxWidth()
            if (turn.isUser) UserBubble(turn, width) else CoPilotReply(turn, onOpenLink, onEvent, width)
        }
    }
}

/** An assistant reply: Markdown text with a caret while it streams, a thinking line before the first token, or the error copy. */
@Composable
private fun CoPilotReply(turn: ChatTurn, onOpenLink: (String) -> Unit, onEvent: (CoPilotEvent) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier, shape = TravelShape.ItemCard, color = TravelTheme.colors.surfaceVariant, contentColor = TravelTheme.colors.onSurface) {
        Column(Modifier.padding(TravelTheme.spacing.md), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            if (turn.content.isNotBlank() && !(turn.showsErrorCopy && turn.error != TurnError.STREAM)) {
                MarkdownText(turn.content, onOpenLink = onOpenLink, color = TravelTheme.colors.onSurface)
            }
            CoPilotToolActivity(running = turn.toolRunning && turn.streaming, summaries = turn.toolSummaries)
            if (!turn.streaming && turn.chips.isNotEmpty()) {
                CoPilotChipRow(
                    chips = turn.chips,
                    onQuestion = { onEvent(CoPilotEvent.AskChip(it)) },
                    onRunAction = { onEvent(CoPilotEvent.RunAction(it)) },
                )
            }
            if (turn.streaming) {
                if (turn.content.isBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
                        CircularProgressIndicator(Modifier.size(ChatDimens.SmallIcon), strokeWidth = ChatDimens.RouteSpine)
                        Text(stringResource(R.string.chat_thinking), style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.primary)
                    }
                } else {
                    // Decorative caret: not read out.
                    Text(CARET, color = TravelTheme.colors.primary, modifier = Modifier.clearAndSetSemantics { })
                }
            }
            if (turn.showsErrorCopy) ErrorCopy(turn)
            if (turn.stopped) {
                Text(
                    stringResource(R.string.chat_stopped),
                    style = TravelTheme.typography.labelMedium,
                    color = TravelTheme.colors.onSurfaceVariant,
                )
            }
        }
    }
}

/** Multi-line input with a 48 dp Send (or Stop while a reply streams). */
@Composable
private fun CoPilotComposer(streaming: Boolean, onSend: (String) -> Unit, onStop: () -> Unit, modifier: Modifier = Modifier) {
    var text by rememberSaveable { mutableStateOf("") }
    val send = {
        if (text.isNotBlank() && !streaming) {
            onSend(text)
            text = ""
        }
    }
    Row(
        modifier.fillMaxWidth().bottomInputBarInsets().padding(horizontal = TravelTheme.spacing.gutter, vertical = TravelTheme.spacing.sm),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
    ) {
        TpOutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.weight(1f).heightIn(max = ChatDimens.ComposerMaxHeight).testTag(CoPilotTags.INPUT),
            placeholder = { Text(stringResource(R.string.copilot_placeholder)) },
            enabled = !streaming,
            shape = TravelShape.ItemCard,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            maxLines = COMPOSER_MAX_LINES,
            tid = "chat.copilot_placeholder",
        )
        if (streaming) {
            TpFilledIconButton(
                onClick = onStop,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = TravelTheme.colors.error, contentColor = TravelTheme.colors.onError),
                modifier = Modifier.size(TravelTheme.spacing.minTouchTarget),
                tid = "chat.copilot_stop",
            ) {
                Icon(painterResource(R.drawable.ic_chat_stop), contentDescription = stringResource(R.string.chat_stop))
            }
        } else {
            TpFilledIconButton(
                onClick = send,
                enabled = text.isNotBlank(),
                modifier = Modifier.size(TravelTheme.spacing.minTouchTarget).testTag(CoPilotTags.SEND),
                tid = "chat.copilot_send",
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.copilot_send))
            }
        }
    }
}

private const val COMPOSER_MAX_LINES = 4
private const val CARET = "▍"
