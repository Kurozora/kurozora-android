package app.kurozora.core.feed

import app.kurozora.core.feed.editing.ComposerText
import app.kurozora.core.feed.mentions.KurozoraMentionSource
import app.kurozora.core.feed.mentions.MentionCandidate
import app.kurozora.core.feed.mentions.MentionInsertion
import app.kurozora.core.feed.mentions.MentionRef
import app.kurozora.core.feed.mentions.MentionTriggerDetector
import app.kurozora.core.feed.mentions.MentionTriggerKind
import app.kurozora.core.feed.mentions.MentionType
import app.kurozora.core.items.ItemBatchFetcher
import kotlinx.coroutines.runBlocking
import kurozorakit.core.KurozoraKit
import kurozorakit.shared.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MentionInsertionTest {

    private val frieren = MentionCandidate(MentionType.Anime, "2", "frieren", "Frieren: Beyond Journey's End")
    private val luffy = MentionCandidate(MentionType.User, "7", "luffy", "Monkey D. Luffy")

    private fun at(text: String, caret: Int = text.length) =
        ComposerText(text, caret, caret) to MentionTriggerDetector.detect(text, caret)!!

    @Test
    fun aPickReplacesTheQueryWithTheSlugAsTheWebDoes() {
        val (value, trigger) = at("watch [[frie")
        val result = MentionInsertion.insert(value, trigger, frieren)
        assertEquals("watch [[frieren]] ", result.text)
        assertEquals(result.text.length, result.selectionStart)

        val (user, userTrigger) = at("hi @luf")
        assertEquals("hi @luffy ", MentionInsertion.insert(user, userTrigger, luffy).text)

        val (book, bookTrigger) = at("『frie")
        assertEquals("『frieren』 ", MentionInsertion.insert(book, bookTrigger, frieren).text)
    }

    @Test
    fun aCloserOrSpaceAlreadyTypedIsNotDoubled() {
        val (value, trigger) = at("[[frie]] is great", caret = 6)
        assertEquals("[[frieren]] is great", MentionInsertion.insert(value, trigger, frieren).text)
    }

    @Test
    fun onlyCatalogTagsAreKeptAndOnlyWhileTheyAreInTheText() {
        val (_, catalog) = at("[[frie")
        val (_, user) = at("@luf")
        var refs = MentionInsertion.remember(emptyList(), catalog, frieren)
        refs = MentionInsertion.remember(refs, catalog, frieren)
        refs = MentionInsertion.remember(refs, user, luffy)
        assertEquals(listOf(MentionRef(MentionType.Anime, "2", "frieren")), refs)

        assertEquals(refs, MentionInsertion.active(refs, "so good 《frieren》"))
        assertTrue(MentionInsertion.active(refs, "so good [[frier").isEmpty())
    }

    @Test
    fun kindsTakeTurnsUpToTheLimit() {
        fun c(type: MentionType, id: String) = MentionCandidate(type, id, "s$id", "t$id")
        val anime = listOf(c(MentionType.Anime, "1"), c(MentionType.Anime, "2"), c(MentionType.Anime, "3"))
        val games = listOf(c(MentionType.Game, "4"))
        val people = listOf(c(MentionType.Person, "5"), c(MentionType.Person, "6"))
        val result = MentionInsertion.interleave(listOf(anime, games, people), limit = 5)
        assertEquals(listOf("1", "4", "5", "2", "6"), result.map { it.id })
    }

    @Test
    fun suggestionsComeFromTheAppSearchWithSlugs() = runBlocking {
        val kit = KurozoraKit.mock()
        val source = KurozoraMentionSource(kit, ItemBatchFetcher(kit))

        val catalog = (source.search(MentionTriggerKind.Catalog, "frieren") as Result.Success).data
        assertTrue(catalog.any { it.type == MentionType.Anime && it.slug == "frieren" })
        assertTrue(catalog.any { it.type == MentionType.Character && it.slug == "frieren" })

        val users = (source.search(MentionTriggerKind.User, "luff") as Result.Success).data
        assertTrue(users.any { it.type == MentionType.User && it.slug == "luffy" })

        assertTrue((source.search(MentionTriggerKind.Hashtag, "anime") as Result.Success).data.isEmpty())
    }
}
