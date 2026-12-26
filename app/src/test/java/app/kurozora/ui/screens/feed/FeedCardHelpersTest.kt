package app.kurozora.ui.screens.feed

import app.kurozora.ui.components.cards.collapsedPreviewText
import app.kurozora.ui.components.cards.shouldCollapseFeedBody
import app.kurozora.ui.components.messages.FeedPollMath
import app.kurozora.ui.screens.feed.components.FeedMediaPrefetcher
import kurozorakit.data.models.feed.message.FeedMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedCardHelpersTest {

    @Test
    fun pollMathHandlesZeroesRoundingAndTies() {
        assertEquals(listOf(0, 0), FeedPollMath.percentages(listOf(0, 0)))
        assertTrue(FeedPollMath.leaderIndices(listOf(0, 0)).isEmpty())

        assertEquals(listOf(33, 67), FeedPollMath.percentages(listOf(1, 2)))
        assertEquals(setOf(1), FeedPollMath.leaderIndices(listOf(1, 2)))

        assertEquals(setOf(0, 2), FeedPollMath.leaderIndices(listOf(5, 3, 5)))
        assertEquals(listOf(38, 23, 38), FeedPollMath.percentages(listOf(5, 3, 5)))
    }

    @Test
    fun collapseHelpersRespectCharAndLineLimits() {
        val shortPost = "Great episode!"
        assertFalse(shouldCollapseFeedBody(shortPost))

        val manyLines = (1..10).joinToString("\n") { "Line $it" }
        assertTrue(shouldCollapseFeedBody(manyLines))
        assertTrue(collapsedPreviewText(manyLines).endsWith("…"))

        val longPost = "anime ".repeat(80).trim()
        assertTrue(shouldCollapseFeedBody(longPost))
        val preview = collapsedPreviewText(longPost)
        assertTrue(preview.length <= 362)
        assertTrue(preview.endsWith("…"))
    }

    @Test
    fun mediaPrefetcherSlicesInitialAndScrollAheadAndExtractsUniqueUrls() {
        val items = (0 until 20).map { i ->
            FeedMessage(
                id = "m$i",
                attributes = FeedMessage.Attributes(content = "https://cdn.example.com/img-$i.png"),
            )
        }
        assertEquals(10, FeedMediaPrefetcher.sliceToPrefetch(items, lastVisibleIndex = 0).size)
        assertEquals(16, FeedMediaPrefetcher.sliceToPrefetch(items, lastVisibleIndex = 10).size)

        val dupes = listOf(
            FeedMessage(id = "a", attributes = FeedMessage.Attributes(content = "https://cdn.example.com/x.jpg")),
            FeedMessage(id = "b", attributes = FeedMessage.Attributes(content = "https://cdn.example.com/x.jpg")),
        )
        assertEquals(listOf("https://cdn.example.com/x.jpg"), FeedMediaPrefetcher.collectMediaUrls(dupes))
    }
}
