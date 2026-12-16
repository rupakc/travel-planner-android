package io.github.rupakc.travelplanner.feature.search.booking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import io.github.rupakc.travelplanner.core.designsystem.component.SkeletonList
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.component.TpCard
import io.github.rupakc.travelplanner.core.designsystem.component.TpCardSize
import io.github.rupakc.travelplanner.core.designsystem.component.TpChip
import io.github.rupakc.travelplanner.core.designsystem.component.TpOutlinedTextField
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.search.ImportInput
import io.github.rupakc.travelplanner.core.domain.search.ImportLimits
import io.github.rupakc.travelplanner.core.model.importlink.BookingFlight
import io.github.rupakc.travelplanner.core.model.importlink.BookingGround
import io.github.rupakc.travelplanner.core.model.importlink.BookingPreview
import io.github.rupakc.travelplanner.core.model.importlink.BookingStay
import io.github.rupakc.travelplanner.core.ui.watch.currentLocale
import io.github.rupakc.travelplanner.feature.search.R
import io.github.rupakc.travelplanner.feature.search.importlink.ErrorCard
import io.github.rupakc.travelplanner.feature.search.importlink.ScreenshotRow
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** "A travel post" / "A booking" switch inside the Search tab's import mode (the web has a separate "From a booking" tab). */
@Composable
internal fun ImportSourceSwitch(bookingActive: Boolean, onSelect: (booking: Boolean) -> Unit, modifier: Modifier = Modifier) {
    val group = stringResource(R.string.search_booking_source_group)
    Row(
        modifier.selectableGroup().semantics { contentDescription = group },
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
    ) {
        TpChip(
            label = stringResource(R.string.search_booking_source_post),
            selected = !bookingActive,
            onClick = { onSelect(false) },
            modifier = Modifier.testTag("import_source_post"),
            tid = "search.import_source_post",
        )
        TpChip(
            label = stringResource(R.string.search_booking_source_booking),
            selected = bookingActive,
            onClick = { onSelect(true) },
            modifier = Modifier.testTag("import_source_booking"),
            tid = "search.import_source_booking",
        )
    }
}

/** Web "Import a booking": the smart box, screenshots and submit, the progress while reading, then the review. */
@Composable
internal fun BookingPanel(state: BookingUiState, onEvent: (BookingEvent) -> Unit, onPickImages: () -> Unit, modifier: Modifier = Modifier) {
    val preview = state.preview
    if (preview != null) {
        BookingReview(preview, state, onEvent, modifier)
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.lg)) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
            Text(
                stringResource(R.string.search_booking_heading),
                style = TravelTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.search_booking_sub), style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.onSurfaceVariant)
        }
        if (state.busy) BookingProgress(state.elapsedSeconds) { onEvent(BookingEvent.Cancel) } else BookingInputCard(state, onEvent, onPickImages)
    }
}

@Composable
private fun BookingInputCard(state: BookingUiState, onEvent: (BookingEvent) -> Unit, onPickImages: () -> Unit) {
    TpCard(modifier = Modifier.fillMaxWidth(), size = TpCardSize.Large) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
            TpOutlinedTextField(
                value = state.text,
                onValueChange = { onEvent(BookingEvent.TextChanged(it)) },
                modifier = Modifier.fillMaxWidth().testTag("booking_input"),
                label = { Text(stringResource(R.string.search_booking_input_label)) },
                enabled = state.shots.isEmpty(),
                minLines = 4,
                isError = state.tooLong,
                shape = TravelShape.Input,
                supportingText = { InputHint(state) },
                tid = "search.search_booking_input_label",
            )
            ScreenshotRow(
                shots = state.shots,
                problems = state.shotProblems,
                keptShots = state.keptShots,
                onRemove = { onEvent(BookingEvent.RemoveShot(it)) },
                onPickImages = onPickImages,
            )
            state.error?.let { ErrorCard(it) { action -> onEvent(BookingEvent.RunAction(action)) } }
            TpButton(
                stringResource(R.string.search_booking_submit),
                { onEvent(BookingEvent.Submit) },
                enabled = state.canSubmit,
                modifier = Modifier.fillMaxWidth().testTag("booking_submit"),
                tid = "search.search_booking_submit",
            )
        }
    }
}

@Composable
private fun InputHint(state: BookingUiState) {
    val hint =
        when {
            state.shots.isNotEmpty() -> pluralStringResource(R.plurals.search_import_hint_shots, state.shots.size, state.shots.size)
            state.input is ImportInput.Url -> stringResource(R.string.search_import_hint_link)
            else -> ""
        }
    Text(hint)
}

/** One live-announced line, the elapsed time, Cancel and a skeleton (no staged story: there is no map step). */
@Composable
private fun BookingProgress(elapsedSeconds: Int, onCancel: () -> Unit) {
    TpCard(modifier = Modifier.fillMaxWidth().testTag("booking_progress"), size = TpCardSize.Large) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
            Text(
                stringResource(R.string.search_booking_reading),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = TravelTheme.typography.titleMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                val typical = stringResource(R.string.search_import_typical_long)
                Text(
                    if (elapsedSeconds > 0) stringResource(R.string.search_import_elapsed, typical, elapsedSeconds) else typical,
                    style = TravelTheme.typography.bodySmall,
                    color = TravelTheme.colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TpButton(
                    stringResource(R.string.search_import_cancel),
                    onCancel,
                    variant = TpButtonVariant.Text,
                    modifier = Modifier.testTag("booking_cancel"),
                    tid = "search.search_booking_cancel",
                )
            }
            SkeletonList(lines = 3)
        }
    }
}

