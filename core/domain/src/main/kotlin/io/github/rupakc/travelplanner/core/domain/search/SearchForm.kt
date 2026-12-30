package io.github.rupakc.travelplanner.core.domain.search

import io.github.rupakc.travelplanner.core.domain.format.parseLocalizedAmount
import io.github.rupakc.travelplanner.core.model.preferences.Preferences
import io.github.rupakc.travelplanner.core.model.search.ImportSource
import io.github.rupakc.travelplanner.core.model.search.MustIncludePlace
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import java.time.LocalDate
import java.util.Locale

/** The web's 10 interest ids, in the order the Search form shows them (SearchPage `INTERESTS`). */
val INTEREST_IDS: List<String> =
    listOf("food", "history", "adventure", "culture", "nature", "shopping", "nightlife", "wellness", "art", "family")

/** The web's 4 accessibility need ids (TravelerPanel `ACCESSIBILITY_OPTIONS`). */
val ACCESSIBILITY_IDS: List<String> = listOf("wheelchair", "visual_impairment", "hearing_impairment", "cognitive_disability")

/** At most this many stops on the way (web "+ Add stop", backend `stops` max 3). */
const val MAX_EXTRA_STOPS = 3

/** Per-stop nights bounds (web number input 1–30, backend `nights` 1..30). */
val STOP_NIGHTS_RANGE: IntRange = 1..30

/** Web form defaults: departure a week out, return two weeks out. */
const val DEFAULT_DEPARTURE_DAYS = 7L
const val DEFAULT_RETURN_DAYS = 14L

/** Serendipity dial thresholds and default (web: <0.33 classics, >0.66 hidden gems). */
const val SERENDIPITY_DEFAULT = 0.5
const val SERENDIPITY_CLASSICS_BELOW = 0.33
const val SERENDIPITY_GEMS_ABOVE = 0.66

/** "Carbon footprint" dial bands (backend C1: < 0.34 low-carbon, < 0.67 balanced, else flexible). */
const val CARBON_LOW_BELOW = 0.34
const val CARBON_BALANCED_BELOW = 0.67

/**
 * The known-destination Search form, field for field as the web keeps it (dates are ISO
 * `YYYY-MM-DD`; [returnDate] is the return flight on a round trip and the trip end on a one-way trip, where it may
 * be blank; [budgetUsd] is the raw text typed).
 * [origin]/[destination] hold what the API gets: an IATA code after a typeahead pick, else the text typed.
 */
data class SearchForm(
    val origin: String = "",
    val destination: String = "",
    val departureDate: String = "",
    val returnDate: String = "",
    val nationality: String = "",
    val residencePermits: List<String> = emptyList(),
    val existingVisas: List<String> = emptyList(),
    val interests: List<String> = emptyList(),
    val budgetUsd: String = "",
    val travellers: TravellerCounts = TravellerCounts(),
    val accessibilityNeeds: List<String> = emptyList(),
    val serendipity: Double = SERENDIPITY_DEFAULT,
    val pace: String = TravelSearchRequest.PACE_BALANCED,
    val mustInclude: List<MustIncludePlace>? = null,
    val importSource: ImportSource? = null,
    /** [TravelSearchRequest.TRIP_ROUND] (default) or [TravelSearchRequest.TRIP_ONE_WAY]; one way keeps [returnDate] as the trip end. */
    val tripType: String = TravelSearchRequest.TRIP_ROUND,
    /** "Carbon footprint" dial 0..1 (0 = minimise emissions, 1 = flexible). */
    val carbonAppetite: Double = TravelSearchRequest.CARBON_APPETITE_DEFAULT,
    /**
     * Selected ways to get there (any of flight/train/bus/car); empty = today's flights-only behaviour. The picker
     * that writes this is shown only when `features.multimodal_transport` is on, so an off/older backend never gets
     * modes (mirrors web SearchPage).
     */
    val transportModes: List<String> = emptyList(),
) {
    /** True when the user picked "One way" (no return flight; the second date is when the trip ends). */
    val isOneWay: Boolean get() = tripType == TravelSearchRequest.TRIP_ONE_WAY

    companion object {
        /** The web's initial form: departure today+7, return today+14, everything else empty. */
        fun initial(today: LocalDate): SearchForm =
            SearchForm(
                departureDate = today.plusDays(DEFAULT_DEPARTURE_DAYS).toString(),
                returnDate = today.plusDays(DEFAULT_RETURN_DAYS).toString(),
            )
    }
}

