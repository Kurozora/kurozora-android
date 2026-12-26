package app.kurozora.core.local.db

import androidx.room.Entity
import androidx.room.Index
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.data.enums.DayOfWeek
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.SeasonOfYear
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.library.LibrarySyncEntry
import kurozorakit.data.models.library.LibrarySyncEpisode
import kurozorakit.data.models.library.LibrarySyncReview
import kurozorakit.data.models.library.LibrarySyncTrackable
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.show.Show
import java.util.Locale

/**
 * Composite identity key for any catalog media item across kinds (Show / Literature / Game).
 * Scoping by `(kindRaw, trackableId)` prevents cross-kind ID collisions (e.g. Anime #42 vs Manga #42).
 */
data class TrackableKey(
    val kindRaw: Int,
    val trackableId: String,
)

/**
 * Composite identity key for a server library entry row scoped by media kind.
 */
data class RemoteEntryKey(
    val kindRaw: Int,
    val remoteId: String,
)

/**
 * Joined projection pairing a user's local library entry with its catalog metadata and personal review.
 */
data class LibraryJoinedItem(
    val entry: LocalLibraryEntryEntity,
    val trackable: LocalTrackableEntity?,
    val review: LocalReviewEntity?,
)

/**
 * Shared catalog projection for trackable media items (Shows, Literatures, Games).
 * Shared across local accounts and pruned when no account references it.
 */
