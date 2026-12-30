package io.github.rupakc.travelplanner.feature.trips.trip

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.component.TpIconButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpOutlinedTextField
import io.github.rupakc.travelplanner.core.designsystem.component.TpTopBar
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.itinerary.PlanItinerary
import io.github.rupakc.travelplanner.core.domain.itinerary.ScheduledDay
import io.github.rupakc.travelplanner.core.domain.itinerary.ScheduledSlot
import io.github.rupakc.travelplanner.feature.trips.R

/**
 * The plan editor (item 8): rename, remove any selected item and edit itinerary notes, then Save. A full-screen surface
 * laid over the trip screen; [onEvent] carries every change to [TripViewModel], which owns persistence. Stateless.
 */
@Composable
internal fun EditPlanScreen(edit: TripEdit, onEvent: (TripEvent) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxSize(), color = TravelTheme.colors.background) {
        Column(Modifier.fillMaxSize()) {
            TpTopBar(
                title = stringResource(R.string.trip_edit_plan_title),
                onBack = { onEvent(TripEvent.CancelEditPlan) },
                actions = {
                    TpButton(
                        stringResource(R.string.trip_edit_save),
                        { onEvent(TripEvent.SaveEditPlan) },
                        variant = TpButtonVariant.Text,
                        loading = edit.saving,
                        enabled = !edit.nameInvalid,
                        tid = "trip.edit.save",
                    )
                },
            )
            EditBody(edit, onEvent)
        }
    }
    edit.note?.let { NoteDialog(it, onEvent) }
}

@Composable
private fun EditBody(edit: TripEdit, onEvent: (TripEvent) -> Unit) {
    val groups = EditPlanRules.groups(edit.selections)
    val days = PlanItinerary.days(edit.selections)
    val empty = groups.isEmpty() && days.isEmpty()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(TravelTheme.spacing.gutter),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md),
    ) {
        item(key = "name", contentType = "name") {
            TpOutlinedTextField(
                value = edit.name,
                onValueChange = { onEvent(TripEvent.EditPlanName(it)) },
                label = { Text(stringResource(R.string.trip_edit_name_label)) },
                isError = edit.nameInvalid,
                supportingText = if (edit.nameInvalid) ({ Text(stringResource(R.string.trip_edit_name_invalid)) }) else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                tid = "trip.edit.name",
            )
        }
        edit.failure?.let { failure ->
            item(key = "error", contentType = "error") {
                SaveError(failure.message ?: stringResource(R.string.trip_edit_save_failed), onEvent)
            }
        }
        if (empty) {
            item(key = "empty", contentType = "empty") {
                Text(stringResource(R.string.trip_edit_empty), style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.onSurfaceVariant)
            }
        }
        groups.forEach { group ->
            item(key = "h-${group.category}", contentType = "header") {
                GroupHeader(group.category.label(), group.entries.size)
            }
            items(group.entries, key = { "e-${group.category}-${it.key}" }, contentType = { "entry" }) { entry ->
                RemovableRow(
                    title = entry.title ?: stringResource(R.string.trip_edit_item_unnamed),
                    subtitle = entry.subtitle,
                    onRemove = { onEvent(TripEvent.RemoveSelection(entry.item)) },
                )
            }
        }
        if (days.isNotEmpty()) {
            item(key = "h-itinerary", contentType = "header") {
                GroupHeader(stringResource(R.string.trip_edit_cat_itinerary), days.sumOf { it.slots.size })
            }
            days.forEach { day ->
                items(day.slots, key = { "slot-${day.day.dayNumber}-${it.key ?: it.hashCode()}" }, contentType = { "slot" }) { slot ->
                    SlotRow(edit, day, slot, onEvent)
                }
            }
        }
    }
}

@Composable
private fun SaveError(message: String, onEvent: (TripEvent) -> Unit) {
    Surface(color = TravelTheme.colors.errorContainer, modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(Modifier.padding(TravelTheme.spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Text(message, color = TravelTheme.colors.onErrorContainer, modifier = Modifier.weight(1f))
            TpButton(stringResource(R.string.trip_edit_retry), { onEvent(TripEvent.SaveEditPlan) }, variant = TpButtonVariant.Text, tid = "trip.edit.retry")
        }
    }
}

@Composable
private fun GroupHeader(label: String, count: Int) {
    Text(
        stringResource(R.string.trip_edit_group_heading, label, count),
        style = TravelTheme.typography.titleSmall,
        color = TravelTheme.colors.primary,
        modifier = Modifier.fillMaxWidth().padding(top = TravelTheme.spacing.sm).semantics { heading() },
    )
}

@Composable
private fun RemovableRow(title: String, subtitle: String?, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = TravelTheme.spacing.xs)) {
            Text(title, style = TravelTheme.typography.bodyLarge)
            subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
            }
        }
        TpIconButton(onClick = onRemove, tid = "trip.edit.remove") {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.trip_edit_remove_a11y, title))
        }
    }
}

