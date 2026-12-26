package app.kurozora.ui.screens.detail.season

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.usableImageUrl
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteGridScrollHandler
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.ShimmerCard
import app.kurozora.ui.components.ShimmerDetailBanner
import app.kurozora.ui.components.episodeGridColumns
import app.kurozora.ui.components.media.MediaLightboxItem
import app.kurozora.ui.components.performAppHaptic
import app.kurozora.ui.components.cards.EpisodeCard
import app.kurozora.ui.components.cards.SeasonCard
import app.kurozora.ui.screens.contribution.components.CatalogDetailLoadEffect
import app.kurozora.ui.screens.detail.DetailCollapsibleTextSection
import app.kurozora.ui.screens.profile.OrangeOutlinedFilterChipRow
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.launch
import kurozorakit.data.enums.WatchStatus

private val CanonFilterOptions = listOf(
    "ALL",
    "HIDE FILLERS",
    "FILLER"
)

/**
 * `SeasonDetailScreen` (`/seasons/{id}/episodes`) using a single-level [LazyColumn]
 * with real multi-page cursor pagination (`next` cursor, `limit = 25`), server-side `hideFillers`
 * filter, sorting, and real watched-status mutations.
 */
@Composable
fun SeasonDetailScreen(
    seasonId: String,
    appState: KurozoraAppState,
    viewModel: SeasonDetailViewModel = kurozoraViewModel(key = "season:$seasonId")
) {
    val colors = LocalKurozoraColors.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    val gridState = rememberLazyGridState()

    CatalogDetailLoadEffect(
        appState = appState,
        kind = kurozorakit.data.enums.ContributionEntryKind.SEASON,
        entryId = seasonId,
        resolvedId = state.season?.id,
    ) { forceRefresh ->
        viewModel.fetchSeasonEpisodes(seasonId, forceRefresh = forceRefresh)
    }

    if (state.isLoading && state.season == null) {
        ShimmerDetailBanner()
        return
    }
    if (state.errorMessage != null && state.season == null) {
        ErrorState(
            message = state.errorMessage.orEmpty(),
            onRetry = { viewModel.fetchSeasonEpisodes(seasonId, forceRefresh = true) }
        )
        return
    }
    val season = state.season ?: return

    var searchQuery by remember(seasonId) { mutableStateOf("") }
    var isSortMenuOpen by remember(seasonId) { mutableStateOf(false) }

    InfiniteGridScrollHandler(
        gridState = gridState,
        hasMore = state.hasMore,
        isLoadingMore = state.isLoadingMore,
        isInitialLoading = state.episodePage.isLoading,
        buffer = 4,
        onLoadMore = { viewModel.loadMoreEpisodes() }
    )

    // Compute visible episode IDs respecting client-side search/filler-only filter & sort
    val visibleEpisodeIds = remember(
        state.episodeIds,
        state.hydratedEpisodes,
        state.selectedCanonFilter,
        state.sortOption,
        searchQuery,
    ) {
        val baseIds = state.episodeIds.filter { id ->
            val ep = state.hydratedEpisodes[id] ?: return@filter (
                searchQuery.isBlank() && state.selectedCanonFilter != "FILLER"
            )
            val canonOk = when (state.selectedCanonFilter) {
                "FILLER" -> ep.attributes.isFiller
                "HIDE FILLERS" -> !ep.attributes.isFiller
                else -> true
            }
            val queryOk = searchQuery.isBlank() ||
                ep.attributes.title.contains(searchQuery, ignoreCase = true) ||
                ep.attributes.number.toString().contains(searchQuery.trim())
            canonOk && queryOk
        }

        when (state.sortOption) {
            EpisodeSortOption.EPISODE_ASC -> baseIds
            EpisodeSortOption.EPISODE_DESC -> baseIds.sortedByDescending { id ->
                state.hydratedEpisodes[id]?.attributes?.number ?: Int.MIN_VALUE
            }
            EpisodeSortOption.HIGHEST_RATED -> baseIds.sortedByDescending { id ->
                state.hydratedEpisodes[id]?.attributes?.stats?.ratingAverage ?: -1.0
            }
            EpisodeSortOption.AIR_DATE -> baseIds.sortedByDescending { id ->
                state.hydratedEpisodes[id]?.attributes?.startedAtTimestamp ?: Long.MIN_VALUE
            }
        }
    }

    val hydratedVisible = remember(visibleEpisodeIds, state.hydratedEpisodes) {
        visibleEpisodeIds.mapNotNull { state.hydratedEpisodes[it] }
    }
    val allWatched = hydratedVisible.isNotEmpty() && hydratedVisible.all { ep ->
        appState.watchedEpisodes[ep.id] ?: (ep.attributes.watchStatus == WatchStatus.watched)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = episodeGridColumns(maxWidth.value)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(
                key = "season-header-$seasonId",
                span = { GridItemSpan(maxLineSpan) }
            ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.clickable { appState.navigateBack() },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = colors.tint,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(stringResource(R.string.action_back), color = colors.tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${stringResource(R.string.detail_stat_season)} ${season.attributes.number}: ${season.attributes.title}",
                            color = colors.textPrimary,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val totalCount = if (season.attributes.episodeCount > 0) season.attributes.episodeCount else state.episodeIds.size
                        val epCountLabel = pluralStringResource(R.plurals.plural_episodes, totalCount, totalCount)
                        val loadedLabel = buildString {
                            append(epCountLabel)
                            if (state.episodeIds.isNotEmpty()) {
                                append(" · ${state.episodeIds.size}")
                                if (state.hasMore) append("+")
                            }
                        }
                        Text(
                            text = loadedLabel,
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .clip(KurozoraDimens.ShapeFull)
                                .background(if (allWatched) colors.bgTertiary else colors.tint)
                                .clickable(enabled = !state.isMutatingWatchStatus) {
                                    if (appState.isAuthenticated || appState.isMockKitMode) {
                                        scope.launch {
                                            val (newStatus, err) = viewModel.markSeasonWatched()
                                            if (err != null) {
                                                appState.presentAlert("Update Failed", err)
                                            } else if (newStatus != null) {
                                                val watchedBool = newStatus == WatchStatus.watched
                                                hydratedVisible.forEach { appState.watchedEpisodes[it.id] = watchedBool }
                                            }
                                        }
                                    } else {
                                        appState.presentAlert(
                                            "Sign In Required",
                                            "Sign in with your Kurozora Account to mark episodes as watched."
                                        )
                                        appState.navigate("/sign-in")
                                    }
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when {
                                    state.isMutatingWatchStatus -> "UPDATING..."
                                    allWatched -> "ALL WATCHED ✓"
                                    else -> "MARK ALL WATCHED"
                                },
                                color = if (allWatched) colors.textPrimary else colors.btnTintedText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, CircleShape)
                                .clickable { appState.navigate("/seasons/${season.id}/edit") },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit), tint = colors.textPrimary, modifier = Modifier.size(15.dp))
                        }
                    }
                }

                // Redesigned Season summary card (3:4 poster + Premiere/Episodes/Score table) right before Synopsis
                val seasonPosterUrl = season.attributes.poster.usableImageUrl()
                val seasonPosterSubtitle = stringResource(R.string.lightbox_poster)
                SeasonCard(
                    season = season,
                    onClick = {},
                    onPosterClick = seasonPosterUrl?.let { url ->
                        {
                            appState.openMediaLightbox(
                                items = listOf(
                                    MediaLightboxItem(
                                        url = url,
                                        title = season.attributes.title.ifBlank { "Season ${season.attributes.number}" },
                                        subtitle = seasonPosterSubtitle,
                                    )
                                )
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                season.attributes.synopsis?.takeIf { it.isNotBlank() }?.let { synopsis ->
                    DetailCollapsibleTextSection(
                        title = stringResource(R.string.detail_synopsis),
                        text = synopsis,
                        key = season.id,
                    )
                }

                SeasonEpisodeSearchToolbar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onSearchTipsClick = { appState.isSearchTipsModalOpen = true },
                    onRandomClick = {
                        if (hydratedVisible.isNotEmpty()) {
                            appState.navigate("/episodes/${hydratedVisible.random().id}")
                        }
                    },
                )

                // Server-side Hide Fillers / Canon filter chips + Real Sort dropdown
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        OrangeOutlinedFilterChipRow(
                            options = CanonFilterOptions,
                            selected = state.selectedCanonFilter,
                            onSelect = { viewModel.selectCanonFilter(it) }
                        )
                    }

                    Box {
                        Row(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                .clickable { isSortMenuOpen = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = stringResource(R.string.season_sort_episodes),
                                tint = colors.tint,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = state.sortOption.label,
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        DropdownMenu(
                            expanded = isSortMenuOpen,
                            onDismissRequest = { isSortMenuOpen = false },
                            modifier = Modifier
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                        ) {
                            EpisodeSortOption.entries.forEach { option ->
                                val selected = option == state.sortOption
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (selected) "✓ ${option.label}" else option.label,
                                            color = if (selected) colors.tint else colors.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        viewModel.selectSortOption(option)
                                        isSortMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.episodePage.isLoading && state.episodeIds.isEmpty()) {
            item(
                key = "season-episodes-loading-$seasonId",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = colors.tint, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                    Text(
                        text = stringResource(R.string.season_loading_episodes),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
            }
        } else if (state.episodePage.error != null && state.episodeIds.isEmpty()) {
            item(
                key = "season-episodes-error-$seasonId",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                ErrorState(
                    message = state.episodePage.error.orEmpty(),
                    onRetry = { viewModel.fetchSeasonEpisodes(seasonId, forceRefresh = true) }
                )
            }
        } else if (visibleEpisodeIds.isEmpty()) {
            item(
                key = "season-episodes-empty-$seasonId",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeXl)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.season_no_matching_episodes),
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            itemsIndexed(
                items = visibleEpisodeIds,
                key = { index, epId -> "season_${seasonId}_ep_${epId}_$index" }
            ) { _, epId ->
                val ep = state.hydratedEpisodes[epId]
                LaunchedEffect(epId) {
                    if (ep == null) {
                        viewModel.requestEpisodeHydration(epId)
                    }
                }
                if (ep != null) {
                    val watched = appState.watchedEpisodes[ep.id] ?: (ep.attributes.watchStatus == WatchStatus.watched)
                    val haptic = LocalHapticFeedback.current
                    EpisodeCard(
                        episode = ep,
                        isWatched = watched,
                        onToggleWatched = {
                            if (appState.isAuthenticated || appState.isMockKitMode) {
                                performAppHaptic(haptic, appState.hapticsEnabled, HapticFeedbackType.LongPress)
                                scope.launch {
                                    val (isNowWatched, err) = viewModel.toggleEpisodeWatched(ep.id)
                                    if (err != null) {
                                        appState.presentAlert("Update Failed", err)
                                    } else if (isNowWatched != null) {
                                        appState.watchedEpisodes[ep.id] = isNowWatched
                                    }
                                }
                            } else {
                                appState.presentAlert(
                                    "Sign In Required",
                                    "Sign in with your Kurozora Account to track watched episodes."
                                )
                                appState.navigate("/sign-in")
                            }
                        },
                        onClick = { appState.navigate("/episodes/${ep.id}") },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    ShimmerCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    )
                }
            }
        }

        item(
            key = "season-pagination-footer-$seasonId",
            span = { GridItemSpan(maxLineSpan) }
        ) {
            PaginationFooter(
                isLoadingMore = state.isLoadingMore,
                loadMoreError = state.loadMoreError,
                hasMore = state.hasMore,
                onRetry = { viewModel.loadMoreEpisodes() },
                showEndReached = state.episodeIds.isNotEmpty()
            )
        }

        item(
            key = "season-global-footer-$seasonId",
            span = { GridItemSpan(maxLineSpan) }
        ) {
            Column {
                KurozoraGlobalFooter(
                    onNavigate = { appState.navigate(it) }
                )
                Spacer(modifier = Modifier.height(80.dp))
            }
        }
        }
    }
}

@Composable
private fun SeasonEpisodeSearchToolbar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchTipsClick: () -> Unit,
    onRandomClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    var isOverflowMenuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(38.dp)
                .clip(KurozoraDimens.ShapeMd)
                .background(colors.bgSecondary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (query.isEmpty()) {
                Text(stringResource(R.string.nav_search_placeholder), color = colors.textSecondary, fontSize = 13.sp)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = colors.textPrimary, fontSize = 13.sp),
                cursorBrush = SolidColor(colors.tint),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Box {
            IconButton(
                onClick = { isOverflowMenuOpen = true },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.action_more),
                    tint = colors.textSecondary
                )
            }
            DropdownMenu(
                expanded = isOverflowMenuOpen,
                onDismissRequest = { isOverflowMenuOpen = false },
                modifier = Modifier
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.search_tips_title), color = colors.textPrimary, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            tint = colors.textSecondary
                        )
                    },
                    onClick = {
                        isOverflowMenuOpen = false
                        onSearchTipsClick()
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.random_episode), color = colors.textPrimary, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Casino,
                            contentDescription = null,
                            tint = colors.textSecondary
                        )
                    },
                    onClick = {
                        isOverflowMenuOpen = false
                        onRandomClick()
                    }
                )
            }
        }
    }
}
