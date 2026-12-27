package io.github.rupakc.travelplanner.feature.results

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.rupakc.travelplanner.core.designsystem.component.EmptyState
import io.github.rupakc.travelplanner.core.designsystem.component.SkeletonList
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.component.TpIconButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpTab
import io.github.rupakc.travelplanner.core.designsystem.component.TpTopBar
import io.github.rupakc.travelplanner.core.designsystem.component.rememberReduceMotion
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.carbon.CarbonCardState
import io.github.rupakc.travelplanner.core.domain.itinerary.ItineraryMapRoute
import io.github.rupakc.travelplanner.core.model.search.StreamPhase
import io.github.rupakc.travelplanner.core.model.section.ActivitiesData
import io.github.rupakc.travelplanner.core.model.section.FlightsData
import io.github.rupakc.travelplanner.core.model.section.HotelsData
import io.github.rupakc.travelplanner.core.model.section.ItineraryData
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.SectionStatus
import io.github.rupakc.travelplanner.core.model.section.WeatherData
import io.github.rupakc.travelplanner.core.ui.CollapsibleCard
import io.github.rupakc.travelplanner.core.ui.R as CoreUiR
import io.github.rupakc.travelplanner.core.ui.SectionFooterRow
import io.github.rupakc.travelplanner.core.ui.SectionScrollAnchors
import io.github.rupakc.travelplanner.core.ui.StreamingStatusAnnouncer
import io.github.rupakc.travelplanner.core.ui.carbon.CarbonFootprintCard
import io.github.rupakc.travelplanner.core.ui.map.ItineraryMap
import io.github.rupakc.travelplanner.core.ui.rememberSectionScrollAnchors
import io.github.rupakc.travelplanner.feature.results.replan.CarbonPlannerCard
import io.github.rupakc.travelplanner.feature.results.sections.CommerceRow
import io.github.rupakc.travelplanner.feature.results.sections.CommerceRowContent
import io.github.rupakc.travelplanner.feature.results.sections.LocalSelections
import io.github.rupakc.travelplanner.feature.results.sections.ResultsSectionCard
import io.github.rupakc.travelplanner.feature.results.sections.SectionActions
import io.github.rupakc.travelplanner.feature.results.sections.commerce.CommerceContext
import io.github.rupakc.travelplanner.feature.results.sections.commerce.LocalCommerceContext
import io.github.rupakc.travelplanner.feature.results.sections.commerceRows
import io.github.rupakc.travelplanner.feature.results.ui.ActivityFilterSheet
import io.github.rupakc.travelplanner.feature.results.ui.BestValueCard
import io.github.rupakc.travelplanner.feature.results.ui.BudgetPlannerCard
import io.github.rupakc.travelplanner.feature.results.ui.FilterSheet
import io.github.rupakc.travelplanner.feature.results.ui.FlightFilterSheet
import io.github.rupakc.travelplanner.feature.results.ui.HotelFilterSheet
import io.github.rupakc.travelplanner.feature.results.ui.LayoverDetailsSheet
import io.github.rupakc.travelplanner.feature.results.ui.LayoverSheet
import io.github.rupakc.travelplanner.feature.results.ui.PlanBar
import io.github.rupakc.travelplanner.feature.results.ui.QuickJumpRow
import io.github.rupakc.travelplanner.feature.results.ui.RemixBar
import io.github.rupakc.travelplanner.feature.results.ui.RemixComparisonBanner
import io.github.rupakc.travelplanner.feature.results.ui.ResultsSearchField
import io.github.rupakc.travelplanner.feature.results.ui.SearchCriteriaCard
import io.github.rupakc.travelplanner.feature.results.ui.SectionNavRow
import io.github.rupakc.travelplanner.feature.results.ui.StreamBanner
import io.github.rupakc.travelplanner.feature.results.ui.TravelEaseBanner
import io.github.rupakc.travelplanner.feature.results.ui.TripSummary
import io.github.rupakc.travelplanner.feature.results.ui.VerificationSheet
import io.github.rupakc.travelplanner.feature.results.ui.destinationName
import io.github.rupakc.travelplanner.feature.results.watch.WatchFareAction
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Width from which the screen switches to list | detail (Material expanded window class). */
private val EXPANDED_WIDTH = 840.dp
private val LIST_PANE_WIDTH = 380.dp

