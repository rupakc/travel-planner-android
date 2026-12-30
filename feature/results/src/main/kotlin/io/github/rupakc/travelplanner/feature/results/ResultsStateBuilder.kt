package io.github.rupakc.travelplanner.feature.results

import io.github.rupakc.travelplanner.core.domain.facts.PlaceFactsView
import io.github.rupakc.travelplanner.core.domain.feature.FeatureId
import io.github.rupakc.travelplanner.core.domain.plan.computePlanCost
import io.github.rupakc.travelplanner.core.domain.plan.planBudgetStatus
import io.github.rupakc.travelplanner.core.domain.plan.planCostDetail
import io.github.rupakc.travelplanner.core.domain.plan.tripFacts
import io.github.rupakc.travelplanner.core.domain.plan.withCityNames
import io.github.rupakc.travelplanner.core.domain.results.BestValuePackage
import io.github.rupakc.travelplanner.core.domain.results.BudgetAllocation
import io.github.rupakc.travelplanner.core.domain.results.BudgetPlanner
import io.github.rupakc.travelplanner.core.domain.results.FareCalendarRules
import io.github.rupakc.travelplanner.core.domain.results.Remix
import io.github.rupakc.travelplanner.core.domain.results.RemixMetrics
import io.github.rupakc.travelplanner.core.domain.results.RemixPreset
import io.github.rupakc.travelplanner.core.domain.results.ResultsTextFilter
import io.github.rupakc.travelplanner.core.domain.results.SectionArrangement
import io.github.rupakc.travelplanner.core.domain.results.TripResults
import io.github.rupakc.travelplanner.core.domain.results.WatchSpecs
import io.github.rupakc.travelplanner.core.domain.results.WithinBudget
import io.github.rupakc.travelplanner.core.domain.results.clearPendingVerification
import io.github.rupakc.travelplanner.core.domain.results.orderSectionByCity
import io.github.rupakc.travelplanner.core.model.health.Health
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.plan.PlanDraft
import io.github.rupakc.travelplanner.core.model.search.ActivityFilters
import io.github.rupakc.travelplanner.core.model.search.FlightFilters
import io.github.rupakc.travelplanner.core.model.search.HotelFilters
import io.github.rupakc.travelplanner.core.model.search.SearchResultsState
import io.github.rupakc.travelplanner.core.model.search.SectionResult
import io.github.rupakc.travelplanner.core.model.search.StreamPhase
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.search.searchKey
import io.github.rupakc.travelplanner.core.model.section.ActivitiesData
import io.github.rupakc.travelplanner.core.model.section.EventsData
import io.github.rupakc.travelplanner.core.model.section.FlightsData
import io.github.rupakc.travelplanner.core.model.section.ForexData
import io.github.rupakc.travelplanner.core.model.section.GastronomyData
import io.github.rupakc.travelplanner.core.model.section.GettingAroundData
import io.github.rupakc.travelplanner.core.model.section.HotelsData
import io.github.rupakc.travelplanner.core.model.section.InsuranceData
import io.github.rupakc.travelplanner.core.model.section.ItineraryData
import io.github.rupakc.travelplanner.core.model.section.PlacesData
import io.github.rupakc.travelplanner.core.model.section.SectionData
import io.github.rupakc.travelplanner.core.model.section.SectionDecoder
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.SectionStatus
import io.github.rupakc.travelplanner.core.model.section.ShoppingData
import io.github.rupakc.travelplanner.core.model.section.SimData
import io.github.rupakc.travelplanner.core.model.section.TipsData
import io.github.rupakc.travelplanner.core.model.section.TransportData
import io.github.rupakc.travelplanner.core.model.section.VisaData
import io.github.rupakc.travelplanner.core.model.section.WalkingToursData
import io.github.rupakc.travelplanner.core.model.section.WeatherData
import io.github.rupakc.travelplanner.feature.results.sections.ResultsSection
import java.time.LocalDate
import kotlinx.serialization.json.JsonObject