/** A stop on the way to the final destination; [nights] is the raw text (blank = split automatically). */
data class ExtraStop(val city: String = "", val nights: String = "")

/** Serendipity dial label bucket (web: "Famous classics" / "Balanced mix" / "Hidden gems"). */
enum class SerendipityStyle { CLASSICS, BALANCED, HIDDEN_GEMS }

fun serendipityStyle(value: Double): SerendipityStyle =
    when {
        value < SERENDIPITY_CLASSICS_BELOW -> SerendipityStyle.CLASSICS
        value > SERENDIPITY_GEMS_ABOVE -> SerendipityStyle.HIDDEN_GEMS
        else -> SerendipityStyle.BALANCED
    }

/** "Carbon footprint" dial label bucket (web: "Low-carbon" / "Balanced" / "Flexible"). */
enum class CarbonAppetiteBand { LOW, BALANCED, FLEXIBLE }

fun carbonAppetiteBand(value: Double): CarbonAppetiteBand {
    val v = normalizeCarbonAppetite(value)
    return when {
        v < CARBON_LOW_BELOW -> CarbonAppetiteBand.LOW
        v < CARBON_BALANCED_BELOW -> CarbonAppetiteBand.BALANCED
        else -> CarbonAppetiteBand.FLEXIBLE
    }
}

/** Web `normalizeCarbonAppetite`: a finite number clamped to 0..1, else balanced (0.5). */
fun normalizeCarbonAppetite(value: Double?): Double =
    if (value == null || !value.isFinite()) TravelSearchRequest.CARBON_APPETITE_DEFAULT else value.coerceIn(0.0, 1.0)

/** Web `normalizeTripType`: a known trip type, else round trip. */
fun normalizeTripType(value: String?): String =
    if (value == TravelSearchRequest.TRIP_ONE_WAY) TravelSearchRequest.TRIP_ONE_WAY else TravelSearchRequest.TRIP_ROUND

/**
 * Web `tripTypeForSearch`: the trip type a saved search reopens with. One saved before the trip type existed
 * (null) had no field: a blank return then meant "no return flight", so it reopens as one way.
 */
fun tripTypeForSaved(tripType: String?, returnDate: String?): String =
    when (tripType) {
        TravelSearchRequest.TRIP_ROUND -> TravelSearchRequest.TRIP_ROUND
        TravelSearchRequest.TRIP_ONE_WAY -> TravelSearchRequest.TRIP_ONE_WAY
        else -> if (returnDate.isNullOrBlank()) TravelSearchRequest.TRIP_ONE_WAY else TravelSearchRequest.TRIP_ROUND
    }

/**
 * The trip type the request carries: one way when picked, and also when no return date is set (no return
 * flight can be searched without one — the backend's legacy reading of a blank return).
 */
fun effectiveTripType(form: SearchForm): String =
    if (form.isOneWay || form.returnDate.isBlank()) TravelSearchRequest.TRIP_ONE_WAY else TravelSearchRequest.TRIP_ROUND

/** The saved spending styles (Preferences `budget_category`) an agent is told about; "medium" is also the stored default of someone who never chose. */
const val SPENDING_STYLE_LOW = "low"
const val SPENDING_STYLE_HIGH = "high"

/**
 * Web `spendingStyleHint`: the saved spending style the backend passes to the agents as a hint for this search
 * ([SPENDING_STYLE_LOW] or [SPENDING_STYLE_HIGH]), else null. The style is never an amount of money: nothing turns it
 * into a budget. It applies only when the backend does this at all ([enabled], `features.spending_style`) and only
 * while the form has no budget ([budgetUsd] blank, or zero in [locale]): a typed budget is the wish.
 */
fun spendingStyleHint(prefs: Preferences?, budgetUsd: String?, locale: Locale, enabled: Boolean): String? {
    val hasBudget = !budgetUsd.isNullOrBlank() && parseLocalizedAmount(budgetUsd, locale) != 0.0
    if (!enabled || hasBudget) return null
    return prefs?.budgetCategory?.takeIf { it == SPENDING_STYLE_LOW || it == SPENDING_STYLE_HIGH }
}

