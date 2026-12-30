package io.github.rupakc.travelplanner.feature.results

import androidx.annotation.StringRes
import io.github.rupakc.travelplanner.core.model.section.SectionId

/**
 * The three tabs of Workspace v2 (`features.workspace_v2`), in screen order, each owning a fixed set of result
 * sections and a [tid] for telemetry and tests. Mirrors the web's workspace tabs.
 */
internal enum class WorkspaceTab(
    @StringRes val label: Int,
    val tid: String,
    val sections: Set<SectionId>,
) {
    /** How to get there and what to do: flights, weather, stays, things to do. Leads with Travel Ease and the remix tools. */
    Discover(
        R.string.results_tab_discover,
        "results.tab.discover",
        setOf(
            SectionId.FLIGHTS,
            SectionId.TRANSPORT,
            SectionId.WEATHER,
            SectionId.HOTELS,
            SectionId.ACTIVITIES,
            SectionId.PLACES_TO_SEE,
            SectionId.SHOPPING,
            SectionId.WALKING_TOURS,
            SectionId.EVENTS,
            SectionId.GASTRONOMY,
        ),
    ),

    /** The day-by-day plan and its stress test, then the best-value package, budget planner and carbon footprint. */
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
            SectionId.INSURANCE,
            SectionId.PACKING_LIST,
        ),
    ),
}

/** The sections of [tab] that are on screen, in their screen order. */
internal fun List<SectionUi>.forTab(tab: WorkspaceTab): List<SectionUi> = filter { it.id in tab.sections }