@Entity(
    tableName = "local_trackables",
    primaryKeys = ["kindRaw", "trackableId"],
)
data class LocalTrackableEntity(
    val kindRaw: Int,
    val trackableId: String,
    val slug: String = "",
    val title: String,
    val sortTitle: String,
    val tagline: String? = null,
    val posterUrl: String? = null,
    val posterBackgroundColor: String? = null,
    val posterFocalX: Double? = null,
    val posterFocalY: Double? = null,
    val bannerUrl: String? = null,
    val bannerBackgroundColor: String? = null,
    val mediaTypeName: String? = null,
    val statusName: String? = null,
    val tvRatingName: String? = null,
    val countryOfOrigin: String? = null,
    val isNsfw: Boolean = false,
    val popularityRank: Int? = null,
    val publicRating: Double? = null,
    val durationCount: Int? = null,
    val seasonCount: Int? = null,
    val episodeCount: Int? = null,
    val airDay: String? = null,
    val airTime: String? = null,
    val airSeason: String? = null,
    val startedAtEpoch: Long? = null,
    val endedAtEpoch: Long? = null,
    val nextBroadcastAtEpoch: Long? = null,
    val studioName: String? = null,
    val genresJson: String = "[]",
    val updatedAtEpoch: Long = 0L,
) {
    fun trackableKey(): TrackableKey = TrackableKey(kindRaw = kindRaw, trackableId = trackableId)

    fun genresList(): List<String> = decodeGenres(genresJson)

    companion object {
        private val leadingArticleRegex = Regex("^(?:the|a|an)\\s+", RegexOption.IGNORE_CASE)
        private val json = Json { ignoreUnknownKeys = true }

        /**
         * Derives a normalized sort key by trimming, lowercasing, and stripping a leading
         * English article (`"the "`, `"a "`, `"an "`) case-insensitively — matching `kurozora-web`.
         */
        fun normalizedSortTitle(title: String): String {
            val trimmed = title.trim()
            if (trimmed.isEmpty()) return ""
            val stripped = leadingArticleRegex.replaceFirst(trimmed, "").trim()
            val candidate = if (stripped.isNotEmpty()) stripped else trimmed
            return candidate.lowercase(Locale.ROOT)
        }

        fun encodeGenres(genres: List<String>?): String {
            if (genres.isNullOrEmpty()) return "[]"
            val cleaned = genres.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (cleaned.isEmpty()) return "[]"
            return runCatching { json.encodeToString(cleaned) }.getOrDefault("[]")
        }

        fun decodeGenres(genresJson: String): List<String> {
            val trimmed = genresJson.trim()
            if (trimmed.isEmpty() || trimmed == "[]") return emptyList()
            return runCatching { json.decodeFromString<List<String>>(trimmed) }
                .getOrDefault(emptyList())
        }

        private fun LocalDate.toUtcEpochSeconds(): Long =
            atStartOfDayIn(TimeZone.UTC).epochSeconds

        fun fromSyncTrackable(
            trackable: LibrarySyncTrackable,
            updatedAtEpoch: Long = System.currentTimeMillis() / 1000L,
        ): LocalTrackableEntity {
            val genres = trackable.genresLocalized
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            val airDayName = trackable.scheduleDay?.let { raw ->
                DayOfWeek.entries.find { it.rawValue == raw }?.displayName
            }
            val airSeasonName = trackable.scheduleSeason?.let { raw ->
                SeasonOfYear.entries.find { it.rawValue == raw }?.displayName
            }
            val resolvedSortTitle = trackable.sortTitle
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.lowercase(Locale.ROOT)
                ?: normalizedSortTitle(trackable.title)

            return LocalTrackableEntity(
                kindRaw = trackable.kind,
                trackableId = trackable.id,
                slug = trackable.slug,
                title = trackable.title,
                sortTitle = resolvedSortTitle,
                tagline = trackable.tagline?.takeIf { it.isNotBlank() },
                posterUrl = trackable.posterURL?.takeIf { it.isNotBlank() },
                posterBackgroundColor = trackable.posterBackgroundColor?.takeIf { it.isNotBlank() },
                posterFocalX = null,
                posterFocalY = null,
                bannerUrl = trackable.bannerURL?.takeIf { it.isNotBlank() },
                bannerBackgroundColor = trackable.bannerBackgroundColor?.takeIf { it.isNotBlank() },
                mediaTypeName = trackable.mediaTypeName?.takeIf { it.isNotBlank() },
                statusName = trackable.statusName?.takeIf { it.isNotBlank() },
                tvRatingName = trackable.tvRatingName?.takeIf { it.isNotBlank() },
                countryOfOrigin = trackable.countryOfOrigin?.takeIf { it.isNotBlank() },
                isNsfw = trackable.isNSFW ?: false,
                popularityRank = trackable.popularityRank?.takeIf { it > 0 },
                publicRating = trackable.publicRating?.takeIf { it > 0.0 },
                durationCount = trackable.durationCount?.takeIf { it > 0 },
                seasonCount = trackable.seasonCount?.takeIf { it >= 0 },
                episodeCount = trackable.episodeCount?.takeIf { it >= 0 },
                airDay = airDayName,
                airTime = trackable.airTime?.takeIf { it.isNotBlank() },
                airSeason = airSeasonName,
                startedAtEpoch = trackable.firstAired,
                endedAtEpoch = trackable.lastAired,
                nextBroadcastAtEpoch = trackable.airingDate,
                studioName = trackable.studioName?.takeIf { it.isNotBlank() },
                genresJson = encodeGenres(genres),
                updatedAtEpoch = updatedAtEpoch,
            )
        }

        fun fromShow(
            show: Show,
            updatedAtEpoch: Long = System.currentTimeMillis() / 1000L,
        ): LocalTrackableEntity {
            val attrs = show.attributes
            val airTimeFormatted = attrs.airTime?.let { instant ->
                val ldt = instant.toLocalDateTime(TimeZone.UTC)
                "%02d:%02d".format(Locale.ROOT, ldt.hour, ldt.minute)
            }
            return LocalTrackableEntity(
                kindRaw = KKLibrary.Kind.SHOWS.value,
                trackableId = show.id,
                slug = attrs.slug,
                title = attrs.title,
                sortTitle = normalizedSortTitle(attrs.title),
                tagline = attrs.tagline?.takeIf { it.isNotBlank() },
                posterUrl = attrs.poster?.url?.takeIf { it.isNotBlank() },
                posterBackgroundColor = attrs.poster?.backgroundColor?.takeIf { it.isNotBlank() },
                posterFocalX = attrs.poster?.focalX,
                posterFocalY = attrs.poster?.focalY,
                bannerUrl = attrs.banner?.url?.takeIf { it.isNotBlank() },
                bannerBackgroundColor = attrs.banner?.backgroundColor?.takeIf { it.isNotBlank() },
                mediaTypeName = attrs.type.name.takeIf { it.isNotBlank() },
                statusName = attrs.status.name.takeIf { it.isNotBlank() },
                tvRatingName = attrs.tvRating.name.takeIf { it.isNotBlank() },
                countryOfOrigin = attrs.countryOfOrigin?.code?.takeIf { it.isNotBlank() },
                isNsfw = attrs.isNSFW,
                popularityRank = attrs.stats?.rankTotal?.takeIf { it > 0 }
                    ?: attrs.stats?.rankGlobal?.takeIf { it > 0 },
                publicRating = attrs.stats?.ratingAverage?.takeIf { it > 0.0 },
                durationCount = attrs.durationCount.takeIf { it > 0 },
                seasonCount = attrs.seasonCount.takeIf { it >= 0 },
                episodeCount = attrs.episodeCount.takeIf { it >= 0 },
                airDay = attrs.airDay?.takeIf { it.isNotBlank() },
                airTime = airTimeFormatted,
                airSeason = attrs.airSeason?.takeIf { it.isNotBlank() },
                startedAtEpoch = attrs.startedAt?.epochSeconds ?: attrs.firstAired?.epochSeconds,
                endedAtEpoch = attrs.endedAt?.epochSeconds ?: attrs.lastAired?.epochSeconds,
                nextBroadcastAtEpoch = attrs.nextBroadcastAt?.epochSeconds,
                studioName = attrs.studio?.takeIf { it.isNotBlank() },
                genresJson = encodeGenres(attrs.genres),
                updatedAtEpoch = updatedAtEpoch,
            )
        }

        fun fromLiterature(
            literature: Literature,
            updatedAtEpoch: Long = System.currentTimeMillis() / 1000L,
        ): LocalTrackableEntity {
            val attrs = literature.attributes
            return LocalTrackableEntity(
                kindRaw = KKLibrary.Kind.LITERATURES.value,
                trackableId = literature.id,
                slug = attrs.slug,
                title = attrs.title,
                sortTitle = normalizedSortTitle(attrs.title),
                tagline = attrs.tagline?.takeIf { it.isNotBlank() },
                posterUrl = attrs.poster?.url?.takeIf { it.isNotBlank() },
                posterBackgroundColor = attrs.poster?.backgroundColor?.takeIf { it.isNotBlank() },
                posterFocalX = attrs.poster?.focalX,
                posterFocalY = attrs.poster?.focalY,
                bannerUrl = attrs.banner?.url?.takeIf { it.isNotBlank() },
                bannerBackgroundColor = attrs.banner?.backgroundColor?.takeIf { it.isNotBlank() },
                mediaTypeName = attrs.type.name.takeIf { it.isNotBlank() },
                statusName = attrs.status.name.takeIf { it.isNotBlank() },
                tvRatingName = attrs.tvRating.name.takeIf { it.isNotBlank() },
                countryOfOrigin = attrs.countryOfOrigin?.code?.takeIf { it.isNotBlank() },
                isNsfw = attrs.isNSFW,
                popularityRank = attrs.stats?.rankTotal?.takeIf { it > 0 }
                    ?: attrs.stats?.rankGlobal?.takeIf { it > 0 },
                publicRating = attrs.stats?.ratingAverage?.takeIf { it > 0.0 },
                durationCount = attrs.durationCount.takeIf { it > 0 },
                seasonCount = attrs.volumeCount.takeIf { it >= 0 },
                episodeCount = attrs.chapterCount.takeIf { it >= 0 },
                airDay = attrs.publicationDay?.takeIf { it.isNotBlank() },
                airTime = attrs.publicationTime?.takeIf { it.isNotBlank() },
                airSeason = attrs.publicationSeason?.takeIf { it.isNotBlank() },
                startedAtEpoch = attrs.startedAt?.toUtcEpochSeconds(),
                endedAtEpoch = attrs.endedAt?.toUtcEpochSeconds(),
                nextBroadcastAtEpoch = attrs.nextPublicationAt?.toUtcEpochSeconds(),
                studioName = attrs.studio?.takeIf { it.isNotBlank() },
                genresJson = encodeGenres(attrs.genres),
                updatedAtEpoch = updatedAtEpoch,
            )
        }

        fun fromGame(
            game: Game,
            updatedAtEpoch: Long = System.currentTimeMillis() / 1000L,
        ): LocalTrackableEntity {
            val attrs = game.attributes
            return LocalTrackableEntity(
                kindRaw = KKLibrary.Kind.GAMES.value,
                trackableId = game.id,
                slug = attrs.slug,
                title = attrs.title,
                sortTitle = normalizedSortTitle(attrs.title),
                tagline = attrs.tagline?.takeIf { it.isNotBlank() },
                posterUrl = attrs.poster?.url?.takeIf { it.isNotBlank() },
                posterBackgroundColor = attrs.poster?.backgroundColor?.takeIf { it.isNotBlank() },
                posterFocalX = attrs.poster?.focalX,
                posterFocalY = attrs.poster?.focalY,
                bannerUrl = attrs.banner?.url?.takeIf { it.isNotBlank() },
                bannerBackgroundColor = attrs.banner?.backgroundColor?.takeIf { it.isNotBlank() },
                mediaTypeName = attrs.type.name.takeIf { it.isNotBlank() },
                statusName = attrs.status.name.takeIf { it.isNotBlank() },
                tvRatingName = attrs.tvRating.name.takeIf { it.isNotBlank() },
                countryOfOrigin = attrs.countryOfOrigin?.code?.takeIf { it.isNotBlank() },
                isNsfw = attrs.isNSFW,
                popularityRank = attrs.stats?.rankTotal?.takeIf { it > 0 }
                    ?: attrs.stats?.rankGlobal?.takeIf { it > 0 },
                publicRating = attrs.stats?.ratingAverage?.takeIf { it > 0.0 },
                durationCount = attrs.durationCount.takeIf { it > 0 },
                seasonCount = null,
                episodeCount = attrs.editionCount.takeIf { it >= 0 },
                airDay = attrs.publicationDay?.takeIf { it.isNotBlank() },
                airTime = attrs.publicationTime?.takeIf { it.isNotBlank() },
                airSeason = attrs.publicationSeason?.takeIf { it.isNotBlank() },
                startedAtEpoch = (attrs.startedAt ?: attrs.publishedAt)?.toUtcEpochSeconds(),
                endedAtEpoch = attrs.endedAt?.toUtcEpochSeconds(),
                nextBroadcastAtEpoch = null,
                studioName = attrs.studio?.takeIf { it.isNotBlank() },
                genresJson = encodeGenres(attrs.genres),
                updatedAtEpoch = updatedAtEpoch,
            )
        }
    }
}