/** Web `budget_usd ? parseFloat(budget_usd) : null` (negative or junk → null), read in [locale] ("1.500" is 1500 in Spanish). */
fun parseBudget(text: String?, locale: Locale): Double? = parseLocalizedAmount(text, locale)?.takeIf { it > 0.0 }

/** A budget number back as form text, like JS `String(n)`: 3000.0 → "3000", 2500.5 → "2500.5". */
fun budgetText(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

/** Web `parseNights`: a positive whole number, else null (split automatically). */
fun parseNights(text: String?): Int? = text?.trim()?.toIntOrNull()?.takeIf { it > 0 }

/**
 * Web `SearchPage.startSearch`: the form + stops on the way → the TravelSearchRequest.
 * Journey order: stops first, the To city last; `destination_nights` aligned, null last.
 */
fun buildSearchRequest(form: SearchForm, stops: List<ExtraStop>, locale: Locale): TravelSearchRequest {
    val kept = stops.map { it.copy(city = it.city.trim()) }.filter { it.city.isNotEmpty() }
    return TravelSearchRequest(
        origin = form.origin.trim(),
        destination = form.destination.trim(),
        departureDate = form.departureDate,
        returnDate = form.returnDate.ifBlank { null },
        interests = form.interests,
        nationality = form.nationality.trim(),
        residencePermits = form.residencePermits,
        existingVisas = form.existingVisas,
        budgetUsd = parseBudget(form.budgetUsd, locale),
        numTravelers = form.travellers.total.coerceAtLeast(1),
        adults = form.travellers.adults,
        children = form.travellers.children,
        seniors = form.travellers.seniors,
        infants = form.travellers.infants,
        accessibilityNeeds = form.accessibilityNeeds,
        destinations = if (kept.isEmpty()) null else kept.map { it.city } + form.destination.trim(),
        destinationNights = if (kept.isEmpty()) null else kept.map { parseNights(it.nights) } + null,
        pace = form.pace,
        serendipity = form.serendipity,
        mustInclude = form.mustInclude,
        importSource = form.importSource,
        tripType = effectiveTripType(form),
        carbonAppetite = normalizeCarbonAppetite(form.carbonAppetite),
        // Send only when some mode was picked; empty = today's flights-only default (and keeps the search cache key).
        transportModes = form.transportModes.takeIf { it.isNotEmpty() },
    )
}

/**
 * Two-way binding (web `startSearch` → `updatePreferences`): the preference fields the search
 * writes back. [interests] defaults to the form's (the import flow writes the known form's instead).
 * Everything else in [current] (username, current residence, the spending style) is kept: PUT replaces all fields.
 * The spending style (`budget_category`) is chosen in Preferences only: a budget typed for one trip never rewrites it.
 */
fun preferencesFromForm(current: Preferences, form: SearchForm, interests: List<String> = form.interests): Preferences =
    current.copy(
        nationality = form.nationality.trim(),
        residencePermits = form.residencePermits,
        existingVisas = form.existingVisas,
        interests = interests,
        numTravelers = form.travellers.total.coerceAtLeast(1),
        adults = form.travellers.adults,
        children = form.travellers.children,
        seniors = form.travellers.seniors,
        infants = form.travellers.infants,
        accessibilityNeeds = form.accessibilityNeeds,
        tripType = unlessUnknownDefault(current.tripType, normalizeTripType(form.tripType), TravelSearchRequest.TRIP_ROUND),
        carbonAppetite =
            unlessUnknownDefault(current.carbonAppetite, normalizeCarbonAppetite(form.carbonAppetite), TravelSearchRequest.CARBON_APPETITE_DEFAULT),
    )

/**
 * [value], except that a field the server never sent ([current] null: an older backend) stays null while the form
 * holds its default — no PUT just to write a default the server would not store anyway.
 */
private fun <T : Any> unlessUnknownDefault(current: T?, value: T, default: T): T? = if (current == null && value == default) null else value

/** True when [preferencesFromForm] would change anything (skip the PUT otherwise). */
fun preferencesChanged(current: Preferences, form: SearchForm, interests: List<String> = form.interests): Boolean =
    preferencesFromForm(current, form, interests) != current

/**
 * Web pre-fill from saved preferences: non-empty preference values replace the form's, traveller counts always come
 * from preferences. The budget is never pre-filled: the saved spending style is a hint, not an amount.
 */
fun applyPreferences(form: SearchForm, prefs: Preferences): SearchForm =
    form.copy(
        nationality = prefs.nationality.ifBlank { form.nationality },
        residencePermits = prefs.residencePermits.ifEmpty { form.residencePermits },
        existingVisas = prefs.existingVisas.ifEmpty { form.existingVisas },
        interests = prefs.interests.ifEmpty { form.interests },
        travellers = TravellerCounts.of(prefs.adults, prefs.children, prefs.seniors, prefs.infants) ?: form.travellers,
        accessibilityNeeds = prefs.accessibilityNeeds.ifEmpty { form.accessibilityNeeds },
        // Null = an older backend that doesn't store them: keep the form's.
        tripType = prefs.tripType?.let(::normalizeTripType) ?: form.tripType,
        carbonAppetite = prefs.carbonAppetite?.let(::normalizeCarbonAppetite) ?: form.carbonAppetite,
    )

/** Toggles [id] in [list] (web chip toggles keep insertion order). */
fun List<String>.toggle(id: String): List<String> = if (id in this) this - id else this + id

/** A problem that blocks submitting the known-destination form. */
enum class SearchFormIssue {
    ORIGIN_REQUIRED,
    DESTINATION_REQUIRED,
    NATIONALITY_REQUIRED,
    STOP_CITY_REQUIRED,
    STOP_NIGHTS_OUT_OF_RANGE,
    BUDGET_INVALID,
    DEPARTURE_REQUIRED,
    DEPARTURE_IN_PAST,
    RETURN_BEFORE_DEPARTURE,

    /** Round trip picked but no return date (pick one, or switch to One way). */
    RETURN_REQUIRED,
}

/**
 * The web form's `required`/`min` rules, as explicit issues (the web relies on the browser's
 * native messages). Empty list = ready to submit.
 */
fun validateSearchForm(
    form: SearchForm,
    stops: List<ExtraStop>,
    today: LocalDate,
    locale: Locale,
    // Only when the trip-type picker is shown (`features.trip_type`) does a round trip require a
    // return date. On an older backend the picker is hidden and a blank return means one way, so
    // we never block submit by requiring a return the user was given no way to mark optional.
    tripTypeEnabled: Boolean = true,
): List<SearchFormIssue> =
    buildList {
        if (form.origin.isBlank()) add(SearchFormIssue.ORIGIN_REQUIRED)
        if (form.destination.isBlank()) add(SearchFormIssue.DESTINATION_REQUIRED)
        if (stops.any { it.city.isBlank() }) add(SearchFormIssue.STOP_CITY_REQUIRED)
        if (stops.any { it.nights.isNotBlank() && it.nights.trim().toIntOrNull() !in STOP_NIGHTS_RANGE }) {
            add(SearchFormIssue.STOP_NIGHTS_OUT_OF_RANGE)
        }
        addAll(validateTripDates(form.departureDate, form.returnDate, today))
        if (tripTypeEnabled && !form.isOneWay && form.returnDate.isBlank()) add(SearchFormIssue.RETURN_REQUIRED)
        if (form.nationality.isBlank()) add(SearchFormIssue.NATIONALITY_REQUIRED)
        if (form.budgetUsd.isNotBlank() && parseLocalizedAmount(form.budgetUsd, locale)?.takeIf { it >= 0 } == null) {
            add(SearchFormIssue.BUDGET_INVALID)
        }
    }

/** Date rules shared by every mode: departure required and ≥ today (web `min=today`); return ≥ departure (web `min=departure`). */
fun validateTripDates(departure: String, returnDate: String, today: LocalDate): List<SearchFormIssue> {
    val dep = parseIsoDate(departure) ?: return listOf(SearchFormIssue.DEPARTURE_REQUIRED)
    val ret = parseIsoDate(returnDate)
    return buildList {
        if (dep.isBefore(today)) add(SearchFormIssue.DEPARTURE_IN_PAST)
        if (ret != null && ret.isBefore(dep)) add(SearchFormIssue.RETURN_BEFORE_DEPARTURE)
    }
}

/** `YYYY-MM-DD` → date, or null when blank/invalid. */
fun parseIsoDate(value: String?): LocalDate? = value?.trim()?.takeIf(String::isNotEmpty)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

/** Short city name for route summaries (web `split(',')[0]`). */
fun shortCity(place: String?): String = place.orEmpty().substringBefore(',').trim()
