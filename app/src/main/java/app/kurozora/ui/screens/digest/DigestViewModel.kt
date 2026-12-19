package app.kurozora.ui.screens.digest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.explore.ItemType
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.WeeklyDigestSectionKind
import kurozorakit.data.models.digest.WeeklyDigestMomentum
import kurozorakit.data.models.digest.WeeklyDigestSection
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.show.Show
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

/** Which kind of item a digest section lists. */
enum class DigestItemKind { SHOW, GAME, EPISODE, PERSON, NONE }

/**
 * One renderable section of the weekly digest.
 *
 * @property itemIds identities of the section's items, in server order.
 */
data class DigestSectionUi(
    val kind: WeeklyDigestSectionKind,
    val title: String?,
    val subtitle: String?,
    val itemKind: DigestItemKind,
    val itemIds: List<String>,
    val momentum: WeeklyDigestMomentum? = null,
) {
    /** A stable key for lazy lists. */
    val key: String get() = "digest_${kind.name}"
}

data class DigestState(
    val sections: List<DigestSectionUi> = emptyList(),
    val shows: Map<String, Show> = emptyMap(),
    val games: Map<String, Game> = emptyMap(),
    val episodes: Map<String, Episode> = emptyMap(),
    val people: Map<String, Person> = emptyMap(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasLoaded: Boolean = false,
    val error: String? = null,
    val isOffline: Boolean = false,
)

/** The item kind each section lists, matching the relationship the backend attaches to it. */
fun WeeklyDigestSectionKind.itemKind(): DigestItemKind = when (this) {
    WeeklyDigestSectionKind.hero,
    WeeklyDigestSectionKind.becauseYouWatched,
    WeeklyDigestSectionKind.dropIn,
    WeeklyDigestSectionKind.rescueOnHold,
    WeeklyDigestSectionKind.rescuePlanning,
    WeeklyDigestSectionKind.premiering -> DigestItemKind.SHOW
    WeeklyDigestSectionKind.newReleases,
    WeeklyDigestSectionKind.releasing -> DigestItemKind.GAME
    WeeklyDigestSectionKind.newEpisodes,
    WeeklyDigestSectionKind.finales,
    WeeklyDigestSectionKind.trending -> DigestItemKind.EPISODE
    WeeklyDigestSectionKind.birthdays -> DigestItemKind.PERSON
    WeeklyDigestSectionKind.momentum,
    WeeklyDigestSectionKind.growth,
    WeeklyDigestSectionKind.unknown -> DigestItemKind.NONE
}

/**
 * Maps the API sections to renderable ones in `position` order, dropping unknown kinds and
 * sections with nothing to show (the iOS app does the same).
 */
fun buildDigestSections(sections: List<WeeklyDigestSection>): List<DigestSectionUi> =
    sections.sortedBy { it.attributes.position }.mapNotNull { section ->
        val kind = section.attributes.sectionKind
        val itemKind = kind.itemKind()
        val rel = section.relationships
        val ids = when (itemKind) {
            DigestItemKind.SHOW -> rel?.shows?.data?.map { it.id }
            DigestItemKind.GAME -> rel?.games?.data?.map { it.id }
            DigestItemKind.EPISODE -> rel?.episodes?.data?.map { it.id }
            DigestItemKind.PERSON -> rel?.people?.data?.map { it.id }
            DigestItemKind.NONE -> null
        }.orEmpty().filter { it.isNotBlank() }
        val ui = DigestSectionUi(
            kind = kind,
            title = section.attributes.title?.takeIf { it.isNotBlank() },
            subtitle = section.attributes.subtitle?.takeIf { it.isNotBlank() },
            itemKind = itemKind,
            itemIds = if (kind == WeeklyDigestSectionKind.hero) ids.take(1) else ids,
            momentum = section.attributes.momentum,
        )
        val keep = when (kind) {
            WeeklyDigestSectionKind.unknown -> false
            WeeklyDigestSectionKind.momentum -> ui.momentum?.let { it.hasMomentum || it.episodesWatched > 0 || it.finishedCount > 0 } == true
            WeeklyDigestSectionKind.growth -> ui.subtitle != null
            else -> ui.itemIds.isNotEmpty()
        }
        ui.takeIf { keep }
    }.distinctBy { it.kind }

/**
 * Loads the signed-in user's weekly digest (`GET /v1/me/digest`) and hydrates every section's
 * identities with one batched request per item type.
 */
class DigestViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
) : ViewModel() {
    private val _state = MutableStateFlow(DigestState())
    val state: StateFlow<DigestState> = _state.asStateFlow()

    private var job: Job? = null

    /** Loads the digest once; later calls are no-ops until [refresh] or [retry]. */
    fun loadIfNeeded() {
        val current = _state.value
        if (current.hasLoaded || current.isLoading) return
        load(isRefresh = false)
    }

    fun refresh() = load(isRefresh = true)

    fun retry() = load(isRefresh = false)

    private fun load(isRefresh: Boolean) {
        job?.cancel()
        _state.update {
            it.copy(
                isLoading = !isRefresh,
                isRefreshing = isRefresh,
                error = if (isRefresh) it.error else null,
                isOffline = false,
            )
        }
        job = viewModelScope.launch {
            when (val res = kurozoraKit.user().getMyDigest()) {
                is Result.Success -> {
                    val sections = buildDigestSections(res.data.data)
                    fun idsOf(kind: DigestItemKind) = sections.filter { it.itemKind == kind }.flatMap { it.itemIds }.distinct()
                    val (shows, games, episodes, people) = coroutineScope {
                        val s = async { fetch<Show>(ItemType.Show, idsOf(DigestItemKind.SHOW)) }
                        val g = async { fetch<Game>(ItemType.Game, idsOf(DigestItemKind.GAME)) }
                        val e = async { fetch<Episode>(ItemType.Episode, idsOf(DigestItemKind.EPISODE)) }
                        val p = async { fetch<Person>(ItemType.Person, idsOf(DigestItemKind.PERSON)) }
                        listOf(s.await(), g.await(), e.await(), p.await())
                    }
                    @Suppress("UNCHECKED_CAST")
                    _state.update {
                        it.copy(
                            sections = sections,
                            shows = shows as Map<String, Show>,
                            games = games as Map<String, Game>,
                            episodes = episodes as Map<String, Episode>,
                            people = people as Map<String, Person>,
                            isLoading = false,
                            isRefreshing = false,
                            hasLoaded = true,
                            error = null,
                            isOffline = false,
                        )
                    }
                }
                is Result.Error -> _state.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = ErrorMessageProvider.getMessage(res.error),
                        isOffline = res.error is KurozoraError.OfflineError,
                    )
                }
            }
        }
    }

    private suspend fun <T : Any> fetch(type: ItemType, ids: List<String>): Map<String, T> =
        if (ids.isEmpty()) emptyMap() else itemBatchFetcher.fetchTyped(type, ids)
}

