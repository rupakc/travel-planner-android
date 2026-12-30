package io.github.rupakc.travelplanner.core.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.rupakc.travelplanner.core.designsystem.component.tpClickable
import io.github.rupakc.travelplanner.core.designsystem.theme.SectionAccent
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.SectionStatus
import kotlinx.coroutines.launch

/** Web section labels as string resources. */
@StringRes
fun SectionId.titleRes(): Int =
    when (this) {
        SectionId.FLIGHTS -> R.string.section_flights
        SectionId.TRANSPORT -> R.string.section_transport
        SectionId.WEATHER -> R.string.section_weather
        SectionId.HOTELS -> R.string.section_hotels
        SectionId.ACTIVITIES -> R.string.section_activities
        SectionId.PLACES_TO_SEE -> R.string.section_places_to_see
        SectionId.SHOPPING -> R.string.section_shopping
        SectionId.WALKING_TOURS -> R.string.section_walking_tours
        SectionId.EVENTS -> R.string.section_events
        SectionId.GASTRONOMY -> R.string.section_gastronomy
        SectionId.VISA -> R.string.section_visa
        SectionId.SIM -> R.string.section_sim
        SectionId.TIPS -> R.string.section_tips
        SectionId.PLACE_FACTS -> R.string.section_place_facts
        SectionId.EMERGENCY_CARD -> R.string.section_emergency_card
        SectionId.GETTING_AROUND -> R.string.section_getting_around
        SectionId.FOREX -> R.string.section_forex
        SectionId.INSURANCE -> R.string.section_insurance
        SectionId.ITINERARY -> R.string.section_itinerary
        SectionId.STRESS_TEST -> R.string.section_stress_test
        SectionId.PACKING_LIST -> R.string.section_packing_list
    }

/**
 * A results section card: accent bar (spec §5 map), icon, title (semantic heading,
 * toggles collapse; expanded/collapsed exposed as state), optional [headerActions]
 * and [badge] (e.g. VerificationChip), status indicator, and [content] when expanded.
 *
 * With [showSectionFooter] (batch-4 #5), a Collapse / Back-to-top row is drawn at the end of the expanded
 * body; Back to top scrolls the section header into view through a [bringIntoViewRequester] on the header,
 * so it works in any scrolling container without the caller wiring a scroll position.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SectionScaffold(
    section: SectionId,
    status: SectionStatus,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    badge: (@Composable () -> Unit)? = null,
    showSectionFooter: Boolean = false,
    /**
     * A modifier applied to the section header (batch-4 #5). Pass [SectionScrollAnchors.headerModifier] when the
     * Collapse / Back-to-top footer is emitted as a separate item outside the scaffold (the results lists emit
     * section cards as separate lazy items), so [SectionScrollAnchors.scrollTo] can bring the header into view.
     */
    headerModifier: Modifier = Modifier,
    headerActions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val accent = TravelTheme.sectionAccents[section]
    val title = stringResource(section.titleRes())
    val stateText = stringResource(if (expanded) R.string.section_collapse else R.string.section_expand, title)
    val barWidth = TravelTheme.spacing.accentBar
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    // The accent bar is drawn, not measured: an IntrinsicSize.Min row would ask the expanded content for
    // intrinsic heights, which lazy lists / BoxWithConstraints inside a section cannot answer (crash).
    Box(
        modifier
            .fillMaxWidth()
            .clip(TravelShape.ItemCard)
            .background(TravelTheme.colors.surface)
            .drawBehind { drawRect(accent.bar, size = Size(barWidth.toPx(), size.height)) }
            .padding(start = barWidth),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .bringIntoViewRequester(requester)
                    .then(headerModifier)
                    .heightIn(min = TravelTheme.spacing.minTouchTarget)
                    .background(accent.tint)
                    .tpClickable(tid = "ui.section_scaffold_clickable", role = Role.Button, onClickLabel = stateText, onClick = onToggle)
                    .padding(horizontal = TravelTheme.spacing.md, vertical = TravelTheme.spacing.sm)
                    .semantics { stateDescription = stateText },
                horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = accent.icon, modifier = Modifier.size(20.dp))
                }
                // The title truncates (web `flex-1 min-w-0`) and the actions + badge sit on its line rather than
                // wrapping to a row of their own (item 8: single-row header, web parity). They live in their own
                // weighted column so a crowded header (Flights: fare calendar + watch fare + filters + chip) wraps
                // them instead of squeezing the title to one letter per line — the regression SectionScaffoldTest
                // guards; the 2:1 split keeps the title comfortably above its minimum width.
                Text(
                    title,
                    style = TravelTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(2f).semantics { heading() },
                )
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm, Alignment.End),
                ) {
                    headerActions()
                    badge?.invoke()
                }
                SectionStatusIndicator(status)
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(Modifier.fillMaxWidth().padding(TravelTheme.spacing.lg)) {
                    content()
                    if (showSectionFooter) {
                        SectionFooterRow(
                            onCollapse = onToggle,
                            onBackToTop = { scope.launch { requester.bringIntoView() } },
                            tidPrefix = "section.${section.name.lowercase()}",
                        )
                    }
                }
            }
        }
    }
}

