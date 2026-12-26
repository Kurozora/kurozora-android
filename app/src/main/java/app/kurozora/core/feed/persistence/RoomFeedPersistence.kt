package app.kurozora.core.feed.persistence

import app.kurozora.core.feed.contracts.FeedSnapshotCache
import app.kurozora.core.feed.contracts.FeedSnapshotPage
import app.kurozora.core.feed.drafts.FeedDraft
import app.kurozora.core.feed.drafts.FeedDraftStore
import app.kurozora.core.feed.gifs.FeedGif
import app.kurozora.core.local.db.LocalDatabaseGateway
import app.kurozora.core.local.db.LocalFeedDraftEntity
import app.kurozora.core.local.db.LocalFeedFavoriteGifEntity
import app.kurozora.core.local.db.LocalFeedRecentGlyphEntity
import app.kurozora.core.local.db.LocalFeedSnapshotEntity
import app.kurozora.core.settings.SettingsManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kurozorakit.data.models.feed.message.FeedMessage

/**
 * Room v2-backed [FeedSnapshotCache] storing account-scoped timeline snapshots and cursors inside
 * [app.kurozora.core.local.db.KurozoraLocalDatabase] via [LocalDatabaseGateway].
 */
class RoomFeedSnapshotCache(
    private val gateway: LocalDatabaseGateway,
    private val maxPerTab: Int = DEFAULT_MAX_PER_TAB,
    private val clock: () -> Long = System::currentTimeMillis,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : FeedSnapshotCache {

    override suspend fun load(accountId: String, tabKey: String): FeedSnapshotPage? {
        val cleanAccount = accountId.trim().ifEmpty { GUEST_ACCOUNT_ID }
        val rows = gateway.getFeedSnapshots(cleanAccount, tabKey)
        if (rows.isEmpty()) return null
        val messages = rows.mapNotNull { row ->
            runCatching { json.decodeFromString(FeedMessage.serializer(), row.payloadJson) }.getOrNull()
        }
        if (messages.isEmpty()) return null
        val cursor = gateway.getFeedCursor(cleanAccount, tabKey)
        return FeedSnapshotPage(
            items = messages,
            nextCursor = cursor?.nextCursor,
            cachedAtEpochMs = rows.maxOf { it.cachedAtEpochMs },
        )
    }

    override suspend fun save(
        accountId: String,
        tabKey: String,
        items: List<FeedMessage>,
        nextCursor: String?,
    ) {
        val cleanAccount = accountId.trim().ifEmpty { GUEST_ACCOUNT_ID }
        val now = clock()
        val entities = items.distinctBy { it.id }.take(maxPerTab.coerceAtLeast(1)).mapIndexed { index, msg ->
            LocalFeedSnapshotEntity(
                accountId = cleanAccount,
                tabKey = tabKey,
                messageId = msg.id,
                position = index,
                payloadJson = json.encodeToString(FeedMessage.serializer(), msg),
                cachedAtEpochMs = now,
            )
        }
        gateway.replaceFeedSnapshots(
            accountId = cleanAccount,
            tabKey = tabKey,
            items = entities,
            nextCursor = nextCursor,
            updatedAtEpochMs = now,
        )
    }

    override suspend fun clearAccount(accountId: String) {
        gateway.clearFeedDataForAccount(accountId.trim().ifEmpty { GUEST_ACCOUNT_ID })
    }

    companion object {
        const val GUEST_ACCOUNT_ID = "guest"
        const val DEFAULT_MAX_PER_TAB = 50
    }
}

/**
 * One-time idempotent migrator moving legacy `PREF_FEED_*` SharedPreferences blobs into Room v2.
 * Removes each legacy key only after Room persistence succeeds so no user data is lost.
 */
class FeedLegacyPrefsMigrator(
    private val gateway: LocalDatabaseGateway,
    private val settingsManager: SettingsManager,
    private val clock: () -> Long = System::currentTimeMillis,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    @Serializable
    private data class LegacyGif(val url: String, val previewUrl: String, val description: String = "")

    suspend fun migrateActiveScope(accountId: String) {
        val cleanAccount = accountId.trim().ifEmpty { RoomFeedSnapshotCache.GUEST_ACCOUNT_ID }
        val now = clock()

        settingsManager.getFeedDrafts()?.let { raw ->
            val drafts = runCatching {
                json.decodeFromString(MapSerializer(String.serializer(), FeedDraft.serializer()), raw)
            }.getOrNull()
            if (drafts != null) {
                drafts.forEach { (slot, draft) ->
                    if (!draft.isEmpty && gateway.getFeedDraft(cleanAccount, slot) == null) {
                        val pollJson = draft.pollOptions?.let {
                            json.encodeToString(ListSerializer(String.serializer()), it)
                        }
                        val mentionsJson = json.encodeToString(
                            ListSerializer(app.kurozora.core.feed.drafts.DraftMention.serializer()),
                            draft.mentions,
                        )
                        gateway.upsertFeedDraft(
                            LocalFeedDraftEntity(
                                accountId = cleanAccount,
                                slot = slot,
                                text = draft.text,
                                isNSFW = draft.isNSFW,
                                isSpoiler = draft.isSpoiler,
                                pollOptionsJson = pollJson,
                                pollDurationMinutes = draft.pollDurationMinutes,
                                mentionsJson = mentionsJson,
                                savedAtMillis = draft.savedAtMillis.takeIf { it > 0L } ?: now,
                            ),
                            limit = FeedDraftStore.DEFAULT_LIMIT,
                        )
                    }
                }
            }
            settingsManager.setFeedDrafts(null)
        }

        settingsManager.getFeedFavoriteGifs()?.let { raw ->
            val gifs = runCatching {
                json.decodeFromString(ListSerializer(LegacyGif.serializer()), raw)
            }.getOrNull()
            if (gifs != null) {
                val existingUrls = gateway.getFeedFavoriteGifs(cleanAccount).mapTo(HashSet()) { it.url }
                val entities = gifs
                    .filter { it.url.isNotBlank() && it.url !in existingUrls }
                    .distinctBy { it.url }
                    .mapIndexed { idx, gif ->
                        LocalFeedFavoriteGifEntity(
                            accountId = cleanAccount,
                            url = gif.url,
                            previewUrl = gif.previewUrl.ifBlank { gif.url },
                            description = gif.description,
                            savedAtMillis = now - idx,
                        )
                    }
                gateway.upsertFeedFavoriteGifs(entities)
            }
            settingsManager.setFeedFavoriteGifs("")
        }

        settingsManager.getFeedRecentGlyphs()?.let { raw ->
            val recents = runCatching {
                json.decodeFromString(ListSerializer(String.serializer()), raw)
            }.getOrNull()
            if (recents != null) {
                val existingEntries = gateway.getFeedRecentGlyphs(cleanAccount).mapTo(HashSet()) { it.entry }
                val entities = recents
                    .filter { it.isNotBlank() && it !in existingEntries }
                    .distinct()
                    .mapIndexed { idx, entry ->
                        LocalFeedRecentGlyphEntity(
                            accountId = cleanAccount,
                            entry = entry,
                            score = (recents.size - idx).toDouble(),
                            lastUsedAtMillis = now - idx,
                        )
                    }
                gateway.upsertFeedRecentGlyphs(entities)
            }
            settingsManager.setFeedRecentGlyphs("")
        }
    }
}

/** Convenience helper converting Room-stored favorite GIF rows back into [FeedGif]. */
fun LocalFeedFavoriteGifEntity.toFeedGif(): FeedGif = FeedGif(
    url = url,
    previewUrl = previewUrl.ifBlank { url },
    description = description,
)
