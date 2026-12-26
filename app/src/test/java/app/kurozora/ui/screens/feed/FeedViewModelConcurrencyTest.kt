package app.kurozora.ui.screens.feed

import app.kurozora.core.feed.contracts.FeedBookmarkRepository
import app.kurozora.core.feed.contracts.FeedCapabilities
import app.kurozora.core.feed.contracts.FeedMessagePage
import app.kurozora.core.feed.contracts.FeedRealtimeEvent
import app.kurozora.core.feed.contracts.FeedRealtimeSource
import app.kurozora.core.feed.contracts.FeedSnapshotCache
import app.kurozora.core.feed.contracts.FeedSnapshotPage
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.screens.profile.ProfileViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.data.models.feed.message.FeedMessageResponse
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModelConcurrencyTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    private fun sampleMessage(
        id: String,
        content: String = "Post $id",
        hearts: Int = 2,
        isHearted: Boolean = false,
        isReShared: Boolean = false,
        reShares: Int = 0,
    ) = FeedMessage(
        id = id,
        attributes = FeedMessage.Attributes(
            content = content,
            isHearted = isHearted,
            isReShared = isReShared,
            metrics = FeedMessage.Attributes.Metrics(
                heartCount = hearts,
                reShareCount = reShares,
            ),
        ),
    )

    private class FakeRealtimeSource : FeedRealtimeSource {
        private val _events = MutableSharedFlow<FeedRealtimeEvent>(extraBufferCapacity = 16)
        override val events: SharedFlow<FeedRealtimeEvent> = _events.asSharedFlow()
        fun emit(event: FeedRealtimeEvent) {
            _events.tryEmit(event)
        }
    }

    private class FakeSnapshotCache(
        private var stored: FeedSnapshotPage? = null,
    ) : FeedSnapshotCache {
        var savedCount = 0
        override suspend fun load(accountId: String, tabKey: String): FeedSnapshotPage? = stored
        override suspend fun save(accountId: String, tabKey: String, items: List<FeedMessage>, nextCursor: String?) {
            savedCount++
            stored = FeedSnapshotPage(items, nextCursor, cachedAtEpochMs = 100L)
        }
        override suspend fun clearAccount(accountId: String) {
            stored = null
        }
    }

    private class FakeBookmarkRepo(
        override val isAvailable: Boolean = true,
        private val resultProvider: suspend (String) -> Result<Boolean> = { Result.Success(true) },
    ) : FeedBookmarkRepository {
        val calls = AtomicInteger(0)
        override suspend fun list(next: String?, limit: Int): Result<FeedMessagePage> =
            Result.Success(FeedMessagePage(emptyList()))

        override suspend fun toggle(messageId: String): Result<Boolean> {
            calls.incrementAndGet()
            return resultProvider(messageId)
        }
    }

    @Test
    fun doubleTapHeartOnlySendsOneRequestAndClearsPendingFlag() = runBlocking {
        val heartCalls = AtomicInteger(0)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("explore") { _, _ ->
                MockRouteResponse(200, json.encodeToString(FeedMessageResponse(listOf(sampleMessage("m1", hearts = 3)))))
            }
            onRoute("heart") { _, _ ->
                heartCalls.incrementAndGet()
                delay(60L)
                MockRouteResponse(200, """{"data":{"isHearted":true}}""")
            }
        }
        val vm = mainDispatcherRule.track(FeedViewModel(kit, ioDispatcher = Dispatchers.Unconfined))
        vm.loadExploreFeed()
        awaitUntil { vm.state.value.explorePaged.items.size == 1 }

        vm.toggleHeart("m1")
        vm.toggleHeart("m1")
        assertTrue("m1" in vm.state.value.pendingHeartIds)

        awaitUntil { "m1" !in vm.state.value.pendingHeartIds }
        assertEquals(1, heartCalls.get())
        val updated = vm.state.value.explorePaged.items.first()
        assertEquals(true, updated.attributes.isHearted)
        assertEquals(4, updated.attributes.metrics.heartCount)
    }

    @Test
    fun refreshCancelsPreviousInFlightLoad() = runBlocking {
        val requestNo = AtomicInteger(0)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("explore") { _, _ ->
                val idx = requestNo.incrementAndGet()
                if (idx == 1) {
                    delay(180L)
                    MockRouteResponse(200, json.encodeToString(FeedMessageResponse(listOf(sampleMessage("stale")))))
                } else {
                    delay(10L)
                    MockRouteResponse(200, json.encodeToString(FeedMessageResponse(listOf(sampleMessage("fresh")))))
                }
            }
        }
        val vm = mainDispatcherRule.track(FeedViewModel(kit, ioDispatcher = Dispatchers.Unconfined))
        vm.loadExploreFeed()
        delay(20L)
        vm.loadExploreFeed(forceRefresh = true)

        awaitUntil { vm.state.value.explorePaged.items.firstOrNull()?.id == "fresh" && !vm.state.value.isRefreshingExplore }
        delay(220L)
        assertEquals("fresh", vm.state.value.explorePaged.items.firstOrNull()?.id)
    }

    @Test
    fun refreshingFlagsAreIndependentPerTab() = runBlocking {
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("explore") { _, _ ->
                delay(120L)
                MockRouteResponse(200, json.encodeToString(FeedMessageResponse(listOf(sampleMessage("e1")))))
            }
            onRoute("home") { _, _ ->
                MockRouteResponse(200, json.encodeToString(FeedMessageResponse(listOf(sampleMessage("h1")))))
            }
        }
        val vm = mainDispatcherRule.track(FeedViewModel(kit, ioDispatcher = Dispatchers.Unconfined))
        vm.loadExploreFeed(forceRefresh = true)
        awaitUntil { vm.state.value.isRefreshingExplore }
        assertFalse(vm.state.value.isRefreshingHome)

        vm.selectTab(FeedTab.HOME)
        assertFalse(vm.state.value.isRefreshing)
        awaitUntil { vm.state.value.homePaged.items.size == 1 && !vm.state.value.isRefreshingHome }
    }

    @Test
    fun snapshotHydratesImmediatelyAndClearsFlagOnFreshResponse() = runBlocking {
        val cache = FakeSnapshotCache(
            FeedSnapshotPage(listOf(sampleMessage("cached-1", "Cached post")), nextCursor = "c2", cachedAtEpochMs = 1L)
        )
        val failExplore = java.util.concurrent.atomic.AtomicBoolean(true)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("explore") { _, _ ->
                if (failExplore.get()) {
                    MockRouteResponse(503, """{"errors":[{"id":503,"status":503,"title":"Offline","detail":"No network"}]}""")
                } else {
                    MockRouteResponse(200, json.encodeToString(FeedMessageResponse(listOf(sampleMessage("live-1", "Live post")))))
                }
            }
        }
        val vm = mainDispatcherRule.track(
            FeedViewModel(kit, snapshotCache = cache, ioDispatcher = Dispatchers.Unconfined)
        )
        vm.loadExploreFeed()
        awaitUntil { vm.state.value.explorePaged.items.firstOrNull()?.id == "cached-1" && !vm.state.value.explorePaged.isLoading }
        assertTrue(vm.state.value.isExploreShowingSnapshot)

        failExplore.set(false)
        vm.loadExploreFeed(forceRefresh = true)
        awaitUntil { vm.state.value.explorePaged.items.firstOrNull()?.id == "live-1" }
        assertFalse(vm.state.value.isExploreShowingSnapshot)
        assertEquals(1, cache.savedCount)
    }

    @Test
    fun realtimeEventsUpdateMetricsAndNewPostsHint() = runBlocking {
        val realtime = FakeRealtimeSource()
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("explore") { _, _ ->
                MockRouteResponse(200, json.encodeToString(FeedMessageResponse(listOf(sampleMessage("m1", hearts = 5)))))
            }
        }
        val vm = mainDispatcherRule.track(
            FeedViewModel(kit, realtimeSource = realtime, ioDispatcher = Dispatchers.Unconfined)
        )
        vm.loadExploreFeed()
        awaitUntil { vm.state.value.explorePaged.items.size == 1 }

        realtime.emit(FeedRealtimeEvent.MetricsChanged("m1", heartCount = 9, replyCount = 3))
        realtime.emit(FeedRealtimeEvent.NewPostHint(FeedTab.EXPLORE.tabKey, count = 4, listOf("https://example.com/a.png")))
        awaitUntil {
            val m = vm.state.value.explorePaged.items.first().attributes.metrics
            m.heartCount == 9 && m.replyCount == 3 && vm.state.value.activeNewPostsHint?.count == 4
        }

        vm.dismissNewPostsHint()
        assertNull(vm.state.value.activeNewPostsHint)
    }

    @Test
    fun bookmarkToggleGuardsDuplicatesRollsBackAndRejectsUnavailableRepo() = runBlocking {
        val kit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val unavailableVm = mainDispatcherRule.track(
            FeedViewModel(kit, bookmarkRepository = FakeBookmarkRepo(isAvailable = false), ioDispatcher = Dispatchers.Unconfined)
        )
        unavailableVm.toggleBookmark("m1")
        assertNotNull(unavailableVm.state.value.actionError)
        assertTrue(unavailableVm.state.value.bookmarkedIds.isEmpty())

        val deferred = CompletableDeferred<Result<Boolean>>()
        val repo = FakeBookmarkRepo(isAvailable = true) { deferred.await() }
        val sync = FeedMessageSync()
        val vm = mainDispatcherRule.track(
            FeedViewModel(kit, messageSync = sync, bookmarkRepository = repo, ioDispatcher = Dispatchers.Unconfined)
        )

        vm.toggleBookmark("m1")
        vm.toggleBookmark("m1")
        assertEquals(true, vm.state.value.bookmarkedIds["m1"])
        assertTrue("m1" in vm.state.value.pendingBookmarkIds)

        deferred.complete(Result.Error(KurozoraError.ApiError("500", "Bookmark failed")))
        awaitUntil { "m1" !in vm.state.value.pendingBookmarkIds }
        assertEquals(1, repo.calls.get())
        assertNull(vm.state.value.bookmarkedIds["m1"])
        assertNotNull(vm.state.value.actionError)
    }

    @Test
    fun duplicateReshareIsIgnoredWithoutUnReshareCapability() = runBlocking {
        val postCalls = AtomicInteger(0)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("explore") { _, _ ->
                MockRouteResponse(
                    200,
                    json.encodeToString(FeedMessageResponse(listOf(sampleMessage("m1", isReShared = true, reShares = 2))))
                )
            }
            onRoute("messages") { req, _ ->
                if (req.method.equals("POST", ignoreCase = true)) postCalls.incrementAndGet()
                MockRouteResponse(200, json.encodeToString(FeedMessageResponse(emptyList())))
            }
        }
        val vm = mainDispatcherRule.track(
            FeedViewModel(kit, capabilities = FeedCapabilities.Current, ioDispatcher = Dispatchers.Unconfined)
        )
        vm.loadExploreFeed()
        awaitUntil { vm.state.value.explorePaged.items.size == 1 }

        vm.reshareMessage("m1")
        delay(40L)
        assertEquals(0, postCalls.get())
        assertEquals(2, vm.state.value.explorePaged.items.first().attributes.metrics.reShareCount)
    }

    @Test
    fun profileInlineHeartSyncsWithFeedViewModel() = runBlocking {
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("explore") { _, _ ->
                MockRouteResponse(200, json.encodeToString(FeedMessageResponse(listOf(sampleMessage("shared-1", hearts = 1)))))
            }
            onRoute("feed-messages") { _, _ ->
                MockRouteResponse(200, json.encodeToString(FeedMessageResponse(listOf(sampleMessage("shared-1", hearts = 1)))))
            }
            onRoute("heart") { _, _ ->
                MockRouteResponse(200, """{"data":{"isHearted":true}}""")
            }
        }
        val sync = FeedMessageSync()
        val feedVm = mainDispatcherRule.track(
            FeedViewModel(kit, messageSync = sync, ioDispatcher = Dispatchers.Unconfined)
        )
        val profileVm = mainDispatcherRule.track(
            ProfileViewModel(kit, ItemBatchFetcher(kit), messageSync = sync)
        )
        feedVm.loadExploreFeed()
        profileVm.fetchUserDetails("u1", forceRefresh = true)
        awaitUntil {
            feedVm.state.value.explorePaged.items.any { it.id == "shared-1" } &&
                profileVm.state.value.feedMessagesPage.items.any { it.id == "shared-1" }
        }

        profileVm.toggleFeedHeart("shared-1")
        awaitUntil {
            feedVm.state.value.explorePaged.items.first { it.id == "shared-1" }.attributes.isHearted == true
        }
        assertEquals(2, feedVm.state.value.explorePaged.items.first { it.id == "shared-1" }.attributes.metrics.heartCount)
    }
}
