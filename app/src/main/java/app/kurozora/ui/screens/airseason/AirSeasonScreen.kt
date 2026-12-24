package app.kurozora.ui.screens.airseason

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteGridScrollHandler
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.MediaDisplayModeButton
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.resolveBrowseDefaultColumns
import app.kurozora.ui.components.resolveMediaGridColumns
import app.kurozora.ui.components.cards.AnimeCard
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.components.cards.LiteratureCard
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.SeasonOfYear

/**
 * Real `AirSeasonScreen` (`/air-season`, `/anime/seasons/{year}/{season}`, `/manga/seasons/...`, `/games/seasons/...`).
 *
 * Uses a single-level [LazyVerticalGrid] with Media Kind (`Anime`/`Manga`/`Games`), Season (`Winter`/`Spring`/`Summer`/`Fall`),
 * Year picker (`2026..1960`), and dynamic format filter chips.
 */
@Composable
fun AirSeasonScreen(
    mediaType: String = "anime",
    initialYear: Int? = null,
    initialSeason: String? = null,
    appState: KurozoraAppState,
    viewModel: AirSeasonViewModel = kurozoraViewModel(key = "airseason:$mediaType:${initialYear ?: ""}:${initialSeason.orEmpty()}")
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val gridState = rememberLazyGridState()
    var yearDropdownExpanded by remember { mutableStateOf(false) }
    var overrideViewMode by remember(appState.activeSettingsScope) { mutableStateOf<MediaCardViewMode?>(null) }
    var overrideColumns by remember(appState.activeSettingsScope) { mutableStateOf<Int?>(null) }
    val defaultBrowseMode = appState.defaultBrowseViewMode ?: MediaCardViewMode.Big
    val effectiveViewMode = overrideViewMode ?: defaultBrowseMode
    val isGameMedia = state.mediaType == "games" && state.games.isNotEmpty()

    LaunchedEffect(mediaType, initialYear, initialSeason) {
        viewModel.ensureLoaded(
            mediaType = mediaType,
            year = initialYear,
            season = initialSeason?.let { AirSeasonViewModel.parseSeason(it) },
        )
    }

    InfiniteGridScrollHandler(
        gridState = gridState,
        hasMore = state.hasMore,
        isLoadingMore = state.isLoadingMore,
        isInitialLoading = state.isLoading,
        buffer = 6,
        onLoadMore = { viewModel.loadMore() }
    )

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.fillMaxSize(),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val defaultBrowseCols = resolveBrowseDefaultColumns(
                browseSettingCols = appState.defaultBrowseGridColumns,
                viewMode = effectiveViewMode,
                maxWidthDp = maxWidth.value,
            )
            val effectiveColumns = overrideColumns ?: defaultBrowseCols
            val resolvedColumns = resolveMediaGridColumns(
                viewMode = effectiveViewMode,
                preferredColumns = effectiveColumns,
                maxWidthDp = maxWidth.value,
                isGame = isGameMedia,
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(resolvedColumns),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
        item(
            key = "airseason-header",
            span = { GridItemSpan(maxLineSpan) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val mediaTitle = when (state.mediaType) {
                    "manga" -> stringResource(R.string.nav_manga)
                    "games" -> stringResource(R.string.nav_games)
                    else -> stringResource(R.string.nav_anime)
                }
                val activeSeasonLabel = when (state.season) {
                    SeasonOfYear.SPRING -> stringResource(R.string.air_season_spring)
                    SeasonOfYear.SUMMER -> stringResource(R.string.air_season_summer)
                    SeasonOfYear.FALL -> stringResource(R.string.air_season_fall)
                    SeasonOfYear.WINTER -> stringResource(R.string.air_season_winter)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "$activeSeasonLabel ${state.year} $mediaTitle",
                            color = colors.textPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (state.isLoading) "Loading seasonal lineup..." else "${state.activeItemCount} titles",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }

                    // Prev / Next season quick steppers + Temporary Card View Switcher
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MediaDisplayModeButton(
                            viewMode = effectiveViewMode,
                            columns = effectiveColumns,
                            isOverridden = overrideViewMode != null || overrideColumns != null,
                            onViewModeSelected = { mode ->
                                overrideViewMode = if (mode == defaultBrowseMode) null else mode
                            },
                            onColumnsSelected = { cols ->
                                overrideColumns = if (cols == defaultBrowseCols) null else cols
                            },
                            onResetToDefault = {
                                overrideViewMode = null
                                overrideColumns = null
                            },
                        )
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, CircleShape)
                                .clickable { viewModel.stepSeason(-1) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.airseason_previous),
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, CircleShape)
                                .clickable { viewModel.stepSeason(1) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.airseason_next),
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // 1. Media Kind Selector: Anime / Manga / Games
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "anime" to stringResource(R.string.nav_anime),
                        "manga" to stringResource(R.string.nav_manga),
                        "games" to stringResource(R.string.nav_games),
                    ).forEach { (key, label) ->
                        val selected = state.mediaType == key
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(KurozoraDimens.ShapeLg)
                                .background(if (selected) colors.tint else colors.bgSecondary)
                                .border(1.dp, if (selected) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeLg)
                                .clickable { viewModel.selectMediaType(key) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (selected) colors.btnTintedText else colors.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 2. Season Selector + Year Dropdown Picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SeasonOfYear.entries.forEach { season ->
                            val selected = state.season == season
                            val seasonLabel = when (season) {
                                SeasonOfYear.SPRING -> stringResource(R.string.air_season_spring)
                                SeasonOfYear.SUMMER -> stringResource(R.string.air_season_summer)
                                SeasonOfYear.FALL -> stringResource(R.string.air_season_fall)
                                SeasonOfYear.WINTER -> stringResource(R.string.air_season_winter)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeMd)
                                    .background(if (selected) colors.tint else colors.bgPrimary)
                                    .border(1.dp, colors.tint, KurozoraDimens.ShapeMd)
                                    .clickable { viewModel.selectSeason(season) }
                                    .padding(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = seasonLabel,
                                    color = if (selected) colors.btnTintedText else colors.tint,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.padding(start = 8.dp)) {
                        Row(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                .clickable { yearDropdownExpanded = true }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = state.year.toString(),
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.airseason_select_year),
                                tint = colors.tint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = yearDropdownExpanded,
                            onDismissRequest = { yearDropdownExpanded = false },
                            modifier = Modifier
                                .background(colors.bgSecondary)
                                .heightIn(max = 320.dp)
                        ) {
                            viewModel.availableYears.forEach { year ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = year.toString(),
                                            color = if (year == state.year) colors.tint else colors.textPrimary,
                                            fontWeight = if (year == state.year) FontWeight.ExtraBold else FontWeight.Medium
                                        )
                                    },
                                    onClick = {
                                        yearDropdownExpanded = false
                                        viewModel.selectYear(year)
                                    }
                                )
                            }
                        }
                    }
                }

                // 3. Dynamic Format Filter Chips (TV, Movie, OVA, etc.)
                if (state.formatGroups.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val allSelected = state.selectedFormat == "All"
                        FormatChip(
                            label = "All",
                            selected = allSelected,
                            onClick = { viewModel.selectFormat("All") }
                        )
                        state.formatGroups.forEach { group ->
                            FormatChip(
                                label = "${group.formatName} (${group.count})",
                                selected = state.selectedFormat == group.formatName,
                                onClick = { viewModel.selectFormat(group.formatName) }
                            )
                        }
                    }
                }
            }
        }

        when {
            state.isLoading -> {
                item(key = "airseason-loading", span = { GridItemSpan(maxLineSpan) }) {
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
            state.error != null -> {
                item(key = "airseason-error", span = { GridItemSpan(maxLineSpan) }) {
                    ErrorState(
                        message = state.error.orEmpty(),
                        onRetry = { viewModel.refresh() }
                    )
                }
            }
            state.activeItemCount == 0 -> {
                item(key = "airseason-empty", span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.airseason_empty, state.season.displayName, state.year.toString()),
                            color = colors.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
            }
            else -> {
                when (state.mediaType) {
                    "manga" -> {
                        if (state.literatures.isNotEmpty()) {
                            val items = state.filteredLiteratures
                            itemsIndexed(items, key = { idx, item -> "as-lit-${item.id}-$idx" }) { _, lit ->
                                LiteratureCard(
                                    literature = lit,
                                    libraryStatus = appState.getLibraryStatus(
                                        KKLibrary.Kind.LITERATURES,
                                        lit.id,
                                        lit.attributes.library?.status
                                    ),
                                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, it) },
                                    onClick = { appState.navigateToEntity(lit) },
                                    viewMode = effectiveViewMode,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            // Live API `/v1/manga/seasons` serializes entries under `relationships.shows`
                            val items = state.filteredShows
                            itemsIndexed(items, key = { idx, item -> "as-mlit-${item.id}-$idx" }) { _, show ->
                                AnimeCard(
                                    show = show,
                                    libraryStatus = appState.getLibraryStatus(
                                        KKLibrary.Kind.LITERATURES,
                                        show.id,
                                        show.attributes.library?.status
                                    ),
                                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.LITERATURES, show.id, it) },
                                    onClick = { appState.navigate("/manga/${show.id}") },
                                    viewMode = effectiveViewMode,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    "games" -> {
                        if (state.games.isNotEmpty()) {
                            val items = state.filteredGames
                            itemsIndexed(items, key = { idx, item -> "as-game-${item.id}-$idx" }) { _, game ->
                                GameCard(
                                    game = game,
                                    libraryStatus = appState.getLibraryStatus(
                                        KKLibrary.Kind.GAMES,
                                        game.id,
                                        game.attributes.library?.status
                                    ),
                                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.GAMES, game.id, it) },
                                    onClick = { appState.navigateToEntity(game) },
                                    viewMode = effectiveViewMode,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            // Live API `/v1/games/seasons` serializes entries under `relationships.shows`
                            val items = state.filteredShows
                            itemsIndexed(items, key = { idx, item -> "as-gshow-${item.id}-$idx" }) { _, show ->
                                AnimeCard(
                                    show = show,
                                    libraryStatus = appState.getLibraryStatus(
                                        KKLibrary.Kind.GAMES,
                                        show.id,
                                        show.attributes.library?.status
                                    ),
                                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.GAMES, show.id, it) },
                                    onClick = { appState.navigate("/games/${show.id}") },
                                    viewMode = effectiveViewMode,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    else -> {
                        val items = state.filteredShows
                        itemsIndexed(items, key = { idx, item -> "as-show-${item.id}-$idx" }) { _, show ->
                            AnimeCard(
                                show = show,
                                libraryStatus = appState.getLibraryStatus(
                                    KKLibrary.Kind.SHOWS,
                                    show.id,
                                    show.attributes.library?.status
                                ),
                                onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, show.id, it) },
                                onClick = { appState.navigateToEntity(show) },
                                viewMode = effectiveViewMode,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        item(key = "airseason-pagination", span = { GridItemSpan(maxLineSpan) }) {
            PaginationFooter(
                isLoadingMore = state.isLoadingMore,
                loadMoreError = state.loadMoreError,
                hasMore = state.hasMore,
                onRetry = { viewModel.loadMore() },
                showEndReached = !state.isLoading && state.activeItemCount > 0
            )
        }

        item(key = "airseason-footer", span = { GridItemSpan(maxLineSpan) }) {
            KurozoraGlobalFooter(
                onNavigate = { appState.navigate(it) }
            )
        }
            }
        }
    }
}

@Composable
private fun FormatChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = Modifier
            .clip(KurozoraDimens.ShapeFull)
            .background(if (selected) colors.tint.copy(alpha = 0.2f) else colors.bgSecondary)
            .border(1.dp, if (selected) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeFull)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (selected) colors.tint else colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
