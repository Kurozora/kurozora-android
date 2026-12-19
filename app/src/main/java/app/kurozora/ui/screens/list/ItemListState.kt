package app.kurozora.ui.screens.list

import app.kurozora.core.util.PagedState
import app.kurozora.ui.screens.explore.ItemType
import kurozorakit.data.models.language.Language

/**
 * Strongly-typed data source descriptor for [ItemListViewModel] and [ItemListScreen].
 * Supports Explore categories, Upcoming/Adapted/Trailers/Museum indexes, and extensible
 * detail sub-lists (Seasons, Cast, Songs, Staff, Studios, Reviews, Related, MoreByStudio).
 */
sealed interface ItemListSource {
    val cacheKey: String

    data class ExploreCategory(val categoryId: String) : ItemListSource {
        override val cacheKey: String = "explore:$categoryId"
    }

    data object UpcomingAnime : ItemListSource {
        override val cacheKey: String = "anime:upcoming"
    }

    data object UpcomingManga : ItemListSource {
        override val cacheKey: String = "manga:upcoming"
    }

    data object UpcomingGames : ItemListSource {
        override val cacheKey: String = "games:upcoming"
    }

    data object AdaptedManga : ItemListSource {
        override val cacheKey: String = "manga:adapted"
    }

    data object AdaptedGames : ItemListSource {
        override val cacheKey: String = "games:adapted"
    }

    data class Trailers(val mediaType: String = "anime") : ItemListSource {
        override val cacheKey: String = "trailers:$mediaType"
    }

    data class MuseumOverview(val mediaType: String = "anime") : ItemListSource {
        override val cacheKey: String = "museum:$mediaType"
    }

    data class MuseumYear(val mediaType: String = "anime", val year: Int) : ItemListSource {
        override val cacheKey: String = "museum:$mediaType:$year"
    }

    data class Catalog(val catalogType: String) : ItemListSource {
        override val cacheKey: String = "catalog:$catalogType"
    }

    data class ShowSubList(val showId: String, val kind: String) : ItemListSource {
        override val cacheKey: String = "show:$showId:$kind"
    }

    data class LiteratureSubList(val literatureId: String, val kind: String) : ItemListSource {
        override val cacheKey: String = "literature:$literatureId:$kind"
    }

    data class GameSubList(val gameId: String, val kind: String) : ItemListSource {
        override val cacheKey: String = "game:$gameId:$kind"
    }

    // Secondary detail paginated sub-routes (Phase 5)
    data class EpisodeReviews(val episodeId: String) : ItemListSource {
        override val cacheKey: String = "episode:$episodeId:reviews"
    }

    data class SongShows(val songId: String) : ItemListSource {
        override val cacheKey: String = "song:$songId:anime"
    }

    data class SongGames(val songId: String) : ItemListSource {
        override val cacheKey: String = "song:$songId:games"
    }

    data class SongReviews(val songId: String) : ItemListSource {
        override val cacheKey: String = "song:$songId:reviews"
    }

    data class CharacterShows(val characterId: String) : ItemListSource {
        override val cacheKey: String = "character:$characterId:anime"
    }

    data class CharacterLiteratures(val characterId: String) : ItemListSource {
        override val cacheKey: String = "character:$characterId:manga"
    }

    data class CharacterGames(val characterId: String) : ItemListSource {
        override val cacheKey: String = "character:$characterId:games"
    }

    data class CharacterPeople(val characterId: String) : ItemListSource {
        override val cacheKey: String = "character:$characterId:people"
    }

    data class CharacterReviews(val characterId: String) : ItemListSource {
        override val cacheKey: String = "character:$characterId:reviews"
    }

    data class PersonCharacters(val personId: String) : ItemListSource {
        override val cacheKey: String = "person:$personId:characters"
    }

    data class PersonShows(val personId: String) : ItemListSource {
        override val cacheKey: String = "person:$personId:anime"
    }

    data class PersonLiteratures(val personId: String) : ItemListSource {
        override val cacheKey: String = "person:$personId:manga"
    }

    data class PersonGames(val personId: String) : ItemListSource {
        override val cacheKey: String = "person:$personId:games"
    }

    data class PersonReviews(val personId: String) : ItemListSource {
        override val cacheKey: String = "person:$personId:reviews"
    }

    data class StudioShows(val studioId: String) : ItemListSource {
        override val cacheKey: String = "studio:$studioId:anime"
    }

    data class StudioLiteratures(val studioId: String) : ItemListSource {
        override val cacheKey: String = "studio:$studioId:manga"
    }

    data class StudioGames(val studioId: String) : ItemListSource {
        override val cacheKey: String = "studio:$studioId:games"
    }

    data class StudioPredecessors(val studioId: String) : ItemListSource {
        override val cacheKey: String = "studio:$studioId:predecessors"
    }

    data class StudioSuccessors(val studioId: String) : ItemListSource {
        override val cacheKey: String = "studio:$studioId:successors"
    }

    data class StudioReviews(val studioId: String) : ItemListSource {
        override val cacheKey: String = "studio:$studioId:reviews"
    }

    /** Episode credits: [kind] is `cast` or `staff`. */
    data class EpisodeSubList(val episodeId: String, val kind: String) : ItemListSource {
        override val cacheKey: String = "episode:$episodeId:$kind"
    }

    data class CharacterEpisodes(val characterId: String) : ItemListSource {
        override val cacheKey: String = "character:$characterId:episodes"
    }

    data class PersonEpisodes(val personId: String) : ItemListSource {
        override val cacheKey: String = "person:$personId:episodes"
    }
}

/** Whether [this] lists a cast whose voice language can be picked (anime, game or episode cast). */
val ItemListSource.supportsCastLanguages: Boolean
    get() = when (this) {
        is ItemListSource.ShowSubList -> kind.equals("cast", ignoreCase = true)
        is ItemListSource.GameSubList -> kind.equals("cast", ignoreCase = true)
        is ItemListSource.EpisodeSubList -> kind.equals("cast", ignoreCase = true)
        else -> false
    }

data class ReviewTargetSummary(
    val targetId: String,
    val targetKind: String,
    val targetTitle: String,
    val score: Double,
    val ratingsCount: Int,
    val positivePercent: Int,
    val givenRating: Double? = null,
    val givenReview: String? = null,
)

data class ItemListState(
    val source: ItemListSource? = null,
    val title: String = "",
    val subtitle: String = "",
    val itemType: ItemType = ItemType.Show,
    val page: PagedState<Any> = PagedState(),
    val items: Map<String, Any> = emptyMap(),
    val loadingItems: Set<String> = emptySet(),
    val reviewSummary: ReviewTargetSummary? = null,
    val isRefreshing: Boolean = false,
    /** Languages the listed cast is voiced in; empty when the source has no cast or only one language. */
    val castLanguages: List<Language> = emptyList(),
    /** The picked cast language code, or null for the server default. */
    val selectedCastLanguage: String? = null,
) {
    val itemIds: List<String> get() = page.ids
    val next: String? get() = page.nextUrl
    val hasMore: Boolean get() = page.hasMore
    val isLoading: Boolean get() = page.isLoading
    val isLoadingMore: Boolean get() = page.isLoadingMore
    val error: String? get() = page.error
    val loadMoreError: String? get() = page.loadMoreError
}
