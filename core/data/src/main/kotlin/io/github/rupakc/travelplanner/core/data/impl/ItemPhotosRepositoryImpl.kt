package io.github.rupakc.travelplanner.core.data.impl

import io.github.rupakc.travelplanner.core.common.AppClock
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.data.di.ApplicationScope
import io.github.rupakc.travelplanner.core.data.repository.ItemPhotosRepository
import io.github.rupakc.travelplanner.core.model.section.ItemImage
import io.github.rupakc.travelplanner.core.model.section.ItemPhotoSubject
import io.github.rupakc.travelplanner.core.model.section.ItemPhotosRequest
import io.github.rupakc.travelplanner.core.network.api.ItemPhotosApi
import io.github.rupakc.travelplanner.core.network.apiCall
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Groups the cards that ask at the same moment into one request per section and destination, and keeps the answers
 * for the life of the process. After a failure (offline, an older backend's 404, a rate limit) it rests for
 * [REST_SECONDS] instead of asking again for every card.
 */
@Singleton
class ItemPhotosRepositoryImpl
    @Inject
    constructor(
        private val api: ItemPhotosApi,
        private val clock: AppClock,
        @param:ApplicationScope private val scope: CoroutineScope,
    ) : ItemPhotosRepository {
        private data class Ask(val section: String, val destination: String, val subject: ItemPhotoSubject, val failedUrls: List<String>)

        private class Waiting(val ask: Ask, val answer: CompletableDeferred<ItemImage?>)

        private val lock = Any()
        private val answers =
            object : LinkedHashMap<Ask, CompletableDeferred<ItemImage?>>() {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Ask, CompletableDeferred<ItemImage?>>): Boolean = size > MAX_ANSWERS
            }
        private var queue = listOf<Waiting>()
        private var restUntil: Instant = Instant.MIN
        private val parallel = Semaphore(PARALLEL)

        override suspend fun find(section: String, destination: String, subject: ItemPhotoSubject, failedUrls: List<String>): ItemImage? {
            if (subject.name.isBlank()) return null
            val ask = Ask(section, destination.trim().take(MAX_PLACE), subject.trimmed(), failedUrls)
            val answer =
                synchronized(lock) {
                    answers[ask] ?: run {
                        if (clock.now() < restUntil) return null
                        CompletableDeferred<ItemImage?>().also {
                            answers[ask] = it
                            if (queue.isEmpty()) scope.launch { sendSoon() }
                            queue = queue + Waiting(ask, it)
                        }
                    }
                }
            return answer.await()
        }

        private suspend fun sendSoon() {
            delay(COLLECT_MILLIS)
            val waiting =
                synchronized(lock) {
                    queue.also { queue = emptyList() }
                }
            waiting.groupBy { it.ask.section to it.ask.destination }.values.flatMap { it.chunked(BATCH) }.forEach { batch ->
                scope.launch { parallel.withPermit { send(batch) } }
            }
        }

        private suspend fun send(batch: List<Waiting>) {
            var images = emptyList<ItemImage?>()
            try {
                if (clock.now() < synchronized(lock) { restUntil }) return forget(batch)
                val first = batch.first().ask
                val failed = batch.flatMap { it.ask.failedUrls }.distinct().take(MAX_FAILED)
                when (val result = apiCall { api.find(ItemPhotosRequest(first.section, first.destination, batch.map { it.ask.subject }, failed)) }) {
                    is AppResult.Success -> {
                        images = result.value.images
                    }

                    is AppResult.Failure -> {
                        synchronized(lock) { restUntil = clock.now().plusSeconds(REST_SECONDS) }
                        forget(batch)
                    }
                }
            } finally {
                batch.forEachIndexed { i, waiting -> waiting.answer.complete(images.getOrNull(i)) }
            }
        }

        /** Not an answer: a later card may ask again. */
        private fun forget(batch: List<Waiting>) = synchronized(lock) { batch.forEach { answers.remove(it.ask) } }

        private fun ItemPhotoSubject.trimmed(): ItemPhotoSubject {
            fun String?.short(max: Int = MAX_TEXT) = this?.trim()?.take(max)?.ifEmpty { null }
            return ItemPhotoSubject(
                name = name.trim().take(MAX_TEXT),
                city = city.short(MAX_PLACE),
                location = location.short(),
                neighborhood = neighborhood.short(),
                neighbourhood = neighbourhood.short(),
                venue = venue.short(),
                category = category.short(),
            )
        }

        private companion object {
            const val COLLECT_MILLIS = 60L
            const val BATCH = 12
            const val PARALLEL = 2
            const val REST_SECONDS = 60L
            const val MAX_ANSWERS = 500
            const val MAX_FAILED = 48
            const val MAX_TEXT = 300
            const val MAX_PLACE = 100
        }
    }
