package app.kurozora

import app.kurozora.core.local.db.InMemoryLocalDatabaseGateway
import app.kurozora.core.local.db.LibraryJoinedItem
import app.kurozora.core.local.db.LocalEpisodeSnapshotEntity
import app.kurozora.core.local.db.LocalLibraryEntryEntity
import app.kurozora.core.local.db.LocalNoteEntity
import app.kurozora.core.local.db.LocalOutboxOperationEntity
import app.kurozora.core.local.db.LocalReviewEntity
import app.kurozora.core.local.db.LocalSyncCursorEntity
import app.kurozora.core.local.db.LocalTrackableEntity
import app.kurozora.core.local.db.LocalWatchedEpisodeEntity
import app.kurozora.core.local.db.RemoteEntryKey
import app.kurozora.core.local.db.TrackableKey
import app.kurozora.core.local.search.LibrarySearchEngine
import app.kurozora.core.local.store.LibraryStore
import app.kurozora.core.local.store.WatchedEpisodesStore
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.ReviewRecommendation
import kurozorakit.data.models.country.Country
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.library.LibrarySyncEntry
import kurozorakit.data.models.library.LibrarySyncReview
import kurozorakit.data.models.library.LibrarySyncTrackable
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.media.Media
import kurozorakit.data.models.media.MediaStat
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.show.attributes.AiringStatus
import kurozorakit.data.models.show.attributes.MediaType
import kurozorakit.data.models.show.attributes.TVRating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class KurozoraLocalStoreTest {

    private val showsKind = KKLibrary.Kind.SHOWS.value
    private val litKind = KKLibrary.Kind.LITERATURES.value
    private val gamesKind = KKLibrary.Kind.GAMES.value

    private fun trackable(
        id: String,
        title: String,
        kindRaw: Int = showsKind,
        mediaTypeName: String? = "TV",
        popularityRank: Int? = null,
        publicRating: Double? = null,
        startedAtEpoch: Long? = null,
        tagline: String? = null,
        studioName: String? = null,
        genres: List<String> = emptyList(),
    ): LocalTrackableEntity = LocalTrackableEntity(
        kindRaw = kindRaw,
        trackableId = id,
        slug = title.lowercase().replace(" ", "-"),
        title = title,
        sortTitle = LocalTrackableEntity.normalizedSortTitle(title),
        tagline = tagline,
        mediaTypeName = mediaTypeName,
        popularityRank = popularityRank,
        publicRating = publicRating,
        startedAtEpoch = startedAtEpoch,
        studioName = studioName,
        genresJson = LocalTrackableEntity.encodeGenres(genres),
        updatedAtEpoch = 1000L,
    )

    private fun entry(
        accountId: String,
        remoteId: String,
        trackableId: String,
        kindRaw: Int = showsKind,
        status: Int = KKLibrary.Status.INPROGRESS.value,
        isFavorited: Boolean = false,
        isReminded: Boolean = false,
        isHidden: Boolean = false,
        rewatchCount: Int = 0,
        updatedAtEpoch: Long = 1000L,
    ): LocalLibraryEntryEntity = LocalLibraryEntryEntity(
        accountId = accountId,
        kindRaw = kindRaw,
        remoteId = remoteId,
        trackableId = trackableId,
        status = status,
        isFavorited = isFavorited,
        isReminded = isReminded,
        isHidden = isHidden,
        rewatchCount = rewatchCount,
        createdAtEpoch = 500L,
        updatedAtEpoch = updatedAtEpoch,
    )

    // -------------------------------------------------------------------------
    // 1. applySyncRoundTransaction — Dirty-Row Protection & Placeholder Replacement
    // -------------------------------------------------------------------------

    @Test
    fun applySyncRoundTransaction_protectsDirtyEntriesAndReviewsFromOverwriteOrTombstone() = runTest {
        val gateway = InMemoryLocalDatabaseGateway()
        val acc = "acc_1"
        val dirtyKey = TrackableKey(showsKind, "10")
        val cleanKey = TrackableKey(showsKind, "20")
        val dirtyTombstonedKey = TrackableKey(showsKind, "30")

        // Seed existing local optimistic state for dirty rows + a clean placeholder row
        gateway.upsertEntry(
            entry(acc, "srv-10", "10", status = KKLibrary.Status.COMPLETED.value, isFavorited = true, updatedAtEpoch = 2000L)
        )
        gateway.upsertReview(
            LocalReviewEntity(acc, showsKind, "10", remoteId = "rev-10", score = 5.0, description = "Local draft", updatedAtEpoch = 2000L)
        )
        gateway.upsertEntry(
            entry(acc, "local-uuid-20", "20", status = KKLibrary.Status.PLANNING.value, updatedAtEpoch = 1000L)
        )
        gateway.upsertEntry(
            entry(acc, "srv-30", "30", status = KKLibrary.Status.INPROGRESS.value, updatedAtEpoch = 2000L)
        )
        gateway.upsertReview(
            LocalReviewEntity(acc, showsKind, "30", remoteId = "rev-30", score = 4.5, updatedAtEpoch = 2000L)
        )

        val protected = setOf(dirtyKey, dirtyTombstonedKey)

        // Server tries to overwrite dirty #10, tombstone dirty #30, and deliver server row for clean #20
        gateway.applySyncRoundTransaction(
            accountId = acc,
            trackables = listOf(
                trackable("10", "Dirty Show Updated Catalog"),
                trackable("20", "Clean Show"),
            ),
            upsertEntries = listOf(
                entry(acc, "srv-10", "10", status = KKLibrary.Status.DROPPED.value, isFavorited = false, updatedAtEpoch = 1500L),
                entry(acc, "srv-20", "20", status = KKLibrary.Status.INPROGRESS.value, updatedAtEpoch = 1500L),
            ),
            tombstoneRemoteKeys = listOf(RemoteEntryKey(showsKind, "srv-30")),
            tombstoneTrackableKeys = listOf(dirtyTombstonedKey),
            upsertReviews = listOf(
                LocalReviewEntity(acc, showsKind, "10", remoteId = "rev-10", score = 1.0, description = "Stale server review", updatedAtEpoch = 1500L),
                LocalReviewEntity(acc, showsKind, "20", remoteId = "rev-20", score = 4.0, updatedAtEpoch = 1500L),
            ),
            deleteReviewKeys = listOf(dirtyTombstonedKey),
            episodeSnapshots = listOf(
                LocalEpisodeSnapshotEntity(acc, "ep-1", "20", seasonNumber = 1, number = 5, numberTotal = 5, startedAtEpoch = 9000L)
            ),
            cursors = listOf(
                LocalSyncCursorEntity(acc, LocalSyncCursorEntity.STREAM_ENTRIES, cursorUpdatedAt = "2026-01-01", cursorId = "srv-20", syncedAtEpoch = 3000L, lastServerStateVersion = 7L)
            ),
            protectedTrackables = protected,
        )

        // Dirty #10 entry & review MUST remain untouched
        val e10 = gateway.getEntry(acc, showsKind, "10")
        assertNotNull(e10)
        assertEquals(KKLibrary.Status.COMPLETED.value, e10!!.status)
        assertTrue(e10.isFavorited)
        val r10 = gateway.getReviewsForAccount(acc).first { it.trackableId == "10" }
        assertEquals(5.0, r10.score, 0.001)
        assertEquals("Local draft", r10.description)

        // Shared catalog trackable metadata for #10 SHOULD still refresh
        val t10 = gateway.getTrackables(listOf(dirtyKey))[dirtyKey]
        assertEquals("Dirty Show Updated Catalog", t10?.title)

        // Dirty #30 MUST survive both remote-key and trackable-key tombstones + review deletion
        assertNotNull(gateway.getEntry(acc, showsKind, "30"))
        assertTrue(gateway.getReviewsForAccount(acc).any { it.trackableId == "30" && it.score == 4.5 })

        // Clean #20 local placeholder MUST be replaced cleanly with server entry "srv-20"
        val entriesFor20 = gateway.getEntriesForAccount(acc).filter { it.trackableId == "20" }
        assertEquals(1, entriesFor20.size)
        assertEquals("srv-20", entriesFor20.single().remoteId)
        assertFalse(entriesFor20.single().isLocalPlaceholder)
        assertEquals(KKLibrary.Status.INPROGRESS.value, entriesFor20.single().status)

        // Snapshots and cursor metadata persisted atomically
        assertEquals(1, gateway.getEpisodeSnapshots(acc).size)
        assertEquals(3000L, gateway.getLastSyncedAtEpoch(acc))
        assertEquals(7L, gateway.getLastServerStateVersion(acc))
        assertNotNull(gateway.getTrackables(listOf(cleanKey))[cleanKey])
    }

    // -------------------------------------------------------------------------
    // 2. Tombstone Cleanup Removes Both remoteId AND "local-*" Placeholders
    // -------------------------------------------------------------------------

    @Test
    fun applySyncRoundTransaction_tombstoneRemovesBothRemoteAndLocalPlaceholders() = runTest {
        val gateway = InMemoryLocalDatabaseGateway()
        val acc = "acc_1"

        // Case A: trackable tombstone removes both server row and local placeholder for trackable "100"
        gateway.upsertEntry(entry(acc, "srv-100", "100"))
        gateway.upsertEntry(entry(acc, "local-abc-100", "100"))

        // Case B: remote tombstone for "srv-200" also cleans up coexisting local placeholder for trackable "200"
        gateway.upsertEntry(entry(acc, "srv-200", "200"))
        gateway.upsertEntry(entry(acc, "local-abc-200", "200"))

        // Case C: pure local placeholder with trackable tombstone for "300"
        gateway.upsertEntry(entry(acc, "local-abc-300", "300"))

        gateway.applySyncRoundTransaction(
            accountId = acc,
            trackables = emptyList(),
            upsertEntries = emptyList(),
            tombstoneRemoteKeys = listOf(RemoteEntryKey(showsKind, "srv-200")),
            tombstoneTrackableKeys = listOf(
                TrackableKey(showsKind, "100"),
                TrackableKey(showsKind, "300"),
            ),
            upsertReviews = emptyList(),
            deleteReviewKeys = emptyList(),
            episodeSnapshots = null,
            cursors = emptyList(),
            protectedTrackables = emptySet(),
        )

        assertTrue(gateway.getEntriesForAccount(acc).isEmpty())
    }

    // -------------------------------------------------------------------------
    // 3. sweepEntries Cross-Kind Safety
    // -------------------------------------------------------------------------

    @Test
    fun sweepEntries_enforcesCrossKindIsolationAndProtectsDirtyRows() = runTest {
        val gateway = InMemoryLocalDatabaseGateway()
        val acc = "acc_1"

        // Same numeric IDs "42" and remoteId "42" across Anime (0) and Manga (1)!
        gateway.upsertEntry(entry(acc, remoteId = "42", trackableId = "42", kindRaw = showsKind))
        gateway.upsertEntry(entry(acc, remoteId = "42", trackableId = "42", kindRaw = litKind))
        // Protected local placeholder for Game "42"
        gateway.upsertEntry(entry(acc, remoteId = "local-game-42", trackableId = "42", kindRaw = gamesKind))
        // Unprotected stale local placeholder for Show "99"
        gateway.upsertEntry(entry(acc, remoteId = "local-stale-99", trackableId = "99", kindRaw = showsKind))

        // Only Anime remoteId "42" was seen on server; only Game trackable "42" is protected.
        // Manga "42" MUST be swept even though Anime "42" shares both remoteId and trackableId!
        val swept = gateway.sweepEntries(
            accountId = acc,
            seenRemoteKeys = setOf(RemoteEntryKey(showsKind, "42")),
            protectedTrackables = setOf(
                TrackableKey(showsKind, "42"),
                TrackableKey(gamesKind, "42"),
            ),
        )

        assertEquals(2, swept) // Manga "42" + stale Show "99"
        assertNotNull("Anime 42 must be kept", gateway.getEntry(acc, showsKind, "42"))
        assertNull("Manga 42 must be swept without cross-kind collision", gateway.getEntry(acc, litKind, "42"))
        assertNotNull("Protected local Game 42 must survive sweep", gateway.getEntry(acc, gamesKind, "42"))
        assertNull("Unprotected stale Show 99 must be swept", gateway.getEntry(acc, showsKind, "99"))
    }

    // -------------------------------------------------------------------------
    // 4. Multi-Account Isolation & Orphan Trackable Pruning
    // -------------------------------------------------------------------------

    @Test
    fun clearAccount_isolatesAccountsPreservesSharedTrackablesAndPrunesOrphans() = runTest {
        val gateway = InMemoryLocalDatabaseGateway()
        val store = LibraryStore(gateway)
        val watchedStore = WatchedEpisodesStore(gateway)

        val sharedKey = TrackableKey(showsKind, "1")
        val acc1OnlyKey = TrackableKey(showsKind, "2")
        val acc2OnlyKey = TrackableKey(litKind, "3")

        val sharedTrackable = trackable("1", "Shared Anime")
        val acc1OnlyTrackable = trackable("2", "Acc1 Exclusive Anime")
        val acc2OnlyTrackable = trackable("3", "Acc2 Exclusive Manga", kindRaw = litKind)

        // Populate Account 1
        store.applyStatus("acc_1", showsKind, "1", KKLibrary.Status.INPROGRESS.value, seedTrackable = sharedTrackable)
        store.applyStatus("acc_1", showsKind, "2", KKLibrary.Status.COMPLETED.value, seedTrackable = acc1OnlyTrackable)
        store.applyRating("acc_1", showsKind, "1", score = 4.5, description = "Great!")
        watchedStore.setWatched("acc_1", episodeId = "ep-101", showId = "1", isWatched = true)
        gateway.replaceEpisodeSnapshots("acc_1", listOf(LocalEpisodeSnapshotEntity("acc_1", "ep-102", "1")))
        gateway.upsertNote(LocalNoteEntity("acc_1", showsKind, "1", "My acc1 note"))
        gateway.upsertSyncCursors(listOf(LocalSyncCursorEntity("acc_1", LocalSyncCursorEntity.STREAM_ENTRIES, syncedAtEpoch = 100L)))
        gateway.upsertOutboxOperation(
            LocalOutboxOperationEntity("op-1", "acc_1", showsKind, "1", operationTypeRaw = 1, payloadJson = "{}", createdAtEpochMs = 1L)
        )

        // Populate Account 2
        store.applyStatus("acc_2", showsKind, "1", KKLibrary.Status.PLANNING.value, seedTrackable = sharedTrackable)
        store.applyStatus("acc_2", litKind, "3", KKLibrary.Status.INPROGRESS.value, seedTrackable = acc2OnlyTrackable)
        store.applyRating("acc_2", showsKind, "1", score = 5.0, description = "Acc2 loves it")
        watchedStore.setWatched("acc_2", episodeId = "ep-101", showId = "1", isWatched = true)
        gateway.replaceEpisodeSnapshots("acc_2", listOf(LocalEpisodeSnapshotEntity("acc_2", "ep-202", "1")))
        gateway.upsertNote(LocalNoteEntity("acc_2", showsKind, "1", "My acc2 note"))
        gateway.upsertSyncCursors(listOf(LocalSyncCursorEntity("acc_2", LocalSyncCursorEntity.STREAM_ENTRIES, syncedAtEpoch = 200L)))
        gateway.upsertOutboxOperation(
            LocalOutboxOperationEntity("op-2", "acc_2", showsKind, "1", operationTypeRaw = 1, payloadJson = "{}", createdAtEpochMs = 2L)
        )

        // Wipe Account 1 completely
        store.clearAccount("acc_1")
        watchedStore.hydrateAccount("acc_1")

        // Account 1 must be 100% wiped across all tables and overlays
        assertTrue(gateway.getEntriesForAccount("acc_1").isEmpty())
        assertTrue(gateway.getReviewsForAccount("acc_1").isEmpty())
        assertTrue(gateway.getWatchedEpisodesForAccount("acc_1").isEmpty())
        assertTrue(gateway.getEpisodeSnapshots("acc_1").isEmpty())
        assertTrue(gateway.getNotesForAccount("acc_1").isEmpty())
        assertTrue(gateway.getSyncCursors("acc_1").isEmpty())
        assertTrue(gateway.getOutboxOperations("acc_1").isEmpty())
        assertNull(store.effectiveLibrary("acc_1", showsKind, "1"))
        assertNull(store.effectiveReview("acc_1", showsKind, "1"))
        assertNull(watchedStore.isWatched("acc_1", "ep-101"))

        // Account 2 must be 100% intact
        assertEquals(2, gateway.getEntriesForAccount("acc_2").size)
        assertEquals(1, gateway.getReviewsForAccount("acc_2").size)
        assertEquals(1, gateway.getWatchedEpisodesForAccount("acc_2").size)
        assertEquals(1, gateway.getEpisodeSnapshots("acc_2").size)
        assertEquals(1, gateway.getNotesForAccount("acc_2").size)
        assertEquals(1, gateway.getSyncCursors("acc_2").size)
        assertEquals(1, gateway.getOutboxOperations("acc_2").size)
        assertEquals(KKLibrary.Status.PLANNING.value, store.effectiveLibrary("acc_2", showsKind, "1")?.status)
        assertEquals(5.0, store.effectiveReview("acc_2", showsKind, "1")?.score ?: 0.0, 0.001)
        assertEquals(true, watchedStore.isWatched("acc_2", "ep-101"))

        // Trackable pruning: shared #1 & acc2-only #3 MUST remain; orphaned acc1-only #2 MUST be pruned!
        val remaining = gateway.getTrackables(listOf(sharedKey, acc1OnlyKey, acc2OnlyKey))
        assertNotNull("Shared trackable still referenced by acc_2 must survive", remaining[sharedKey])
        assertNull("Orphaned trackable referenced only by cleared acc_1 must be pruned", remaining[acc1OnlyKey])
        assertNotNull("Acc2 exclusive trackable must survive", remaining[acc2OnlyKey])
    }

    // -------------------------------------------------------------------------
    // 5. LibraryStore Optimistic Mutations, Seed Trackables, Counts & Multi-Sort
    // -------------------------------------------------------------------------

    @Test
    fun libraryStore_optimisticMutationsOverlaysCountsClearKindAndMultiSort() = runTest {
        val gateway = InMemoryLocalDatabaseGateway()
        var clock = 1000L
        val store = LibraryStore(gateway = gateway, nowEpochSeconds = { clock++ })
        val acc = "acc_1"

        val t1 = trackable("1", "The Apothecary Diaries", mediaTypeName = "TV", popularityRank = 2, publicRating = 4.8, startedAtEpoch = 1700000000L)
        val t2 = trackable("2", "Attack on Titan", mediaTypeName = "TV", popularityRank = 1, publicRating = 4.9, startedAtEpoch = 1365000000L)
        val t3 = trackable("3", "A Silent Voice", mediaTypeName = "Movie", popularityRank = 5, publicRating = 4.6, startedAtEpoch = 1474000000L)
        val m1 = trackable("10", "Berserk", kindRaw = litKind, mediaTypeName = "Manga", popularityRank = 1, publicRating = 4.95)

        val gen0 = store.changeGeneration.value
        store.applyStatus(acc, showsKind, "1", KKLibrary.Status.INPROGRESS.value, seedTrackable = t1)
        store.applyStatus(acc, showsKind, "2", KKLibrary.Status.INPROGRESS.value, seedTrackable = t2)
        store.applyStatus(acc, showsKind, "3", KKLibrary.Status.INPROGRESS.value, seedTrackable = t3)
        store.applyStatus(acc, litKind, "10", KKLibrary.Status.INPROGRESS.value, seedTrackable = m1)

        // Seed trackables ensure offline adds never leave orphan entries lacking metadata
        assertFalse(gateway.hasEntriesWithoutTrackable(acc))
        assertTrue(store.changeGeneration.value > gen0)

        // Optimistic entry flag mutations & O(1) overlay verification
        store.applyFavorite(acc, showsKind, "1", true)
        store.applyReminder(acc, showsKind, "1", true)
        store.applyHidden(acc, showsKind, "3", true)
        store.applyRewatchCount(acc, showsKind, "2", 3)

        val o1 = store.effectiveLibrary(acc, showsKind, "1")
        assertNotNull(o1)
        assertTrue(o1!!.isFavorited)
        assertTrue(o1.isReminded)
        assertEquals(KKLibrary.Status.INPROGRESS, o1.statusEnum)
        assertEquals(3, store.effectiveLibrary(acc, showsKind, "2")?.rewatchCount)
        assertTrue(store.effectiveLibrary(acc, showsKind, "3")!!.isHidden)

        // Personal ratings & deletion
        store.applyRating(acc, showsKind, "1", score = 4.0, description = "Smart mystery", isSpoiler = false, recommendation = ReviewRecommendation.recommended.rawValue)
        store.applyRating(acc, showsKind, "2", score = 5.0)
        store.applyRating(acc, showsKind, "3", score = 3.5)
        assertEquals(4.0, store.effectiveReview(acc, showsKind, "1")?.score ?: 0.0, 0.001)

        // Hidden filter
        val visibleOnly = store.queryLibraryItems(acc, showsKind, status = KKLibrary.Status.INPROGRESS.value, includeHidden = false)
        assertEquals(setOf("1", "2"), visibleOnly.map { it.entry.trackableId }.toSet())

        // Media type counts
        val counts = store.mediaTypeCounts(acc, showsKind, KKLibrary.Status.INPROGRESS.value)
        assertEquals(mapOf("TV" to 2, "Movie" to 1), counts)

        // Alphabetical sort uses article-stripped sortTitle:
        // "The Apothecary Diaries" -> "apothecary diaries"
        // "Attack on Titan"        -> "attack on titan"
        // "A Silent Voice"         -> "silent voice"
        val alphaAsc = store.queryLibraryItems(acc, showsKind, sortType = KKLibrary.SortType.ALPHABETICALLY, sortOption = KKLibrary.Option.ASCENDING)
        assertEquals(listOf("1", "2", "3"), alphaAsc.map { it.entry.trackableId })
        val alphaDesc = store.queryLibraryItems(acc, showsKind, sortType = KKLibrary.SortType.ALPHABETICALLY, sortOption = KKLibrary.Option.DESCENDING)
        assertEquals(listOf("3", "2", "1"), alphaDesc.map { it.entry.trackableId })

        // Popularity sort (rank #1 < #2 < #5)
        val popMost = store.queryLibraryItems(acc, showsKind, sortType = KKLibrary.SortType.POPULARITY, sortOption = KKLibrary.Option.MOST)
        assertEquals(listOf("2", "1", "3"), popMost.map { it.entry.trackableId })
        val popLeast = store.queryLibraryItems(acc, showsKind, sortType = KKLibrary.SortType.POPULARITY, sortOption = KKLibrary.Option.LEAST)
        assertEquals(listOf("3", "1", "2"), popLeast.map { it.entry.trackableId })

        // Date sort
        val dateNewest = store.queryLibraryItems(acc, showsKind, sortType = KKLibrary.SortType.DATE, sortOption = KKLibrary.Option.NEWEST)
        assertEquals(listOf("1", "3", "2"), dateNewest.map { it.entry.trackableId })
        val dateOldest = store.queryLibraryItems(acc, showsKind, sortType = KKLibrary.SortType.DATE, sortOption = KKLibrary.Option.OLDEST)
        assertEquals(listOf("2", "3", "1"), dateOldest.map { it.entry.trackableId })

        // Public rating sort
        val ratingBest = store.queryLibraryItems(acc, showsKind, sortType = KKLibrary.SortType.RATING, sortOption = KKLibrary.Option.BEST)
        assertEquals(listOf("2", "1", "3"), ratingBest.map { it.entry.trackableId })

        // Personal rating sort + delete rating places unrated last
        store.applyDeleteRating(acc, showsKind, "3")
        assertNull(store.effectiveReview(acc, showsKind, "3"))
        val myRatingBest = store.queryLibraryItems(acc, showsKind, sortType = KKLibrary.SortType.MYRATING, sortOption = KKLibrary.Option.BEST)
        assertEquals(listOf("2", "1", "3"), myRatingBest.map { it.entry.trackableId })
        val myRatingWorst = store.queryLibraryItems(acc, showsKind, sortType = KKLibrary.SortType.MYRATING, sortOption = KKLibrary.Option.WORST)
        assertEquals(listOf("1", "2", "3"), myRatingWorst.map { it.entry.trackableId })

        // clearKind removes only Shows, leaving Literature intact
        store.clearKind(acc, showsKind)
        assertTrue(gateway.getEntriesByKind(acc, showsKind).isEmpty())
        assertNull(store.effectiveLibrary(acc, showsKind, "1"))
        assertNull(store.effectiveReview(acc, showsKind, "1"))
        assertNotNull(store.effectiveLibrary(acc, litKind, "10"))
    }

    // -------------------------------------------------------------------------
    // 6. WatchedEpisodesStore — Process-Death Persistence & Multi-Account Isolation
    // -------------------------------------------------------------------------

    @Test
    fun watchedEpisodesStore_persistsAcrossRestartAndIsolatesAccounts() = runTest {
        val gateway = InMemoryLocalDatabaseGateway()
        val storeBeforeRestart = WatchedEpisodesStore(gateway)

        storeBeforeRestart.setWatched("acc_1", episodeId = "ep-1", showId = "10", isWatched = true)
        storeBeforeRestart.setWatched("acc_1", episodeId = "ep-2", showId = "10", isWatched = false)
        storeBeforeRestart.applyServerBatch("acc_1", watchedIds = setOf("ep-3", "ep-4"), showId = "10")
        storeBeforeRestart.setWatched("acc_2", episodeId = "ep-1", showId = "10", isWatched = false)
        storeBeforeRestart.setWatched("acc_2", episodeId = "ep-9", showId = "20", isWatched = true)

        // Simulate process death by constructing a brand-new store instance against the same gateway
        val storeAfterRestart = WatchedEpisodesStore(gateway)
        assertNull(storeAfterRestart.isWatched("acc_1", "ep-1"))

        storeAfterRestart.hydrateAccount("acc_1")
        storeAfterRestart.hydrateAccount("acc_2")

        assertEquals(true, storeAfterRestart.isWatched("acc_1", "ep-1"))
        assertEquals(false, storeAfterRestart.isWatched("acc_1", "ep-2"))
        assertEquals(true, storeAfterRestart.isWatched("acc_1", "ep-3"))
        assertEquals(true, storeAfterRestart.isWatched("acc_1", "ep-4"))
        assertNull(storeAfterRestart.isWatched("acc_1", "ep-9"))

        assertEquals(false, storeAfterRestart.isWatched("acc_2", "ep-1"))
        assertEquals(true, storeAfterRestart.isWatched("acc_2", "ep-9"))

        // Clearing acc_1 leaves acc_2 completely untouched
        storeAfterRestart.clearAccount("acc_1")
        assertNull(storeAfterRestart.isWatched("acc_1", "ep-1"))
        assertTrue(gateway.getWatchedEpisodesForAccount("acc_1").isEmpty())
        assertEquals(true, storeAfterRestart.isWatched("acc_2", "ep-9"))
        assertEquals(2, gateway.getWatchedEpisodesForAccount("acc_2").size)
    }

    // -------------------------------------------------------------------------
    // 7. LibrarySearchEngine — Exact/Prefix/Contains, Diacritics & Transposition Typo
    // -------------------------------------------------------------------------

    @Test
    fun librarySearchEngine_ranksExactPrefixContainsHandlesDiacriticsAndFirstCharTransposition() {
        val items = listOf(
            LibraryJoinedItem(
                entry("a", "1", "1"),
                trackable("1", "Boruto: Naruto Next Generations", tagline = "A new ninja era", studioName = "Pierrot", genres = listOf("Action")),
                null,
            ),
            LibraryJoinedItem(
                entry("a", "2", "2"),
                trackable("2", "Naruto Shippuden", tagline = "Return of the ninja", studioName = "Pierrot", genres = listOf("Action", "Adventure")),
                null,
            ),
            LibraryJoinedItem(
                entry("a", "3", "3"),
                trackable("3", "Naruto", tagline = "Believe it!", studioName = "Pierrot", genres = listOf("Action")),
                null,
            ),
            LibraryJoinedItem(
                entry("a", "4", "4"),
                trackable("4", "Pokémon: Indigo League", tagline = "Gotta catch 'em all", studioName = "OLM", genres = listOf("Adventure", "Fantasy")),
                null,
            ),
            LibraryJoinedItem(
                entry("a", "5", "5"),
                trackable("5", "Frieren: Beyond Journey's End", tagline = "Memories of a ten-year quest", studioName = "Madhouse", genres = listOf("Fantasy", "Drama")),
                null,
            ),
        )

        // Exact > Prefix > Contains ranking
        val narutoMatches = LibrarySearchEngine.search(items, "naruto")
        assertEquals(listOf("3", "2", "1"), narutoMatches.map { it.entry.trackableId })

        // First-character transposition typo ("anruto" <-> "naruto", Damerau-Levenshtein distance 1)
        assertEquals(1, LibrarySearchEngine.damerauLevenshteinDistance("anruto", "naruto"))
        val typoMatches = LibrarySearchEngine.search(items, "anruto")
        assertTrue("First-char transposition 'anruto' MUST match Naruto", typoMatches.any { it.entry.trackableId == "3" })
        assertEquals("3", typoMatches.first().entry.trackableId)

        // Diacritic folding both directions ("Pokémon" <-> "pokemon")
        val asciiToDiacritic = LibrarySearchEngine.search(items, "pokemon")
        assertEquals(listOf("4"), asciiToDiacritic.map { it.entry.trackableId })
        val diacriticToAscii = LibrarySearchEngine.search(items, "Pokémon")
        assertEquals(listOf("4"), diacriticToAscii.map { it.entry.trackableId })

        // Studio & genre matching
        val madhouseMatches = LibrarySearchEngine.search(items, "madhouse")
        assertEquals(listOf("5"), madhouseMatches.map { it.entry.trackableId })
        val multiTokenMatches = LibrarySearchEngine.search(items, "madhouse drama")
        assertEquals(listOf("5"), multiTokenMatches.map { it.entry.trackableId })
    }

    // -------------------------------------------------------------------------
    // 8. Entity Mappers, Throttle Metadata Before First Sync & Backup Exclusions
    // -------------------------------------------------------------------------

    @Test
    fun entityMappersAndThrottleBeforeFirstSync_workCleanly() = runTest {
        assertEquals("apothecary diaries", LocalTrackableEntity.normalizedSortTitle("The Apothecary Diaries"))
        assertEquals("silent voice", LocalTrackableEntity.normalizedSortTitle("A Silent Voice"))
        assertEquals("ancient magus' bride", LocalTrackableEntity.normalizedSortTitle("An Ancient Magus' Bride"))

        val syncTrackable = LibrarySyncTrackable(
            id = "77",
            kind = showsKind,
            slug = "the-rising",
            title = "The Rising",
            genresLocalized = "Action, Fantasy, Drama",
            studioName = "Kinema Citrus",
            mediaTypeName = "TV",
            statusName = "Currently Airing",
            tvRatingName = "PG-12",
            popularityRank = 14,
            publicRating = 4.3,
            scheduleDay = 3, // Wednesday
            scheduleSeason = 1, // Spring
            episodeCount = 25,
            seasonCount = 2,
            firstAired = 1546992000L,
        )
        val mappedSync = LocalTrackableEntity.fromSyncTrackable(syncTrackable, updatedAtEpoch = 500L)
        assertEquals("rising", mappedSync.sortTitle)
        assertEquals(listOf("Action", "Fantasy", "Drama"), mappedSync.genresList())
        assertEquals("Wednesday", mappedSync.airDay)
        assertEquals("Spring", mappedSync.airSeason)

        val show = Show(
            id = "88",
            attributes = Show.Attributes(
                slug = "the-show",
                title = "The Show",
                poster = Media(url = "https://cdn.kurozora.app/poster.jpg", backgroundColor = "#112233", focalX = 0.5, focalY = 0.3),
                genres = listOf("Sci-Fi"),
                studio = "Bones",
                countryOfOrigin = Country("Japan", "JP", "JPN"),
                tvRating = TVRating(name = "PG-12"),
                type = MediaType(name = "TV"),
                status = AiringStatus(name = "Finished Airing"),
                episodeCount = 12,
                seasonCount = 1,
                stats = MediaStat(ratingAverage = 4.7, rankTotal = 9),
                startedAt = Instant.fromEpochSeconds(1700000000L),
            ),
        )
        val mappedShow = LocalTrackableEntity.fromShow(show, updatedAtEpoch = 600L)
        assertEquals("show", mappedShow.sortTitle)
        assertEquals(0.5, mappedShow.posterFocalX ?: 0.0, 0.001)
        assertEquals("JP", mappedShow.countryOfOrigin)
        assertEquals(9, mappedShow.popularityRank)

        val lit = Literature(
            id = "89",
            attributes = Literature.Attributes(
                slug = "a-manga",
                title = "A Manga",
                volumeCount = 10,
                chapterCount = 120,
                startedAt = LocalDate(2020, 1, 1),
            ),
        )
        val mappedLit = LocalTrackableEntity.fromLiterature(lit, updatedAtEpoch = 600L)
        assertEquals(litKind, mappedLit.kindRaw)
        assertEquals(10, mappedLit.seasonCount)
        assertEquals(120, mappedLit.episodeCount)
        assertEquals(1577836800L, mappedLit.startedAtEpoch)

        val game = Game(
            id = "90",
            attributes = Game.Attributes(
                slug = "an-rpg",
                title = "An RPG",
                editionCount = 3,
                publishedAt = LocalDate(2024, 5, 1),
            ),
        )
        val mappedGame = LocalTrackableEntity.fromGame(game, updatedAtEpoch = 600L)
        assertEquals(gamesKind, mappedGame.kindRaw)
        assertEquals(3, mappedGame.episodeCount)
        assertNotNull(mappedGame.startedAtEpoch)

        val syncEntry = LibrarySyncEntry(
            id = "srv-5",
            kind = showsKind,
            trackableID = "77",
            status = KKLibrary.Status.COMPLETED,
            isFavorited = true,
            rewatchCount = 2,
            review = LibrarySyncReview(
                id = "rev-5",
                score = 4.5,
                description = "Loved it",
                recommendation = ReviewRecommendation.recommended,
            ),
        )
        val mappedEntry = LocalLibraryEntryEntity.fromSyncEntry("acc_1", syncEntry)
        val mappedReview = LocalReviewEntity.fromSyncReview("acc_1", showsKind, "77", syncEntry.review!!)
        assertEquals(KKLibrary.Status.COMPLETED.value, mappedEntry.status)
        assertEquals(2, mappedEntry.rewatchCount)
        assertEquals(ReviewRecommendation.recommended.rawValue, mappedReview.recommendation)

        // Throttle timestamp works even before any real sync cursor exists, without polluting getSyncCursors()
        val gateway = InMemoryLocalDatabaseGateway()
        gateway.setThrottledUntil("acc_fresh", 123_456_789L)
        assertEquals(123_456_789L, gateway.getThrottledUntil("acc_fresh"))
        assertTrue(gateway.getSyncCursors("acc_fresh").isEmpty())
    }

    @Test
    fun backupRulesAndDataExtractionRules_excludeKurozoraLocalDatabaseFiles() {
        val mainDir = listOf(File("."), File("app"))
            .first { File(it, "src/main/AndroidManifest.xml").exists() }
            .let { File(it, "src/main") }

        val backupXml = File(mainDir, "res/xml/backup_rules.xml").readText()
        val extractionXml = File(mainDir, "res/xml/data_extraction_rules.xml").readText()

        listOf("kurozora_local.db", "kurozora_local.db-wal", "kurozora_local.db-shm").forEach { dbFile ->
            assertTrue("backup_rules.xml must exclude $dbFile", backupXml.contains("domain=\"database\" path=\"$dbFile\""))
            val count = Regex("""domain="database" path="$dbFile"""").findAll(extractionXml).count()
            assertEquals("data_extraction_rules.xml must exclude $dbFile in both cloud-backup and device-transfer", 2, count)
        }
    }
}
