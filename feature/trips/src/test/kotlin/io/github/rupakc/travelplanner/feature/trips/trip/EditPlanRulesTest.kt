package io.github.rupakc.travelplanner.feature.trips.trip

import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.section.Activity
import io.github.rupakc.travelplanner.core.model.section.Flight
import io.github.rupakc.travelplanner.core.model.section.Hotel
import io.github.rupakc.travelplanner.core.model.section.ItinerarySlot
import io.github.rupakc.travelplanner.core.model.section.Tip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditPlanRulesTest {
    private val selections =
        PlanSelections(
            flight = Flight(),
            hotel = Hotel(name = "Grand"),
            activities = listOf(Activity(name = "Food tour"), Activity(name = "Museum")),
            tips = listOf(Tip(title = "Carry cash")),
            itinerarySlots = listOf(ItinerarySlot(key = "1-morning", dayNumber = 1, timeOfDay = "morning", activity = "Walk")),
        )

    @Test
    fun `groups lists only non-empty categories in the web order`() {
        val groups = EditPlanRules.groups(selections)
        assertEquals(
            listOf(
                EditCategory.FLIGHTS,
                EditCategory.HOTEL,
                EditCategory.ACTIVITIES,
                EditCategory.TIPS,
            ),
            groups.map { it.category },
        )
        assertEquals(2, groups.first { it.category == EditCategory.ACTIVITIES }.entries.size)
        assertEquals("Grand", groups.first { it.category == EditCategory.HOTEL }.entries.single().title)
    }

    @Test
    fun `an empty plan has no groups`() {
        assertTrue(EditPlanRules.groups(PlanSelections()).isEmpty())
    }

    @Test
    fun `remove drops a selected item and is a no-op when it is already gone`() {
        val without = EditPlanRules.remove(selections, PlanItem.HotelItem(Hotel(name = "Grand")))
        assertNull(without.hotel)
        // Removing again changes nothing.
        assertEquals(without, EditPlanRules.remove(without, PlanItem.HotelItem(Hotel(name = "Grand"))))
        // One activity out, the other stays.
        val oneLeft = EditPlanRules.remove(selections, PlanItem.ActivityItem(Activity(name = "Food tour")))
        assertEquals(listOf("Museum"), oneLeft.activities.map { it.name })
    }

    @Test
    fun `setNote sets then clears an itinerary note`() {
        val withNote = EditPlanRules.setNote(selections, "1-morning", "  Book ahead  ")
        assertEquals("Book ahead", withNote.itineraryNotes["1-morning"])
        assertEquals("Book ahead", EditPlanRules.noteFor(withNote, "1-morning"))
        val cleared = EditPlanRules.setNote(withNote, "1-morning", "   ")
        assertFalse(cleared.itineraryNotes.containsKey("1-morning"))
        assertEquals("", EditPlanRules.noteFor(cleared, "1-morning"))
    }

    @Test
    fun `pickedSlotItem finds a picked slot and ignores snapshot or unknown keys`() {
        val item = EditPlanRules.pickedSlotItem(selections, "1-morning")
        assertTrue(item is PlanItem.SlotItem)
        assertNull(EditPlanRules.pickedSlotItem(selections, "9-evening"))
        assertNull(EditPlanRules.pickedSlotItem(selections, null))
    }
}