/**
 * Number of lazy items above the first section: summary, search criteria, banner, remix ×2, best value,
 * budget, carbon, ease, search.
 */
private const val HEADER_ITEMS = 10

/** How long the one-shot "plan is ready" toast stays up (web parity: ~3s), fired from [ResultsScreen]. */
private const val READY_TOAST_MS = 3000L

/**
 * Stateless results screen. Compact: one scrolling column (summary → banners → tools →
 * sections). Expanded: section list | selected section detail. A sticky My Plan bar
 * sits at the bottom; filter, layover, verification and no-live-price sheets float above.
 */
@Composable
fun ResultsScreen(
    state: ResultsUiState,
    onEvent: (ResultsEvent) -> Unit,
    actions: SectionActions,
    onBack: () -> Unit,
    onOpenMyPlan: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    coPilotAvailable: Boolean = false,
    onOpenCoPilot: () -> Unit = {},
    workspaceV2: Boolean = false,
) {
    var sheet by rememberSaveable { mutableStateOf<FilterSheet?>(null) }
    // Item 9 / web parity: the "your plan is ready" note is a one-shot toast, not a standing banner. It fires once
    // when the live stream finishes (never for a restored snapshot), auto-dismisses after READY_TOAST_MS, and is
    // anchored to the screen (not the scrolling list), so scrolling can never replay or flicker it. `planReadyToasted`
    // is saved with the navigation entry, so a brand-new search toasts again while returning to a ready plan does not.
    val planReadyMessage = stringResource(R.string.results_ready)
    var planReadyToasted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.phase, state.fromSnapshot) {
        if (state.phase != StreamPhase.DONE || state.fromSnapshot || planReadyToasted) return@LaunchedEffect
        planReadyToasted = true
        launch { snackbarHostState.showSnackbar(planReadyMessage, duration = SnackbarDuration.Indefinite) }
        delay(READY_TOAST_MS)
        snackbarHostState.currentSnackbarData?.dismiss()
    }
    val commerce =
        CommerceContext(
            request = state.request,
            pricingAdvisor = state.pricingAdvisor,
            daysUntilDeparture = state.daysUntilDeparture,
            budget = state.budget,
            weather = state.sections.firstOrNull { it.id == SectionId.WEATHER }?.data as? WeatherData,
            fareCalendar = state.fareCalendar,
            watches = state.watches,
            layoverDetailsEnabled = state.layoverDetailsAvailable,
            onEvent = onEvent,
        )
    Scaffold(
        modifier = modifier,
        topBar = {
            TpTopBar(
                state.request?.destinationName(state.placeNames) ?: stringResource(R.string.results_title),
                onBack = onBack,
                actions = {
                    // The co-pilot talks about the results on screen: only with a search and something to talk about.
                    if (state.request != null && state.hasResults && coPilotAvailable) {
                        TpIconButton(onClick = onOpenCoPilot, tid = "results.copilot", modifier = Modifier.size(TravelTheme.spacing.minTouchTarget)) {
                            Icon(painterResource(R.drawable.ic_results_copilot), contentDescription = stringResource(R.string.results_copilot))
                        }
                    }
                },
            )
        },
        bottomBar = { if (state.request != null) PlanBar(state.plan, onOpen = onOpenMyPlan) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        StreamingStatusAnnouncer(state.sectionStatuses)
        val selections = rememberUpdatedState(state.selections)
        CompositionLocalProvider(LocalCommerceContext provides commerce, LocalSelections provides selections) {
            BoxWithConstraints(Modifier.padding(padding).fillMaxSize()) {
                when {
                    state.request == null -> NoSearch(onBack)
                    workspaceV2 -> WorkspaceLayout(state, onEvent, actions, onOpenFilters = { sheet = it })
                    maxWidth >= EXPANDED_WIDTH -> ExpandedLayout(state, onEvent, actions, onOpenFilters = { sheet = it })
                    else -> CompactLayout(state, onEvent, actions, onOpenFilters = { sheet = it })
                }
            }
        }
    }
    Sheets(state, onEvent, actions, sheet, onCloseFilters = { sheet = null })
}

