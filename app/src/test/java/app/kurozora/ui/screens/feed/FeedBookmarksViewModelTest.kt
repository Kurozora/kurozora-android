package app.kurozora.ui.screens.feed

import app.kurozora.core.feed.contracts.FeedBookmarkRepository
import app.kurozora.core.feed.contracts.FeedMessagePage
import app.kurozora.core.feed.contracts.UnavailableFeedBookmarkRepository
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.screens.feed.bookmarks.FeedBookmarksViewModel
import kotlinx.coroutines.runBlocking
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FeedBookmarksViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun msg(id: String) = FeedMessage(id = id, attributes = FeedMessage.Attributes(content = "Saved $id"))

    private class FakeBookmarkRepository(
        override val isAvailable: Boolean = true,
        private val listHandler: suspend (String?) -> Result<FeedMessagePage>,
        private val toggleHandler: suspend (String) -> Result<Boolean> = { Result.Success(false) },
    ) : FeedBookmarkRepository {
        override suspend fun list(next: String?, limit: Int): Result<FeedMessagePage> = listHandler(next)
        override suspend fun toggle(messageId: String): Result<Boolean> = toggleHandler(messageId)
    }

    @Test
    fun unavailableRepositoryReportsHonestUnavailableState() = runBlocking {
        val kit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val vm = mainDispatcherRule.track(FeedBookmarksViewModel(kit, UnavailableFeedBookmarkRepository))
        vm.load()
        assertFalse(vm.state.value.isAvailable)
        assertTrue(vm.state.value.paged.items.isEmpty())
    }

    @Test
    fun listsPaginatesAndRemovesBookmarkWithSyncRollbackOnError() = runBlocking {
        val kit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        var failToggle = false
        val repo = FakeBookmarkRepository(
            listHandler = { cursor ->
                if (cursor == null) Result.Success(FeedMessagePage(listOf(msg("b1")), nextCursor = "p2"))
                else Result.Success(FeedMessagePage(listOf(msg("b2")), nextCursor = null))
            },
            toggleHandler = {
                if (failToggle) Result.Error(KurozoraError.ApiError("500", "Toggle failed"))
                else Result.Success(false)
            },
        )
        val sync = FeedMessageSync()
        val vm = mainDispatcherRule.track(FeedBookmarksViewModel(kit, repo, messageSync = sync))

        vm.load()
        awaitUntil { vm.state.value.paged.items.size == 1 }
        assertTrue(vm.state.value.paged.hasMore)

        vm.loadMore()
        awaitUntil { vm.state.value.paged.items.size == 2 }
        assertEquals(listOf("b1", "b2"), vm.state.value.paged.items.map { it.id })

        // Unbookmark succeeds and removes item
        vm.removeBookmark("b1")
        awaitUntil { vm.state.value.pendingBookmarkIds.isEmpty() }
        assertEquals(listOf("b2"), vm.state.value.paged.items.map { it.id })

        // Unbookmark failure restores item and surfaces error
        failToggle = true
        vm.removeBookmark("b2")
        awaitUntil { vm.state.value.pendingBookmarkIds.isEmpty() && vm.state.value.actionError != null }
        assertEquals(listOf("b2"), vm.state.value.paged.items.map { it.id })
        assertNotNull(vm.state.value.actionError)
    }
}
