package app.kurozora.core.feed

import app.kurozora.core.feed.contracts.FeedActivitySort
import app.kurozora.core.feed.contracts.FeedActivityTab
import app.kurozora.core.feed.contracts.FeedCapabilities
import app.kurozora.core.feed.contracts.FeedPoll
import app.kurozora.core.feed.contracts.FeedPollOption
import app.kurozora.core.feed.contracts.UnavailableFeedActivitySource
import app.kurozora.core.feed.contracts.UnavailableFeedBookmarkRepository
import app.kurozora.core.feed.contracts.UnavailableFeedMediaUploader
import app.kurozora.core.feed.contracts.UnavailableFeedPollVoteSource
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kurozorakit.shared.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedContractsTest {

    @Test
    fun unavailableSourcesReportHonestUnsupportedErrors() = runTest {
        assertFalse(UnavailableFeedBookmarkRepository.isAvailable)
        assertTrue(UnavailableFeedBookmarkRepository.list() is Result.Error)
        assertTrue(UnavailableFeedBookmarkRepository.toggle("1") is Result.Error)

        assertFalse(UnavailableFeedActivitySource.isAvailable)
        assertTrue(UnavailableFeedActivitySource.quotes("1", FeedActivitySort.TOP) is Result.Error)
        assertTrue(UnavailableFeedActivitySource.reShares("1", FeedActivitySort.RECENT) is Result.Error)

        assertFalse(UnavailableFeedPollVoteSource.isAvailable)
        assertTrue(UnavailableFeedPollVoteSource.vote("1", 0) is Result.Error)

        assertFalse(UnavailableFeedMediaUploader.isAvailable)
        assertTrue(UnavailableFeedMediaUploader.upload("content://x", "image/png").toList().isEmpty())
    }

    @Test
    fun capabilitiesAndPollTotalsBehaveAsExpected() {
        assertFalse(FeedCapabilities.Current.bookmarks)
        assertTrue(FeedCapabilities.AllEnabled.bookmarks)
        assertEquals(FeedActivityTab.QUOTES, FeedActivityTab.fromQuery("unknown"))
        assertEquals(FeedActivitySort.RECENT, FeedActivitySort.fromQuery(null))

        val open = FeedPoll("p1", listOf(FeedPollOption("1", "A", 2), FeedPollOption("2", "B", -1)))
        assertEquals(2, open.totalVotes)
        assertFalse(open.showResults)
        assertTrue(open.copy(votedOptionIndex = 0).showResults)
        assertTrue(open.copy(isClosed = true).showResults)
    }
}