/** Web `BookingReview`: read-only reservations as parsed, then "Start over" and "Plan a trip around this". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BookingReview(preview: BookingPreview, state: BookingUiState, onEvent: (BookingEvent) -> Unit, modifier: Modifier = Modifier) {
    val canPlan = state.trip?.canPlan == true
    Column(modifier.testTag("booking_review"), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.lg)) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
            Text(
                stringResource(R.string.search_booking_review_heading),
                style = TravelTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.search_booking_review_sub), style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.onSurfaceVariant)
        }
        if (preview.flights.isNotEmpty()) {
            ReviewSection(R.string.search_booking_flights) { preview.flights.forEach { FlightCard(it) } }
        }
        if (preview.stays.isNotEmpty()) {
            ReviewSection(R.string.search_booking_stays) { preview.stays.forEach { StayCard(it) } }
        }
        if (preview.ground.isNotEmpty()) {
            ReviewSection(R.string.search_booking_ground) { preview.ground.forEach { GroundCard(it) } }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            TpButton(
                stringResource(R.string.search_booking_start_over),
                { onEvent(BookingEvent.StartOver) },
                variant = TpButtonVariant.Secondary,
                leadingIcon = Icons.Filled.Refresh,
                modifier = Modifier.testTag("booking_start_over"),
                tid = "search.search_booking_start_over",
            )
            TpButton(
                stringResource(R.string.search_booking_plan_trip),
                { onEvent(BookingEvent.PlanTrip) },
                enabled = canPlan,
                modifier = Modifier.testTag("booking_plan_trip"),
                tid = "search.search_booking_plan_trip",
            )
        }
        if (!canPlan) {
            Text(
                stringResource(R.string.search_booking_no_destination),
                style = TravelTheme.typography.bodySmall,
                color = TravelTheme.colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReviewSection(titleRes: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        Text(
            stringResource(titleRes),
            style = TravelTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

@Composable
private fun ReservationCard(title: String, price: String?, details: List<String>, confirmation: String?, titleDescription: String? = null) {
    TpCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
            Row(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = TravelTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f).semantics { titleDescription?.let { contentDescription = it } },
                )
                price?.let { Text(it, style = TravelTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
            }
            details.filter { it.isNotBlank() }.forEach {
                Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
            }
            confirmation?.takeIf { it.isNotBlank() }?.let {
                Text(
                    stringResource(R.string.search_booking_conf) + ": " + it,
                    style = TravelTheme.typography.bodySmall,
                    color = TravelTheme.colors.onSurfaceVariant,
                )
            }
        }
    }
}

private const val MISSING = "—"
private const val SEPARATOR = " · "
private const val ARROW = " → "

@Composable
private fun FlightCard(f: BookingFlight) {
    val locale = currentLocale()
    val from = f.origin ?: MISSING
    val to = f.destination ?: MISSING
    ReservationCard(
        title = "$from → $to",
        titleDescription = stringResource(R.string.search_booking_route, from, to),
        price = formatBookingPrice(f.priceAmount, f.priceCurrency, locale),
        details =
            listOf(
                listOfNotNull(f.airline, f.flightNumber).joinToString(SEPARATOR),
                listOfNotNull(f.departAt, f.arriveAt).joinToString(ARROW),
                f.cabin.orEmpty(),
            ),
        confirmation = f.confirmation,
    )
}

@Composable
private fun StayCard(s: BookingStay) {
    ReservationCard(
        title = s.name ?: s.city ?: MISSING,
        price = formatBookingPrice(s.priceAmount, s.priceCurrency, currentLocale()),
        details =
            listOf(
                if (s.name != null) s.city.orEmpty() else "",
                listOfNotNull(s.checkIn, s.checkOut).joinToString(ARROW),
                s.room.orEmpty(),
            ),
        confirmation = s.confirmation,
    )
}

@Composable
private fun GroundCard(g: BookingGround) {
    ReservationCard(
        title = g.provider ?: stringResource(groundKindRes(g.kind)),
        price = formatBookingPrice(g.priceAmount, g.priceCurrency, currentLocale()),
        details = listOf(g.detail.orEmpty(), listOfNotNull(g.startAt, g.endAt).joinToString(ARROW)),
        confirmation = g.confirmation,
    )
}

private fun groundKindRes(kind: String): Int =
    when (kind) {
        "car" -> R.string.search_booking_kind_car
        "rail" -> R.string.search_booking_kind_rail
        "bus" -> R.string.search_booking_kind_bus
        "ferry" -> R.string.search_booking_kind_ferry
        "transfer" -> R.string.search_booking_kind_transfer
        else -> R.string.search_booking_kind_other
    }

/** Web `fmtCurrency`: the amount in its own currency; no amount = nothing, unknown currency = the bare number. Never invents a price. */
internal fun formatBookingPrice(amount: Double?, currency: String?, locale: Locale): String? {
    if (amount == null) return null
    val code = currency?.takeIf { it.isNotBlank() }
    val formatted =
        code?.let {
            runCatching {
                NumberFormat.getCurrencyInstance(locale).apply { this.currency = Currency.getInstance(it) }.format(amount)
            }.getOrNull()
        }
    return formatted ?: if (amount % 1.0 == 0.0) amount.toLong().toString() else amount.toString()
}
