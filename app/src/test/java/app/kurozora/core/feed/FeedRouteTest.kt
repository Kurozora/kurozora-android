package app.kurozora.core.feed

import app.kurozora.core.feed.contracts.FeedActivitySort
import app.kurozora.core.feed.contracts.FeedActivityTab
import app.kurozora.core.feed.contracts.FeedRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedRouteTest {

    @Test
    fun parsesTimelineAndTabAliases() {
        assertEquals(FeedRoute.Timeline(null), FeedRoute.parse(listOf("feed")))
        assertEquals(FeedRoute.Timeline(FeedRoute.TAB_FOLLOWING), FeedRoute.parse(listOf("feed"), mapOf("tab" to "following")))
        assertEquals(FeedRoute.Timeline(FeedRoute.TAB_FOLLOWING), FeedRoute.parse(listOf("feed"), mapOf("tab" to "home")))
        assertEquals(FeedRoute.Timeline(FeedRoute.TAB_FOR_YOU), FeedRoute.parse(listOf("feed"), mapOf("tab" to "for-you")))
        assertEquals(FeedRoute.Timeline(FeedRoute.TAB_FOR_YOU), FeedRoute.parse(listOf("feed"), mapOf("tab" to "explore")))
        assertNull(FeedRoute.parse(listOf("anime", "1")))
    }

    @Test
    fun matchesStaticBookmarksAndActivityBeforeThreadId() {
        assertEquals(FeedRoute.Bookmarks, FeedRoute.parse(listOf("feed", "bookmarks")))
        assertEquals(FeedRoute.Bookmarks, FeedRoute.parse(listOf("feed", "BOOKMARKS")))
        assertEquals(FeedRoute.Thread("912"), FeedRoute.parse(listOf("feed", "912")))
        assertEquals(
            FeedRoute.Activity("923", FeedActivityTab.QUOTES, FeedActivitySort.RECENT),
            FeedRoute.parse(listOf("feed", "923", "activity")),
        )
        assertEquals(
            FeedRoute.Activity("923", FeedActivityTab.RESHARES, FeedActivitySort.TOP),
            FeedRoute.parse(listOf("feed", "923", "activity"), mapOf("tab" to "reshares", "sort" to "top")),
        )
    }
}
