package app.kurozora.ui.screens.feed.compose

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import app.kurozora.core.feed.editing.ComposerFormat
import app.kurozora.core.feed.editing.ComposerText
import app.kurozora.core.feed.gifs.FeedGif
import app.kurozora.core.feed.glyphs.BundledKuroChanGlyphSource
import app.kurozora.core.feed.glyphs.RecentGlyphStore
import app.kurozora.core.feed.media.ComposerMedia
import app.kurozora.core.feed.poll.PollDraft
import app.kurozora.core.feed.drafts.FeedDraft
import app.kurozora.core.feed.drafts.FeedDraftSlot
import app.kurozora.core.feed.drafts.FeedDraftStore
import app.kurozora.core.feed.mentions.KurozoraMentionSource
import app.kurozora.core.feed.mentions.MentionRef
import app.kurozora.core.feed.mentions.MentionType
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.R
import app.kurozora.ui.screens.feed.ComposerMode
import app.kurozora.ui.screens.feed.FeedViewModel
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kurozorakit.api.Platform
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.feed.message.FeedMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FeedComposerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun mockKit() = KurozoraKit.mock {
        latencyMs = 0L
        jitterMs = 0L
    }

    private fun composer(
        kit: KurozoraKit,
        events: FeedComposerEvents = FeedComposerEvents(),
        accountManager: AccountManager? = null,
        limit: Int = 280,
    ) = mainDispatcherRule.track(FeedComposerViewModel(kit, events, accountManager, charLimit = { limit }))

    /** A feed with its first page loaded, wired to [events] like the app does. */
    private suspend fun loadedFeed(kit: KurozoraKit, events: FeedComposerEvents): FeedViewModel {
        val feed = mainDispatcherRule.track(FeedViewModel(kit, composerEvents = events))
        feed.loadExploreFeed()
        awaitUntil { feed.state.value.explorePaged.items.isNotEmpty() && !feed.state.value.explorePaged.isLoading }
        return feed
    }

    @Test
    fun countsTheWebWayAndBlocksEmptyOrOverLimitPosts() {
        val vm = composer(mockKit(), limit = 5)
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        assertFalse(vm.state.value.canPost)

        vm.updateText("**hi**")
        assertEquals(2, vm.state.value.charCount)
        assertEquals(3, vm.state.value.remaining)
        assertTrue(vm.state.value.canPost)

        vm.updateText("abcdef")
        assertTrue(vm.state.value.isOverLimit)
        assertFalse(vm.state.value.canPost)
        vm.post()
        assertFalse(vm.state.value.isPosting)

        vm.updateText("   ")
        assertFalse(vm.state.value.canPost)
    }

    @Test
    fun reopeningTheSameRequestKeepsTheTextAndANewOneStartsFresh() {
        val vm = composer(mockKit())
        val request = FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 7)
        vm.open(request)
        vm.updateText("half written")
        assertTrue(vm.state.value.hasChanges)

        vm.open(request)
        assertEquals("half written", vm.state.value.text)

        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 8))
        assertEquals("", vm.state.value.text)

        vm.reset()
        assertNull(vm.state.value.request)
    }

    @Test
    fun newPostReachesTheFeedThroughEvents() = runBlocking {
        val kit = mockKit()
        val events = FeedComposerEvents()
        val results = mutableListOf<FeedComposerResult>()
        val collector = launch(Dispatchers.Unconfined) { events.results.collect { results += it } }
        val feed = loadedFeed(kit, events)

        val vm = composer(kit, events)
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        vm.updateText("Hello from the full-screen composer")
        vm.toggleSpoiler()
        vm.post()

        awaitUntil { vm.state.value.isFinished }
        val posted = results.single() as FeedComposerResult.Posted
        assertEquals(ComposerMode.NEW_MESSAGE, posted.mode)
        assertNull(posted.target)

        awaitUntil { feed.state.value.explorePaged.items.any { it.attributes.content == "Hello from the full-screen composer" } }
        val created = feed.state.value.explorePaged.items.first { it.attributes.content == "Hello from the full-screen composer" }
        assertTrue(created.attributes.isSpoiler)
        // The composer says it once; the feed, like every open thread, stays quiet.
        assertEquals("@string/${R.string.feed_composer_posted}", vm.state.value.successMessage)
        assertNull(feed.state.value.actionBanner)
        collector.cancel()
    }

    @Test
    fun editStartsFromThePostAndUpdatesItInPlace() = runBlocking {
        val kit = mockKit()
        val events = FeedComposerEvents()
        val feed = loadedFeed(kit, events)
        val target: FeedMessage = feed.state.value.explorePaged.items.first()

        val vm = composer(kit, events)
        vm.open(FeedComposerRequest(ComposerMode.EDIT, target, id = 1))
        assertEquals(target.attributes.content, vm.state.value.text)
        assertFalse(vm.state.value.hasChanges)

        vm.updateText("Edited in the new composer")
        vm.post()
        awaitUntil { feed.state.value.explorePaged.items.first { it.id == target.id }.attributes.content == "Edited in the new composer" }
        assertTrue(vm.state.value.isFinished)
        assertEquals("@string/${R.string.feed_composer_updated}", vm.state.value.successMessage)
        assertNull(feed.state.value.actionBanner)
    }

    @Test
    fun replyCountsOnTheParent() = runBlocking {
        val kit = mockKit()
        val events = FeedComposerEvents()
        val feed = loadedFeed(kit, events)
        val parent = feed.state.value.explorePaged.items.first()
        val before = parent.attributes.metrics.replyCount

        val vm = composer(kit, events)
        vm.open(FeedComposerRequest(ComposerMode.REPLY, parent, id = 1))
        vm.updateText("A reply")
        vm.post()

        awaitUntil { feed.state.value.explorePaged.items.first { it.id == parent.id }.attributes.metrics.replyCount == before + 1 }
        awaitUntil { vm.state.value.isFinished }
        assertEquals("@string/${R.string.feed_composer_reply_posted}", vm.state.value.successMessage)
        assertNull(feed.state.value.actionBanner)
    }

    @Test
    fun guestsAreStoppedBeforeAnyRequest() = runBlocking {
        val attempts = AtomicInteger(0)
        val liveKit = KurozoraKit.Builder()
            .apiEndpoint("http://127.0.0.1:1")
            .apiKey("test-key")
            .platform(object : Platform {
                override val platform = "Android"
                override val platformVersion = "14"
                override val deviceVendor = "Test"
                override val deviceModel = "UnitTest"
            })
            .isOnline {
                attempts.incrementAndGet()
                false
            }
            .consoleLogging(false)
            .maxRetries(0)
            .build()
        val guest = AccountManager(SettingsManager(InMemoryKeyValueStore()))

        val vm = composer(liveKit, accountManager = guest)
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        vm.updateText("Should not be sent")
        vm.post()
        delay(50L)

        assertNotNull(vm.state.value.errorMessage)
        assertFalse(vm.state.value.isPosting)
        assertFalse(vm.state.value.isFinished)
        assertEquals(0, attempts.get())
    }

    @Test
    fun fabFoldsWhileScrollingDownAndUnfoldsOnTheWayUp() {
        val fab = FeedComposerFabState()
        assertTrue(fab.expanded)
        fab.connection.onPreScroll(Offset(0f, -40f), NestedScrollSource.UserInput)
        assertFalse(fab.expanded)
        fab.connection.onPreScroll(Offset(0f, 4f), NestedScrollSource.UserInput)
        assertFalse(fab.expanded)
        fab.connection.onPreScroll(Offset(0f, 40f), NestedScrollSource.UserInput)
        assertTrue(fab.expanded)
    }

    @Test
    fun formattingWorksOnTheSelectionAndUndoes() {
        val vm = composer(mockKit())
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        vm.updateText("hello world")
        vm.onEditorChange(ComposerText("hello world", 6, 11))
        vm.applyFormat(ComposerFormat.Bold)

        assertEquals("hello **world**", vm.state.value.text)
        // Markers are not counted, so the counter does not move.
        assertEquals(11, vm.state.value.charCount)
        assertTrue(vm.state.value.canUndo)

        vm.undo()
        assertEquals("hello world", vm.state.value.text)
        assertTrue(vm.state.value.canRedo)
        vm.redo()
        assertEquals("hello **world**", vm.state.value.text)
    }

    @Test
    fun enterContinuesAListThroughTheViewModel() {
        val vm = composer(mockKit())
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        vm.updateText("1. one")
        vm.onEditorChange(ComposerText("1. one\n", 7))
        assertEquals("1. one\n2. ", vm.state.value.text)
        assertEquals(10, vm.state.value.value.selectionStart)
    }

    @Test
    fun theLinkDialogInsertsALinkAndRejectsOtherAddresses() {
        val vm = composer(mockKit())
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        vm.updateText("see this")
        vm.onEditorChange(ComposerText("see this", 4, 8))
        vm.openLinkDialog()
        assertEquals("this", vm.state.value.linkDraft?.label)

        vm.confirmLink("this", "javascript:alert(1)")
        assertEquals(true, vm.state.value.linkDraft?.isInvalid)
        assertEquals("see this", vm.state.value.text)

        vm.confirmLink("this", "kurozora.app")
        assertNull(vm.state.value.linkDraft)
        assertEquals("see [this](https://kurozora.app)", vm.state.value.text)
    }

    @Test
    fun aNewRequestForgetsTheLastOnesHistory() {
        val vm = composer(mockKit())
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        vm.updateText("draft")
        vm.toggleFormatBar()
        vm.setPreviewing(true)
        assertTrue(vm.state.value.canUndo)

        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 2))
        assertFalse(vm.state.value.canUndo)
        assertFalse(vm.state.value.isPreviewing)
        assertFalse(vm.state.value.isFormatBarVisible)
    }

    @Test
    fun aPickedGifGoesOnItsOwnLineAndAPostHoldsAtMostFour() {
        val vm = composer(mockKit())
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        vm.onEditorChange(ComposerText("look"))
        vm.showExpressionPanel(ExpressionTab.Gifs)

        vm.insertGif(FeedGif("https://media.tenor.com/a.gif", "https://media.tenor.com/a.gif"))
        assertEquals("look\nhttps://media.tenor.com/a.gif\n", vm.state.value.text)
        assertNull(vm.state.value.expressionTab)

        repeat(3) { vm.insertGif(FeedGif("https://media.tenor.com/${it + 2}.gif", "")) }
        val full = vm.state.value.text
        vm.insertGif(FeedGif("https://media.tenor.com/5.gif", ""))
        assertEquals(full, vm.state.value.text)
        assertEquals("@string/${R.string.feed_composer_gif_limit}(4)", vm.state.value.mediaNotice)
    }

    @Test
    fun expressionPanelInsertsOverTheSelectionAndRemembersWhatWasPicked() {
        val saved = InMemoryKeyValueStore()
        val store = RecentGlyphStore({ saved.getStringOrNull("recent") }, { saved.putString("recent", it) })
        val vm = mainDispatcherRule.track(
            FeedComposerViewModel(mockKit(), FeedComposerEvents(), charLimit = { 280 }, recentGlyphStore = store)
        )
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        vm.onEditorChange(ComposerText("hi there", 3, 8))

        vm.showExpressionPanel(ExpressionTab.Stickers)
        assertEquals(ExpressionTab.Stickers, vm.state.value.expressionTab)

        vm.insertEmoji("👋")
        assertEquals("hi 👋", vm.state.value.text)

        val heart = BundledKuroChanGlyphSource.find("kurochan-heart")!!
        vm.insertGlyph(heart)
        assertEquals("hi 👋:kurochan-heart:", vm.state.value.text)
        assertEquals(listOf(":kurochan-heart:", "👋"), vm.state.value.recentGlyphs)

        vm.insertRecent("👋")
        assertEquals("hi 👋:kurochan-heart:👋", vm.state.value.text)
        assertEquals(listOf("👋", ":kurochan-heart:"), vm.state.value.recentGlyphs)

        vm.undo()
        assertEquals("hi 👋:kurochan-heart:", vm.state.value.text)

        // A new composer for the same account starts with what was used before.
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 2))
        assertEquals(listOf("👋", ":kurochan-heart:"), vm.state.value.recentGlyphs)
        assertNull(vm.state.value.expressionTab)
    }

    @Test
    fun previewingClosesTheExpressionPanel() {
        val vm = composer(mockKit())
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        vm.showExpressionPanel(ExpressionTab.Emoji)

        vm.setPreviewing(true)
        assertNull(vm.state.value.expressionTab)

        vm.insertEmoji("🔥")
        assertEquals("🔥", vm.state.value.text)
        assertTrue(vm.state.value.recentGlyphs.isEmpty())
    }

    @Test
    fun attachedImagesBlockPostingUntilTheApiTakesThem() {
        val vm = composer(mockKit())
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        vm.updateText("look at this")
        assertTrue(vm.state.value.canPost)

        val picked = (1..5).map { ComposerMedia("content://media/picker/$it", "image/png") }
        vm.addMedia(picked)
        assertEquals(4, vm.state.value.media.size)
        assertEquals("@string/${R.string.feed_composer_media_limit}(4)", vm.state.value.mediaNotice)
        assertTrue(vm.state.value.isBlockedByMedia)
        assertFalse(vm.state.value.canPost)
        assertFalse(vm.state.value.canAttachMedia)

        vm.post()
        assertFalse(vm.state.value.isPosting)

        vm.openAltText(picked[0].uri)
        assertEquals(picked[0].uri, vm.state.value.altTextUri)
        vm.saveAltText(picked[0].uri, "a sleepy cat")
        assertEquals("a sleepy cat", vm.state.value.media[0].altText)
        assertNull(vm.state.value.altTextUri)

        picked.take(4).forEach { vm.removeMedia(it.uri) }
        assertTrue(vm.state.value.media.isEmpty())
        assertNull(vm.state.value.mediaNotice)
        assertTrue(vm.state.value.canPost)
    }

    @Test
    fun imagesCountAsChangesAndCannotBeAddedToAnEdit() = runBlocking {
        val kit = mockKit()
        val events = FeedComposerEvents()
        val message: FeedMessage = loadedFeed(kit, events).state.value.explorePaged.items.first()
        val vm = composer(kit, events)
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        assertFalse(vm.state.value.hasChanges)
        vm.addMedia(listOf(ComposerMedia("content://media/picker/1")))
        assertTrue(vm.state.value.hasChanges)

        vm.reset()
        vm.open(FeedComposerRequest(ComposerMode.EDIT, target = message, id = 2))
        assertFalse(vm.state.value.canAttachMedia)
        vm.addMedia(listOf(ComposerMedia("content://media/picker/1")))
        assertTrue(vm.state.value.media.isEmpty())
    }

    @Test
    fun aPollIsWrittenWithTheWebRulesAndBlocksPostingUntilTheApiTakesIt() {
        val vm = composer(mockKit())
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        vm.updateText("which one?")
        assertTrue(vm.state.value.canPost)

        vm.togglePoll()
        val poll = vm.state.value.poll
        assertNotNull(poll)
        assertEquals(PollDraft.DEFAULT_DURATION_MINUTES, poll!!.durationMinutes)
        assertTrue(vm.state.value.isBlockedByPoll)
        assertTrue(vm.state.value.hasChanges)
        assertFalse(vm.state.value.canPost)

        vm.updatePollOption(0, "Frieren")
        vm.updatePollOption(1, "frieren ")
        assertTrue(vm.state.value.poll!!.hasDuplicates)
        vm.updatePollOption(1, "Bocchi the Rock! Bocchi the Rock!")
        assertEquals(PollDraft.MAX_OPTION_LENGTH, vm.state.value.poll!!.options[1].length)
        assertTrue(vm.state.value.poll!!.isValid)
        vm.updatePollOption(7, "ignored")
        assertEquals(4, vm.state.value.poll!!.options.size)

        vm.setPollDuration(4320)
        assertEquals(4320, vm.state.value.poll!!.durationMinutes)
        vm.setPollDuration(5)
        assertEquals(4320, vm.state.value.poll!!.durationMinutes)

        // Still blocked: the API takes no polls, so nothing is sent without it.
        assertFalse(vm.state.value.canPost)
        vm.post()
        assertFalse(vm.state.value.isPosting)

        vm.togglePoll()
        assertNull(vm.state.value.poll)
        assertTrue(vm.state.value.canPost)
    }

    @Test
    fun aPollCannotBeAddedToAnEdit() = runBlocking {
        val kit = mockKit()
        val events = FeedComposerEvents()
        val message: FeedMessage = loadedFeed(kit, events).state.value.explorePaged.items.first()
        val vm = composer(kit, events)
        vm.open(FeedComposerRequest(ComposerMode.EDIT, target = message, id = 1))
        assertFalse(vm.state.value.canAddPoll)
        vm.togglePoll()
        assertNull(vm.state.value.poll)
    }

    private fun mentionComposer(kit: KurozoraKit) = mainDispatcherRule.track(
        FeedComposerViewModel(
            kit,
            FeedComposerEvents(),
            charLimit = { 280 },
            mentionSource = KurozoraMentionSource(kit, ItemBatchFetcher(kit)),
            mentionDebounceMs = 0L,
        )
    )

    @Test
    fun typingATagShowsSuggestionsAndPickingOneWritesItsSlug() = runBlocking {
        val vm = mentionComposer(mockKit())
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))

        vm.updateText("watching [[frier")
        assertNotNull(vm.state.value.mentionTrigger)
        awaitUntil { !vm.state.value.isSearchingMentions && vm.state.value.mentionCandidates.isNotEmpty() }
        val anime = vm.state.value.mentionCandidates.first { it.type == MentionType.Anime }

        vm.pickMention(anime)
        assertEquals("watching [[frieren]] ", vm.state.value.text)
        assertNull(vm.state.value.mentionTrigger)
        assertEquals(listOf(MentionRef(MentionType.Anime, anime.id, "frieren")), vm.state.value.activeMentions)
        // The API does not take the mentions list yet, so the tag goes out as text and the composer says so.
        assertTrue(vm.state.value.hasUnlinkedMentions)
        assertTrue(vm.state.value.canPost)

        vm.updateText("watching ")
        assertFalse(vm.state.value.hasUnlinkedMentions)
    }

    @Test
    fun aKindTabNarrowsCatalogSuggestionsAndANewTagStartsOnAll() = runBlocking {
        val vm = mentionComposer(mockKit())
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))

        vm.updateText("[[frieren")
        awaitUntil { !vm.state.value.isSearchingMentions && vm.state.value.mentionCandidates.isNotEmpty() }
        assertNull(vm.state.value.mentionFilter)

        vm.setMentionFilter(MentionType.Anime)
        assertEquals(MentionType.Anime, vm.state.value.mentionFilter)
        awaitUntil { !vm.state.value.isSearchingMentions }
        assertTrue(vm.state.value.mentionCandidates.isNotEmpty())
        assertTrue(vm.state.value.mentionCandidates.all { it.type == MentionType.Anime })

        // Typing on in the same tag keeps the tab.
        vm.updateText("[[frieren ")
        assertEquals(MentionType.Anime, vm.state.value.mentionFilter)

        vm.updateText("[[frieren done @kiri")
        assertNull(vm.state.value.mentionFilter)
        // Users have no tabs.
        vm.setMentionFilter(MentionType.Anime)
        assertNull(vm.state.value.mentionFilter)
    }

    @Test
    fun suggestionsFollowTheKeysAndStayClosedOnceDismissed() = runBlocking {
        val vm = mentionComposer(mockKit())
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))

        vm.updateText("[[frieren")
        awaitUntil { !vm.state.value.isSearchingMentions && vm.state.value.mentionCandidates.size >= 2 }
        val count = vm.state.value.mentionCandidates.size
        assertTrue(vm.moveMentionSelection(-1))
        assertEquals(count - 1, vm.state.value.mentionActiveIndex)
        assertTrue(vm.moveMentionSelection(1))
        assertEquals(0, vm.state.value.mentionActiveIndex)

        assertTrue(vm.dismissMentions())
        assertNull(vm.state.value.mentionTrigger)
        vm.updateText("[[frieren ")
        assertNull(vm.state.value.mentionTrigger)
        assertFalse(vm.pickActiveMention())

        vm.updateText("[[frieren @luf")
        assertNotNull(vm.state.value.mentionTrigger)
        awaitUntil { !vm.state.value.isSearchingMentions && vm.state.value.mentionCandidates.isNotEmpty() }
        assertTrue(vm.pickActiveMention())
        assertEquals("[[frieren @luffy ", vm.state.value.text)
        assertTrue(vm.state.value.mentions.isEmpty())

        vm.updateText("#anime")
        assertNull(vm.state.value.mentionTrigger)
    }

    /** Drafts kept in memory under [scope], like the app's per-account preferences. */
    private class MemoryDrafts {
        var raw: String? = null
        var scope = "user_1"
        val store = FeedDraftStore({ raw }, { raw = it }, scope = { scope })
    }

    private fun draftComposer(kit: KurozoraKit, drafts: MemoryDrafts, delayMs: Long = 0L) = mainDispatcherRule.track(
        FeedComposerViewModel(kit, FeedComposerEvents(), charLimit = { 280 }, draftStore = drafts.store, draftSaveDelayMs = delayMs)
    )

    @Test
    fun aDraftIsSavedAsYouTypeAndOpensAgainNextTime() = runBlocking {
        val drafts = MemoryDrafts()
        val vm = draftComposer(mockKit(), drafts)
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        assertTrue(vm.state.value.canSaveDraft)
        vm.updateText("half a thought")
        vm.toggleSpoiler()
        vm.togglePoll()
        vm.updatePollOption(0, "Fern")
        awaitUntil { drafts.store.get(FeedDraftSlot.NEW_POST)?.pollOptions?.first() == "Fern" }
        vm.reset()

        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 2))
        val state = vm.state.value
        assertEquals("half a thought", state.text)
        assertTrue(state.isSpoiler)
        assertEquals("Fern", state.poll?.options?.first())
        assertTrue(state.isDraftRestored)
        assertFalse(state.hasChanges)

        vm.updateText("half a thought, finished")
        assertFalse(vm.state.value.isDraftRestored)
    }

    @Test
    fun discardingOrPostingRemovesTheDraft() = runBlocking {
        val drafts = MemoryDrafts()
        val vm = draftComposer(mockKit(), drafts)
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        vm.updateText("not this")
        vm.keepDraft()
        assertEquals("not this", drafts.store.get(FeedDraftSlot.NEW_POST)?.text)
        vm.discardDraft()
        assertNull(drafts.store.get(FeedDraftSlot.NEW_POST))
        vm.reset()

        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 2))
        vm.updateText("posting this")
        vm.keepDraft()
        vm.post()
        awaitUntil { vm.state.value.isFinished }
        assertNull(drafts.store.get(FeedDraftSlot.NEW_POST))
    }

    @Test
    fun repliesKeepTheirOwnDraftAndEditsKeepNone() = runBlocking {
        val kit = mockKit()
        val drafts = MemoryDrafts()
        val message: FeedMessage = loadedFeed(kit, FeedComposerEvents()).state.value.explorePaged.items.first()
        val vm = draftComposer(kit, drafts)

        vm.open(FeedComposerRequest(ComposerMode.REPLY, target = message, id = 1))
        vm.updateText("my reply")
        vm.keepDraft()
        vm.reset()
        assertEquals("my reply", drafts.store.get(FeedDraftSlot.reply(message.id))?.text)

        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 2))
        assertEquals("", vm.state.value.text)
        vm.reset()
        vm.open(FeedComposerRequest(ComposerMode.QUOTE, target = message, id = 3))
        assertEquals("", vm.state.value.text)
        vm.reset()

        vm.open(FeedComposerRequest(ComposerMode.EDIT, target = message, id = 4))
        assertFalse(vm.state.value.canSaveDraft)
        vm.updateText("edited")
        vm.reset()
        assertNull(drafts.store.get(FeedDraftSlot.NEW_POST))
    }

    @Test
    fun aDraftNeverMovesToAnotherAccountAndPendingChangesAreSavedOnClose() = runBlocking {
        val drafts = MemoryDrafts()
        val vm = draftComposer(mockKit(), drafts, delayMs = 60_000L)
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        vm.updateText("first account")
        vm.reset()
        assertEquals("first account", drafts.store.get(FeedDraftSlot.NEW_POST)?.text)

        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 2))
        vm.updateText("")
        vm.reset()
        assertNull(drafts.store.get(FeedDraftSlot.NEW_POST))

        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 3))
        vm.updateText("typed before the switch")
        drafts.scope = "user_2"
        vm.keepDraft()
        assertNull(drafts.raw)
    }

    @Test
    fun clearingARestoredDraftStartsOverAndUndoBringsItBack() = runBlocking {
        val drafts = MemoryDrafts()
        drafts.store.save(FeedDraftSlot.NEW_POST, FeedDraft("saved earlier", isNSFW = true))
        val vm = draftComposer(mockKit(), drafts, delayMs = 60_000L)
        vm.open(FeedComposerRequest(ComposerMode.NEW_MESSAGE, id = 1))
        assertTrue(vm.state.value.isDraftRestored)

        vm.clearRestoredDraft()
        assertEquals("", vm.state.value.text)
        assertFalse(vm.state.value.isNSFW)
        assertFalse(vm.state.value.isDraftRestored)
        assertNull(drafts.store.get(FeedDraftSlot.NEW_POST))

        vm.undo()
        assertEquals("saved earlier", vm.state.value.text)
    }
}
