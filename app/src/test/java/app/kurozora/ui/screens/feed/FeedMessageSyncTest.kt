package app.kurozora.ui.screens.feed

import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import kotlinx.coroutines.runBlocking
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.feed.message.FeedMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The feed and each `/feed/{id}` thread screen have their own view model; these keep them in step. */
class FeedMessageSyncTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun mockKit() = KurozoraKit.mock {
        latencyMs = 0L
        jitterMs = 0L
    }

    private fun feedViewModel(kit: KurozoraKit, sync: FeedMessageSync) =
        mainDispatcherRule.track(FeedViewModel(kit, messageSync = sync))

    private suspend fun loadedFeed(kit: KurozoraKit, sync: FeedMessageSync): FeedViewModel {
        val feed = feedViewModel(kit, sync)
        feed.loadExploreFeed()
        awaitUntil { feed.state.value.explorePaged.items.isNotEmpty() && !feed.state.value.explorePaged.isLoading }
        return feed
    }

    private fun FeedViewModel.explore(id: String): FeedMessage? =
        state.value.explorePaged.items.firstOrNull { it.id == id }

    @Test
    fun aThreadOpensWithTheMessageTheFeedHandedIt() = runBlocking {
        val kit = mockKit()
        val sync = FeedMessageSync()
        val feed = loadedFeed(kit, sync)
        val message = feed.state.value.explorePaged.items.first()

        feed.prepareThread(message)
        val thread = feedViewModel(kit, sync)
        thread.openMessageById(message.id)

        // No request first: the message is there at once.
        assertSame(message, thread.state.value.activeThreadMessage)
    }

    @Test
    fun aHeartGivenInTheThreadShowsInTheFeed() = runBlocking {
        val kit = mockKit()
        val sync = FeedMessageSync()
        val feed = loadedFeed(kit, sync)
        val message = feed.state.value.explorePaged.items.first { it.attributes.isHearted != true }
        val hearts = message.attributes.metrics.heartCount

        val thread = feedViewModel(kit, sync)
        thread.openRepliesSheet(message)
        thread.toggleHeart(message.id)

        awaitUntil { feed.explore(message.id)?.attributes?.isHearted == true }
        assertEquals(hearts + 1, feed.explore(message.id)?.attributes?.metrics?.heartCount)
        assertEquals(true, thread.state.value.activeThreadMessage?.attributes?.isHearted)
    }

    @Test
    fun aPostDeletedInTheThreadLeavesTheFeed() = runBlocking {
        val kit = mockKit()
        val sync = FeedMessageSync()
        val feed = loadedFeed(kit, sync)
        val message = feed.state.value.explorePaged.items.first()

        val thread = feedViewModel(kit, sync)
        thread.openRepliesSheet(message)
        thread.requestDeleteMessage(message)
        thread.confirmDeleteMessage()

        awaitUntil { feed.explore(message.id) == null }
        // The thread screen closes when its message goes.
        assertNull(thread.state.value.activeThreadMessage)
    }

    @Test
    fun aReshareFromTheThreadLandsAtTheTopOfTheFeed() = runBlocking {
        val kit = mockKit()
        val sync = FeedMessageSync()
        val feed = loadedFeed(kit, sync)
        val message = feed.state.value.explorePaged.items.first()
        val firstBefore = feed.state.value.explorePaged.items.first().id

        val thread = feedViewModel(kit, sync)
        thread.openRepliesSheet(message)
        thread.reshareMessage(message.id)

        awaitUntil { feed.state.value.explorePaged.items.first().id != firstBefore }
        val top = feed.state.value.explorePaged.items.first()
        assertTrue(top.id != message.id)
        // Counted once in the feed, though both the thread's echo and its own update reach it.
        assertEquals(
            message.attributes.metrics.reShareCount + 1,
            feed.explore(message.id)?.attributes?.metrics?.reShareCount,
        )
    }

    @Test
    fun aViewModelIgnoresItsOwnChanges() = runBlocking {
        val kit = mockKit()
        val sync = FeedMessageSync()
        val feed = loadedFeed(kit, sync)
        val message = feed.state.value.explorePaged.items.first()
        val count = feed.state.value.explorePaged.items.size

        sync.emit(FeedMessageChange.Removed(message.id, source = feed))
        sync.emit(FeedMessageChange.Removed("not-shown", source = Any()))
        awaitUntil { true }

        assertEquals(count, feed.state.value.explorePaged.items.size)
        assertFalse(feed.explore(message.id) == null)
    }

    @Test
    fun pinningAndBlockingPropagateAcrossViewModels() = runBlocking {
        val kit = mockKit()
        val sync = FeedMessageSync()
        val feed = loadedFeed(kit, sync)
        val message = feed.state.value.explorePaged.items.first()
        val authorId = message.relationships.users.data.first().id

        sync.emit(FeedMessageChange.Pinned(message.id, isPinned = true, source = Any()))
        awaitUntil { feed.explore(message.id)?.attributes?.isPinned == true }

        sync.emit(FeedMessageChange.UserBlocked(authorId, source = Any()))
        awaitUntil { feed.explore(message.id) == null }
        assertTrue(feed.state.value.explorePaged.items.none { it.relationships.users.data.firstOrNull()?.id == authorId })
    }
}
