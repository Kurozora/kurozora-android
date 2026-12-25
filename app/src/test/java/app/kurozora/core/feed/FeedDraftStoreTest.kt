package app.kurozora.core.feed

import app.kurozora.core.feed.drafts.DraftMention
import app.kurozora.core.feed.drafts.FeedDraft
import app.kurozora.core.feed.drafts.FeedDraftSlot
import app.kurozora.core.feed.drafts.FeedDraftStore
import app.kurozora.core.feed.mentions.MentionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedDraftStoreTest {

    private var raw: String? = null
    private var now = 0L
    private fun store(limit: Int = FeedDraftStore.DEFAULT_LIMIT) =
        FeedDraftStore({ raw }, { raw = it }, scope = { "user_1" }, clock = { ++now }, limit = limit)

    @Test
    fun eachSlotKeepsItsOwnDraftWithFlagsPollAndTags() {
        val store = store()
        val draft = FeedDraft(
            text = "[[frieren]] hangisi?",
            isSpoiler = true,
            pollOptions = listOf("Fern", "Stark", "", ""),
            pollDurationMinutes = 4320,
            mentions = listOf(DraftMention(MentionType.Anime, "2", "frieren")),
        )
        store.save(FeedDraftSlot.NEW_POST, draft)
        store.save(FeedDraftSlot.reply("42"), FeedDraft("a reply"))

        assertEquals(draft.copy(savedAtMillis = 1), store.get(FeedDraftSlot.NEW_POST))
        assertEquals("a reply", store.get(FeedDraftSlot.reply("42"))?.text)
        assertNull(store.get(FeedDraftSlot.quote("42")))
    }

    @Test
    fun anEmptyDraftRemovesTheSlotAndTheLastOneRemovesTheKey() {
        val store = store()
        store.save(FeedDraftSlot.NEW_POST, FeedDraft("hello"))
        store.save(FeedDraftSlot.NEW_POST, FeedDraft("   "))
        assertNull(store.get(FeedDraftSlot.NEW_POST))
        assertNull(raw)

        store.save(FeedDraftSlot.NEW_POST, FeedDraft("", pollOptions = List(4) { "" }))
        assertEquals("", store.get(FeedDraftSlot.NEW_POST)?.text)
        store.remove(FeedDraftSlot.NEW_POST)
        assertNull(raw)
    }

    @Test
    fun onlyTheNewestDraftsAreKeptAndBrokenDataIsIgnored() {
        val store = store(limit = 2)
        store.save(FeedDraftSlot.reply("1"), FeedDraft("one"))
        store.save(FeedDraftSlot.reply("2"), FeedDraft("two"))
        store.save(FeedDraftSlot.reply("3"), FeedDraft("three"))
        assertNull(store.get(FeedDraftSlot.reply("1")))
        assertEquals("three", store.get(FeedDraftSlot.reply("3"))?.text)

        raw = "{not json"
        assertNull(store.get(FeedDraftSlot.reply("3")))
        store.save(FeedDraftSlot.NEW_POST, FeedDraft("fresh"))
        assertEquals("fresh", store.get(FeedDraftSlot.NEW_POST)?.text)
    }
}