/**
 * Per-account local library entry row, scoped by immutable `accountId`.
 * Offline additions use `"local-<uuid>"` as `remoteId` until reconciled with the server.
 */
@Entity(
    tableName = "local_library_entries",
    primaryKeys = ["accountId", "kindRaw", "remoteId"],
    indices = [
        Index(value = ["accountId", "kindRaw", "status"]),
        Index(value = ["accountId", "kindRaw", "trackableId"]),
        Index(value = ["accountId", "kindRaw", "updatedAtEpoch"]),
    ],
)
data class LocalLibraryEntryEntity(
    val accountId: String,
    val kindRaw: Int,
    val remoteId: String,
    val trackableId: String,
    val status: Int,
    val isFavorited: Boolean = false,
    val favoritedAtEpoch: Long? = null,
    val isReminded: Boolean = false,
    val remindedAtEpoch: Long? = null,
    val isHidden: Boolean = false,
    val rewatchCount: Int = 0,
    val startedAtEpoch: Long? = null,
    val endedAtEpoch: Long? = null,
    val createdAtEpoch: Long = 0L,
    val updatedAtEpoch: Long = 0L,
) {
    val isLocalPlaceholder: Boolean
        get() = remoteId.startsWith(LOCAL_ID_PREFIX)

    fun trackableKey(): TrackableKey = TrackableKey(kindRaw = kindRaw, trackableId = trackableId)

    fun remoteEntryKey(): RemoteEntryKey = RemoteEntryKey(kindRaw = kindRaw, remoteId = remoteId)

    companion object {
        const val LOCAL_ID_PREFIX = "local-"

        fun fromSyncEntry(
            accountId: String,
            entry: LibrarySyncEntry,
        ): LocalLibraryEntryEntity = LocalLibraryEntryEntity(
            accountId = accountId,
            kindRaw = entry.kind,
            remoteId = entry.id,
            trackableId = entry.trackableID,
            status = entry.status.value,
            isFavorited = entry.isFavorited,
            favoritedAtEpoch = entry.favoritedAt,
            isReminded = entry.isReminded,
            remindedAtEpoch = entry.remindedAt,
            isHidden = entry.isHidden,
            rewatchCount = entry.rewatchCount,
            startedAtEpoch = entry.startedAt,
            endedAtEpoch = entry.endedAt,
            createdAtEpoch = entry.createdAt ?: 0L,
            updatedAtEpoch = entry.updatedAt ?: entry.createdAt ?: 0L,
        )
    }
}