@Composable
private fun NoSearch(onBack: () -> Unit) {
    EmptyState(
        title = stringResource(R.string.results_empty_title),
        message = stringResource(R.string.results_empty_message),
        actionLabel = stringResource(R.string.results_new_search),
        onAction = onBack,
        tid = "results.results_empty_action",
    )
}

@Composable
private fun CompactLayout(state: ResultsUiState, onEvent: (ResultsEvent) -> Unit, actions: SectionActions, onOpenFilters: (FilterSheet) -> Unit) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    val anchors = rememberSectionScrollAnchors()
    val rows = rememberRows(state)
    val ids = remember(state.sections) { state.sections.map { it.id } }
    // batch-4 #5: the sections that emit a trailing Collapse / Back-to-top footer item (same condition as the
    // footer below, with anchors present and no list|detail pane here) so the scroll-spy index stays aligned.
    val footerIds =
        remember(state.sections) {
            state.sections.filter { it.expanded && it.data != null && !it.notLoaded }.map { it.id }.toSet()
        }
    val index = remember(ids, rows, footerIds) { ResultsListIndex(ids, rows.mapValues { it.value.size }, HEADER_ITEMS, footerIds) }
    // A tapped chip stays selected until the list scrolls for another reason (drag, fling, TalkBack scroll):
    // the last sections are too short to reach the top, so the spy alone would never pick them.
    val jumpTarget = remember { mutableStateOf<SectionId?>(null) }
    val jumps = remember { JumpTracker() }
    LaunchedEffect(listState) {
        // Scrolls that are not a jump (TalkBack scroll actions, programmatic scrolls) start a new scroll.
        snapshotFlow { listState.isScrollInProgress }.collect { if (it && !jumps.running) jumpTarget.value = null }
    }
    // A drag or fling is seen directly, even when it takes over from a running jump in the same frame.
    val userScroll = remember { UserScrollConnection { jumpTarget.value = null } }
    val spied by remember(listState, index) { derivedStateOf { spiedSection(listState.layoutInfo, index) } }
    val scrolled by remember(listState) { derivedStateOf { listState.canScrollBackward } }
    Column(Modifier.fillMaxSize()) {
        PinnedJumpRow(state.sections, active = activeSection(jumpTarget.value, spied, ids), divider = scrolled, onJump = { id ->
            index.indexOf(id)?.let { target ->
                jumpTarget.value = id
                val jump = jumps.start()
                scope.launch {
                    try {
                        if (reduceMotion) listState.scrollToItem(target) else listState.animateScrollToItem(target)
                    } catch (e: CancellationException) {
                        // Cut short by the user (not by a newer jump): the spy takes over again.
                        if (jumps.isLatest(jump)) jumpTarget.value = null
                        throw e
                    } finally {
                        jumps.finish()
                    }
                }
            }
        })
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().nestedScroll(userScroll).testTag("results_list"),
            contentPadding = PaddingValues(TravelTheme.spacing.gutter),
            verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md),
        ) {
            headerItems(state, onEvent, actions)
            state.sections.forEach { section -> sectionItems(section, rows[section.id].orEmpty(), state, onEvent, actions, onOpenFilters, anchors = anchors) }
        }
    }
}

/** Counts running tap-to-jump scrolls; [isLatest] tells a jump cut short by the user from one replaced by a newer jump. */
private class JumpTracker {
    private val runningCount = AtomicInteger(0)
    private val latest = AtomicInteger(0)

    val running: Boolean get() = runningCount.get() > 0

    fun start(): Int {
        runningCount.incrementAndGet()
        return latest.incrementAndGet()
    }

    fun isLatest(jump: Int): Boolean = latest.get() == jump

    fun finish() {
        runningCount.decrementAndGet()
    }
}

/** Calls [onUserScroll] for every drag or fling step the list receives (never for programmatic scrolls). */
private class UserScrollConnection(private val onUserScroll: () -> Unit) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput) onUserScroll()
        return Offset.Zero
    }
}

/** Scroll-spy: the section in view near the top of the list (null while only the header items are there). */
private fun spiedSection(info: LazyListLayoutInfo, index: ResultsListIndex): SectionId? {
    val spans = info.visibleItemsInfo.map { ItemSpan(it.index, it.offset, it.offset + it.size) }
    return firstVisibleIndex(spans, spyLine(info.viewportStartOffset, info.viewportEndOffset))?.let(index::sectionAt)
}