/**
 * Where the results on screen come from (explicit source selection, see [ResultsStateBuilder.selectSource]).
 * [LIVE] = the app-wide stream for this draft's search; [SNAPSHOT] = the draft's stored sections;
 * [RUN_SAVED] = a search without stored results ("Run this search"); [NONE] = nothing to show.
 */
enum class ResultsSource { LIVE, SNAPSHOT, RUN_SAVED, NONE }

/** The results to render and where they came from. */
internal data class SourcedResults(val results: SearchResultsState, val source: ResultsSource)

/** Per-search local state of the results screen (owned by the ViewModel). */
internal data class LocalState(
    /** [TravelSearchRequest.searchKey] of the search these fields belong to; a new search resets them. */
    val key: String? = null,
    val loading: Set<SectionId> = emptySet(),
    val errors: Map<SectionId, FilterError> = emptyMap(),
    val flightFilters: FlightFilters? = null,
    val hotelFilters: HotelFilters? = null,
    val activityFilters: ActivityFilters? = null,
    /** User expand/collapse choices (default comes from the traveller type). */
    val expanded: Map<SectionId, Boolean> = emptyMap(),
    val query: String = "",
    val allocation: BudgetAllocation? = null,
    val budgetTouched: Boolean = false,
    val showOnlyFits: Boolean = false,
    /** Sections in which the traveller asked to see what alone costs more than the whole trip budget. */
    val overBudgetShown: Set<SectionId> = emptySet(),
    val findingCheaperHotels: Boolean = false,
    val packageUndo: PlanDraft? = null,
    val newPlanUndo: PlanDraft? = null,
    val remix: Pair<RemixPreset, RemixMetrics>? = null,
    val fareCalendar: FareCalendarUi = FareCalendarUi(),
    val layover: LayoverUi? = null,
    val layoverDetails: LayoverDetailsUi? = null,
    /** `features.layover_details`, read once from `/api/config`; outlives a new search (a server capability). */
    val layoverDetailsAvailable: Boolean = false,
    val watches: WatchesUi = WatchesUi(),
    val verificationFor: SectionId? = null,
    val selected: SectionId? = null,
    /** Airport code → city ("LIS" → "Lisbon") for the request's places, from the airport lookup (web `useAirportCities`). */
    val placeNames: Map<String, String> = emptyMap(),
    /** Batch-4 #4: pending Studio edits (carbon targets/appetite, optimizations, budget) staged before a Re-plan. */
    val pendingReplan: ReplanPatch = ReplanPatch(),
) {
    /** Keeps what outlives a new search (filters text, expand choices, remix banner, undo). */
    fun forNewSearch(key: String?): LocalState =
        LocalState(
            key = key,
            query = query,
            expanded = expanded,
            remix = remix,
            newPlanUndo = newPlanUndo,
            watches = WatchesUi(),
            placeNames = placeNames,
            layoverDetailsAvailable = layoverDetailsAvailable,
        )
}

/**
 * Pure derivation of [ResultsUiState] from the stream, the plan draft and the local
 * state. Runs off the main thread; decodes only sections whose JSON changed.
 */
internal class ResultsStateBuilder {
    /** Cache key: the section's original JSON by identity (no deep hashing), its trip order and stream state. */
    private class CacheKey(val id: SectionId, val raw: JsonObject, val destinations: List<String>?, val streaming: Boolean) {
        override fun equals(other: Any?): Boolean =
            other is CacheKey && other.id == id && other.raw === raw && other.destinations == destinations && other.streaming == streaming

        override fun hashCode(): Int = (id.hashCode() * HASH_PRIME + System.identityHashCode(raw)) * HASH_PRIME + streaming.hashCode()
    }