@Composable
private fun SlotRow(edit: TripEdit, day: ScheduledDay, slot: ScheduledSlot, onEvent: (TripEvent) -> Unit) {
    val activity = slot.slot.activity?.takeIf { it.isNotBlank() } ?: stringResource(R.string.trip_edit_item_unnamed)
    val label = slotLabel(day.day.dayNumber, slot.slot.timeOfDay)
    val note = slot.key?.let { EditPlanRules.noteFor(edit.selections, it) }.orEmpty()
    val removeItem = EditPlanRules.pickedSlotItem(edit.selections, slot.key)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = TravelTheme.spacing.xs)) {
            Text(label, style = TravelTheme.typography.labelMedium, color = TravelTheme.colors.primary)
            Text(activity, style = TravelTheme.typography.bodyLarge)
            note.takeIf { it.isNotBlank() }?.let {
                Text(stringResource(R.string.trip_edit_note_prefix, it), style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
            }
        }
        slot.key?.let { key ->
            TpIconButton(onClick = { onEvent(TripEvent.OpenNote(key, "$label · $activity")) }, tid = "trip.edit.note") {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.trip_edit_note_a11y, activity))
            }
        }
        if (removeItem != null) {
            TpIconButton(onClick = { onEvent(TripEvent.RemoveSelection(removeItem)) }, tid = "trip.edit.remove_slot") {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.trip_edit_remove_a11y, activity))
            }
        }
    }
}

/** "Day 2 · Afternoon" (or just "Day 2" / the time); other time values as stored. */
@Composable
private fun slotLabel(dayNumber: Int?, timeOfDay: String?): String {
    val day = dayNumber?.let { stringResource(R.string.trip_edit_day, it) }
    val tod =
        when (timeOfDay) {
            "morning" -> stringResource(R.string.trip_edit_time_morning)
            "afternoon" -> stringResource(R.string.trip_edit_time_afternoon)
            "evening" -> stringResource(R.string.trip_edit_time_evening)
            null, "" -> null
            else -> timeOfDay.replaceFirstChar { it.uppercase() }
        }
    return listOfNotNull(day, tod).joinToString(" · ").ifEmpty { stringResource(R.string.trip_edit_item_unnamed) }
}

@Composable
private fun NoteDialog(note: NoteEdit, onEvent: (TripEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(TripEvent.DismissNote) },
        title = { Text(stringResource(R.string.trip_edit_note_title)) },
        text = {
            Box {
                TpOutlinedTextField(
                    value = note.text,
                    onValueChange = { onEvent(TripEvent.EditNoteText(it)) },
                    label = { Text(note.slotLabel) },
                    modifier = Modifier.fillMaxWidth(),
                    tid = "trip.edit.note_text",
                )
            }
        },
        confirmButton = { TpButton(stringResource(R.string.trip_edit_save), { onEvent(TripEvent.SaveNote) }, tid = "trip.edit.note_save") },
        dismissButton = {
            TpButton(stringResource(R.string.trip_cancel), { onEvent(TripEvent.DismissNote) }, variant = TpButtonVariant.Text, tid = "trip.edit.note_cancel")
        },
    )
}

@Composable
private fun EditCategory.label(): String =
    stringResource(
        when (this) {
            EditCategory.FLIGHTS -> R.string.trip_edit_cat_flights
            EditCategory.TRANSPORT -> R.string.trip_edit_cat_transport
            EditCategory.HOTEL -> R.string.trip_edit_cat_hotel
            EditCategory.ACTIVITIES -> R.string.trip_edit_cat_activities
            EditCategory.PLACES -> R.string.trip_edit_cat_places
            EditCategory.WALKING_TOURS -> R.string.trip_edit_cat_walking_tours
            EditCategory.SIM -> R.string.trip_edit_cat_sim
            EditCategory.GETTING_AROUND -> R.string.trip_edit_cat_getting_around
            EditCategory.TIPS -> R.string.trip_edit_cat_tips
            EditCategory.PLACE_FACTS -> R.string.trip_edit_cat_place_facts
            EditCategory.EVENTS -> R.string.trip_edit_cat_events
        },
    )