/**
 * The section-jump chips, pinned under the top app bar outside the scrolling list (web sticky badge strip),
 * on the screen background with a divider once the list has scrolled under it.
 */
@Composable
private fun PinnedJumpRow(sections: List<SectionUi>, active: SectionId?, divider: Boolean, onJump: (SectionId) -> Unit) {
    if (sections.isEmpty()) return
    Surface(color = TravelTheme.colors.background, modifier = Modifier.fillMaxWidth().testTag("results_section_nav")) {
        Column {
            QuickJumpRow(
                sections,
                active = active,
                onJump = onJump,
                modifier = Modifier.padding(vertical = TravelTheme.spacing.xs),
                contentPadding = PaddingValues(horizontal = TravelTheme.spacing.gutter),
            )
            if (divider) HorizontalDivider()
        }
    }
}

/** Card rows per section, recomputed only when data, budget or selections change. */
@Composable
private fun rememberRows(state: ResultsUiState, expandAll: Boolean = false): Map<SectionId, List<CommerceRow>> =
    remember(state.sections, state.budget, state.selections, expandAll) {
        state.sections.associate { s ->
            val show = (s.expanded || expandAll) && !s.filterLoading && !s.notLoaded
            s.id to if (show) commerceRows(s.id, s.data, state.budget, state.selections) else emptyList()
        }
    }

/** A section header item followed by one lazy item per card (stable keys, content type per card kind). */
private fun LazyListScope.sectionItems(
    section: SectionUi,
    rows: List<CommerceRow>,
    state: ResultsUiState,
    onEvent: (ResultsEvent) -> Unit,
    actions: SectionActions,
    onOpenFilters: (FilterSheet) -> Unit,
    expandedPane: Boolean = false,
    anchors: SectionScrollAnchors? = null,
) {
    val headerModifier = anchors?.headerModifier(section.id.name) ?: Modifier
    item(key = section.id.name, contentType = "section") {
        ResultsSectionCard(
            section = if (expandedPane) section.copy(expanded = true) else section,
            actions = actions,
            onToggleExpanded = { if (!expandedPane) onEvent(ResultsEvent.ToggleSection(section.id)) },
            onShowVerification = { onEvent(ResultsEvent.ShowVerification(section.id)) },
            onRunSearch = { onEvent(ResultsEvent.RetryStream) },
            cardsOutside = true,
            headerModifier = headerModifier,
            headerActions = { SectionHeaderActions(section.id, state, onEvent, onOpenFilters) },
            onShowOverBudget = { show -> onEvent(ResultsEvent.ShowOverBudget(section.id, show)) },
        )
    }
    items(rows, key = { it.key }, contentType = { it.contentType }) { row ->
        CommerceRowContent(row, actions, Modifier.padding(start = TravelTheme.spacing.md))
    }
    // batch-4 #5: a Collapse / Back-to-top row ends every expanded accordion section (not the list|detail pane,
    // which never collapses). Emitted as its own item because the section's cards are separate lazy items above it.
    val showFooter = anchors != null && !expandedPane && section.expanded && section.data != null && !section.notLoaded
    if (showFooter) {
        item(key = "footer_" + section.id.name, contentType = "section_footer") {
            SectionFooterRow(
                onCollapse = { onEvent(ResultsEvent.ToggleSection(section.id)) },
                onBackToTop = { anchors?.scrollTo(section.id.name) },
                modifier = Modifier.padding(start = TravelTheme.spacing.md),
                tidPrefix = "section.${section.id.name.lowercase()}",
            )
        }
    }
}

/** The fixed items above the sections; always exactly [HEADER_ITEMS] (empty ones render nothing). */
private fun LazyListScope.headerItems(state: ResultsUiState, onEvent: (ResultsEvent) -> Unit, actions: SectionActions) {
    summaryItem(state)
    criteriaItem(state)
    bannerItem(state, onEvent)
    remixItems(state, onEvent, withEase = false)
    bestValueItem(state, onEvent, actions)
    budgetItem(state, onEvent)
    carbonItem(state, onEvent)
    easeItem(state)
    searchItem(state, onEvent)
}

