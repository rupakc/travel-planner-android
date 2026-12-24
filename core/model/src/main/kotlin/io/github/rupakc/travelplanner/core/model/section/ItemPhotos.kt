package io.github.rupakc.travelplanner.core.model.section

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What names an item when the app asks for a photo of it (`POST /api/item-images`); no link is ever sent. */
@Serializable
data class ItemPhotoSubject(
    val name: String,
    val city: String? = null,
    val location: String? = null,
    val neighborhood: String? = null,
    val neighbourhood: String? = null,
    val venue: String? = null,
    val category: String? = null,
)

/** `POST /api/item-images` body: at most 24 items; [failedUrls] are addresses that didn't load here and are never answered again. */
@Serializable
data class ItemPhotosRequest(
    val section: String,
    val destination: String,
    val items: List<ItemPhotoSubject>,
    @SerialName("failed_urls") val failedUrls: List<String> = emptyList(),
)

/** One [ItemImage] or null per asked item, in order. */
@Serializable
data class ItemPhotosResponse(val images: List<ItemImage?> = emptyList())
