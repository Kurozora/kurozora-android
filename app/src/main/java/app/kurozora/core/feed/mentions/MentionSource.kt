package app.kurozora.core.feed.mentions

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.screens.explore.ItemType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.enums.KKSearchType
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.studio.Studio
import kurozorakit.data.models.user.User
import kurozorakit.shared.Result

/** Finds what can be tagged for what is being typed. */
interface MentionSource {
    /** [filter], for a catalog tag, keeps to one kind of item; null mixes all of them. */
    suspend fun search(kind: MentionTriggerKind, query: String, filter: MentionType? = null): Result<List<MentionCandidate>>
}

/**
 * Suggestions from the app's own search, since the API has no counterpart of the web's
 * `/feed/mentions/search`. Search returns identities, which [ItemBatchFetcher] fills in.
 *
 * Songs are left out: the API gives them no slug, and the web tags them by slug.
 * Hashtags get no suggestions, as the API has no hashtag search.
 */
class KurozoraMentionSource(
    private val kurozoraKit: KurozoraKit,
    private val fetcher: ItemBatchFetcher,
) : MentionSource {

    override suspend fun search(kind: MentionTriggerKind, query: String, filter: MentionType?): Result<List<MentionCandidate>> =
        when (kind) {
            MentionTriggerKind.User -> users(query)
            MentionTriggerKind.Catalog -> if (filter == null || filter == MentionType.User) catalog(query) else catalogOf(filter, query)
            MentionTriggerKind.Hashtag -> Result.Success(emptyList())
        }

    private suspend fun users(query: String): Result<List<MentionCandidate>> {
        val response = kurozoraKit.search().search(KKSearchScope.kurozora, listOf(KKSearchType.users), query, limit = USER_LIMIT)
        val ids = when (response) {
            is Result.Success -> response.data.data.users?.data?.map { it.id }.orEmpty()
            is Result.Error -> return response
        }
        val users = fetcher.fetchTyped<User>(ItemType.User, ids)
        return Result.Success(ids.mapNotNull { users[it] }.mapNotNull { it.toCandidate() })
    }

    private suspend fun catalog(query: String): Result<List<MentionCandidate>> {
        val response = kurozoraKit.search().search(KKSearchScope.kurozora, CATALOG_TYPES, query, limit = PER_KIND_LIMIT)
        val found = when (response) {
            is Result.Success -> response.data.data
            is Result.Error -> return response
        }
        val groups = coroutineScope {
            listOf(
                async { hydrate<Show>(ItemType.Show, found.shows?.data?.map { it.id }) { it.toCandidate() } },
                async { hydrate<Literature>(ItemType.Literature, found.literatures?.data?.map { it.id }) { it.toCandidate() } },
                async { hydrate<Game>(ItemType.Game, found.games?.data?.map { it.id }) { it.toCandidate() } },
                async { hydrate<Character>(ItemType.Character, found.characters?.data?.map { it.id }) { it.toCandidate() } },
                async { hydrate<Person>(ItemType.Person, found.people?.data?.map { it.id }) { it.toCandidate() } },
                async { hydrate<Studio>(ItemType.Studio, found.studios?.data?.map { it.id }) { it.toCandidate() } },
            ).awaitAll()
        }
        return Result.Success(MentionInsertion.interleave(groups, CATALOG_LIMIT))
    }

    /** One kind of item only, so the list has room for more of it. */
    private suspend fun catalogOf(type: MentionType, query: String): Result<List<MentionCandidate>> {
        val searchType = when (type) {
            MentionType.Anime -> KKSearchType.shows
            MentionType.Manga -> KKSearchType.literatures
            MentionType.Game -> KKSearchType.games
            MentionType.Character -> KKSearchType.characters
            MentionType.Person -> KKSearchType.people
            MentionType.Studio -> KKSearchType.studios
            MentionType.User -> KKSearchType.users
        }
        val response = kurozoraKit.search().search(KKSearchScope.kurozora, listOf(searchType), query, limit = CATALOG_LIMIT)
        val found = when (response) {
            is Result.Success -> response.data.data
            is Result.Error -> return response
        }
        val candidates = when (type) {
            MentionType.Anime -> hydrate<Show>(ItemType.Show, found.shows?.data?.map { it.id }) { it.toCandidate() }
            MentionType.Manga -> hydrate<Literature>(ItemType.Literature, found.literatures?.data?.map { it.id }) { it.toCandidate() }
            MentionType.Game -> hydrate<Game>(ItemType.Game, found.games?.data?.map { it.id }) { it.toCandidate() }
            MentionType.Character -> hydrate<Character>(ItemType.Character, found.characters?.data?.map { it.id }) { it.toCandidate() }
            MentionType.Person -> hydrate<Person>(ItemType.Person, found.people?.data?.map { it.id }) { it.toCandidate() }
            MentionType.Studio -> hydrate<Studio>(ItemType.Studio, found.studios?.data?.map { it.id }) { it.toCandidate() }
            MentionType.User -> emptyList()
        }
        return Result.Success(candidates)
    }

    private suspend fun <T : Any> hydrate(
        type: ItemType,
        ids: List<String>?,
        toCandidate: (T) -> MentionCandidate?,
    ): List<MentionCandidate> {
        if (ids.isNullOrEmpty()) return emptyList()
        val items = fetcher.fetchTyped<T>(type, ids)
        return ids.mapNotNull { items[it] }.mapNotNull(toCandidate)
    }

    private companion object {
        const val USER_LIMIT = 8
        const val PER_KIND_LIMIT = 3
        const val CATALOG_LIMIT = 12
        val CATALOG_TYPES = listOf(
            KKSearchType.shows,
            KKSearchType.literatures,
            KKSearchType.games,
            KKSearchType.characters,
            KKSearchType.people,
            KKSearchType.studios,
        )
    }
}

private fun candidate(type: MentionType, id: String, slug: String, title: String, image: String?) =
    if (slug.isBlank()) null else MentionCandidate(type, id, slug, title.ifBlank { slug }, image)

private fun User.toCandidate() = attributes.let { candidate(MentionType.User, id, it.slug, it.username, it.profile.usableImageUrl()) }
private fun Show.toCandidate() = attributes.let { candidate(MentionType.Anime, id, it.slug, it.title, it.poster.usableImageUrl()) }
private fun Literature.toCandidate() = attributes.let { candidate(MentionType.Manga, id, it.slug, it.title, it.poster.usableImageUrl()) }
private fun Game.toCandidate() = attributes.let { candidate(MentionType.Game, id, it.slug, it.title, it.poster.usableImageUrl()) }
private fun Character.toCandidate() = attributes.let { candidate(MentionType.Character, id, it.slug, it.name, it.profile.usableImageUrl()) }
private fun Person.toCandidate() = attributes.let { candidate(MentionType.Person, id, it.slug, it.fullName, it.profile.usableImageUrl()) }
private fun Studio.toCandidate() = attributes.let { candidate(MentionType.Studio, id, it.slug, it.name, (it.profile ?: it.logo).usableImageUrl()) }
