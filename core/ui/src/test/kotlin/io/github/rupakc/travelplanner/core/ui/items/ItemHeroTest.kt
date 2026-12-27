package io.github.rupakc.travelplanner.core.ui.items

import android.app.Application
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ColorImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.ItemImage
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** ItemHero (batch-4 #1): a real photo only for a safe http(s) URL, otherwise nothing at all (no placeholder). */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ItemHeroTest {
    @get:Rule val compose = createComposeRule()

    // Coil's AsyncImage can't decode under Robolectric; a preview handler makes it resolve to a
    // flat colour (a success state) so the photo path renders instead of erroring to the fallback.
    private val previewHandler = AsyncImagePreviewHandler { ColorImage(Color.Gray.toArgb()) }

    private fun show(image: ItemImage?, large: Boolean = false, photos: ItemPhotos? = null, onOpenSource: ((String) -> Unit)? = null) {
        compose.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides previewHandler,
                LocalItemPhotos provides photos,
            ) {
                TravelTheme(themeMode = ThemeMode.LIGHT) {
                    ItemHero(
                        image = image,
                        category = ItemHeroCategory.Place,
                        title = "Belém Tower",
                        destination = "Lisbon",
                        modifier = Modifier.width(320.dp),
                        large = large,
                        onOpenSource = onOpenSource,
                    )
                }
            }
        }
    }

    @Test
    fun `no image renders nothing at all`() {
        show(null)
        compose.onNodeWithTag(ItemHeroTags.PHOTO).assertDoesNotExist()
        compose.onNodeWithTag(ItemHeroTags.CREDIT, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `an image without a url renders nothing`() {
        show(ItemImage(alt = "A tower", attribution = "Someone"))
        compose.onNodeWithTag(ItemHeroTags.PHOTO).assertDoesNotExist()
        compose.onNodeWithTag(ItemHeroTags.CREDIT, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `unsafe schemes are rejected and never loaded`() {
        show(ItemImage(url = "javascript:alert(1)", alt = "x"), large = true)
        compose.onNodeWithTag(ItemHeroTags.PHOTO).assertDoesNotExist()
    }

    @Test
    fun `an https image shows the photo with its alt text and credit`() {
        show(
            ItemImage(
                url = "https://upload.wikimedia.org/wikipedia/commons/belem.jpg",
                source = "wikimedia",
                alt = "Belém Tower at sunset",
                attribution = "Jane Doe",
                license = "CC BY-SA 4.0",
                pageUrl = "https://commons.wikimedia.org/wiki/File:belem.jpg",
            ),
        )
        compose.onNodeWithTag(ItemHeroTags.PHOTO).assertExists()
        compose.onNodeWithContentDescription("Belém Tower at sunset").assertExists()
        compose.onNodeWithText("Photo: Jane Doe · CC BY-SA 4.0", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `a card photo without alt text is decorative (the title is not read twice)`() {
        // On a card the title shows right beside the photo, so the photo itself carries no
        // description — otherwise TalkBack would announce the name twice.
        show(ItemImage(url = "https://example.com/tower.jpg"), large = false)
        compose.onNodeWithTag(ItemHeroTags.PHOTO).assertExists()
        compose.onNodeWithContentDescription("Belém Tower").assertDoesNotExist()
        compose.onNodeWithTag(ItemHeroTags.CREDIT, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `a detail photo without alt text is described by the title`() {
        show(ItemImage(url = "https://example.com/tower.jpg"), large = true)
        compose.onNodeWithTag(ItemHeroTags.PHOTO).assertExists()
        compose.onNodeWithContentDescription("Belém Tower").assertExists()
    }

    @Test
    fun `the credit opens the image source page when the host asks for it`() {
        val opened = mutableListOf<String>()
        show(
            ItemImage(
                url = "https://upload.wikimedia.org/a.jpg",
                attribution = "Jane Doe",
                license = "CC BY 4.0",
                pageUrl = "https://commons.wikimedia.org/wiki/File:a.jpg",
            ),
            large = true,
            onOpenSource = { opened += it },
        )
        compose.onNodeWithTag(ItemHeroTags.CREDIT, useUnmergedTree = true).performClick()
        assertEquals(listOf("https://commons.wikimedia.org/wiki/File:a.jpg"), opened)
    }

    @Test
    fun `a card without a photo asks for one and labels a photo of the area`() {
        val asked = mutableListOf<List<Any>>()
        val area = ItemImage(url = "https://x.org/a.jpg", alt = "Lisbon", attribution = "Lisbon · Ana / Wikimedia Commons", depicts = "Lisbon")
        show(
            null,
            photos =
                ItemPhotos(ready = true) { section, destination, subject, failed ->
                    asked += listOf(section, destination, subject.name, failed)
                    area
                },
        )
        compose.waitForIdle()
        compose.onNodeWithText("Illustrative photo: Lisbon · Ana / Wikimedia Commons", useUnmergedTree = true).assertExists()
        assertEquals(listOf(listOf("places_to_see", "Lisbon", "Belém Tower", emptyList<String>())), asked)
    }

    @Test
    fun `it waits while the search runs and gives up when there is none`() {
        val none = ItemPhotos(ready = true) { _, _, _, _ -> null }
        val waiting = ItemPhotos(ready = false) { _, _, _, _ -> error("too early") }
        val photos = mutableStateOf(waiting)
        compose.setContent {
            CompositionLocalProvider(LocalItemPhotos provides photos.value) {
                TravelTheme(themeMode = ThemeMode.LIGHT) { ItemHero(null, ItemHeroCategory.Hotel, "Unknown Inn", "Lisbon") }
            }
        }
        compose.onNodeWithTag(ItemHeroTags.LOADING).assertExists()
        photos.value = none
        compose.waitForIdle()
        compose.onNodeWithTag(ItemHeroTags.LOADING).assertDoesNotExist()
        compose.onNodeWithTag(ItemHeroTags.PHOTO).assertDoesNotExist()
    }

    @Test
    fun `with no photo finder a card without a photo stays calm and asks nothing`() {
        // features.item_images off -> LocalItemPhotos is null (the results screen provides no finder). A card
        // with no photo of its own renders nothing at all: no shimmer, and there is nothing to ask.
        show(null) // photos defaults to null
        compose.waitForIdle()
        compose.onNodeWithTag(ItemHeroTags.LOADING).assertDoesNotExist()
        compose.onNodeWithTag(ItemHeroTags.PHOTO).assertDoesNotExist()
    }

    @Test
    fun `with no photo finder a card still shows its own photo`() {
        show(ItemImage(url = "https://x.org/a.jpg")) // photos null, but the item carries its own photo
        compose.waitForIdle()
        compose.onNodeWithTag(ItemHeroTags.PHOTO).assertExists()
    }

    @Test
    fun `a stock library's watermarked picture is never shown`() {
        listOf("https://c8.alamy.com/a.jpg", "https://media.gettyimages.co.uk/a.jpg", "https://t3.ftcdn.net/a.jpg").forEach {
            assertNull(heroPhotoUrl(ItemImage(url = it)))
        }
        assertNull(heroPhotoUrl(ItemImage(url = "https://x.org/a.jpg", pageUrl = "https://www.alamy.com/a.html")))
        assertEquals("https://www.stockholm.se/a.jpg", heroPhotoUrl(ItemImage(url = "https://www.stockholm.se/a.jpg")))
    }

    @Test
    fun `an address that fails gives way to the spare one, then to the answer`() {
        val own = ItemImage(url = "https://x.org/a.jpg", fallbackUrl = "https://y.org/a.jpg")
        val answer = ItemImage(url = "https://z.org/b.jpg")
        assertEquals("https://x.org/a.jpg", heroChoice(listOf(own, answer), emptyList())?.second)
        assertEquals("https://y.org/a.jpg", heroChoice(listOf(own, answer), listOf("https://x.org/a.jpg"))?.second)
        assertEquals(answer to "https://z.org/b.jpg", heroChoice(listOf(own, answer), listOf("https://x.org/a.jpg", "https://y.org/a.jpg")))
        assertNull(heroChoice(listOf(own, null), listOf("https://x.org/a.jpg", "https://y.org/a.jpg")))
    }
}
