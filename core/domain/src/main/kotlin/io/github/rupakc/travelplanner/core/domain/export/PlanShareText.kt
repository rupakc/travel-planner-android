package io.github.rupakc.travelplanner.core.domain.export

import io.github.rupakc.travelplanner.core.domain.facts.PlaceFactsView
import io.github.rupakc.travelplanner.core.domain.format.formatPrice
import io.github.rupakc.travelplanner.core.model.plan.LayoverPick
import io.github.rupakc.travelplanner.core.model.plan.PlaceFactPick
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.section.Flight
import kotlinx.serialization.json.JsonObject

/**
 * Localised headings for [PlanShareText]; the feature fills them from its string resources so
 * the text follows the app language (domain code holds no UI copy).
 */
data class PlanTextLabels(
    val flights: String,
    val hotel: String,
    val activities: String,
    val places: String,
    val walkingTours: String,
    val events: String,
    val sim: String,
    val gettingAround: String,
    /** "Transport" (How to get there); the section is left out while it is blank (older callers). */
    val transport: String = "",
    val tips: String,
    val itinerary: String,
    /** "Day %d" */
    val day: (Int) -> String,
    /** "Estimated cost: %s" */
    val estimatedCost: (String) -> String,
    /** "%s / night" */
    val perNight: (String) -> String,
    /** "Estimate" (web label for estimated prices) */
    val estimate: String,
    /** "Place facts" (web print `placeFacts`); the section is left out while it is blank. */
    val placeFacts: String = "",
    /** "Layovers" (Layover Details); the section is left out while it is blank. */
    val layovers: String = "",
    /** "AI-suggested, not verified", under every AI fact. */
    val aiFact: String = "",
    /** "Source: %s", a crawler fact's source name. */
    val source: (String) -> String = { it },
    /** "as of %s", after a crawler fact's source name (the day only, YYYY-MM-DD). */
    val asOf: (String) -> String = { it },
)

/**
 * Plain-text plan for "Share as text" (the phone's take on the web's Print / PDF page): plan
 * name, trip summary, each selected item with its own price and only http(s) links ([safeUrl]),
 * and the day-by-day itinerary from [PlanIcs.planItineraryDays]. Never adds a number the plan
 * does not contain.
 */
object PlanShareText {
    fun build(
        planName: String,
        summaryLines: List<String>,
        selections: PlanSelections,
        itineraryDays: List<JsonObject>,
        totalCostUsd: Double?,
        labels: PlanTextLabels,
    ): String =
        buildString {
            appendLine(planName)
            summaryLines.filter(String::isNotBlank).forEach(::appendLine)
            totalCostUsd?.takeIf { it > 0 }?.let { appendLine(labels.estimatedCost(formatPrice(it))) }

            val flights = listOfNotNull(selections.flight) + selections.flights
            section(labels.flights, flights) { flightLine(it, labels.estimate) + link(it.bookingUrl) }
            section(labels.hotel, listOfNotNull(selections.hotel)) { h ->
                listOfNotNull(
                    h.name,
                    h.location,
                    h.pricePerNightUsd?.takeIf { it > 0 }?.let { labels.perNight(formatPrice(it)) },
                ).joinToString(", ") + link(h.bookingUrl)
            }
            section(labels.activities, selections.activities) { a -> named(a.name, a.priceUsd) + link(a.bookingUrl) }
            section(labels.places, selections.placesToSee) { p -> named(p.name, p.admissionFeeUsd) + link(p.infoUrl) }
            section(labels.walkingTours, selections.walkingTours) { t -> (t.name ?: "") + link(t.url) }
            section(labels.events, selections.events) { e ->
                listOfNotNull(e.name, listOfNotNull(e.startDate, e.endDate).distinct().joinToString(" – ").ifEmpty { null }).joinToString(", ")
            }
            section(labels.sim, listOfNotNull(selections.sim)) { s ->
                named(listOfNotNull(s.provider, s.planName).joinToString(" "), s.priceUsd) + link(s.url)
            }
            section(labels.gettingAround, selections.gettingAround) { o -> listOfNotNull(o.name, o.priceInfo).joinToString(", ") + link(o.bookingUrl) }
            if (labels.transport.isNotBlank()) {
                section(labels.transport, selections.transport) { t ->
                    val route = listOfNotNull(t.from, t.to).filter { !it.isNullOrBlank() }.joinToString(" – ").ifEmpty { null }
                    val price = t.price?.takeIf { it.currency.equals("USD", ignoreCase = true) }?.amount?.takeIf { it > 0 }?.let { formatPrice(it) }
                    listOfNotNull(route, t.summary, t.mode, price).joinToString(", ") + link(t.bookingUrl)
                }
            }
            section(labels.tips, selections.tips) { it.title.orEmpty() }
            if (labels.placeFacts.isNotBlank()) section(labels.placeFacts, selections.placeFacts) { factLine(it, labels) }
            if (labels.layovers.isNotBlank()) section(labels.layovers, selections.layovers) { layoverLine(it, labels) }
            itinerarySection(itineraryDays, selections, labels)
        }.trimEnd()