/**
 * A collapsible card that matches [SectionScaffold] for non-section content (the best-value,
 * budget and carbon extras on the Itinerary Studio tab): the same accent bar and title that
 * toggles collapse, with [content] shown only when [expanded]. The title comes from the caller
 * rather than a [SectionId]. Pass [status] to show the same [SectionStatusIndicator] chip as an
 * agent section card (e.g. a spinner while a Studio extra is still streaming); null shows none.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollapsibleCard(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    accent: SectionAccent,
    modifier: Modifier = Modifier,
    tid: String = "ui.collapsible_card_clickable",
    showSectionFooter: Boolean = false,
    status: SectionStatus? = null,
    content: @Composable () -> Unit,
) {
    val stateText = stringResource(if (expanded) R.string.section_collapse else R.string.section_expand, title)
    val barWidth = TravelTheme.spacing.accentBar
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    Box(
        modifier
            .fillMaxWidth()
            .clip(TravelShape.ItemCard)
            .background(TravelTheme.colors.surface)
            .drawBehind { drawRect(accent.bar, size = Size(barWidth.toPx(), size.height)) }
            .padding(start = barWidth),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .bringIntoViewRequester(requester)
                    .heightIn(min = TravelTheme.spacing.minTouchTarget)
                    .background(accent.tint)
                    .tpClickable(tid = tid, role = Role.Button, onClickLabel = stateText, onClick = onToggle)
                    .padding(horizontal = TravelTheme.spacing.md, vertical = TravelTheme.spacing.sm)
                    .semantics { stateDescription = stateText },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = TravelTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                Spacer(Modifier.width(TravelTheme.spacing.sm))
                if (status != null) {
                    SectionStatusIndicator(status)
                    Spacer(Modifier.width(TravelTheme.spacing.sm))
                }
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(Modifier.fillMaxWidth().padding(TravelTheme.spacing.lg)) {
                    content()
                    if (showSectionFooter) {
                        SectionFooterRow(
                            onCollapse = onToggle,
                            onBackToTop = { scope.launch { requester.bringIntoView() } },
                            tidPrefix = "section.extra",
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SectionStatusIndicator(status: SectionStatus, modifier: Modifier = Modifier) {
    val label =
        stringResource(
            when (status) {
                SectionStatus.LOADING -> R.string.section_status_loading
                SectionStatus.ENHANCING -> R.string.section_status_enhancing_hint
                SectionStatus.DONE -> R.string.section_status_done
                SectionStatus.WAITING -> R.string.section_status_waiting
            },
        )
    val m = modifier.size(18.dp).semantics { contentDescription = label }
    when (status) {
        SectionStatus.LOADING -> {
            CircularProgressIndicator(m, strokeWidth = 2.dp)
        }

        SectionStatus.ENHANCING -> {
            CircularProgressIndicator(m, strokeWidth = 2.dp, color = TravelTheme.extendedColors.warning)
        }

        SectionStatus.DONE -> {
            Icon(
                Icons.Filled.Check,
                contentDescription = label,
                tint = TravelTheme.colors.primary,
                modifier = modifier.size(18.dp),
            )
        }

        SectionStatus.WAITING -> {
            Box(m.padding(6.dp).clip(TravelShape.Pill).background(TravelTheme.colors.outline))
        }
    }
}