/**
 * Per-account user rating/review row, scoped by immutable `accountId`.
 */
@Entity(
    tableName = "local_reviews",
    primaryKeys = ["accountId", "kindRaw", "trackableId"],
)
data class LocalReviewEntity(
    val accountId: String,
    val kindRaw: Int,
    val trackableId: String,
    val remoteId: String? = null,
    val score: Double,
    val description: String? = null,
    val isSpoiler: Boolean = false,
    val recommendation: Int? = null,
    val updatedAtEpoch: Long = 0L,
) {
    fun trackableKey(): TrackableKey = TrackableKey(kindRaw = kindRaw, trackableId = trackableId)

    companion object {
        fun fromSyncReview(
            accountId: String,
            kindRaw: Int,
            trackableId: String,
            review: LibrarySyncReview,
        ): LocalReviewEntity = LocalReviewEntity(
            accountId = accountId,
            kindRaw = kindRaw,
            trackableId = trackableId,
            remoteId = review.id,
            score = review.score,
            description = review.description,
            isSpoiler = review.isSpoiler,
            recommendation = review.recommendation?.rawValue,
            updatedAtEpoch = review.updatedAt ?: review.createdAt ?: 0L,
        )
    }
}

/**
 * Per-account watched episode state, persisted across process death.
 */
