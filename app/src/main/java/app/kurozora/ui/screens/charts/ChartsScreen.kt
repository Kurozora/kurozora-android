package app.kurozora.ui.screens.charts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteListScrollHandler
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.ShimmerCard
import app.kurozora.ui.components.cards.AnimeCard
import app.kurozora.ui.components.cards.CharacterCard
import app.kurozora.ui.components.cards.EpisodeCard
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.components.cards.LiteratureCard
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.components.cards.PersonCard
import app.kurozora.ui.components.cards.SongCard
import app.kurozora.ui.components.cards.StudioCard
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.WatchStatus
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.studio.Studio

/**
 * Real paginated `ChartsScreen` (`/charts` & `/charts/{type}`) supporting all 8 live chart endpoints
 * (`Anime`, `Manga`, `Games`, `Episodes`, `Songs`, `Characters`, `People`, `Studios`) with
 * continuous rank badges (`#1`, `#2`, `#3`, ..., `#26`, ...) across pages.
 */
@Composable
fun ChartsScreen(
    chartCategory: String?,
    appState: KurozoraAppState,
    viewModel: ChartsViewModel = kurozoraViewModel(key = "charts")
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(chartCategory) {
        viewModel.selectTab(chartCategory)
    }

    var previousTabName by rememberSaveable { mutableStateOf(state.activeTab.name) }

    // Reset scroll position to top only when switching chart tabs, not on Back navigation re-entry
    LaunchedEffect(state.activeTab) {
        if (previousTabName != state.activeTab.name) {
            previousTabName = state.activeTab.name
            listState.scrollToItem(0)
        }
    }

    InfiniteListScrollHandler(
        listState = listState,
        hasMore = state.hasMore,
        isLoadingMore = state.isLoadingMore,
        isInitialLoading = state.isLoading,
        buffer = 4,
        onLoadMore = { viewModel.loadMore(state.activeTab) }
    )

    val activeTab = state.activeTab
    val ids = state.activeIds
    val hydrated = state.activeHydrated

    Column(modifier = Modifier.fillMaxSize()) {
        // Fixed header & 8-tab switcher so tabs remain accessible even after scrolling deep into Page 2+
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgPrimary)
                .padding(top = 14.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val activeTabLabel = when (activeTab) {
                        ChartTab.ANIME -> stringResource(R.string.nav_anime)
                        ChartTab.MANGA -> stringResource(R.string.nav_manga)
                        ChartTab.GAMES -> stringResource(R.string.nav_games)
                        ChartTab.EPISODES -> stringResource(R.string.detail_episodes)
                        ChartTab.SONGS -> stringResource(R.string.nav_songs)
                        ChartTab.CHARACTERS -> stringResource(R.string.nav_characters)
                        ChartTab.PEOPLE -> stringResource(R.string.nav_people)
                        ChartTab.STUDIOS -> stringResource(R.string.nav_studios)
                    }
                    Text(
                        text = "$activeTabLabel · ${stringResource(R.string.charts_title)}",
                        color = colors.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = stringResource(R.string.charts_subtitle),
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            // All 8 Live Chart Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChartTab.entries.forEach { tab ->
                    val isSelected = activeTab == tab
                    val tabLabel = when (tab) {
                        ChartTab.ANIME -> stringResource(R.string.nav_anime)
                        ChartTab.MANGA -> stringResource(R.string.nav_manga)
                        ChartTab.GAMES -> stringResource(R.string.nav_games)
                        ChartTab.EPISODES -> stringResource(R.string.detail_episodes)
                        ChartTab.SONGS -> stringResource(R.string.nav_songs)
                        ChartTab.CHARACTERS -> stringResource(R.string.nav_characters)
                        ChartTab.PEOPLE -> stringResource(R.string.nav_people)
                        ChartTab.STUDIOS -> stringResource(R.string.nav_studios)
                    }
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .background(if (isSelected) colors.tint else colors.bgPrimary)
                            .border(1.dp, colors.tint, KurozoraDimens.ShapeMd)
                            .clickable {
                                viewModel.selectTab(tab)
                                val target = "/charts/${tab.routeKey}"
                                if (appState.currentRoute != target) {
                                    appState.navigate(target)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = tabLabel.uppercase(),
                            color = if (isSelected) colors.btnTintedText else colors.tint,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        KurozoraPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refreshActiveTab() },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

        when {
            state.isLoading && ids.isEmpty() -> {
                item(key = "charts-loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 56.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = colors.tint)
                    }
                }
            }
            state.errorMessage != null && ids.isEmpty() -> {
                item(key = "charts-error") {
                    ErrorState(
                        message = state.errorMessage.orEmpty(),
                        onRetry = { viewModel.refreshActiveTab() }
                    )
                }
            }
            ids.isEmpty() -> {
                item(key = "charts-empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No ${activeTab.label.lowercase()} chart entries available.",
                            color = colors.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
            }
            else -> {
                itemsIndexed(
                    items = ids,
                    key = { idx, itemId -> "chart-${activeTab.routeKey}-${itemId}-$idx" }
                ) { idx, itemId ->
                    val rank = idx + 1
                    val entity = hydrated[itemId]
                    LaunchedEffect(activeTab, itemId) {
                        if (entity == null) {
                            viewModel.requestItemHydration(activeTab, itemId)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChartRankBadge(rank = rank)

                        Box(modifier = Modifier.weight(1f)) {
                            when (entity) {
                                is Show -> AnimeCard(
                                    show = entity,
                                    libraryStatus = appState.getLibraryStatus(
                                        KKLibrary.Kind.SHOWS,
                                        entity.id,
                                        entity.attributes.library?.status
                                    ),
                                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, entity.id, it) },
                                    onClick = { appState.navigateToEntity(entity) },
                                    viewMode = MediaCardViewMode.List,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                is Literature -> LiteratureCard(
                                    literature = entity,
                                    libraryStatus = appState.getLibraryStatus(
                                        KKLibrary.Kind.LITERATURES,
                                        entity.id,
                                        entity.attributes.library?.status
                                    ),
                                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.LITERATURES, entity.id, it) },
                                    onClick = { appState.navigateToEntity(entity) },
                                    viewMode = MediaCardViewMode.List,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                is Game -> GameCard(
                                    game = entity,
                                    libraryStatus = appState.getLibraryStatus(
                                        KKLibrary.Kind.GAMES,
                                        entity.id,
                                        entity.attributes.library?.status
                                    ),
                                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.GAMES, entity.id, it) },
                                    onClick = { appState.navigateToEntity(entity) },
                                    viewMode = MediaCardViewMode.List,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                is Episode -> EpisodeCard(
                                    episode = entity,
                                    isWatched = appState.watchedEpisodes[entity.id] ?: (entity.attributes.watchStatus == WatchStatus.watched),
                                    onToggleWatched = { appState.toggleEpisodeWatched(entity.id) },
                                    onClick = { appState.navigateToEntity(entity) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                is Song -> SongCard(
                                    song = entity,
                                    isPlaying = appState.nowPlayingSong?.id == entity.id && appState.isSongPlaying,
                                    onPlayPause = { appState.playOrPauseSong(entity) },
                                    onClick = { appState.navigateToEntity(entity) },
                                    compactRow = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                is Character -> CharacterCard(
                                    character = entity,
                                    onClick = { appState.navigateToEntity(entity) },
                                    compactRow = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                is Person -> PersonCard(
                                    person = entity,
                                    onClick = { appState.navigateToEntity(entity) },
                                    compactRow = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                is Studio -> StudioCard(
                                    studio = entity,
                                    onClick = { appState.navigateToEntity(entity) },
                                    compactRow = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                else -> ShimmerCard(modifier = Modifier.fillMaxWidth().height(92.dp))
                            }
                        }
                    }
                }
            }
        }

        item(key = "charts-pagination-footer") {
            PaginationFooter(
                isLoadingMore = state.isLoadingMore,
                loadMoreError = state.loadMoreError,
                hasMore = state.hasMore,
                onRetry = { viewModel.loadMore(activeTab) },
                showEndReached = ids.isNotEmpty()
            )
        }

        item(key = "charts-global-footer") {
            KurozoraGlobalFooter(
                onNavigate = { appState.navigate(it) }
            )
        }
        }
    }
    }
}

@Composable
private fun ChartRankBadge(rank: Int) {
    val colors = LocalKurozoraColors.current
    val (bg, fg) = when (rank) {
        1 -> Color(0xFFF59E0B) to Color(0xFF111827) // Gold
        2 -> Color(0xFF94A3B8) to Color(0xFF111827) // Silver
        3 -> Color(0xFFB45309) to Color.White       // Bronze
        else -> colors.bgSecondary to colors.textPrimary
    }
    Box(
        modifier = Modifier
            .widthIn(min = 44.dp)
            .clip(KurozoraDimens.ShapeLg)
            .background(bg)
            .border(1.dp, if (rank <= 3) bg else colors.borderPrimary, KurozoraDimens.ShapeLg)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "#$rank",
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            softWrap = false
        )
    }
}
