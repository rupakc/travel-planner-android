package io.github.rupakc.travelplanner.core.ui.items

import android.app.Application
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.ItemImage
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** ItemHero (C5): a real photo only for a safe http(s) URL, otherwise the labelled illustration. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ItemHeroTest {
    @get:Rule val compose = createComposeRule()

    private fun show(image: ItemImage?, large: Boolean = false, onOpenSource: ((String) -> Unit)? = null) {
        compose.setContent {
            // Inspection mode: Coil renders its preview state and never touches the network,
            // so the photo path stays put instead of racing a real (failing) load.
            CompositionLocalProvider(LocalInspectionMode provides true) {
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
    fun `no image draws the labelled illustration`() {
        show(null)
        compose.onNodeWithTag(ItemHeroTags.ILLUSTRATION).assertExists()
        compose.onNodeWithContentDescription("Illustration — no photo available").assertExists()
        compose.onNodeWithTag(ItemHeroTags.PHOTO).assertDoesNotExist()
    }

    @Test
    fun `an image without a url draws the illustration`() {
        show(ItemImage(alt = "A tower", attribution = "Someone"))
        compose.onNodeWithTag(ItemHeroTags.ILLUSTRATION).assertExists()
        compose.onNodeWithTag(ItemHeroTags.CREDIT, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `unsafe schemes are rejected and never loaded`() {
        show(ItemImage(url = "javascript:alert(1)", alt = "x"), large = true)
        compose.onNodeWithTag(ItemHeroTags.ILLUSTRATION).assertExists()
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
        compose.onNodeWithTag(ItemHeroTags.ILLUSTRATION).assertDoesNotExist()
        compose.onNodeWithContentDescription("Belém Tower at sunset").assertExists()
        compose.onNodeWithText("Photo: Jane Doe · CC BY-SA 4.0", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `a photo without alt text is described by the title`() {
        show(ItemImage(url = "https://example.com/tower.jpg"))
        compose.onNodeWithTag(ItemHeroTags.PHOTO).assertExists()
        compose.onNodeWithContentDescription("Belém Tower").assertExists()
        compose.onNodeWithTag(ItemHeroTags.CREDIT, useUnmergedTree = true).assertDoesNotExist()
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
}
