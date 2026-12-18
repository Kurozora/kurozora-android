package app.kurozora

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import app.kurozora.ui.components.media.MediaLightboxHelpers
import app.kurozora.ui.components.media.MediaLightboxItem
import app.kurozora.ui.state.KurozoraAppState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaLightboxTest {

    @Test
    fun buildStateFiltersBlankDeduplicatesAndResolvesPreferredUrl() {
        val state = MediaLightboxHelpers.buildState(
            candidates = listOf(
                MediaLightboxItem(url = "   ", title = "Blank"),
                MediaLightboxItem(url = "https://cdn.kurozora.app/poster.webp", title = "One Piece", subtitle = "Poster"),
                MediaLightboxItem(url = "https://cdn.kurozora.app/poster.webp", title = "Duplicate"),
                MediaLightboxItem(url = "https://cdn.kurozora.app/banner.jpg", title = "One Piece", subtitle = "Banner"),
            ),
            preferredUrl = "https://cdn.kurozora.app/banner.jpg",
        )

        assertNotNull(state)
        assertEquals(2, state!!.items.size)
        assertEquals("https://cdn.kurozora.app/poster.webp", state.items[0].url)
        assertEquals("https://cdn.kurozora.app/banner.jpg", state.items[1].url)
        assertEquals(1, state.initialIndex)
    }

    @Test
    fun buildStateReturnsNullWhenNoValidUrlsExist() {
        val state = MediaLightboxHelpers.buildState(
            candidates = listOf(
                MediaLightboxItem(url = ""),
                MediaLightboxItem(url = "   "),
            )
        )
        assertNull(state)
    }

    @Test
    fun computeFittedImageSizeMatchesContentScaleFit() {
        // 16:9 landscape banner inside 1000x2000 portrait container -> 1000 x 562.5
        val landscape = MediaLightboxHelpers.computeFittedImageSize(
            containerWidth = 1000f,
            containerHeight = 2000f,
            imageWidth = 1920f,
            imageHeight = 1080f,
        )
        assertEquals(1000f, landscape.width, 0.5f)
        assertEquals(562.5f, landscape.height, 0.5f)

        // 2:3 portrait poster inside 1000x1000 square container -> 666.67 x 1000
        val portrait = MediaLightboxHelpers.computeFittedImageSize(
            containerWidth = 1000f,
            containerHeight = 1000f,
            imageWidth = 1000f,
            imageHeight = 1500f,
        )
        assertEquals(666.67f, portrait.width, 0.5f)
        assertEquals(1000f, portrait.height, 0.5f)
    }

    @Test
    fun clampPanOffsetLocksToActualFittedImageEdges() {
        val container = Size(1000f, 2000f)
        // 16:9 banner fitted inside 1000x2000 -> 1000x562.5
        val fittedBanner = Size(1000f, 562.5f)

        // At 2x zoom: scaledWidth = 2000 (maxX = 500), scaledHeight = 1125 (< 2000, so maxY = 0!)
        val clamped = MediaLightboxHelpers.clampPanOffset(
            rawOffset = Offset(900f, 400f),
            scale = 2f,
            containerSize = container,
            fittedImageSize = fittedBanner,
        )
        assertEquals(500f, clamped.x, 0.01f)
        assertEquals(0f, clamped.y, 0.01f)

        // At 1x zoom: always Offset.Zero
        val unzoomed = MediaLightboxHelpers.clampPanOffset(
            rawOffset = Offset(100f, 100f),
            scale = 1f,
            containerSize = container,
            fittedImageSize = fittedBanner,
        )
        assertEquals(Offset.Zero, unzoomed)
    }

    @Test
    fun sniffImageMimeTypeAndSafeFileNameWorkForCommonFormats() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertEquals("image/png", MediaLightboxHelpers.sniffImageMimeType(pngHeader, "https://kurozora.app/img"))
        assertEquals("png", MediaLightboxHelpers.extensionForMimeType("image/png", "https://kurozora.app/img"))

        val webpHeader = "RIFF1234WEBP".encodeToByteArray()
        assertEquals("image/webp", MediaLightboxHelpers.sniffImageMimeType(webpHeader, "https://kurozora.app/img"))

        val gifHeader = "GIF89a".encodeToByteArray()
        assertEquals("image/gif", MediaLightboxHelpers.sniffImageMimeType(gifHeader, "https://kurozora.app/img"))

        val fileName = MediaLightboxHelpers.buildSafeFileName(
            suggestedTitle = "Re:Zero — Starting Life / Poster!",
            extension = "webp",
            timestampMs = 1700000000000L,
        )
        assertEquals("Re_Zero_Starting_Life_Poster_1700000000000.webp", fileName)
    }

    @Test
    fun appStateOpenDismissAndNavigateBackPrioritizesLightbox() {
        val appState = KurozoraAppState()
        appState.navigate("/anime/1")
        appState.isLyricsOverlayOpen = true
        appState.openMediaLightbox(
            items = listOf(MediaLightboxItem(url = "https://cdn.kurozora.app/poster.jpg", title = "Show")),
        )

        assertNotNull(appState.activeMediaLightbox)
        // First back press closes lightbox, NOT lyrics overlay or route
        assertTrue(appState.navigateBack())
        assertNull(appState.activeMediaLightbox)
        assertTrue(appState.isLyricsOverlayOpen)
        assertEquals("/anime/1", appState.currentRoute)

        // Blank URLs do not open lightbox
        appState.openMediaLightbox(items = listOf(MediaLightboxItem(url = "   ")))
        assertNull(appState.activeMediaLightbox)
        assertFalse(appState.activeMediaLightbox != null)
    }
}
