package app.kurozora.ui.screens.upnext

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.util.PagedState
import app.kurozora.core.util.ViewingDateSupport
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.explore.ItemType
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.episode.viewing.EpisodeViewing
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

/** The three lists of the Up Next screen, mirroring the web and iOS apps. */
enum class UpNextTab(val routeKey: String) {
    UP_NEXT("up-next"),
    RECENTLY_WATCHED("recently-watched"),
    JOURNAL("journal");

    companion object {
        fun fromRouteKey(key: String?): UpNextTab = entries.firstOrNull { it.routeKey == key } ?: UP_NEXT
    }
}

/** A day of the journal; [day] is null for viewings without a known date. */
data class JournalDay(val day: LocalDate?, val viewings: List<EpisodeViewing>)

data class UpNextState(
    val activeTab: UpNextTab = UpNextTab.UP_NEXT,
    val upNext: PagedState<Episode> = PagedState(),
    val recentlyWatched: PagedState<Episode> = PagedState(),
    val journal: PagedState<EpisodeViewing> = PagedState(),
    /** Hydrated episodes of journal viewings, keyed by public ID. */
    val journalEpisodes: Map<String, Episode> = emptyMap(),
    val isRefreshing: Boolean = false,
) {
    fun pageFor(tab: UpNextTab): PagedState<*> = when (tab) {
        UpNextTab.UP_NEXT -> upNext
        UpNextTab.RECENTLY_WATCHED -> recentlyWatched
        UpNextTab.JOURNAL -> journal
    }
}

/**
 * Groups viewings into journal days, newest day first, with undated viewings last.
 */
fun groupJournal(viewings: List<EpisodeViewing>, zone: ZoneId = ZoneId.systemDefault()): List<JournalDay> {
    val byDay = LinkedHashMap<LocalDate?, MutableList<EpisodeViewing>>()
    viewings.forEach { viewing ->
        byDay.getOrPut(ViewingDateSupport.journalDay(viewing, zone)) { mutableListOf() } += viewing
    }
    val dated = byDay.filterKeys { it != null }.entries
        .sortedByDescending { it.key }
        .map { (day, list) -> JournalDay(day, list.sortedByDescending { it.attributes.watchedAtTimestamp ?: 0L }) }
    val undated = byDay[null]?.let { listOf(JournalDay(null, it)) }.orEmpty()
    return dated + undated
}

/**
 * Loads the signed-in user's Up Next episodes, recently watched episodes, and the journal of
 * dated viewings (rewatches included), each with guarded cursor pagination.
 */
class UpNextViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
) : ViewModel() {
    private val _state = MutableStateFlow(UpNextState())
    val state: StateFlow<UpNextState> = _state.asStateFlow()

    private val jobs = mutableMapOf<UpNextTab, Job>()

    fun selectTab(tab: UpNextTab) {
        _state.update { it.copy(activeTab = tab) }
        val page = _state.value.pageFor(tab)
        if (page.totalCount == 0 && !page.isLoading && page.error == null) load(tab)
    }

    fun refresh() {
        val tab = _state.value.activeTab
        _state.update { it.copy(isRefreshing = true) }
        load(tab, isRefresh = true)
    }

    fun retry() = load(_state.value.activeTab)

    fun load(tab: UpNextTab, isRefresh: Boolean = false) {
        jobs[tab]?.cancel()
        setPage(tab) { it.startInitialLoad(clearExisting = !isRefresh) }
        jobs[tab] = viewModelScope.launch { fetch(tab, next = null) }
    }

    fun loadMore() {
        val tab = _state.value.activeTab
        val page = _state.value.pageFor(tab)
        if (!page.canLoadMore) return
        val next = page.nextUrl ?: return
        setPage(tab) { it.startLoadMore() }
        jobs[tab] = viewModelScope.launch { fetch(tab, next) }
    }

    private suspend fun fetch(tab: UpNextTab, next: String?) {
        val isInitial = next == null
        val result: Result<Unit> = when (tab) {
            UpNextTab.UP_NEXT, UpNextTab.RECENTLY_WATCHED -> {
                val res = if (tab == UpNextTab.UP_NEXT) {
                    kurozoraKit.user().getMyUpNextEpisodes(next = next, limit = 25)
                } else {
                    kurozoraKit.user().getMyWatchedEpisodes(next = next, limit = 25)
                }
                when (res) {
                    is Result.Success -> {
                        val ids = res.data.data.map { it.id }
                        val map = if (ids.isEmpty()) emptyMap() else itemBatchFetcher.fetchTyped<Episode>(ItemType.Episode, ids)
                        val episodes = ids.mapNotNull { map[it] }
                        updateEpisodes(tab) { page ->
                            if (isInitial) page.replaceItems(episodes, res.data.next) { it.id }
                            else page.appendItems(episodes, res.data.next) { it.id }
                        }
                        Result.Success(Unit)
                    }
                    is Result.Error -> Result.Error(res.error)
                }
            }
            UpNextTab.JOURNAL -> when (val res = kurozoraKit.user().getMyEpisodeViewings(next = next, limit = 50)) {
                is Result.Success -> {
                    val viewings = res.data.data
                    val missing = viewings.mapNotNull { it.relationships.episodeId }
                        .distinct()
                        .filterNot { _state.value.journalEpisodes.containsKey(it) }
                    val hydrated = if (missing.isEmpty()) emptyMap() else itemBatchFetcher.fetchTyped<Episode>(ItemType.Episode, missing)
                    _state.update { current ->
                        current.copy(
                            journal = if (isInitial) current.journal.replaceItems(viewings, res.data.next) { it.id }
                            else current.journal.appendItems(viewings, res.data.next) { it.id },
                            journalEpisodes = current.journalEpisodes + hydrated,
                            isRefreshing = false,
                        )
                    }
                    Result.Success(Unit)
                }
                is Result.Error -> Result.Error(res.error)
            }
        }
        if (result is Result.Error) {
            val message = ErrorMessageProvider.getMessage(result.error)
            val offline = result.error is KurozoraError.OfflineError
            setPage(tab) { if (isInitial) it.withInitialError(message, offline) else it.withLoadMoreError(message, offline) }
        }
        _state.update { it.copy(isRefreshing = false) }
    }

    private fun updateEpisodes(tab: UpNextTab, transform: (PagedState<Episode>) -> PagedState<Episode>) {
        _state.update {
            when (tab) {
                UpNextTab.UP_NEXT -> it.copy(upNext = transform(it.upNext))
                UpNextTab.RECENTLY_WATCHED -> it.copy(recentlyWatched = transform(it.recentlyWatched))
                UpNextTab.JOURNAL -> it
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun setPage(tab: UpNextTab, transform: (PagedState<Any?>) -> PagedState<Any?>) {
        _state.update {
            when (tab) {
                UpNextTab.UP_NEXT -> it.copy(upNext = transform(it.upNext as PagedState<Any?>) as PagedState<Episode>)
                UpNextTab.RECENTLY_WATCHED -> it.copy(recentlyWatched = transform(it.recentlyWatched as PagedState<Any?>) as PagedState<Episode>)
                UpNextTab.JOURNAL -> it.copy(journal = transform(it.journal as PagedState<Any?>) as PagedState<EpisodeViewing>)
            }
        }
    }
}
