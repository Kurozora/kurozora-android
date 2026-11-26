package app.kurozora.core.items

import app.kurozora.ui.screens.explore.ItemType
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.show.cast.Cast
import kurozorakit.shared.Result

/**
 * Identity → Detail batch hydration helper using real KurozoraKit batch endpoints
 * with automatic deduplication and chunking (max 25 IDs per request).
 */
class ItemBatchFetcher(
    private val kurozoraKit: KurozoraKit,
    private val chunkSize: Int = 25,
) {
    suspend fun fetch(type: ItemType, ids: List<String>): Map<String, Any> {
        val uniqueIds = ids.filter { it.isNotBlank() }.distinct()
        if (uniqueIds.isEmpty()) return emptyMap()

        val merged = LinkedHashMap<String, Any>(uniqueIds.size)
        val effectiveChunk = chunkSize.coerceIn(1, 25)

        uniqueIds.chunked(effectiveChunk).forEach { chunk ->
            val part: Map<String, Any> = when (type) {
                ItemType.Show -> kurozoraKit.show().getShows(chunk)
                    .let { (it as? Result.Success)?.data?.data?.associateBy { s -> s.id } ?: emptyMap() }

                ItemType.Game -> kurozoraKit.game().getGames(chunk)
                    .let { (it as? Result.Success)?.data?.data?.associateBy { g -> g.id } ?: emptyMap() }

                ItemType.Literature -> kurozoraKit.literature().getLiteratures(chunk)
                    .let { (it as? Result.Success)?.data?.data?.associateBy { l -> l.id } ?: emptyMap() }

                ItemType.Character -> kurozoraKit.character().getCharacters(chunk)
                    .let { (it as? Result.Success)?.data?.data?.associateBy { c -> c.id } ?: emptyMap() }

                ItemType.Episode -> kurozoraKit.episode().getEpisodes(chunk)
                    .let { (it as? Result.Success)?.data?.data?.associateBy { e -> e.id } ?: emptyMap() }

                ItemType.Genre -> kurozoraKit.genre().getGenres(chunk)
                    .let { (it as? Result.Success)?.data?.data?.associateBy { g -> g.id } ?: emptyMap() }

                ItemType.Theme -> kurozoraKit.theme().getThemes(chunk)
                    .let { (it as? Result.Success)?.data?.data?.associateBy { t -> t.id } ?: emptyMap() }

                ItemType.Song -> kurozoraKit.song().getSongs(chunk)
                    .let { (it as? Result.Success)?.data?.data?.associateBy { s -> s.id } ?: emptyMap() }

                ItemType.Person -> kurozoraKit.people().getPeople(chunk)
                    .let { (it as? Result.Success)?.data?.data?.associateBy { p -> p.id } ?: emptyMap() }

                ItemType.Studio -> kurozoraKit.studio().getStudios(chunk)
                    .let { (it as? Result.Success)?.data?.data?.associateBy { s -> s.id } ?: emptyMap() }

                ItemType.Cast -> kurozoraKit.cast().getShowCastByIds(chunk)
                    .let { (it as? Result.Success)?.data?.data?.associateBy { c -> c.id } ?: emptyMap() }

                ItemType.Season -> kurozoraKit.season().getSeasons(chunk)
                    .let { (it as? Result.Success)?.data?.data?.associateBy { s -> s.id } ?: emptyMap() }

                ItemType.User -> kurozoraKit.user().getUsers(chunk)
                    .let { (it as? Result.Success)?.data?.data?.associateBy { u -> u.id } ?: emptyMap() }

                else -> emptyMap()
            }
            merged.putAll(part)
        }
        return merged
    }

    suspend fun fetchLiteratureCast(ids: List<String>): Map<String, Cast> {
        val uniqueIds = ids.filter { it.isNotBlank() }.distinct()
        if (uniqueIds.isEmpty()) return emptyMap()
        val merged = LinkedHashMap<String, Cast>(uniqueIds.size)
        uniqueIds.chunked(chunkSize.coerceIn(1, 25)).forEach { chunk ->
            val part = (kurozoraKit.cast().getLiteratureCastByIds(chunk) as? Result.Success)
                ?.data?.data?.associateBy { it.id } ?: emptyMap()
            merged.putAll(part)
        }
        return merged
    }

    suspend fun fetchGameCast(ids: List<String>): Map<String, Cast> {
        val uniqueIds = ids.filter { it.isNotBlank() }.distinct()
        if (uniqueIds.isEmpty()) return emptyMap()
        val merged = LinkedHashMap<String, Cast>(uniqueIds.size)
        uniqueIds.chunked(chunkSize.coerceIn(1, 25)).forEach { chunk ->
            val part = (kurozoraKit.cast().getGameCastByIds(chunk) as? Result.Success)
                ?.data?.data?.associateBy { it.id } ?: emptyMap()
            merged.putAll(part)
        }
        return merged
    }

    suspend fun fetchShows(ids: List<String>): Map<String, Show> =
        fetchTyped(ItemType.Show, ids)

    @Suppress("UNCHECKED_CAST")
    suspend fun <T : Any> fetchTyped(type: ItemType, ids: List<String>): Map<String, T> =
        fetch(type, ids) as Map<String, T>
}