private fun LazyListScope.summaryItem(state: ResultsUiState) {
    item(key = "summary", contentType = "summary") { TripSummary(state) }
}

/** A collapsible, read-only recap of every field the search was run with (web parity: the Search Criteria panel). */
private fun LazyListScope.criteriaItem(state: ResultsUiState) {
    item(key = "criteria", contentType = "criteria") { state.request?.let { SearchCriteriaCard(it, state.placeNames) } }
}

private fun LazyListScope.bannerItem(state: ResultsUiState, onEvent: (ResultsEvent) -> Unit) {
    item(key = "banner", contentType = "banner") {
        StreamBanner(state, onRetry = { onEvent(ResultsEvent.RetryStream) }, onRunSaved = { onEvent(ResultsEvent.RunSavedSearch) })
    }
}

/** The remix comparison banner and the remix bar (and, with [withEase], Travel Ease first, as Discover leads). */
private fun LazyListScope.remixItems(state: ResultsUiState, onEvent: (ResultsEvent) -> Unit, withEase: Boolean) {
    if (withEase) easeItem(state)
    item(key = "remix_diff", contentType = "remix_diff") { state.remix?.let { RemixComparisonBanner(it, onDismiss = { onEvent(ResultsEvent.DismissRemix) }) } }
    item(key = "remix", contentType = "remix") { if (state.isDone) state.request?.let { RemixBar(it, onEvent) } }
}

/**
 * On the Itinerary Studio tab the best-value/budget/carbon extras render inside a [CollapsibleCard] that
 * matches the agent section cards (closed by default); elsewhere they render inline. [status] drives the
 * header status chip so a still-streaming extra reads like an agent section (spinner while loading).
 */
@Composable
private fun ExtraCollapsible(title: String, tid: String, status: SectionStatus? = null, content: @Composable () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    CollapsibleCard(
        title = title,
        expanded = expanded,
        onToggle = { expanded = !expanded },
        accent = TravelTheme.sectionAccents[SectionId.ITINERARY],
        tid = tid,
        showSectionFooter = true,
        status = status,
        content = content,
    )
}

/** Loading body for a Studio extra whose data is still streaming in (reused shimmer skeleton). */
@Composable
private fun StudioExtraPlaceholder() {
    SkeletonList(modifier = Modifier.fillMaxWidth())
}

private fun LazyListScope.bestValueItem(
    state: ResultsUiState,
    onEvent: (ResultsEvent) -> Unit,
    actions: SectionActions,
    collapsible: Boolean = false,
) {
    item(key = "best_value", contentType = "best_value") {
        val bv = state.bestValue
        if (collapsible) {
            // Itinerary Studio: the Best Value card is always on screen. While the package is still forming (no
            // flight/hotel yet) the header keeps a loading chip over a skeleton body; the real card replaces it
            // once [ResultsStateBuilder] can build one from the streamed results.
            ExtraCollapsible(
                stringResource(R.string.results_best_value),
                "results.best_value_toggle",
                status = if (bv == null) SectionStatus.LOADING else SectionStatus.DONE,
            ) {
                if (bv != null) BestValueCard(bv, onEvent, onOpenLink = actions::onOpenLink, embedded = true) else StudioExtraPlaceholder()
            }
        } else {
            bv?.let { BestValueCard(it, onEvent, onOpenLink = actions::onOpenLink) }
        }
    }
}

private fun LazyListScope.budgetItem(state: ResultsUiState, onEvent: (ResultsEvent) -> Unit, collapsible: Boolean = false) {
    item(key = "budget", contentType = "budget") {
        val budget = state.budget
        if (collapsible) {
            // The Budget planner only applies when the traveller set a budget (web parity). Once it does, the card is
            // always on screen: a skeleton while the allocation is still being derived, the real planner once ready.
            val budgetSet = state.request?.budgetUsd?.let { it > 0 } == true
            if (budget != null || budgetSet) {
                ExtraCollapsible(
                    stringResource(R.string.results_budget_planner),
                    "results.budget_planner_toggle",
                    status = if (budget == null) SectionStatus.LOADING else SectionStatus.DONE,
                ) {
                    if (budget != null) BudgetPlannerCard(budget, onEvent, embedded = true) else StudioExtraPlaceholder()
                }
            }
        } else {
            budget?.let { BudgetPlannerCard(it, onEvent) }
        }
    }
}