@Entity(
    tableName = "local_watched_episodes",
    primaryKeys = ["accountId", "episodeId"],
    indices = [
        Index(value = ["accountId", "showId"]),
    ],
)
data class LocalWatchedEpisodeEntity(
    val accountId: String,
    val episodeId: String,
    val showId: String? = null,
    val isWatched: Boolean = true,
    val watchedAtEpoch: Long? = null,
    val updatedAtEpoch: Long = 0L,
)

/**
 * Per-account upcoming reminder episode snapshot returned by `POST /me/library/sync`.
 */
@Entity(
    tableName = "local_episode_snapshots",
    primaryKeys = ["accountId", "episodeId"],
    indices = [
        Index(value = ["accountId", "trackableId", "startedAtEpoch"]),
    ],
)
data class LocalEpisodeSnapshotEntity(
    val accountId: String,
    val episodeId: String,
    val trackableId: String,
    val seasonNumber: Int? = null,
    val number: Int? = null,
    val numberTotal: Int? = null,
    val title: String? = null,
    val startedAtEpoch: Long? = null,
    val bannerUrl: String? = null,
) {
    companion object {
        fun fromSyncEpisode(
            accountId: String,
            episode: LibrarySyncEpisode,
        ): LocalEpisodeSnapshotEntity = LocalEpisodeSnapshotEntity(
            accountId = accountId,
            episodeId = episode.id,
            trackableId = episode.trackableID,
            seasonNumber = episode.seasonNumber,
            number = episode.number,
            numberTotal = episode.numberTotal,
            title = null,
            startedAtEpoch = episode.startedAt,
            bannerUrl = episode.bannerURL?.takeIf { it.isNotBlank() },
        )
    }
}

/**
 * Per-account personal notes stored locally with optional pending sync flag.
 */
@Entity(
    tableName = "local_notes",
    primaryKeys = ["accountId", "kindRaw", "itemId"],
)
data class LocalNoteEntity(
    val accountId: String,
    val kindRaw: Int,
    val itemId: String,
    val body: String,
    val updatedAtEpoch: Long = 0L,
    val pendingSync: Boolean = false,
)

/**
 * Per-account delta sync cursor and throttle metadata per stream (`entries`, `shows`, `literatures`, `games`).
 */
@Entity(
    tableName = "local_sync_cursors",
    primaryKeys = ["accountId", "stream"],
)
data class LocalSyncCursorEntity(
    val accountId: String,
    val stream: String,
    val cursorUpdatedAt: String? = null,
    val cursorId: String? = null,
    val cursorSyncedAt: Long? = null,
    val syncedAtEpoch: Long = 0L,
    val lastServerStateVersion: Long? = null,
    val fullSyncInProgress: Boolean = false,
    val throttledUntilEpochMs: Long? = null,
) {
    companion object {
        const val STREAM_ENTRIES = "entries"
        const val STREAM_SHOWS = "shows"
        const val STREAM_LITERATURES = "literatures"
        const val STREAM_GAMES = "games"
        const val STREAM_META = "__meta__"
    }
}

