package io.github.rupakc.travelplanner.core.data

import io.github.rupakc.travelplanner.core.common.AppClock
import io.github.rupakc.travelplanner.core.data.impl.ItemPhotosRepositoryImpl
import io.github.rupakc.travelplanner.core.model.section.ItemImage
import io.github.rupakc.travelplanner.core.model.section.ItemPhotoSubject
import io.github.rupakc.travelplanner.core.model.section.ItemPhotosRequest
import io.github.rupakc.travelplanner.core.model.section.ItemPhotosResponse
import io.github.rupakc.travelplanner.core.network.api.ItemPhotosApi
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ItemPhotosRepositoryImplTest {
    private class Api : ItemPhotosApi {
        val asked = mutableListOf<ItemPhotosRequest>()
        var offline = false

        override suspend fun find(body: ItemPhotosRequest): ItemPhotosResponse {
            asked += body
            if (offline) throw IOException("offline")
            return ItemPhotosResponse(body.items.map { if (it.name == "None") null else ItemImage(url = "https://x.org/${it.name}.jpg") })
        }
    }

    private val api = Api()
    private var now = Instant.parse("2026-12-24T00:00:00Z")
    private val clock =
        object : AppClock {
            override fun now(): Instant = now

            override fun zone(): ZoneId = ZoneOffset.UTC
        }

    private fun TestScope.repository() = ItemPhotosRepositoryImpl(api, clock, backgroundScope)

    @Test
    fun `cards asking together share requests of twelve and get their own answer`() =
        runTest {
            val repo = repository()
            val urls = (1..14).map { n -> async { repo.find("hotels", "Lisbon", ItemPhotoSubject("H$n"))?.url } }.awaitAll()
            assertEquals((1..14).map { "https://x.org/H$it.jpg" }, urls)
            assertEquals(listOf(12, 2), api.asked.map { it.items.size })
            repo.find("hotels", "Lisbon", ItemPhotoSubject("H3"))
            assertEquals("a kept answer is not asked for again", 2, api.asked.size)
        }

    @Test
    fun `sections are asked separately, with the addresses that failed`() =
        runTest {
            val repo = repository()
            listOf(
                async { repo.find("hotels", "Lisbon", ItemPhotoSubject("A"), listOf("https://dead.example/a.jpg")) },
                async { repo.find("events", "Lisbon", ItemPhotoSubject("None", venue = " Altice Arena ")) },
            ).awaitAll().also { assertNull(it[1]) }
            assertEquals(setOf("hotels", "events"), api.asked.map { it.section }.toSet())
            assertEquals(listOf("https://dead.example/a.jpg"), api.asked.single { it.section == "hotels" }.failedUrls)
            assertEquals("Altice Arena", api.asked.single { it.section == "events" }.items.single().venue)
        }

    @Test
    fun `a failure gives no photo, rests a minute and is then asked again`() =
        runTest {
            val repo = repository()
            api.offline = true
            assertNull(repo.find("hotels", "Lisbon", ItemPhotoSubject("A")))
            api.offline = false
            assertNull(repo.find("hotels", "Lisbon", ItemPhotoSubject("A")))
            assertEquals(1, api.asked.size)
            now = now.plusSeconds(61)
            assertEquals("https://x.org/A.jpg", repo.find("hotels", "Lisbon", ItemPhotoSubject("A"))?.url)
        }
}
