package io.github.rupakc.travelplanner.core.ui.items

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import io.github.rupakc.travelplanner.core.model.section.ItemImage
import io.github.rupakc.travelplanner.core.model.section.ItemPhotoSubject

/**
 * Where [ItemHero] gets a photo for a card that has none, or whose photo doesn't load. [ready]: the search has
 * finished, so no photo is still on its way. [find] gets the section, the destination, the item and the addresses
 * that failed here.
 */
@Immutable
class ItemPhotos(
    val ready: Boolean,
    val find: suspend (section: String, destination: String, subject: ItemPhotoSubject, failedUrls: List<String>) -> ItemImage?,
)

/** Null outside the results screen: then only the item's own photo is shown. */
val LocalItemPhotos = compositionLocalOf<ItemPhotos?> { null }
