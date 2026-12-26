package app.kurozora.ui.screens.feed.compose

import app.kurozora.core.feed.ComposerCapabilities
import app.kurozora.core.feed.contracts.FeedMediaUploadState
import app.kurozora.core.feed.contracts.FeedMediaUploader
import app.kurozora.core.feed.drafts.FeedDraft
import app.kurozora.core.feed.drafts.FeedDraftSlot
import app.kurozora.core.feed.drafts.FeedDraftStore
import app.kurozora.core.feed.media.ComposerMedia
import app.kurozora.core.feed.media.ComposerMediaRules
import app.kurozora.core.feed.persistence.RecentGlyphDecay
import app.kurozora.core.feed.persistence.RoomFeedStoreMirror
import app.kurozora.core.local.db.InMemoryLocalDatabaseGateway
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.screens.feed.ComposerMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kurozorakit.core.KurozoraKit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FeedPhase6PolishTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeUploader(var shouldFail: Boolean = true) : FeedMediaUploader {
        override val isAvailable: Boolean = true
        override fun upload(localUri: String, mimeType: String?): Flow<FeedMediaUploadState> = flow {
            emit(FeedMediaUploadState.Uploading(0.5f))
            if (shouldFail) emit(FeedMediaUploadState.Failed("Network lost"))
            else emit(FeedMediaUploadState.Uploaded("remote-$localUri"))
        }
        override fun cancel(localUri: String) = Unit
    }

    @Test
    fun hasChangesTracksFlagsAndDoesNotFlagUntouchedRestoredDraft() {
        val kit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val prefs = InMemoryKeyValueStore()
        val draftStore = FeedDraftStore(
            read = { prefs.getStringOrNull("drafts") },
            write = { if (it == null) prefs.remove("drafts") else prefs.putString("drafts", it) },
            scope = { "u1" },
        )
        draftStore.save(FeedDraftSlot.NEW_POST, FeedDraft(text = "Saved note", isSpoiler = true))

        val vm = mainDispatcherRule.track(
            FeedComposerViewModel(kit, FeedComposerEvents(), draftStore = draftStore)
        )
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1L))
        assertTrue(vm.state.value.isDraftRestored)
        assertFalse(vm.state.value.hasChanges)

        // Toggling NSFW on an untouched restored draft flips hasChanges true
        vm.toggleNSFW()
        assertTrue(vm.state.value.hasChanges)
        vm.toggleNSFW()
        assertFalse(vm.state.value.hasChanges)
    }

    @Test
    fun keyboardHeightPersistsAndMediaReorderAndUploadGateCanPost() = runBlocking {
        var persistedHeight = 720
        val uploader = FakeUploader(shouldFail = true)
        val kit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val vm = mainDispatcherRule.track(
            FeedComposerViewModel(
                kurozoraKit = kit,
                events = FeedComposerEvents(),
                capabilities = ComposerCapabilities(images = true, polls = false),
                readKeyboardHeightPx = { persistedHeight },
                writeKeyboardHeightPx = { persistedHeight = it },
                mediaUploader = uploader,
                ioDispatcher = Dispatchers.Unconfined,
            )
        )
        assertEquals(720, vm.keyboardHeightPx)
        vm.keyboardHeightPx = 880
        assertEquals(880, persistedHeight)

        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 2L))
        vm.updateText("Two photos")
        val a = ComposerMedia("content://a", "image/png")
        val b = ComposerMedia("content://b", "image/png")
        vm.addMedia(listOf(a, b))
        awaitUntil { vm.state.value.mediaUploadStates["content://a"] is FeedMediaUploadState.Failed }
        assertFalse(vm.state.value.canPost)

        vm.moveMedia(0, 1)
        assertEquals(listOf("content://b", "content://a"), vm.state.value.media.map { it.uri })
        assertEquals(listOf("content://b", "content://a"), ComposerMediaRules.move(listOf(a, b), 0, 1).map { it.uri })

        uploader.shouldFail = false
        vm.retryUpload("content://a")
        vm.retryUpload("content://b")
        awaitUntil {
            vm.state.value.mediaUploadStates["content://a"] is FeedMediaUploadState.Uploaded &&
                vm.state.value.mediaUploadStates["content://b"] is FeedMediaUploadState.Uploaded
        }
        assertTrue(vm.state.value.canPost)
    }

    @Test
    fun recentGlyphDecayAndRoomStoreMirrorOrderFrequentlyUsedItemsFirst() = runBlocking {
        val gateway = InMemoryLocalDatabaseGateway()
        var now = 1_000_000L
        val mirror = RoomFeedStoreMirror(gateway, clock = { now })

        val stale = RecentGlyphDecay.updatedScore(previousScore = 2.0, lastUsedAtMillis = now, nowMillis = now + RecentGlyphDecay.HALF_LIFE_MILLIS)
        assertEquals(2.0, stale, 0.001)

        mirror.recordRecentGlyph("u1", "😂")
        mirror.recordRecentGlyph("u1", "🔥")
        mirror.recordRecentGlyph("u1", "🔥")
        now += 1000L
        val ordered = mirror.loadRecentGlyphs("u1")
        assertEquals("🔥", ordered.first())
    }
}
