package app.kurozora.ui.screens.feed

import app.kurozora.core.feed.contracts.FeedActivitySort
import app.kurozora.core.feed.contracts.FeedActivitySource
import app.kurozora.core.feed.contracts.FeedActivityTab
import app.kurozora.core.feed.contracts.FeedMessagePage
import app.kurozora.core.feed.contracts.UnavailableFeedActivitySource
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.screens.feed.activity.FeedActivityViewModel
import kotlinx.coroutines.runBlocking
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.shared.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FeedActivityViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun msg(id: String) = FeedMessage(id = id, attributes = FeedMessage.Attributes(content = "Activity $id"))

    private inner class FakeActivitySource : FeedActivitySource {
        override val isAvailable: Boolean = true
        var lastSort: FeedActivitySort? = null

        override suspend fun quotes(messageId: String, sort: FeedActivitySort, next: String?, limit: Int): Result<FeedMessagePage> {
            lastSort = sort
            return if (next == null) {
                Result.Success(FeedMessagePage(listOf(msg("q-${sort.queryKey}-1")), nextCursor = "q2"))
            } else {
                Result.Success(FeedMessagePage(listOf(msg("q-${sort.queryKey}-2")), nextCursor = null))
            }
        }

        override suspend fun reShares(messageId: String, sort: FeedActivitySort, next: String?, limit: Int): Result<FeedMessagePage> {
            lastSort = sort
            return Result.Success(FeedMessagePage(listOf(msg("r-${sort.queryKey}-1")), nextCursor = null))
        }
    }

    @Test
    fun unavailableSourceReportsHonestUnavailableState() = runBlocking {
        val kit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val vm = mainDispatcherRule.track(FeedActivityViewModel(kit, UnavailableFeedActivitySource))
        vm.open("m1")
        assertFalse(vm.state.value.isAvailable)
        assertTrue(vm.state.value.activePaged.items.isEmpty())
    }

    @Test
    fun switchesTabsSortsAndPaginates() = runBlocking {
        val kit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val source = FakeActivitySource()
        val vm = mainDispatcherRule.track(FeedActivityViewModel(kit, source))

        vm.open("m1", initialTab = FeedActivityTab.QUOTES, initialSort = FeedActivitySort.RECENT)
        awaitUntil { vm.state.value.quotesPaged.items.size == 1 }
        assertEquals("q-recent-1", vm.state.value.quotesPaged.items.first().id)

        vm.loadMore()
        awaitUntil { vm.state.value.quotesPaged.items.size == 2 }
        assertEquals(listOf("q-recent-1", "q-recent-2"), vm.state.value.quotesPaged.items.map { it.id })

        vm.selectTab(FeedActivityTab.RESHARES)
        awaitUntil { vm.state.value.reSharesPaged.items.size == 1 }
        assertEquals("r-recent-1", vm.state.value.reSharesPaged.items.first().id)

        vm.selectSort(FeedActivitySort.TOP)
        awaitUntil { vm.state.value.reSharesPaged.items.firstOrNull()?.id == "r-top-1" }
        assertEquals(FeedActivitySort.TOP, source.lastSort)
        assertTrue(vm.state.value.quotesPaged.items.isEmpty())
    }
}
