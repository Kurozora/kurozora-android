package app.kurozora.core.feed

import app.kurozora.core.feed.drafts.FeedDraft
import app.kurozora.core.feed.drafts.FeedDraftSlot
import app.kurozora.core.feed.persistence.FeedLegacyPrefsMigrator
import app.kurozora.core.feed.persistence.RoomFeedSnapshotCache
import app.kurozora.core.local.db.InMemoryLocalDatabaseGateway
import app.kurozora.core.local.db.LocalFeedBookmarkEntity
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kurozorakit.data.models.feed.message.FeedMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomFeedPersistenceTest {

    @Test
    fun snapshotCacheIsolatesAccountsCapsRowsAndClearsOnSignOut() = runTest {
        val gateway = InMemoryLocalDatabaseGateway()
        val cache = RoomFeedSnapshotCache(gateway, maxPerTab = 2, clock = { 1000L })

        val messages = (1..3).map {
            FeedMessage(id = "$it", attributes = FeedMessage.Attributes(content = "msg $it"))
        }
        cache.save("u1", "for-you", messages, nextCursor = "cursor-1")
        cache.save("u2", "for-you", listOf(messages.last()), nextCursor = "cursor-2")

        val u1 = cache.load("u1", "for-you")!!
        assertEquals(listOf("1", "2"), u1.items.map { it.id })
        assertEquals("cursor-1", u1.nextCursor)
        assertEquals(listOf("3"), cache.load("u2", "for-you")!!.items.map { it.id })

        gateway.upsertFeedBookmark(LocalFeedBookmarkEntity("u1", "1", "{}", 1000L))
        gateway.clearAllDataForAccount("u1")
        assertNull(cache.load("u1", "for-you"))
        assertTrue(gateway.getFeedBookmarks("u1").isEmpty())
        assertEquals(listOf("3"), cache.load("u2", "for-you")!!.items.map { it.id })
    }

    @Test
    fun legacyPrefsMigratorTransfersDraftsGifsAndRecentsIdempotently() = runTest {
        val gateway = InMemoryLocalDatabaseGateway()
        val kv = InMemoryKeyValueStore()
        val settings = SettingsManager(kv, kv)
        val json = Json
        settings.setFeedDrafts(
            json.encodeToString(
                MapSerializer(String.serializer(), FeedDraft.serializer()),
                mapOf(FeedDraftSlot.NEW_POST to FeedDraft(text = "hello draft", isSpoiler = true)),
            )
        )
        settings.setFeedFavoriteGifs("""[{"url":"https://tenor.com/a","previewUrl":"https://media.tenor.com/a.gif"}]""")
        settings.setFeedRecentGlyphs(json.encodeToString(ListSerializer(String.serializer()), listOf(":kurochan-heart:", "🔥")))

        val migrator = FeedLegacyPrefsMigrator(gateway, settings, clock = { 5000L })
        migrator.migrateActiveScope("u1")
        migrator.migrateActiveScope("u1")

        assertEquals("hello draft", gateway.getFeedDraft("u1", FeedDraftSlot.NEW_POST)?.text)
        assertEquals(true, gateway.getFeedDraft("u1", FeedDraftSlot.NEW_POST)?.isSpoiler)
        assertEquals(listOf("https://tenor.com/a"), gateway.getFeedFavoriteGifs("u1").map { it.url })
        assertEquals(listOf(":kurochan-heart:", "🔥"), gateway.getFeedRecentGlyphs("u1").map { it.entry })
        assertNull(settings.getFeedDrafts())
    }
}
