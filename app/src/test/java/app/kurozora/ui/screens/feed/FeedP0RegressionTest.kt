package app.kurozora.ui.screens.feed

import app.kurozora.core.feed.gifs.FeedGif
import app.kurozora.core.feed.media.ComposerMedia
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.displayContent
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.screens.feed.compose.FeedComposerEvents
import app.kurozora.ui.screens.feed.compose.FeedComposerRequest
import app.kurozora.ui.screens.feed.compose.FeedComposerResult
import app.kurozora.ui.screens.feed.compose.FeedComposerViewModel
import kotlinx.coroutines.runBlocking
import kurozorakit.api.AccountUser
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.models.feed.message.FeedMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FeedP0RegressionTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun mockKit() = KurozoraKit.mock {
        latencyMs = 0L
        jitterMs = 0L
    }

    @Test
    fun displayContentStripsIosObjectReplacementCharacter() {
        val msg = FeedMessage(
            id = "922",
            attributes = FeedMessage.Attributes(content = "I don't know \uFFFC"),
        )
        assertEquals("I don't know ", msg.displayContent())
    }

    @Test
    fun postingNewMessageDoesNotPoisonUnloadedExploreFeed() = runBlocking {
        val kit = mockKit()
        val vm = mainDispatcherRule.track(FeedViewModel(kit))
        val created = FeedMessage(
            id = "9999",
            attributes = FeedMessage.Attributes(content = "Posted from Profile"),
        )

        vm.onComposerResult(
            FeedComposerResult.Posted(
                mode = ComposerMode.NEW_MESSAGE,
                target = null,
                created = listOf(created),
            )
        )

        assertTrue(vm.state.value.explorePaged.items.isEmpty())
        assertTrue(vm.state.value.homePaged.items.isEmpty())
    }

    @Test
    fun insertGifCountsAllUrlsAndSharesAttachmentQuotaWithMediaAndRejectsDuplicates() {
        val kit = mockKit()
        val vm = mainDispatcherRule.track(FeedComposerViewModel(kit, FeedComposerEvents()))
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1L))
        vm.updateText(
            "https://example.com/1\nhttps://example.com/2\nhttps://example.com/3\nhttps://example.com/4"
        )
        vm.addMedia(
            listOf(
                ComposerMedia("content://1", "image/png"),
                ComposerMedia("content://2", "image/png"),
                ComposerMedia("content://3", "image/png"),
            )
        )

        val gif1 = FeedGif("https://media.tenor.com/a.gif", "https://media.tenor.com/a.gif")
        val gif2 = FeedGif("https://media.tenor.com/b.gif", "https://media.tenor.com/b.gif")
        vm.insertGif(gif1)
        assertTrue(vm.state.value.text.contains(gif1.url))

        // Duplicate ignored
        val afterFirst = vm.state.value.text
        vm.insertGif(gif1)
        assertEquals(afterFirst, vm.state.value.text)

        // 3 photos + 1 GIF already hits MAX_ATTACHMENTS (4), even with 4 non-GIF links before it
        vm.insertGif(gif2)
        assertEquals(afterFirst, vm.state.value.text)
        assertNotNull(vm.state.value.mediaNotice)
    }

    @Test
    fun accountSwitchClearsLoadedFeedsAndThreadState() = runBlocking {
        val kit = mockKit()
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(store, store)
        val accountManager = AccountManager(settings)
        accountManager.addAccount(AccountUser(id = "u1", token = "tok1", username = "One", userJson = ""))
        val vm = mainDispatcherRule.track(FeedViewModel(kit, accountManager = accountManager))
        vm.loadExploreFeed()
        awaitUntil { vm.state.value.explorePaged.items.isNotEmpty() }

        accountManager.addAccount(AccountUser(id = "u2", token = "tok2", username = "Two", userJson = ""))
        accountManager.switchAccount("u2")
        awaitUntil { vm.state.value.explorePaged.items.isEmpty() }
        assertTrue(vm.state.value.homePaged.items.isEmpty())
        assertNull(vm.state.value.activeThreadMessage)
    }

    @Test
    fun deleteFailureKeepsConfirmationDialogOpenForRetry() = runBlocking {
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("delete") { _, _ ->
                MockRouteResponse(500, """{"errors":[{"id":500,"status":500,"title":"Server Error","detail":"Delete failed"}]}""")
            }
        }
        val vm = mainDispatcherRule.track(FeedViewModel(kit))
        vm.loadExploreFeed()
        awaitUntil { vm.state.value.explorePaged.items.isNotEmpty() }
        val target = vm.state.value.explorePaged.items.first()

        vm.requestDeleteMessage(target)
        vm.confirmDeleteMessage()
        awaitUntil { !vm.state.value.isDeleting && vm.state.value.actionError != null }

        assertEquals(target.id, vm.state.value.deletingMessage?.id)
    }

    @Test
    fun blockedUserChangeAlsoRemovesQuotedPostsByThatAuthor() = runBlocking {
        val kit = mockKit()
        val sync = FeedMessageSync()
        val vm = mainDispatcherRule.track(FeedViewModel(kit, messageSync = sync))
        vm.loadExploreFeed()
        awaitUntil { vm.state.value.explorePaged.items.isNotEmpty() }
        val original = vm.state.value.explorePaged.items.first()
        val blockedAuthorId = original.relationships.users.data.first().id

        val quote = FeedMessage(
            id = "quote-1",
            attributes = FeedMessage.Attributes(content = "quoting blocked user"),
            relationships = FeedMessage.Relationships(
                users = kurozorakit.data.models.user.UserResponse(
                    data = listOf(
                        original.relationships.users.data.first().copy(id = "different-user")
                    )
                ),
                parent = kurozorakit.data.models.feed.message.FeedMessageResponse(data = listOf(original)),
            ),
        )
        sync.emit(FeedMessageChange.Created(listOf(quote), source = Any()))
        awaitUntil { vm.state.value.explorePaged.items.any { it.id == "quote-1" } }

        sync.emit(FeedMessageChange.UserBlocked(blockedAuthorId, source = Any()))
        awaitUntil { vm.state.value.explorePaged.items.none { it.id == "quote-1" } }
    }
}
