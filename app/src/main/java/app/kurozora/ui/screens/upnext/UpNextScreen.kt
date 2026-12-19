package app.kurozora.ui.screens.upnext

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ViewingDateSupport
import app.kurozora.core.util.currentAppLocale
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ChoiceChip
import app.kurozora.ui.components.ChoiceChipRow
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteGridScrollHandler
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.cards.EpisodeCard
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.LocalKurozoraColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kurozorakit.data.enums.WatchStatus
import kurozorakit.data.models.episode.Episode

/**
 * `/up-next` (`/up-next/recently-watched`, `/up-next/journal`): the next episodes to watch,
 * recently watched episodes, and the journal of viewings grouped by day.
 */
@Composable
fun UpNextScreen(
    appState: KurozoraAppState,
    initialTab: UpNextTab = UpNextTab.UP_NEXT,
    viewModel: UpNextViewModel = kurozoraViewModel(key = "up-next:${appState.activeSettingsScope}"),
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val state by viewModel.state.collectAsState()
    val isSignedIn = appState.isAuthenticated || appState.isMockKitMode
    val gridState = rememberLazyGridState()

    LaunchedEffect(initialTab, isSignedIn) {
        if (isSignedIn) viewModel.selectTab(initialTab)
    }

    if (!isSignedIn) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.up_next_title), color = colors.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.up_next_sign_in_message),
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            TextButton(onClick = { appState.navigate("/sign-in") }) {
                Text(stringResource(R.string.nav_sign_in), color = colors.tint, fontWeight = FontWeight.SemiBold)
            }
        }
        return
    }

    val tab = state.activeTab
    val page = state.pageFor(tab)
    InfiniteGridScrollHandler(
        gridState = gridState,
        hasMore = page.hasMore,
        isLoadingMore = page.isLoadingMore,
        isInitialLoading = page.isLoading,
        onLoadMore = { viewModel.loadMore() },
    )

    val tabChoices = listOf(
        ChoiceChip(UpNextTab.UP_NEXT, stringResource(R.string.up_next_tab_up_next)),
        ChoiceChip(UpNextTab.RECENTLY_WATCHED, stringResource(R.string.up_next_tab_recently_watched)),
        ChoiceChip(UpNextTab.JOURNAL, stringResource(R.string.up_next_tab_journal)),
    )
    val journalDays = remember(state.journal.items) { groupJournal(state.journal.items) }
    val dayFormatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }

    val episodeCard: @Composable (Episode) -> Unit = { episode ->
        EpisodeCard(
            episode = episode,
            isWatched = appState.watchedEpisodes[episode.id] ?: (episode.attributes.watchStatus == WatchStatus.watched),
            onToggleWatched = { appState.toggleEpisodeWatched(episode.id) },
            onClick = { appState.navigate("/episodes/${episode.id}") },
        )
    }

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.fillMaxSize(),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val columns = when {
                maxWidth.value >= 1100f -> 3
                maxWidth.value >= 640f -> 2
                else -> 1
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = gridState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "up-next-header", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.up_next_title), color = colors.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        ChoiceChipRow(choices = tabChoices, selected = tab, onSelected = { viewModel.selectTab(it) })
                    }
                }

                when {
                    page.isLoading && page.totalCount == 0 -> item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = colors.tint)
                        }
                    }
                    page.error != null && page.totalCount == 0 -> item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                        ErrorState(message = page.error, onRetry = { viewModel.retry() })
                    }
                    page.totalCount == 0 -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = stringResource(
                                when (tab) {
                                    UpNextTab.UP_NEXT -> R.string.up_next_empty
                                    UpNextTab.RECENTLY_WATCHED -> R.string.up_next_recently_watched_empty
                                    UpNextTab.JOURNAL -> R.string.up_next_journal_empty
                                }
                            ),
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
                        )
                    }
                    tab == UpNextTab.UP_NEXT -> itemsIndexed(
                        items = state.upNext.items,
                        key = { idx, ep -> "upnext_${ep.id}_$idx" },
                    ) { _, ep -> episodeCard(ep) }
                    tab == UpNextTab.RECENTLY_WATCHED -> itemsIndexed(
                        items = state.recentlyWatched.items,
                        key = { idx, ep -> "watched_${ep.id}_$idx" },
                    ) { _, ep -> episodeCard(ep) }
                    else -> journalDays.forEachIndexed { dayIndex, journalDay ->
                        item(key = "journal-day_${journalDay.day ?: "undated"}_$dayIndex", span = { GridItemSpan(maxLineSpan) }) {
                            JournalDayHeader(
                                day = journalDay.day,
                                count = journalDay.viewings.size,
                                formatter = dayFormatter,
                            )
                        }
                        itemsIndexed(
                            items = journalDay.viewings,
                            key = { idx, viewing -> "journal_${viewing.id}_${dayIndex}_$idx" },
                        ) { _, viewing ->
                            val episode = viewing.relationships.episodeId?.let { state.journalEpisodes[it] }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (episode != null) episodeCard(episode)
                                val label = ViewingDateSupport.label(viewing, locale)
                                if (label != null) {
                                    Text(label, color = colors.textSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                item(key = "footer", span = { GridItemSpan(maxLineSpan) }) {
                    PaginationFooter(
                        isLoadingMore = page.isLoadingMore,
                        loadMoreError = page.loadMoreError,
                        hasMore = page.hasMore,
                        onRetry = { viewModel.loadMore() },
                    )
                }
            }
        }
    }
}

@Composable
private fun JournalDayHeader(day: LocalDate?, count: Int, formatter: DateTimeFormatter) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = day?.format(formatter) ?: stringResource(R.string.up_next_journal_undated),
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Text(text = "$count", color = colors.textSecondary, fontSize = 13.sp)
    }
}
