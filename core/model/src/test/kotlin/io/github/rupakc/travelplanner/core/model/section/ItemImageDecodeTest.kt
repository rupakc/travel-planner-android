package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.json.toJson
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** C5: the optional `image` on hotels, activities, places and events decodes, tolerates junk and round-trips. */
class ItemImageDecodeTest {
    private val wikimedia =
        """{"url":"https://upload.wikimedia.org/a.jpg","source":"wikimedia","alt":"Belém Tower",
           "attribution":"Jane Doe","license":"CC BY-SA 4.0","page_url":"https://commons.wikimedia.org/wiki/File:a.jpg"}"""

    @Test
    fun `image decodes on all four item kinds`() {
        val hotel = TravelJson.decodeFromString(HotelsData.serializer(), """{"results":[{"name":"H","image":$wikimedia}]}""").results.single()
        val activity = TravelJson.decodeFromString(ActivitiesData.serializer(), """{"results":[{"name":"A","image":$wikimedia}]}""").results.single()
        val place = TravelJson.decodeFromString(PlacesData.serializer(), """{"results":[{"name":"P","image":$wikimedia}]}""").results.single()
        val event = TravelJson.decodeFromString(EventsData.serializer(), """{"results":[{"name":"E","image":$wikimedia}]}""").results.single()
        val expected =
            ItemImage(
                url = "https://upload.wikimedia.org/a.jpg",
                source = "wikimedia",
                alt = "Belém Tower",
                attribution = "Jane Doe",
                license = "CC BY-SA 4.0",
                pageUrl = "https://commons.wikimedia.org/wiki/File:a.jpg",
            )
        listOf(hotel.image, activity.image, place.image, event.image).forEach { assertEquals(expected, it) }
    }

    @Test
    fun `absent, null or malformed image is null and never drops the item`() {
        val data =
            TravelJson.decodeFromString(
                HotelsData.serializer(),
                """{"results":[{"name":"none"},{"name":"null","image":null},{"name":"string","image":"https://x.org/a.jpg"},
                   {"name":"array","image":[1,2]},{"name":"partial","image":{"url":"https://x.org/b.jpg","extra":true}}]}""",
            )
        assertEquals(listOf("none", "null", "string", "array", "partial"), data.results.map { it.name })
        data.results.take(4).forEach { assertNull(it.name, it.image) }
        assertEquals(ItemImage(url = "https://x.org/b.jpg"), data.results.last().image)
    }

    @Test
    fun `items keep their original image json for plans`() {
        val hotel = TravelJson.decodeFromString(HotelsData.serializer(), """{"results":[{"name":"H","image":$wikimedia}]}""").results.single()
        val json = hotel.toJson(Hotel.serializer())
        assertEquals("wikimedia", json["image"]!!.jsonObject["source"].toString().trim('"'))
        // A typed item built in the app (no raw) encodes the image with snake_case keys.
        val built = Hotel(name = "B", image = ItemImage(url = "https://x.org/c.jpg", pageUrl = "https://x.org/c"))
        val encoded = TravelJson.encodeToJsonElement(Hotel.serializer(), built).jsonObject
        assertEquals("\"https://x.org/c\"", encoded["image"]!!.jsonObject["page_url"].toString())
    }

    @Test
    fun `the spare address and what an illustrative photo shows are read, and answers may be null`() {
        val answer =
            TravelJson.decodeFromString(
                ItemPhotosResponse.serializer(),
                """{"images":[null,{"url":"https://x.org/a.jpg","fallback_url":"https://y.org/a.jpg","depicts":"Alfama, Lisbon"}]}""",
            )
        assertNull(answer.images.first())
        assertEquals("https://y.org/a.jpg", answer.images.last()?.fallbackUrl)
        assertEquals("Alfama, Lisbon", answer.images.last()?.depicts)
    }
}