    private fun <T> StringBuilder.section(title: String, items: List<T>, line: (T) -> String) {
        val lines = items.map(line).filter(String::isNotBlank)
        if (lines.isEmpty()) return
        appendLine()
        appendLine(title)
        lines.forEach { appendLine("  • $it") }
    }

    /** The day-by-day itinerary (edits/notes overlaid), appended after the selected items. No-op when there are no days. */
    private fun StringBuilder.itinerarySection(itineraryDays: List<JsonObject>, selections: PlanSelections, labels: PlanTextLabels) {
        if (itineraryDays.isEmpty()) return
        appendLine()
        appendLine(labels.itinerary)
        itineraryDays.forEach { appendDay(it, selections, labels) }
    }

    private fun StringBuilder.appendDay(day: JsonObject, selections: PlanSelections, labels: PlanTextLabels) {
        val number = day["day_number"].looseNumber()?.toInt()
        val heading = listOfNotNull(number?.let(labels.day), day["date"].text(), day["city"].text(), day["theme"].text())
        appendLine(heading.joinToString(", "))
        day["slots"].objects().forEach { appendSlot(it, selections) }
    }

    private fun StringBuilder.appendSlot(slot: JsonObject, selections: PlanSelections) {
        val key = slot["key"].text()
        val activity = key?.let { selections.itineraryEdits[it]?.get("activity").text() } ?: slot["activity"].text() ?: return
        val range = slot["start_time"].text()?.let { s -> slot["end_time"].text()?.let { "$s–$it" } }
        val note = key?.let { selections.itineraryNotes[it] }?.takeIf(String::isNotBlank)
        appendLine("  • " + listOfNotNull(range ?: slot["time_of_day"].text(), activity, slot["location"].text()).joinToString(" · "))
        note?.let { appendLine("    $it") }
    }

    /**
     * A place fact as the printed plan shows it (web `planPrint.factLine`): "Place: text", then its source with the
     * as-of day, the source link, the attribution and the licence link; a fact without a crawler source name gets
     * the AI label instead, so shared text never carries an unlabelled, unsourced fact.
     */
    private fun factLine(f: PlaceFactPick, labels: PlanTextLabels): String {
        val text = f.text?.takeIf(String::isNotBlank) ?: return ""
        val head = listOfNotNull(f.place?.takeIf(String::isNotBlank), text).joinToString(": ")
        val c = f.citation?.takeIf { f.isCrawler }
        val name = c?.name?.takeIf(String::isNotBlank)
        if (c == null || name == null) return if (labels.aiFact.isNotBlank()) head + "\n    " + labels.aiFact else head
        val asOf = PlaceFactsView.day(c.asOf)?.let { " · " + labels.asOf(it) } ?: ""
        val attribution = c.attribution?.takeIf(String::isNotBlank)?.let { "\n    $it" } ?: ""
        return head + "\n    " + labels.source(name) + asOf + link(c.url) + attribution + link(c.licenceUrl)
    }

    /**
     * A layover as the printed/shared plan shows it (Layover Details "Add to Plan"): title, then its summary, bullets
     * and each verifiable source as "Source: name" + the http(s) link. Plain text, honest — no badge, no invented data.
     */
    private fun layoverLine(lp: LayoverPick, labels: PlanTextLabels): String {
        val title = lp.title?.takeIf(String::isNotBlank) ?: return ""
        val summary = lp.summary?.takeIf(String::isNotBlank)?.let { "\n    $it" } ?: ""
        val bullets = lp.bullets.filter(String::isNotBlank).joinToString("") { "\n    - $it" }
        val sources =
            lp.sources.joinToString("") { s ->
                val url = safeUrl(s.url)
                val name = listOfNotNull(s.title, s.publisher).firstOrNull { it.isNotBlank() }
                if (url != null && name != null) "\n    " + labels.source(name) + link(url) else ""
            }
        return title + summary + bullets + sources
    }

    private fun named(name: String?, price: Double?): String =
        listOfNotNull(name?.takeIf(String::isNotBlank), price?.takeIf { it > 0 }?.let(::formatPrice)).joinToString(", ")

    private fun link(url: String?): String = safeUrl(url)?.let { "\n    $it" } ?: ""

    private fun flightLine(f: Flight, estimate: String): String {
        val leg = f.outbound
        val route =
            if (leg?.origin != null && leg.destination != null) {
                "${leg.origin} → ${leg.destination}"
            } else {
                listOfNotNull(f.legFrom, f.legTo).joinToString(" → ") { it.split(",")[0] }
            }
        return listOfNotNull(
            listOfNotNull(leg?.airline, leg?.flightNumber).joinToString(" ").ifEmpty { null },
            route.ifEmpty { null },
            listOfNotNull(leg?.departureDate ?: f.legDate, leg?.departureTime).joinToString(" ").ifEmpty { null },
            f.priceUsd?.takeIf { it > 0 }?.let { formatPrice(it) + if (f.isEstimate) " ($estimate)" else "" },
        ).joinToString(" · ")
    }
}