/** A headline number of the momentum card. */
enum class DigestStatKind { EPISODES, TIME, FINISHED }

data class DigestStat(val kind: DigestStatKind, val value: Int)

/** A supporting line of the momentum card. */
sealed interface DigestNote {
    data class Milestone(val remaining: Int, val milestone: Int) : DigestNote
    data class Streak(val weeks: Int) : DigestNote
}

/** The momentum card's numbers, in the order and with the rules the iOS app uses. */
fun digestMomentumStats(momentum: WeeklyDigestMomentum): List<DigestStat> = buildList {
    if (momentum.episodesWatched > 0) {
        add(DigestStat(DigestStatKind.EPISODES, momentum.episodesWatched))
        if (momentum.secondsWatched >= 60) add(DigestStat(DigestStatKind.TIME, momentum.secondsWatched))
    }
    if (momentum.finishedCount > 0) add(DigestStat(DigestStatKind.FINISHED, momentum.finishedCount))
}

/** The milestone line (once the user has any watched episodes) and the streak line (two weeks or more). */
fun digestMomentumNotes(momentum: WeeklyDigestMomentum): List<DigestNote> = buildList {
    if (momentum.lifetimeEpisodes > 0 && momentum.nextMilestone > 0 && momentum.episodesToMilestone > 0) {
        add(DigestNote.Milestone(momentum.episodesToMilestone, momentum.nextMilestone))
    }
    if (momentum.weekStreak >= 2) add(DigestNote.Streak(momentum.weekStreak))
}

/** Splits a watch time into whole hours and remaining minutes. */
fun digestDurationParts(seconds: Int): Pair<Int, Int> {
    val totalMinutes = seconds.coerceAtLeast(0) / 60
    return totalMinutes / 60 to totalMinutes % 60
}
