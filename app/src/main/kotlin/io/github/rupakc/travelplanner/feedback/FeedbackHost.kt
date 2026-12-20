package io.github.rupakc.travelplanner.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import io.github.rupakc.travelplanner.R
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpChip
import io.github.rupakc.travelplanner.core.designsystem.component.TpIconButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpOutlinedTextField
import io.github.rupakc.travelplanner.core.designsystem.component.TpSmallFloatingActionButton
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import kotlinx.coroutines.delay

/** Opens the app-wide feedback sheet, or null when feedback is unavailable (so the launcher hides itself). */
val LocalFeedbackOpen = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * Hosts the app-wide feedback sheet (web `FeedbackWidget`): one sheet, reachable from every signed-in screen through
 * [LocalFeedbackOpen] and the floating launcher. [page] is the analytics page label sent with the feedback. The
 * ViewModel is scoped to the shell's (activity) owner, re-provided inside the sheet window.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedbackHost(page: String, content: @Composable () -> Unit) {
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    val open = remember { { sheetOpen = true } }
    CompositionLocalProvider(LocalFeedbackOpen provides open) {
        content()
    }
    val owner = LocalViewModelStoreOwner.current
    if (sheetOpen && owner != null) {
        ModalBottomSheet(onDismissRequest = { sheetOpen = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                FeedbackSheetContent(page = page, onClose = { sheetOpen = false })
            }
        }
    }
}

/** The global "share feedback" launcher: a small FAB that opens the sheet via [LocalFeedbackOpen]. Nothing when unavailable. */
@Composable
internal fun FeedbackLauncherFab(modifier: Modifier = Modifier) {
    val open = LocalFeedbackOpen.current ?: return
    val label = stringResource(R.string.feedback_open)
    TpSmallFloatingActionButton(
        onClick = open,
        modifier = modifier.semantics { contentDescription = label },
        tid = "page.feedback_open",
    ) {
        Icon(Icons.Filled.Star, contentDescription = null)
    }
}

@Composable
private fun FeedbackSheetContent(page: String, onClose: () -> Unit, viewModel: FeedbackViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val latestClose by rememberUpdatedState(onClose)
    // When the send succeeds, thank the user briefly and then close, resetting for next time.
    LaunchedEffect(state.done) {
        if (state.done) {
            delay(FEEDBACK_THANKS_MS)
            latestClose()
            viewModel.reset()
        }
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = TravelTheme.spacing.gutter).padding(bottom = TravelTheme.spacing.xl),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md),
    ) {
        if (state.done) {
            Text(
                stringResource(R.string.feedback_thanks),
                style = TravelTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth().padding(vertical = TravelTheme.spacing.lg).semantics { heading() }.testTag("feedback_thanks"),
            )
            return@Column
        }
        Text(stringResource(R.string.feedback_title), style = TravelTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })

        Text(stringResource(R.string.feedback_rate), style = TravelTheme.typography.labelLarge, color = TravelTheme.colors.onSurfaceVariant)
        Row(Modifier.testTag("feedback_stars")) {
            for (star in 1..5) {
                val filled = star <= state.rating
                val starLabel = pluralStringResource(R.plurals.feedback_star, star, star)
                TpIconButton(
                    onClick = { viewModel.setRating(star) },
                    tid = "feedback.rate_star",
                    modifier = Modifier.size(TravelTheme.spacing.minTouchTarget).semantics { contentDescription = starLabel },
                ) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        tint = if (filled) TravelTheme.extendedColors.warning else TravelTheme.colors.outlineVariant,
                    )
                }
            }
        }

        Text(stringResource(R.string.feedback_category), style = TravelTheme.typography.labelLarge, color = TravelTheme.colors.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
            FeedbackUiState.CATEGORIES.forEach { cat ->
                TpChip(
                    label = stringResource(feedbackCategoryLabel(cat)),
                    selected = state.category == cat,
                    onClick = { viewModel.setCategory(cat) },
                    tid = "feedback.category_$cat",
                )
            }
        }

        TpOutlinedTextField(
            value = state.message,
            onValueChange = viewModel::setMessage,
            tid = "feedback.message",
            modifier = Modifier.fillMaxWidth().testTag("feedback_message"),
            label = { Text(stringResource(R.string.feedback_message_label)) },
            placeholder = { Text(stringResource(R.string.feedback_placeholder)) },
            minLines = 3,
            maxLines = 5,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            supportingText = { Text("${state.message.length}/${FeedbackUiState.MAX_MESSAGE}") },
        )

        TpButton(
            text = if (state.submitting) stringResource(R.string.feedback_sending) else stringResource(R.string.feedback_send),
            onClick = { viewModel.submit(page) },
            enabled = state.canSend,
            tid = "feedback.send",
            modifier = Modifier.fillMaxWidth().testTag("feedback_send"),
        )
    }
}

private fun feedbackCategoryLabel(category: String): Int =
    when (category) {
        "bug" -> R.string.feedback_cat_bug
        "feature_request" -> R.string.feedback_cat_feature_request
        "praise" -> R.string.feedback_cat_praise
        else -> R.string.feedback_cat_general
    }

private const val FEEDBACK_THANKS_MS = 1800L