/**
 * Per-account durable offline mutation outbox queue row.
 */
@Entity(
    tableName = "local_outbox_operations",
    primaryKeys = ["id"],
    indices = [
        Index(value = ["accountId", "createdAtEpochMs"]),
        Index(value = ["accountId", "kindRaw", "trackableId", "targetId", "operationTypeRaw"]),
    ],
)
data class LocalOutboxOperationEntity(
    val id: String,
    val accountId: String,
    val kindRaw: Int,
    val trackableId: String,
    val targetId: String = "",
    val operationTypeRaw: Int,
    val payloadJson: String,
    val baseStateJson: String? = null,
    val seedJson: String? = null,
    val attemptCount: Int = 0,
    val createdAtEpochMs: Long,
    val lastAttemptAtEpochMs: Long? = null,
    val nextRetryAtEpochMs: Long? = null,
    val lastError: String? = null,
    val status: String = STATUS_PENDING,
) {
    fun trackableKey(): TrackableKey = TrackableKey(kindRaw = kindRaw, trackableId = trackableId)

    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_IN_FLIGHT = "IN_FLIGHT"
        const val STATUS_FAILED = "FAILED"
    }
}

/**
 * Per-account cached timeline message (`for-you` / `following`) for instant cold start & offline read.
 */
@Entity(
    tableName = "local_feed_snapshots",
    primaryKeys = ["accountId", "tabKey", "messageId"],
    indices = [
        Index(value = ["accountId", "tabKey", "position"]),
    ],
)
data class LocalFeedSnapshotEntity(
    val accountId: String,
    val tabKey: String,
    val messageId: String,
    val position: Int,
    val payloadJson: String,
    val cachedAtEpochMs: Long,
)

/**
 * Per-account pagination cursor associated with a cached feed timeline tab.
 */
@Entity(
    tableName = "local_feed_cursors",
    primaryKeys = ["accountId", "tabKey"],
)
data class LocalFeedCursorEntity(
    val accountId: String,
    val tabKey: String,
    val nextCursor: String? = null,
    val updatedAtEpochMs: Long,
)

/**
 * Per-account composer draft stored in Room (replaces legacy `PREF_FEED_DRAFTS`).
 */
@Entity(
    tableName = "local_feed_drafts",
    primaryKeys = ["accountId", "slot"],
    indices = [
        Index(value = ["accountId", "savedAtMillis"]),
    ],
)
data class LocalFeedDraftEntity(
    val accountId: String,
    val slot: String,
    val text: String,
    val isNSFW: Boolean = false,
    val isSpoiler: Boolean = false,
    val pollOptionsJson: String? = null,
    val pollDurationMinutes: Int? = null,
    val mentionsJson: String = "[]",
    val savedAtMillis: Long,
)

/**
 * Per-account starred GIF entry stored in Room (replaces legacy `PREF_FEED_FAVORITE_GIFS`).
 */
@Entity(
    tableName = "local_feed_favorite_gifs",
    primaryKeys = ["accountId", "url"],
    indices = [
        Index(value = ["accountId", "savedAtMillis"]),
    ],
)
data class LocalFeedFavoriteGifEntity(
    val accountId: String,
    val url: String,
    val previewUrl: String,
    val description: String = "",
    val savedAtMillis: Long,
)

/**
 * Per-account recently used emoji/sticker glyph with decayed score (replaces legacy `PREF_FEED_RECENT_GLYPHS`).
 */
@Entity(
    tableName = "local_feed_recent_glyphs",
    primaryKeys = ["accountId", "entry"],
    indices = [
        Index(value = ["accountId", "score"]),
    ],
)
data class LocalFeedRecentGlyphEntity(
    val accountId: String,
    val entry: String,
    val score: Double = 1.0,
    val lastUsedAtMillis: Long,
)

/**
 * Per-account feed bookmark row (backend-ready schema for `/feed/bookmarks`).
 */
@Entity(
    tableName = "local_feed_bookmarks",
    primaryKeys = ["accountId", "messageId"],
    indices = [
        Index(value = ["accountId", "bookmarkedAtEpochMs"]),
    ],
)
data class LocalFeedBookmarkEntity(
    val accountId: String,
    val messageId: String,
    val payloadJson: String,
    val bookmarkedAtEpochMs: Long,
)