private fun LazyListScope.carbonItem(state: ResultsUiState, onEvent: (ResultsEvent) -> Unit, collapsible: Boolean = false) {
    item(key = "carbon", contentType = "carbon") {
        val carbon = state.carbon
        if (collapsible) {
            // The footprint card streams in once FLIGHTS are done (see ResultsViewModel.carbonBody): until then it is
            // Hidden and nothing shows, as the carbon feature may be off. Its own Loading/Ready states are the body;
            // the header chip mirrors them (spinner while loading, enhancing while a newer diet is in flight).
            if (carbon !is CarbonCardState.Hidden) {
                ExtraCollapsible(
                    stringResource(CoreUiR.string.carbon_title),
                    "results.carbon_toggle",
                    status =
                        when (carbon) {
                            is CarbonCardState.Loading -> SectionStatus.LOADING
                            is CarbonCardState.Ready -> if (carbon.refreshing) SectionStatus.ENHANCING else SectionStatus.DONE
                            else -> null
                        },
                ) {
                    Column {
                        CarbonFootprintCard(
                            carbon,
                            onDiet = { onEvent(ResultsEvent.CarbonDiet(it)) },
                            onRetry = { onEvent(ResultsEvent.CarbonRetry) },
                            embedded = true,
                        )
                        CarbonPlannerFor(state, onEvent, embedded = true)
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
                CarbonFootprintCard(
                    carbon,
                    onDiet = { onEvent(ResultsEvent.CarbonDiet(it)) },
                    onRetry = { onEvent(ResultsEvent.CarbonRetry) },
                )
                CarbonPlannerFor(state, onEvent)
            }
        }
    }
}

/** The Carbon planner under a ready footprint card, only with `features.carbon_replan` (web #8). */
@Composable
private fun CarbonPlannerFor(state: ResultsUiState, onEvent: (ResultsEvent) -> Unit, embedded: Boolean = false) {
    val ready = state.carbon as? CarbonCardState.Ready ?: return
    if (!state.carbonReplan || ready.refreshing) return
    CarbonPlannerCard(
        footprint = ready.footprint,
        requestAppetite = state.request?.carbonAppetite,
        onReplan = { onEvent(ResultsEvent.Replan(it)) },
        modifier = if (embedded) Modifier.padding(top = TravelTheme.spacing.md) else Modifier,
        embedded = embedded,
        onStage = { onEvent(ResultsEvent.StageReplan(it)) },
    )
}

private fun LazyListScope.easeItem(state: ResultsUiState) {
    item(key = "ease", contentType = "ease") { state.confidence?.let { TravelEaseBanner(it) } }
}

private fun LazyListScope.searchItem(state: ResultsUiState, onEvent: (ResultsEvent) -> Unit) {
    item(key = "search", contentType = "search") {
        ResultsSearchField(state.query, state.hiddenByQuery, onQuery = { onEvent(ResultsEvent.Query(it)) })
    }
}

/**
 * Workspace v2 (`features.workspace_v2`): the trip summary, stream banner and search stay above
 * a three-tab row; each tab shows only its own sections (the cards, filters and plan selection are the classic ones).
 * Discover leads with Travel Ease and the remix tools then flights; Itinerary Studio follows the timeline with the
 * best-value package, budget planner and carbon footprint. The selected tab survives rotation and process death.
 */
@Composable
private fun WorkspaceLayout(state: ResultsUiState, onEvent: (ResultsEvent) -> Unit, actions: SectionActions, onOpenFilters: (FilterSheet) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(WorkspaceTab.Discover) }
    val listState = rememberLazyListState()
    val anchors = rememberSectionScrollAnchors()
    // Each tab starts at its top (the shared header is above it).
    LaunchedEffect(tab) { listState.scrollToItem(0) }
    val rows = rememberRows(state)
    val tabSections = remember(state.sections, tab) { state.sections.forTab(tab) }
    Column(Modifier.fillMaxSize()) {
        WorkspaceTabRow(tab, onSelect = { tab = it })
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("results_list"),
            contentPadding = PaddingValues(TravelTheme.spacing.gutter),
            verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md),
        ) {
            summaryItem(state)
            criteriaItem(state)
            bannerItem(state, onEvent)
            searchItem(state, onEvent)
            if (tab == WorkspaceTab.Discover) remixItems(state, onEvent, withEase = true)
            if (tabSections.isEmpty()) {
                item(key = "tab_empty", contentType = "tab_empty") { WorkspaceTabEmpty() }
            }
            if (tab == WorkspaceTab.ItineraryStudio) studioMapItem(state)
            tabSections.forEach { section -> sectionItems(section, rows[section.id].orEmpty(), state, onEvent, actions, onOpenFilters, anchors = anchors) }
            if (tab == WorkspaceTab.ItineraryStudio) {
                bestValueItem(state, onEvent, actions, collapsible = true)
                budgetItem(state, onEvent, collapsible = true)
                carbonItem(state, onEvent, collapsible = true)
            }
            aiDisclaimerItem()
        }
    }
}