    private val effective =
        object : LinkedHashMap<CacheKey, Pair<SectionData, JsonObject>>(CACHE_SIZE, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, Pair<SectionData, JsonObject>>?) = size > CACHE_SIZE
        }

    /**
     * Effective section data (filter / retry results are already in [results]: SearchRepository or the
     * draft snapshot hold them for every screen): journey order (not flights/weather, web parity), resolved
     * pending chips. Each section is ordered and decoded once per original JSON object (M5).
     */
    fun effectiveSections(results: SearchResultsState): Map<SectionId, Pair<SectionData, JsonObject>> {
        val merged = results.sections
        val destinations = results.request?.destinations
        val streaming = results.phase == StreamPhase.STREAMING
        return merged.mapValues { (id, r) ->
            val key = CacheKey(id, r.raw, destinations, streaming)
            synchronized(effective) { effective[key] } ?: compute(id, r, destinations, streaming).also { synchronized(effective) { effective[key] = it } }
        }
    }

    /** An optional section (Place facts, Shopping Avenue) is listed only once it holds something to show; an older backend never sends it. */
    private fun optionalShown(id: SectionId, effective: Map<SectionId, Pair<SectionData, JsonObject>>): Boolean =
        !id.optional || PlaceFactsView.hasFacts(effective[id]?.first) ||
            (id == SectionId.SHOPPING && (effective[id]?.first as? ShoppingData)?.results?.isNotEmpty() == true) ||
            (id == SectionId.INSURANCE && (effective[id]?.first as? InsuranceData)?.results?.isNotEmpty() == true) ||
            // Transport ("How to get there") is listed only once it carries at least one journey leg (web parity);
            // an error-only or empty payload, or an older backend that never sends it, shows nothing.
            (id == SectionId.TRANSPORT && (effective[id]?.first as? TransportData)?.hasJourneys == true)

    private fun compute(id: SectionId, r: SectionResult, destinations: List<String>?, streaming: Boolean): Pair<SectionData, JsonObject> {
        val ordered = if (id == SectionId.FLIGHTS || id == SectionId.WEATHER) r.raw else orderSectionByCity(r.raw, destinations)
        val resolved = if (streaming) ordered else clearPendingVerification(mapOf(id to ordered)).getValue(id)
        return (if (resolved === r.raw) r.data else SectionDecoder.decode(id, resolved)) to resolved
    }

    @Suppress("LongParameterList", "CyclomaticComplexMethod", "LongMethod")
    fun build(
        sourced: SourcedResults,
        draft: PlanDraft,
        local: LocalState,
        health: Health?,
        visible: Set<FeatureId>?,
        today: LocalDate,
    ): ResultsUiState {
        val results = sourced.results
        val fromSnapshot = sourced.source == ResultsSource.SNAPSHOT
        val stored = sourced.source == ResultsSource.SNAPSHOT || sourced.source == ResultsSource.RUN_SAVED
        val request = results.request
        val effective = effectiveSections(results)
        val done = results.phase == StreamPhase.DONE || fromSnapshot
        // The Studio extras (Best Value, Budget planner) are shown for an active stream (LIVE, whether streaming or
        // done) and a restored snapshot, but never for a saved search with no results yet (RUN_SAVED): the planner's
        // default allocation is non-null the moment a budget is set, so without this guard it would appear on the
        // "Run this search" screen before anything streamed.
        val showExtras = sourced.source == ResultsSource.LIVE || sourced.source == ResultsSource.SNAPSHOT
        val trip = tripResults(effective)
        // With a budget, whatever alone costs more than the whole trip budget is left out of the default view
        // (WithinBudget). The helpers that count or pick for the traveller read the same lists: the Budget planner
        // keeps a list in which nothing fits as it is; the best-value package never picks from one.
        val affordable = WithinBudget.results(trip, request, keepWhenAllOver = true)
        val pickable = WithinBudget.results(trip, request)
        val facts = request.tripFacts()
        val selections = draft.selections
        val query = local.query
        val sections =
            SectionArrangement.arrange(visible)
                .filter { optionalShown(it.id, effective) }
                // Ground-only search (trains/buses/car): the backend runs no flights agent, so the Flights card is
                // suppressed and the Transport section takes its place (web parity).
                .filter { it.id != SectionId.FLIGHTS || results.wantsFlights }
                .map { arranged ->
                    val id = arranged.id
                    val entry = effective[id]
                    val (found, count) = entry?.let { (d, raw) -> ResultsTextFilter.filter(d, raw, query) } ?: (null to Int.MAX_VALUE)
                    val revealed = id in local.overBudgetShown
                    val within = WithinBudget.section(found, facts, selections, revealed)
                    val data = within?.data ?: found
                    val filtering = query.isNotBlank()
                    SectionUi(
                        section = ResultsSection.of(id),
                        status = if (id in local.loading) SectionStatus.LOADING else results.statuses[id] ?: SectionStatus.WAITING,
                        data = data,
                        relevant = arranged.relevant,
                        // Every section accordion is closed by default (web parity, constitution §9): a section opens
                        // only when the user taps it, or when a text filter has matches to reveal. Collapsing the heavy
                        // Itinerary Studio sections (timeline, trip optimization, budget planner) by default also keeps
                        // scrolling smooth — their tall content is composed on demand, never eagerly during a fling.
                        expanded = local.expanded[id] ?: (filtering && count > 0),
                        matchCount = if (entry == null && filtering) 0 else count,
                        filterLoading = id in local.loading,
                        notLoaded = stored && entry == null && id !in local.loading,
                        filterError = local.errors[id],
                        activeFilterCount = activeFilters(id, local),
                        overBudget =
                            within?.let { w ->
                                WithinBudget.budgetOf(facts)?.let { OverBudgetNote(w.hidden, w.over, w.allOver, revealed, it) }
                            },
                    )
                }
        val visibleSections = if (query.isBlank()) sections else sections.filter { it.matchCount > 0 }
        // Stops are kept as airport codes: the cities already looked up let the ledger place a hotel by its city
        val total = computePlanCost(selections, request, local.placeNames)
        return ResultsUiState(
            request = request,
            phase = if (fromSnapshot) StreamPhase.DONE else results.phase,
            error = results.error,
            fromSnapshot = fromSnapshot,
            canRunSavedSearch = sourced.source == ResultsSource.RUN_SAVED,
            source = sourced.source,
            sections = visibleSections,
            readyCount = results.readyCount,
            totalSections = results.expectedCore.size,
            confidence = results.confidence,
            pricingAdvisor = results.pricingAdvisor,
            query = query,
            hiddenByQuery = sections.size - visibleSections.size,
            selections = selections,
            plan = PlanSummary(selections.count, total, planBudgetStatus(selections, request.tripFacts(local.placeNames)), savedPlanOpen = draft.loadedPlan),
            // Itinerary Studio incremental streaming (web parity): the Best Value package and Budget planner are
            // computed on every emission for an active stream or snapshot ([showExtras]), not gated behind stream
            // completion. Each still returns null until it has enough inputs — BestValuePackage.build until a
            // flight/hotel exists, BudgetPlanner.defaultAllocation until a budget is set — and refines as more
            // sections stream in. RUN_SAVED is excluded so no planner appears before the saved search is run.
            bestValue = if (showExtras) bestValue(pickable, affordable, request, draft, local) else null,
            budget = if (showExtras) budget(affordable, request, local) else null,
            remix = local.remix?.let { (preset, before) -> RemixUi(preset, if (done) Remix.diff(before, Remix.snapshot(trip)) else null) },
            fareCalendar = local.fareCalendar.copy(available = health?.serpapiConfigured == true && request != null && !request.isMultiCity),
            layover = local.layover,
            watches =
                local.watches.copy(
                    fareAvailable = health?.fareWatchAvailable == true && WatchSpecs.isWatchableTrip(request, today),
                    priceAvailable = health?.fareWatchAvailable == true,
                ),
            verificationDetail =
                local.verificationFor?.let { id ->
                    effective[id]?.first?.verification?.let { VerificationDetail(id, it) }
                },
            selectedSection = local.selected,
            placeNames = local.placeNames,
            sectionStatuses = sections.associate { it.id to it.status },
            daysUntilDeparture = daysUntil(request, today),
            flightFilters = local.flightFilters,
            hotelFilters = local.hotelFilters,
            activityFilters = local.activityFilters,
        )
    }

    private fun activeFilters(id: SectionId, local: LocalState): Int =
        when (id) {
            SectionId.FLIGHTS -> {
                local.flightFilters?.let { f ->
                    listOfNotNull(
                        f.maxStops,
                        f.maxPriceUsd,
                        (f.departureTimeEarliest ?: f.departureTimeLatest),
                        (f.arrivalTimeEarliest ?: f.arrivalTimeLatest),
                    ).size
                } ?: 0
            }

            SectionId.HOTELS -> {
                local.hotelFilters?.let { f ->
                    listOfNotNull(f.numBeds, f.maxPricePerNightUsd, f.wifiQuality, f.maxDistanceFromCenterKm, f.privateWashroom?.takeIf { it }).size
                } ?: 0
            }

            SectionId.ACTIVITIES -> {
                local.activityFilters?.let { f ->
                    listOfNotNull(
                        f.filterInterests?.takeIf { it.isNotEmpty() },
                        f.maxPriceUsd,
                        (f.availableFrom ?: f.availableTo),
                        f.minRating,
                    ).size
                } ?: 0
            }

            else -> {
                0
            }
        }

    /** [pickable]: what the package may pick from; [affordable]: what the Budget planner counts (its caps). */
    private fun bestValue(
        pickable: TripResults,
        affordable: TripResults,
        request: TravelSearchRequest?,
        draft: PlanDraft,
        local: LocalState,
    ): BestValueUi? {
        val caps =
            if (local.budgetTouched) {
                budgetAllocation(affordable, request, local)?.let { BudgetPlanner.capsFromFit(BudgetPlanner.fitResults(affordable, it, request)) }
            } else {
                null
            }
        val pkg = BestValuePackage.build(pickable, request, caps, local.placeNames) ?: return null
        val applied = BestValuePackage.isApplied(draft.selections, pkg)
        val planTotal = if (applied) computePlanCost(draft.selections, request, local.placeNames) else null
        return BestValueUi(
            pkg = pkg,
            applied = applied,
            conflicts = if (applied) emptyList() else BestValuePackage.conflicts(draft.selections, pkg),
            canUndo = local.packageUndo != null,
            disabled = draft.loadedPlan,
            planTotal = planTotal?.takeIf { Math.round(it) != Math.round(pkg.total) },
            travellers = request?.numTravelers?.takeIf { it >= 1 } ?: 1,
            unknown = planCostDetail(pkg.selections, request.tripFacts(local.placeNames)).unknown.withCityNames(local.placeNames),
        )
    }

    private fun budgetAllocation(trip: TripResults, request: TravelSearchRequest?, local: LocalState): BudgetAllocation? =
        local.allocation ?: BudgetPlanner.defaultAllocation(request, trip)

    private fun budget(trip: TripResults, request: TravelSearchRequest?, local: LocalState): BudgetUi? {
        val allocation = budgetAllocation(trip, request, local) ?: return null
        return BudgetUi(
            allocation = allocation,
            fit = BudgetPlanner.fitResults(trip, allocation, request),
            showOnlyFits = local.showOnlyFits,
            cardsReact = local.budgetTouched || local.showOnlyFits,
            findingCheaperHotels = local.findingCheaperHotels,
        )
    }

    companion object {
        private const val CACHE_SIZE = 64
        private const val LOAD_FACTOR = 0.75f
        private const val HASH_PRIME = 31

        /** The typed sections the pure utilities read. */
        fun tripResults(effective: Map<SectionId, Pair<SectionData, JsonObject>>): TripResults =
            TripResults(
                flights = effective[SectionId.FLIGHTS]?.first as? FlightsData,
                hotels = effective[SectionId.HOTELS]?.first as? HotelsData,
                activities = effective[SectionId.ACTIVITIES]?.first as? ActivitiesData,
                walkingTours = effective[SectionId.WALKING_TOURS]?.first as? WalkingToursData,
                placesToSee = effective[SectionId.PLACES_TO_SEE]?.first as? PlacesData,
                sim = effective[SectionId.SIM]?.first as? SimData,
                weather = effective[SectionId.WEATHER]?.first as? WeatherData,
                itinerary = effective[SectionId.ITINERARY]?.first as? ItineraryData,
            )

        /**
         * Which results to show (explicit source selection by search identity, [TravelSearchRequest.searchKey]):
         * - the live stream only when its request has the draft's key (or the draft has no search yet,
         *   e.g. right after New plan / Remix); a stream is never written into a draft with another key;
         * - else the draft's stored sections when it has some (saved plan, process death);
         * - else, when the draft has a request, "Run this search" (no automatic stream);
         * - else nothing.
         */
        fun selectSource(live: SearchResultsState, draft: PlanDraft): ResultsSource {
            val liveActive = live.phase != StreamPhase.IDLE && live.request != null
            val draftKey = draft.searchRequest?.searchKey()
            return when {
                draftKey == null -> if (liveActive) ResultsSource.LIVE else ResultsSource.NONE
                liveActive && live.request?.searchKey() == draftKey -> ResultsSource.LIVE
                hasStoredSections(draft) -> ResultsSource.SNAPSHOT
                else -> ResultsSource.RUN_SAVED
            }
        }

        private fun hasStoredSections(draft: PlanDraft): Boolean = draft.searchData?.keys?.any { SectionId.fromWire(it) != null } == true

        /** Results restored from the plan draft's `searchData` (no re-stream after process death / for a saved plan). */
        fun snapshot(draft: PlanDraft): SearchResultsState? {
            val data = draft.searchData?.takeIf { it.isNotEmpty() } ?: return null
            val request = draft.searchRequest ?: return null
            val sections =
                data.mapNotNull { (key, value) ->
                    val id = SectionId.fromWire(key) ?: return@mapNotNull null
                    val raw = value as? JsonObject ?: return@mapNotNull null
                    id to SectionResult(id, SectionDecoder.decode(id, raw), raw, null)
                }.toMap()
            if (sections.isEmpty()) return null
            return SearchResultsState(
                request = request,
                sections = sections,
                // Only what was stored is done; the rest is "not loaded" (never "No results"). An optional
                // section has no status at all unless it was stored.
                statuses =
                    SectionId.entries
                        .filter { !it.optional || it in sections }
                        .associateWith { if (it in sections) SectionStatus.DONE else SectionStatus.WAITING },
                phase = StreamPhase.DONE,
            )
        }

        /** JSON of a typed section (items keep their original JSON via RawBacked). */
        @Suppress("CyclomaticComplexMethod")
        fun encode(data: SectionData): JsonObject {
            val json =
                when (data) {
                    is FlightsData -> TravelJson.encodeToJsonElement(FlightsData.serializer(), data)
                    is HotelsData -> TravelJson.encodeToJsonElement(HotelsData.serializer(), data)
                    is ActivitiesData -> TravelJson.encodeToJsonElement(ActivitiesData.serializer(), data)
                    is PlacesData -> TravelJson.encodeToJsonElement(PlacesData.serializer(), data)
                    is ShoppingData -> TravelJson.encodeToJsonElement(ShoppingData.serializer(), data)
                    is WalkingToursData -> TravelJson.encodeToJsonElement(WalkingToursData.serializer(), data)
                    is EventsData -> TravelJson.encodeToJsonElement(EventsData.serializer(), data)
                    is GastronomyData -> TravelJson.encodeToJsonElement(GastronomyData.serializer(), data)
                    is VisaData -> TravelJson.encodeToJsonElement(VisaData.serializer(), data)
                    is SimData -> TravelJson.encodeToJsonElement(SimData.serializer(), data)
                    is TipsData -> TravelJson.encodeToJsonElement(TipsData.serializer(), data)
                    is GettingAroundData -> TravelJson.encodeToJsonElement(GettingAroundData.serializer(), data)
                    is ForexData -> TravelJson.encodeToJsonElement(ForexData.serializer(), data)
                    is InsuranceData -> TravelJson.encodeToJsonElement(InsuranceData.serializer(), data)
                    is ItineraryData -> TravelJson.encodeToJsonElement(ItineraryData.serializer(), data)
                    else -> null
                }
            return json as? JsonObject ?: JsonObject(emptyMap())
        }

        /** Days helper for the fare calendar's "Now" marker. */
        fun daysUntil(request: TravelSearchRequest?, today: LocalDate): Long = FareCalendarRules.daysUntil(request?.departureDate, today)
    }
}
