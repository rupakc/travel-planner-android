package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gastronomy wire contract: @SerialName mappings, lenient fields, null defaults and the four sub-lists. */
class GastronomyDecodeTest {
    private val sample =
        """
        {
          "results": [
            {
              "name": "Sukiyabashi Jiro", "cuisine": "Sushi", "kind": "fine_dining",
              "dietary": ["Pescatarian"], "calorie_level": "low", "price_tier": "$$$$",
              "price_note": "~$300 pp (estimate)", "rating": "4.9", "review_count": "1200",
              "must_try": ["Omakase"], "michelin_stars": 3, "world_renowned": true,
              "hidden_gem": false, "exotic": false, "carbon_level": "high",
              "highlights": ["Counter seating"], "why_eat": "A legendary sushi counter.",
              "about": "The three-star counter made famous worldwide.", "opening_hours": "11:30–14:00",
              "best_time": "Lunch", "neighbourhood": "Ginza", "address": "4-chome", "city": "Tokyo",
              "info_url": "https://example.org/jiro", "maps_url": "https://maps.google.com/?q=jiro",
              "reservation_url": "https://example.org/reserve"
            },
            { "name": "Ichiran", "kind": "restaurant" }
          ],
          "street_food_markets": [
            { "name": "Ameyoko", "location": "Ueno", "hours": "10:00–20:00", "specialties": ["Takoyaki"] }
          ],
          "must_try_dishes": [
            { "name": "Takoyaki", "where_to_try": "Ameyoko", "dietary": ["Pescatarian"], "calorie_level": "medium", "exotic": true }
          ],
          "delivery_apps": [
            { "name": "Uber Eats", "coverage_note": "Central Tokyo", "website_url": "https://ubereats.com",
              "android_url": "https://play.google.com/x", "ios_url": "https://apps.apple.com/x" }
          ]
        }
        """.trimIndent()

    @Test
    fun `eatery fields decode with their SerialNames`() {
        val data = TravelJson.decodeFromString(GastronomyData.serializer(), sample)
        val jiro = data.results.first()
        assertEquals("Sukiyabashi Jiro", jiro.name)
        assertEquals("fine_dining", jiro.kind)
        assertEquals(listOf("Pescatarian"), jiro.dietary)
        assertEquals("low", jiro.calorieLevel)
        assertEquals("high", jiro.carbonLevel)
        assertEquals(4.9, jiro.rating!!, 0.0)
        assertEquals(1200, jiro.reviewCount)
        assertEquals(listOf("Omakase"), jiro.mustTry)
        assertEquals(3, jiro.michelinStars)
        assertEquals(true, jiro.worldRenowned)
        assertTrue(jiro.isCelebrated)
        assertEquals("A legendary sushi counter.", jiro.whyEat)
        assertEquals("https://example.org/reserve", jiro.reservationUrl)
        assertEquals("https://maps.google.com/?q=jiro", jiro.mapsUrl)
        assertEquals("Tokyo", jiro.city)
    }

    @Test
    fun `absent eatery fields default to null or empty and are not celebrated`() {
        val data = TravelJson.decodeFromString(GastronomyData.serializer(), sample)
        val ichiran = data.results[1]
        assertNull(ichiran.rating)
        assertNull(ichiran.michelinStars)
        assertNull(ichiran.calorieLevel)
        assertTrue(ichiran.dietary.isEmpty())
        assertTrue(ichiran.mustTry.isEmpty())
        assertFalse(ichiran.isCelebrated)
    }

    @Test
    fun `markets, dishes and delivery apps decode from their snake_case keys`() {
        val data = TravelJson.decodeFromString(GastronomyData.serializer(), sample)
        assertEquals("Ameyoko", data.streetFoodMarkets.single().name)
        assertEquals(listOf("Takoyaki"), data.streetFoodMarkets.single().specialties)
        val dish = data.mustTryDishes.single()
        assertEquals("Ameyoko", dish.whereToTry)
        assertEquals(true, dish.exotic)
        val app = data.deliveryApps.single()
        assertEquals("Central Tokyo", app.coverageNote)
        assertEquals("https://ubereats.com", app.websiteUrl)
        assertEquals("https://play.google.com/x", app.androidUrl)
        assertEquals("https://apps.apple.com/x", app.iosUrl)
    }

    @Test
    fun `an empty payload decodes to empty lists and no error`() {
        val data = TravelJson.decodeFromString(GastronomyData.serializer(), "{}")
        assertTrue(data.results.isEmpty())
        assertTrue(data.streetFoodMarkets.isEmpty())
        assertTrue(data.mustTryDishes.isEmpty())
        assertTrue(data.deliveryApps.isEmpty())
        assertNull(data.error)
    }

    // Regression: the model can emit a list-typed field (dietary, must_try,
    // specialties) as a bare string instead of an array. LenientStringList
    // must coerce it to a single-element list so no screen crashes (web's
    // "dietary.join is not a function" crash had no Android equivalent only
    // because the decoder is lenient — this pins that guarantee).
    @Test
    fun `bare-string list fields decode to single-element lists`() {
        val json =
            """
            {
              "results": [
                { "name": "Street Ramen", "kind": "restaurant", "dietary": "Vegan",
                  "must_try": "Shoyu ramen", "highlights": "Open late" }
              ],
              "street_food_markets": [ { "name": "Night Market", "specialties": "Takoyaki" } ],
              "must_try_dishes": [ { "name": "Takoyaki", "dietary": "Pescatarian" } ]
            }
            """.trimIndent()
        val data = TravelJson.decodeFromString(GastronomyData.serializer(), json)
        val eatery = data.results.single()
        assertEquals(listOf("Vegan"), eatery.dietary)
        assertEquals(listOf("Shoyu ramen"), eatery.mustTry)
        assertEquals(listOf("Open late"), eatery.highlights)
        assertEquals(listOf("Takoyaki"), data.streetFoodMarkets.single().specialties)
        assertEquals(listOf("Pescatarian"), data.mustTryDishes.single().dietary)
    }
}
