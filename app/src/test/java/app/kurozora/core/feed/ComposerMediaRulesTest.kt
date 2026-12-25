package app.kurozora.core.feed

import app.kurozora.core.feed.ComposerCapabilities
import app.kurozora.core.feed.media.ComposerMedia
import app.kurozora.core.feed.media.ComposerMediaRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerMediaRulesTest {

    private fun image(n: Int, mime: String = "image/jpeg") = ComposerMedia("content://media/picker/$n", mime)

    @Test
    fun addKeepsOrderSkipsRepeatsAndStopsAtFour() {
        val first = ComposerMediaRules.add(emptyList(), listOf(image(1), image(2), image(1)))
        assertEquals(listOf(image(1), image(2)), first.media)
        assertEquals(0, first.dropped)

        val second = ComposerMediaRules.add(first.media, listOf(image(2), image(3), image(4), image(5), image(6)))
        assertEquals((1..4).map { image(it) }, second.media)
        assertEquals(2, second.dropped)

        val full = ComposerMediaRules.add(second.media, listOf(image(7)))
        assertEquals(second.media, full.media)
        assertEquals(1, full.dropped)

        assertEquals(0, ComposerMediaRules.add(emptyList(), listOf(ComposerMedia(" "))).media.size)
    }

    @Test
    fun removeAndDescribeTouchOnlyTheGivenImage() {
        val media = listOf(image(1), image(2))
        assertEquals(listOf(image(2)), ComposerMediaRules.remove(media, image(1).uri))

        val described = ComposerMediaRules.withAltText(media, image(2).uri, "  a cat on a desk  ")
        assertEquals("", described[0].altText)
        assertEquals("a cat on a desk", described[1].altText)
        assertTrue(described[1].hasAltText)

        val long = ComposerMediaRules.withAltText(media, image(1).uri, "x".repeat(1500))
        assertEquals(ComposerMediaRules.MAX_ALT_TEXT_LENGTH, long[0].altText.length)
    }

    @Test
    fun gifsAreToldApartAndTheApiTakesNoImagesYet() {
        assertTrue(image(1, "image/GIF").isGif)
        assertFalse(image(1).isGif)
        assertFalse(ComposerMedia("content://x").isGif)
        assertFalse(ComposerCapabilities.Current.images)
        assertFalse(ComposerCapabilities.Current.polls)
        assertFalse(ComposerCapabilities.Current.mentions)
    }
}
