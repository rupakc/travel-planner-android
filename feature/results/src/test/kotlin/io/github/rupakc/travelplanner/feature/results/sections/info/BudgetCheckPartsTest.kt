package io.github.rupakc.travelplanner.feature.results.sections.info

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.section.BudgetCheck
import io.github.rupakc.travelplanner.core.model.section.BudgetPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which parts of the trip the budget check names when it cannot tell (web `unknownPartNames`). */
class BudgetCheckPartsTest {
    @Test
    fun `each part without a price is named once, a city's stay by its city`() {
        val parts =
            listOf(
                BudgetPart(kind = "flight", reason = "no_results"),
                BudgetPart(kind = "hotel", reason = "no_price"),
                BudgetPart(kind = "hotel", reason = "no_hotel", city = "Rome, Italy"),
                BudgetPart(kind = "itinerary", reason = "no_price"),
                BudgetPart(kind = "flight", reason = "unpriced_option"),
            )
        assertEquals(
            listOf(BudgetPartName.Flights, BudgetPartName.Hotel, BudgetPartName.StayIn("Rome"), BudgetPartName.Activities),
            budgetPartNames(parts),
        )
    }

    @Test
    fun `two stays in one city are told apart by their stop`() {
        val parts =
            listOf(
                BudgetPart(kind = "hotel", reason = "no_hotel", city = "Rome, Italy", stop = 0, visit = 1),
                BudgetPart(kind = "hotel", reason = "no_hotel", city = "Rome, Italy", stop = 2, visit = 2),
                // a city visited once carries a stop too, and is named plainly
                BudgetPart(kind = "hotel", reason = "no_hotel", city = "Kyoto", stop = 1),
            )
        assertEquals(
            listOf(BudgetPartName.StayIn("Rome", 1), BudgetPartName.StayIn("Rome", 3), BudgetPartName.StayIn("Kyoto")),
            budgetPartNames(parts),
        )
    }

    @Test
    fun `an older server or a part we cannot name gives no names, so the general sentence is used`() {
        assertTrue(budgetPartNames(emptyList()).isEmpty())
        assertTrue(budgetPartNames(listOf(BudgetPart(kind = "spaceship"), BudgetPart(kind = "hotel"))).isEmpty())
        assertTrue(budgetPartNames(listOf(BudgetPart())).isEmpty())
    }

    @Test
    fun `the parts are read from the server's budget check, and their absence is no error`() {
        val check =
            TravelJson.decodeFromString(
                BudgetCheck.serializer(),
                """{"verdict":"cannot_tell","limit":3000,"lo":900,"hi":1200,"unknown":1,
                "unknown_parts":[{"kind":"hotel","reason":"no_hotel","city":"Rome, Italy"}]}""",
            )
        assertEquals(listOf(BudgetPart(kind = "hotel", reason = "no_hotel", city = "Rome, Italy")), check.unknownParts)
        assertEquals(listOf(BudgetPartName.StayIn("Rome")), budgetPartNames(check.unknownParts))
        val older = TravelJson.decodeFromString(BudgetCheck.serializer(), """{"verdict":"cannot_tell","limit":3000,"unknown":1}""")
        assertTrue(older.unknownParts.isEmpty())
    }
}
