package io.github.rupakc.travelplanner.core.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * A small navigation footer shown at the end of every expanded collapsible section across the
 * results tabs (batch-4 #5): **Collapse section** (closes the section) and **Back to top** (scrolls the
 * section header back into view). Two 48 dp text buttons that wrap at large font scales (FlowRow), each
 * carrying its own spoken label through [TpButton]'s text.
 *
 * [onCollapse] should close the section (the same action as tapping its header); [onBackToTop] should
 * bring the section's header into view (the caller wires it, e.g. via a BringIntoViewRequester on the header).
 * [tidPrefix] gives the two controls their telemetry ids `<tidPrefix>.collapse` / `<tidPrefix>.top`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SectionFooterRow(
    onCollapse: () -> Unit,
    onBackToTop: () -> Unit,
    modifier: Modifier = Modifier,
    tidPrefix: String = "section_footer",
) {
    HorizontalDivider(modifier = Modifier.padding(top = TravelTheme.spacing.sm), color = TravelTheme.colors.outlineVariant)
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(top = TravelTheme.spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        TpButton(
            text = stringResource(R.string.section_footer_collapse),
            onClick = onCollapse,
            variant = TpButtonVariant.Text,
            leadingIcon = Icons.Filled.KeyboardArrowUp,
            tid = "$tidPrefix.collapse",
        )
        TpButton(
            text = stringResource(R.string.section_footer_top),
            onClick = onBackToTop,
            variant = TpButtonVariant.Text,
            leadingIcon = Icons.Filled.KeyboardArrowUp,
            tid = "$tidPrefix.top",
        )
    }
}

/**
 * Per-key scroll anchors (batch-4 #5) for sections whose Collapse / Back-to-top footer is emitted as a
 * separate list item from the section header (the results lists emit each section card as its own lazy item).
 * [anchorFor] gives the header a [BringIntoViewRequester] to attach, and [scrollTo] brings that header back
 * into view from the footer. One instance is remembered per list; keys are the section ids.
 */
@OptIn(ExperimentalFoundationApi::class)
@Stable
class SectionScrollAnchors internal constructor(private val scope: CoroutineScope) {
    private val anchors = mutableMapOf<String, BringIntoViewRequester>()

    private fun anchorFor(key: String): BringIntoViewRequester = anchors.getOrPut(key) { BringIntoViewRequester() }

    /**
     * A modifier for [key]'s section header that lets [scrollTo] bring it into view. Callers pass this as the
     * header modifier (they never touch the experimental requester type directly).
     */
    fun headerModifier(key: String): Modifier = Modifier.bringIntoViewRequester(anchorFor(key))

    /** Scrolls [key]'s header into view (no-op until that header has been composed and attached its modifier). */
    fun scrollTo(key: String) {
        scope.launch { anchors[key]?.bringIntoView() }
    }
}

/** Remembers a [SectionScrollAnchors] bound to a composition-scoped coroutine scope. */
@Composable
fun rememberSectionScrollAnchors(): SectionScrollAnchors {
    val scope = rememberCoroutineScope()
    return remember(scope) { SectionScrollAnchors(scope) }
}
