package io.github.rupakc.travelplanner.feature.results

import androidx.annotation.StringRes
import io.github.rupakc.travelplanner.core.model.section.SectionId

/**
 * The four tabs of Workspace v2 (`features.workspace_v2`), in screen order, each owning a fixed set of result
 * sections and a [tid] for telemetry and tests. Mirrors the web's workspace tabs.
 */
internal enum class WorkspaceTab(
    @StringRes val label: Int,
    val tid: String,
    val sections: Set<SectionId>,
) {
    /** Where to go and what to do: weather, stays, things to do. Leads with Travel Ease and the remix tools. */
    Discover(
        R.string.results_tab_discover,
        "results.tab.discover",
        setOf(
            SectionId.WEATHER,
            SectionId.HOTELS,
            SectionId.ACTIVITIES,
            SectionId.PLACES_TO_SEE,
            SectionId.WALKING_TOURS,
            SectionId.EVENTS,
        ),
    ),

    /** The day-by-day plan and its stress test. */
    ItineraryStudio(R.string.results_tab_itinerary, "results.tab.itinerary", setOf(SectionId.ITINERARY, SectionId.STRESS_TEST)),

    /** Entry rules, connectivity and on-the-ground practicalities. */
    Logistics(
        R.string.results_tab_logistics,
        "results.tab.logistics",
        setOf(
            SectionId.VISA,
            SectionId.SIM,
            SectionId.TIPS,
            SectionId.PLACE_FACTS,
            SectionId.EMERGENCY_CARD,
            SectionId.GETTING_AROUND,
            SectionId.FOREX,
            SectionId.PACKING_LIST,
        ),
    ),

    /** Flights, then the best-value package, budget planner and carbon footprint. */
    Deals(R.string.results_tab_deals, "results.tab.deals", setOf(SectionId.FLIGHTS)),
}

/** The sections of [tab] that are on screen, in their screen order. */
internal fun List<SectionUi>.forTab(tab: WorkspaceTab): List<SectionUi> = filter { it.id in tab.sections }