/** A single footer line disclaiming AI results (web parity: the global footer note), shown under every workspace tab. */
private fun LazyListScope.aiDisclaimerItem() {
    item(key = "ai_disclaimer", contentType = "ai_disclaimer") {
        Text(
            stringResource(R.string.results_ai_disclaimer),
            style = TravelTheme.typography.labelSmall,
            color = TravelTheme.colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = TravelTheme.spacing.sm).testTag("results_ai_disclaimer"),
        )
    }
}

/** Itinerary Studio: the trip map above the timeline cards; nothing when the itinerary has no stop with coordinates. */
private fun LazyListScope.studioMapItem(state: ResultsUiState) {
    val itinerary = state.sections.firstOrNull { it.id == SectionId.ITINERARY }?.data as? ItineraryData ?: return
    val stops = ItineraryMapRoute.stops(itinerary.days)
    if (stops.isEmpty()) return
    item(key = "studio_map", contentType = "studio_map") {
        ItineraryMap(stops = stops, modifier = Modifier.testTag("results_studio_map"))
    }
}

/** The three tabs, scrollable so long labels at 200 % font scale still fit; each is a 48 dp target with a selected state. */
@Composable
private fun WorkspaceTabRow(selected: WorkspaceTab, onSelect: (WorkspaceTab) -> Unit) {
    val label = stringResource(R.string.results_tabs_label)
    ScrollableTabRow(
        selectedTabIndex = selected.ordinal,
        edgePadding = TravelTheme.spacing.gutter,
        modifier = Modifier.fillMaxWidth().testTag("results_workspace_tabs").semantics { contentDescription = label },
    ) {
        WorkspaceTab.entries.forEach { tab ->
            TpTab(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                tid = tab.tid,
                modifier = Modifier.testTag(tab.tid),
                text = { Text(stringResource(tab.label)) },
            )
        }
    }
}

@Composable
private fun WorkspaceTabEmpty() {
    Text(
        stringResource(R.string.results_tab_empty),
        style = TravelTheme.typography.bodyMedium,
        color = TravelTheme.colors.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(vertical = TravelTheme.spacing.md).testTag("results_tab_empty"),
    )
}

@Composable
private fun ExpandedLayout(state: ResultsUiState, onEvent: (ResultsEvent) -> Unit, actions: SectionActions, onOpenFilters: (FilterSheet) -> Unit) {
    val selectedId = state.selectedSection ?: state.sections.firstOrNull()?.id
    val rows = rememberRows(state, expandAll = true)
    Column(Modifier.fillMaxSize()) {
        PinnedJumpRow(state.sections, active = selectedId, divider = true, onJump = { onEvent(ResultsEvent.SelectSection(it)) })
        Row(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                modifier = Modifier.width(LIST_PANE_WIDTH).fillMaxHeight().testTag("results_list_pane"),
                contentPadding = PaddingValues(TravelTheme.spacing.gutter),
                verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
            ) {
                headerItems(state, onEvent, actions)
                items(state.sections, key = { "nav_" + it.id.name }, contentType = { "nav" }) { section ->
                    SectionNavRow(section, selected = section.id == selectedId, onClick = { onEvent(ResultsEvent.SelectSection(section.id)) })
                }
            }
            val section = state.sections.firstOrNull { it.id == selectedId }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("results_detail_pane"),
                contentPadding = PaddingValues(TravelTheme.spacing.gutter),
            ) {
                if (section != null) {
                    sectionItems(section, rows[section.id].orEmpty(), state, onEvent, actions, onOpenFilters, expandedPane = true)
                }
            }
        }
    }
}

