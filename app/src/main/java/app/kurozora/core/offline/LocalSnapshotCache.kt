package app.kurozora.core.offline

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.KKScheduleType
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.explore.ExploreCategory
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.genre.Genre
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.theme.Theme
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.achievement.Achievement
import kurozorakit.shared.logging.KurozoraLogger
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Storage abstraction backing [LocalSnapshotCache].
 * Supports atomic file-backed persistence ([FileSnapshotStorage]) on Android and
 * thread-safe in-memory storage ([InMemorySnapshotStorage]) for pure-JVM unit tests.
 */
interface SnapshotStorage {
    fun readText(scope: String, key: String): String?
    fun writeText(scope: String, key: String, content: String)
    fun deleteScope(scope: String)
    fun listKeys(scope: String): List<String>
    fun deleteKey(scope: String, key: String)
}

/**
 * Atomic file-backed [SnapshotStorage] persisting snapshots under:
 * `<rootDir>/<sanitizedScope>/<sanitizedKey>.json`
 * via temp file (`*.tmp` -> `renameTo`) so readers never observe half-written JSON.
 */
class FileSnapshotStorage(
    private val rootDir: File,
) : SnapshotStorage {

    private fun sanitize(segment: String, fallback: String): String {
        val cleaned = segment.trim().replace(INVALID_SEGMENT_REGEX, "_").trim('_')
        return cleaned.ifBlank { fallback }
    }

    private fun scopeDir(scope: String): File =
        File(rootDir, sanitize(scope, LocalSnapshotCache.GUEST_SCOPE))

    private fun keyFile(scope: String, key: String): File =
        File(scopeDir(scope), "${sanitize(key, "snapshot")}.json")

    @Synchronized
    override fun readText(scope: String, key: String): String? = runCatching {
        val file = keyFile(scope, key)
        if (file.exists() && file.isFile) file.readText(Charsets.UTF_8) else null
    }.getOrNull()

    @Synchronized
    override fun writeText(scope: String, key: String, content: String) {
        runCatching {
            val file = keyFile(scope, key)
            val parent = file.parentFile
            if (parent != null && !parent.exists()) {
                parent.mkdirs()
            }
            val tmp = File(parent ?: rootDir, "${file.name}.tmp")
            tmp.writeText(content, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }.onFailure { err ->
            KurozoraLogger.warning("[FileSnapshotStorage]", "Failed to write snapshot $scope/$key: ${err.message}")
        }
    }

    @Synchronized
    override fun deleteScope(scope: String) {
        runCatching {
            val dir = scopeDir(scope)
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }.onFailure { err ->
            KurozoraLogger.warning("[FileSnapshotStorage]", "Failed to delete scope $scope: ${err.message}")
        }
    }

    @Synchronized
    override fun listKeys(scope: String): List<String> = runCatching {
        val dir = scopeDir(scope)
        if (!dir.exists() || !dir.isDirectory) return@runCatching emptyList()
        dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".json") }
            ?.map { it.name.removeSuffix(".json") }
            .orEmpty()
    }.getOrDefault(emptyList())

    @Synchronized
    override fun deleteKey(scope: String, key: String) {
        runCatching {
            val file = keyFile(scope, key)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    private companion object {
        val INVALID_SEGMENT_REGEX = Regex("[^a-zA-Z0-9._-]")
    }
}

/**
 * Thread-safe in-memory [SnapshotStorage] for fast, deterministic pure-JVM unit tests.
 */
class InMemorySnapshotStorage : SnapshotStorage {
    private val buckets = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()

    override fun readText(scope: String, key: String): String? =
        buckets[scope]?.get(key)

    override fun writeText(scope: String, key: String, content: String) {
        buckets.computeIfAbsent(scope) { ConcurrentHashMap() }[key] = content
    }

    override fun deleteScope(scope: String) {
        buckets.remove(scope)
    }

    override fun listKeys(scope: String): List<String> =
        buckets[scope]?.keys?.toList().orEmpty()

    override fun deleteKey(scope: String, key: String) {
        buckets[scope]?.remove(key)
    }
}

/**
 * Typed envelope storing snapshot payload alongside save timestamp and optional pagination cursor.
 */
@Serializable
data class CachedSnapshot<T>(
    val savedAtEpochMs: Long,
    val nextUrl: String? = null,
    val data: T,
)

@Serializable
data class ScheduleSnapshot(
    val dateIso: String,
    val type: String,
    val shows: List<Show> = emptyList(),
    val literatures: List<Literature> = emptyList(),
    val games: List<Game> = emptyList(),
)

@Serializable
data class ProfileSnapshot(
    val user: User? = null,
    val achievements: List<Achievement> = emptyList(),
    val favoriteShows: List<Show> = emptyList(),
    val favoriteLiteratures: List<Literature> = emptyList(),
    val favoriteGames: List<Game> = emptyList(),
    val showsLibrary: List<Show> = emptyList(),
    val literaturesLibrary: List<Literature> = emptyList(),
    val gamesLibrary: List<Game> = emptyList(),
    val remindedShows: List<Show> = emptyList(),
)

@Serializable
data class ExploreSnapshot(
    val categories: List<ExploreCategory> = emptyList(),
    val featuredShows: List<Show> = emptyList(),
    val cachedShows: List<Show> = emptyList(),
    val cachedLiteratures: List<Literature> = emptyList(),
    val cachedGames: List<Game> = emptyList(),
    val cachedEpisodes: List<Episode> = emptyList(),
    val cachedCharacters: List<Character> = emptyList(),
    val cachedPeople: List<Person> = emptyList(),
    val cachedGenres: List<Genre> = emptyList(),
    val cachedThemes: List<Theme> = emptyList(),
)

/**
 * Account-scoped offline-first local snapshot cache for Library, Favorites, Reminders,
 * Schedule (with automatic 7-day pruning), Self Profile, and Explore Root.
 */
class LocalSnapshotCache(
    private val storage: SnapshotStorage,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val todayProvider: () -> LocalDate = {
        Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    },
) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        explicitNulls = false
    }

    private suspend fun <T> readSnapshot(
        scope: String,
        key: String,
        dataSerializer: KSerializer<T>,
    ): CachedSnapshot<T>? = withContext(ioDispatcher) {
        val raw = storage.readText(scope, key) ?: return@withContext null
        if (raw.isBlank()) return@withContext null
        try {
            json.decodeFromString(CachedSnapshot.serializer(dataSerializer), raw)
        } catch (e: Exception) {
            KurozoraLogger.warning("[LocalSnapshotCache]", "Corrupted snapshot $scope/$key; purging: ${e.message}")
            storage.deleteKey(scope, key)
            null
        }
    }

    private suspend fun <T> writeSnapshot(
        scope: String,
        key: String,
        data: T,
        nextUrl: String? = null,
        dataSerializer: KSerializer<T>,
    ) = withContext(ioDispatcher) {
        try {
            val envelope = CachedSnapshot(
                savedAtEpochMs = clockMs(),
                nextUrl = nextUrl,
                data = data,
            )
            val encoded = json.encodeToString(CachedSnapshot.serializer(dataSerializer), envelope)
            storage.writeText(scope, key, encoded)
        } catch (e: Exception) {
            KurozoraLogger.warning("[LocalSnapshotCache]", "Failed to encode snapshot $scope/$key: ${e.message}")
        }
    }

    // -------------------------------------------------------------------------
    // 1. Library (`library_<kind>_<status>`)
    // -------------------------------------------------------------------------

    private fun libraryKey(kind: KKLibrary.Kind, status: KKLibrary.Status): String =
        "library_${kind.name.lowercase()}_${status.name.lowercase()}"

    suspend fun readLibraryShows(scope: String, status: KKLibrary.Status): CachedSnapshot<List<Show>>? =
        readSnapshot(scope, libraryKey(KKLibrary.Kind.SHOWS, status), ListSerializer(Show.serializer()))

    suspend fun writeLibraryShows(
        scope: String,
        status: KKLibrary.Status,
        items: List<Show>,
        nextUrl: String? = null,
    ) = writeSnapshot(scope, libraryKey(KKLibrary.Kind.SHOWS, status), items, nextUrl, ListSerializer(Show.serializer()))

    suspend fun readLibraryLiteratures(scope: String, status: KKLibrary.Status): CachedSnapshot<List<Literature>>? =
        readSnapshot(scope, libraryKey(KKLibrary.Kind.LITERATURES, status), ListSerializer(Literature.serializer()))

    suspend fun writeLibraryLiteratures(
        scope: String,
        status: KKLibrary.Status,
        items: List<Literature>,
        nextUrl: String? = null,
    ) = writeSnapshot(
        scope,
        libraryKey(KKLibrary.Kind.LITERATURES, status),
        items,
        nextUrl,
        ListSerializer(Literature.serializer()),
    )

    suspend fun readLibraryGames(scope: String, status: KKLibrary.Status): CachedSnapshot<List<Game>>? =
        readSnapshot(scope, libraryKey(KKLibrary.Kind.GAMES, status), ListSerializer(Game.serializer()))

    suspend fun writeLibraryGames(
        scope: String,
        status: KKLibrary.Status,
        items: List<Game>,
        nextUrl: String? = null,
    ) = writeSnapshot(scope, libraryKey(KKLibrary.Kind.GAMES, status), items, nextUrl, ListSerializer(Game.serializer()))

    /**
     * Patches cached library show snapshots in-place after an optimistic/offline status change
     * so switching tabs or restarting offline still displays the user's latest state.
     */
    suspend fun patchLibraryShowStatus(
        scope: String,
        itemId: String,
        fromStatus: KKLibrary.Status,
        toStatus: KKLibrary.Status,
        updatedShow: Show?,
    ) {
        val fromCached = readLibraryShows(scope, fromStatus)
        if (fromCached != null) {
            val nextItems = if (fromStatus != toStatus || toStatus == KKLibrary.Status.NONE) {
                fromCached.data.filterNot { it.id == itemId }
            } else if (updatedShow != null) {
                fromCached.data.map { if (it.id == itemId) updatedShow else it }
            } else {
                fromCached.data
            }
            writeLibraryShows(scope, fromStatus, nextItems, fromCached.nextUrl)
        }
        if (toStatus != KKLibrary.Status.NONE && toStatus != fromStatus && updatedShow != null) {
            val toCached = readLibraryShows(scope, toStatus)
            val merged = listOf(updatedShow) + toCached?.data.orEmpty().filterNot { it.id == itemId }
            writeLibraryShows(scope, toStatus, merged, toCached?.nextUrl)
        }
    }

    suspend fun patchLibraryLiteratureStatus(
        scope: String,
        itemId: String,
        fromStatus: KKLibrary.Status,
        toStatus: KKLibrary.Status,
        updatedLiterature: Literature?,
    ) {
        val fromCached = readLibraryLiteratures(scope, fromStatus)
        if (fromCached != null) {
            val nextItems = if (fromStatus != toStatus || toStatus == KKLibrary.Status.NONE) {
                fromCached.data.filterNot { it.id == itemId }
            } else if (updatedLiterature != null) {
                fromCached.data.map { if (it.id == itemId) updatedLiterature else it }
            } else {
                fromCached.data
            }
            writeLibraryLiteratures(scope, fromStatus, nextItems, fromCached.nextUrl)
        }
        if (toStatus != KKLibrary.Status.NONE && toStatus != fromStatus && updatedLiterature != null) {
            val toCached = readLibraryLiteratures(scope, toStatus)
            val merged = listOf(updatedLiterature) + toCached?.data.orEmpty().filterNot { it.id == itemId }
            writeLibraryLiteratures(scope, toStatus, merged, toCached?.nextUrl)
        }
    }

    suspend fun patchLibraryGameStatus(
        scope: String,
        itemId: String,
        fromStatus: KKLibrary.Status,
        toStatus: KKLibrary.Status,
        updatedGame: Game?,
    ) {
        val fromCached = readLibraryGames(scope, fromStatus)
        if (fromCached != null) {
            val nextItems = if (fromStatus != toStatus || toStatus == KKLibrary.Status.NONE) {
                fromCached.data.filterNot { it.id == itemId }
            } else if (updatedGame != null) {
                fromCached.data.map { if (it.id == itemId) updatedGame else it }
            } else {
                fromCached.data
            }
            writeLibraryGames(scope, fromStatus, nextItems, fromCached.nextUrl)
        }
        if (toStatus != KKLibrary.Status.NONE && toStatus != fromStatus && updatedGame != null) {
            val toCached = readLibraryGames(scope, toStatus)
            val merged = listOf(updatedGame) + toCached?.data.orEmpty().filterNot { it.id == itemId }
            writeLibraryGames(scope, toStatus, merged, toCached?.nextUrl)
        }
    }

    // -------------------------------------------------------------------------
    // 2. Favorites (`favorites_<kind>`)
    // -------------------------------------------------------------------------

    private fun favoritesKey(kind: KKLibrary.Kind): String =
        "favorites_${kind.name.lowercase()}"

    suspend fun readFavoriteShows(scope: String): CachedSnapshot<List<Show>>? =
        readSnapshot(scope, favoritesKey(KKLibrary.Kind.SHOWS), ListSerializer(Show.serializer()))

    suspend fun writeFavoriteShows(scope: String, items: List<Show>, nextUrl: String? = null) =
        writeSnapshot(scope, favoritesKey(KKLibrary.Kind.SHOWS), items, nextUrl, ListSerializer(Show.serializer()))

    suspend fun readFavoriteLiteratures(scope: String): CachedSnapshot<List<Literature>>? =
        readSnapshot(scope, favoritesKey(KKLibrary.Kind.LITERATURES), ListSerializer(Literature.serializer()))

    suspend fun writeFavoriteLiteratures(scope: String, items: List<Literature>, nextUrl: String? = null) =
        writeSnapshot(
            scope,
            favoritesKey(KKLibrary.Kind.LITERATURES),
            items,
            nextUrl,
            ListSerializer(Literature.serializer()),
        )

    suspend fun readFavoriteGames(scope: String): CachedSnapshot<List<Game>>? =
        readSnapshot(scope, favoritesKey(KKLibrary.Kind.GAMES), ListSerializer(Game.serializer()))

    suspend fun writeFavoriteGames(scope: String, items: List<Game>, nextUrl: String? = null) =
        writeSnapshot(scope, favoritesKey(KKLibrary.Kind.GAMES), items, nextUrl, ListSerializer(Game.serializer()))

    suspend fun removeFavoriteItem(scope: String, kind: KKLibrary.Kind, itemId: String) {
        when (kind) {
            KKLibrary.Kind.SHOWS -> {
                val cached = readFavoriteShows(scope) ?: return
                writeFavoriteShows(scope, cached.data.filterNot { it.id == itemId }, cached.nextUrl)
            }
            KKLibrary.Kind.LITERATURES -> {
                val cached = readFavoriteLiteratures(scope) ?: return
                writeFavoriteLiteratures(scope, cached.data.filterNot { it.id == itemId }, cached.nextUrl)
            }
            KKLibrary.Kind.GAMES -> {
                val cached = readFavoriteGames(scope) ?: return
                writeFavoriteGames(scope, cached.data.filterNot { it.id == itemId }, cached.nextUrl)
            }
        }
    }

    // -------------------------------------------------------------------------
    // 3. Reminders (`reminders_shows`)
    // -------------------------------------------------------------------------

    suspend fun readReminders(scope: String): CachedSnapshot<List<Show>>? =
        readSnapshot(scope, REMINDERS_KEY, ListSerializer(Show.serializer()))

    suspend fun writeReminders(scope: String, items: List<Show>, nextUrl: String? = null) =
        writeSnapshot(scope, REMINDERS_KEY, items, nextUrl, ListSerializer(Show.serializer()))

    suspend fun removeReminderShow(scope: String, showId: String) {
        val cached = readReminders(scope) ?: return
        writeReminders(scope, cached.data.filterNot { it.id == showId }, cached.nextUrl)
    }

    // -------------------------------------------------------------------------
    // 4. Schedule (`schedule_<type>_<yyyy-MM-dd>`) + 7-day auto-pruning
    // -------------------------------------------------------------------------

    private fun scheduleKey(type: KKScheduleType, dateIso: String): String =
        "schedule_${type.name.lowercase()}_$dateIso"

    suspend fun readSchedule(
        scope: String,
        type: KKScheduleType,
        dateIso: String,
    ): CachedSnapshot<ScheduleSnapshot>? =
        readSnapshot(scope, scheduleKey(type, dateIso), ScheduleSnapshot.serializer())

    suspend fun writeSchedule(
        scope: String,
        type: KKScheduleType,
        dateIso: String,
        snapshot: ScheduleSnapshot,
    ) {
        writeSnapshot(scope, scheduleKey(type, dateIso), snapshot, null, ScheduleSnapshot.serializer())
        pruneOldSchedules(scope)
    }

    /**
     * Deletes schedule snapshot files whose ISO date (`yyyy-MM-dd`) is strictly older than
     * [retentionDays] relative to [referenceDate] (default: 7 days).
     */
    suspend fun pruneOldSchedules(
        scope: String,
        retentionDays: Int = SCHEDULE_RETENTION_DAYS,
        referenceDate: LocalDate = todayProvider(),
    ): Int = withContext(ioDispatcher) {
        val cutoff = referenceDate.minus(DatePeriod(days = retentionDays))
        var removed = 0
        storage.listKeys(scope).forEach { key ->
            if (!key.startsWith("schedule_")) return@forEach
            val datePart = key.substringAfterLast('_', "")
            val parsedDate = runCatching { LocalDate.parse(datePart) }.getOrNull()
            if (parsedDate != null && parsedDate < cutoff) {
                storage.deleteKey(scope, key)
                removed++
            }
        }
        removed
    }

    // -------------------------------------------------------------------------
    // 5. Self Profile (`profile_self`)
    // -------------------------------------------------------------------------

    suspend fun readSelfProfile(scope: String): CachedSnapshot<ProfileSnapshot>? =
        readSnapshot(scope, PROFILE_SELF_KEY, ProfileSnapshot.serializer())

    suspend fun writeSelfProfile(scope: String, snapshot: ProfileSnapshot) =
        writeSnapshot(scope, PROFILE_SELF_KEY, snapshot, null, ProfileSnapshot.serializer())

    // -------------------------------------------------------------------------
    // 6. Explore Root (`explore_root`)
    // -------------------------------------------------------------------------

    suspend fun readExploreRoot(scope: String): CachedSnapshot<ExploreSnapshot>? =
        readSnapshot(scope, EXPLORE_ROOT_KEY, ExploreSnapshot.serializer())

    suspend fun writeExploreRoot(scope: String, snapshot: ExploreSnapshot) =
        writeSnapshot(scope, EXPLORE_ROOT_KEY, snapshot, null, ExploreSnapshot.serializer())

    // -------------------------------------------------------------------------
    // Scope Isolation & Cleanup
    // -------------------------------------------------------------------------

    suspend fun clearScope(scope: String) = withContext(ioDispatcher) {
        storage.deleteScope(scope)
    }

    /**
     * Synchronous scope cleanup for non-suspending lifecycle hooks such as
     * `AccountManager.logout()` and `AccountManager.removeAccount(id)`.
     */
    fun clearScopeSync(scope: String) {
        storage.deleteScope(scope)
    }

    companion object {
        const val GUEST_SCOPE = "guest"
        const val REMINDERS_KEY = "reminders_shows"
        const val PROFILE_SELF_KEY = "profile_self"
        const val EXPLORE_ROOT_KEY = "explore_root"
        const val SCHEDULE_RETENTION_DAYS = 7

        fun scopeForAccount(accountId: String?): String =
            accountId?.trim()?.takeIf { it.isNotEmpty() } ?: GUEST_SCOPE
    }
}