/** Header buttons: "Fare calendar" (pressed state) + "Watch fare" + "Filters" for flights; "Filters" for hotels/activities. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.SectionHeaderActions(
    id: SectionId,
    state: ResultsUiState,
    onEvent: (ResultsEvent) -> Unit,
    onOpenFilters: (FilterSheet) -> Unit,
) {
    val filters = stringResource(R.string.results_filters)
    when (id) {
        SectionId.FLIGHTS -> {
            if (state.fareCalendar.available) {
                val pressed = stringResource(if (state.fareCalendar.open) R.string.results_state_on else R.string.results_state_off)
                TpButton(
                    stringResource(R.string.results_fare_calendar),
                    onClick = { onEvent(ResultsEvent.ToggleFareCalendar) },
                    variant = if (state.fareCalendar.open) TpButtonVariant.Tonal else TpButtonVariant.Text,
                    modifier = Modifier.semantics { stateDescription = pressed },
                    tid = "results.results_fare_calendar",
                )
            }
            WatchFareAction(state.watches.fareAvailable, state.watches.fare, onWatch = { onEvent(ResultsEvent.WatchFare) })
            TpButton(filters, onClick = { onOpenFilters(FilterSheet.Flights) }, variant = TpButtonVariant.Text, tid = "results.results_screen_tp_button")
        }

        SectionId.HOTELS -> {
            TpButton(filters, onClick = { onOpenFilters(FilterSheet.Hotels) }, variant = TpButtonVariant.Text, tid = "results.results_screen_tp_button_2")
        }

        SectionId.ACTIVITIES -> {
            TpButton(filters, onClick = { onOpenFilters(FilterSheet.Activities) }, variant = TpButtonVariant.Text, tid = "results.results_screen_tp_button_3")
        }

        else -> {
            Unit
        }
    }
}

@Composable
private fun Sheets(state: ResultsUiState, onEvent: (ResultsEvent) -> Unit, actions: SectionActions, sheet: FilterSheet?, onCloseFilters: () -> Unit) {
    fun dataOf(id: SectionId) = state.sections.firstOrNull { it.id == id }?.data
    when (sheet) {
        FilterSheet.Flights -> {
            FlightFilterSheet(state.flightFilters, dataOf(SectionId.FLIGHTS) as? FlightsData, onApply = {
                onCloseFilters()
                onEvent(ResultsEvent.ApplyFlightFilters(it))
            }, onDismiss = onCloseFilters)
        }

        FilterSheet.Hotels -> {
            HotelFilterSheet(state.hotelFilters, dataOf(SectionId.HOTELS) as? HotelsData, onApply = {
                onCloseFilters()
                onEvent(ResultsEvent.ApplyHotelFilters(it))
            }, onDismiss = onCloseFilters)
        }

        FilterSheet.Activities -> {
            ActivityFilterSheet(state.activityFilters, dataOf(SectionId.ACTIVITIES) as? ActivitiesData, state.request, onApply = {
                onCloseFilters()
                onEvent(ResultsEvent.ApplyActivityFilters(it))
            }, onDismiss = onCloseFilters)
        }

        null -> {
            Unit
        }
    }
    state.layover?.let { LayoverSheet(it, onDismiss = { onEvent(ResultsEvent.CloseLayover) }) }
    state.layoverDetails?.let {
        LayoverDetailsSheet(
            ui = it,
            actions = actions,
            onRetry = { ref -> onEvent(ResultsEvent.OpenLayoverDetails(ref)) },
            onDismiss = { onEvent(ResultsEvent.CloseLayoverDetails) },
        )
    }
    state.verificationDetail?.let { VerificationSheet(it, onOpenLink = actions::onOpenLink, onDismiss = { onEvent(ResultsEvent.DismissVerification) }) }
}
