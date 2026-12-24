package app.kurozora.ui.screens.search

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteGridScrollHandler
import app.kurozora.ui.components.InfiniteListScrollHandler
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.ListMediaShimmerCard
import app.kurozora.ui.components.MediaDisplayModeButton
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.PosterShimmerCard
import app.kurozora.ui.components.ShimmerCard
import app.kurozora.ui.components.episodeGridColumns
import app.kurozora.ui.components.gameListGridColumns
import app.kurozora.ui.components.portraitGridColumns
import app.kurozora.ui.components.resolveBrowseDefaultColumns
import app.kurozora.ui.components.resolveMediaGridColumns
import app.kurozora.ui.components.songGridColumns
import app.kurozora.ui.components.studioGridColumns
import app.kurozora.ui.components.cards.AnimeCard
import app.kurozora.ui.components.cards.CharacterCard
import app.kurozora.ui.components.cards.EpisodeCard
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.components.cards.GenreCard
import app.kurozora.ui.components.cards.LiteratureCard
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.components.cards.PersonCard
import app.kurozora.ui.components.cards.SongCard
import app.kurozora.ui.components.cards.StudioCard
import app.kurozora.ui.components.cards.ThemeCard
import app.kurozora.ui.components.cards.UserCard
import app.kurozora.ui.screens.search.filters.SearchFilterBottomSheet
import app.kurozora.ui.screens.search.filters.canShowNsfwFilter
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.ContributionEntryKind
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.enums.KKSearchType
import kurozorakit.data.enums.WatchStatus

/**
 * Overhauled Phase 3 Global Search & Catalog Browse screen:
 * - Cancellable 350ms search debounce & 200ms live suggestions (`getSearchSuggestions`)
 * - All 9 `KKSearchType` entity tabs (`Anime`, `Manga`, `Games`, `Episodes`, `Songs`, `Characters`,
 *   `People`, `Studios`, `Users`) + `All` overview + `Kurozora` / `My Library` scope selector
 * - Real server-side `KKSearchFilter` bottom sheet with synchronous TriState chips
 * - Independent per-type cursor pagination (`Page 1 -> Page 2+`) on single-level Lazy lists/grids
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    catalogType: String,
    title: String,
    subtitle: String? = null,
    initialQuery: String = "",
    appState: KurozoraAppState,
    viewModel: SearchViewModel = kurozoraViewModel(key = "search:$catalogType:${initialQuery.trim()}"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val isAuthed = appState.isAuthenticated && appState.hasActiveSessionToken()
    val allowNsfwFilter = canShowNsfwFilter(
        isAuthenticated = isAuthed,
        selectedTvRating = appState.preferredTvRating,
    )

    LaunchedEffect(catalogType, title, subtitle, initialQuery) {
        viewModel.configureCatalog(
            catalogType = catalogType,
            title = title,
            subtitle = subtitle,
            initialQuery = initialQuery,
            isAuthenticated = isAuthed,
        )
    }

    LaunchedEffect(isAuthed) {
        viewModel.setAuthenticated(isAuthed)
    }

    LaunchedEffect(allowNsfwFilter) {
        viewModel.setAllowNsfwFilter(allowNsfwFilter)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // --- Pinned Search Controls Chrome ---
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgPrimary)
                .padding(top = 12.dp)
        ) {
            // Header row + Museum button (for anime/manga/games catalogs) + Scope selector (for global search)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.isGlobalSearchMode && state.query.isNotBlank()) {
                            "${stringResource(R.string.search_title)}: \"${state.query.trim()}\""
                        } else if (state.isGlobalSearchMode) {
                            stringResource(R.string.search_title)
                        } else {
                            when (state.catalogType) {
                                "anime" -> stringResource(R.string.nav_anime)
                                "manga" -> stringResource(R.string.nav_manga)
                                "games" -> stringResource(R.string.nav_games)
                                "songs" -> stringResource(R.string.nav_songs)
                                "characters" -> stringResource(R.string.nav_characters)
                                "people" -> stringResource(R.string.nav_people)
                                "studios" -> stringResource(R.string.nav_studios)
                                else -> state.title
                            }
                        },
                        color = colors.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!state.subtitle.isNullOrBlank() && !state.isGlobalSearchMode) {
                        Text(
                            text = state.subtitle!!,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (state.isGlobalSearchMode) {
                    ScopeSegmentedToggle(
                        selectedScope = state.scope,
                        onSelectScope = { viewModel.selectScope(it) }
                    )
                } else if (state.catalogType in listOf("anime", "games", "manga")) {
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                            .clickable { appState.navigate("/museum/${state.catalogType}") }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(stringResource(R.string.search_museum), color = colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Search Input Bar + Sort + Filter (with active count badge) + Tips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = stringResource(R.string.action_search),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (state.query.isEmpty()) {
                            val placeholder = if (state.isGlobalSearchMode) {
                                if (state.scope == KKSearchScope.library) {
                                    stringResource(R.string.library_search_placeholder)
                                } else {
                                    stringResource(R.string.search_placeholder)
                                }
                            } else {
                                stringResource(R.string.search_placeholder)
                            }
                            Text(placeholder, color = colors.textSecondary, fontSize = 13.sp, maxLines = 1)
                        }
                        BasicTextField(
                            value = state.query,
                            onValueChange = { viewModel.onQueryChanged(it) },
                            singleLine = true,
                            textStyle = TextStyle(color = colors.textPrimary, fontSize = 14.sp),
                            cursorBrush = SolidColor(colors.tint),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    keyboardController?.hide()
                                    viewModel.submitSearch()
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (state.query.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_clear_search),
                            tint = colors.textSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { viewModel.clearQuery() }
                        )
                    }
                }

                // Sort Button
                if (!state.isStaticTaxonomyCatalog) {
                    val sortHighlighted = state.isSortPanelOpen || state.selectedSort != SearchSortOption.RELEVANCE
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(KurozoraDimens.ShapeLg)
                            .background(if (sortHighlighted) colors.tint else colors.bgSecondary)
                            .border(1.dp, if (sortHighlighted) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeLg)
                            .clickable { viewModel.toggleSortPanel() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapVert,
                            contentDescription = stringResource(R.string.library_sort),
                            tint = if (sortHighlighted) colors.btnTintedText else colors.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Real Server Filter Button with active count badge
                if (state.supportsFiltersForActiveTab) {
                    val activeCount = state.activeFilterCount
                    val highlighted = state.isFilterSheetOpen || activeCount > 0
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(KurozoraDimens.ShapeLg)
                            .background(if (highlighted) colors.tint else colors.bgSecondary)
                            .border(1.dp, if (highlighted) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeLg)
                            .clickable {
                                keyboardController?.hide()
                                viewModel.openFilterSheet()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.FilterList,
                            contentDescription = stringResource(R.string.search_filters),
                            tint = if (highlighted) colors.btnTintedText else colors.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                        if (activeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(colors.bgPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = activeCount.toString(),
                                    color = colors.tint,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }

                // Search Tips Button
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                        .clickable { appState.isSearchTipsModalOpen = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                        contentDescription = stringResource(R.string.search_tips_title),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Live Search Suggestions Dropdown (while typing)
            if (state.showSuggestions && (state.isLoadingSuggestions || state.suggestions.isNotEmpty())) {
                SearchSuggestionsDropdown(
                    suggestions = state.suggestions,
                    isLoading = state.isLoadingSuggestions,
                    onSelect = { suggestion ->
                        keyboardController?.hide()
                        viewModel.selectSuggestion(suggestion)
                    },
                    onDismiss = { viewModel.dismissSuggestions() }
                )
            }

            // Sort Panel (real deterministic ordering)
            if (state.isSortPanelOpen) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(KurozoraDimens.ShapeXl)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SearchSortOption.entries.forEach { option ->
                        val active = state.selectedSort == option
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .background(if (active) colors.tint else colors.bgPrimary)
                                .border(1.dp, if (active) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeMd)
                                .clickable { viewModel.applySort(option) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = option.label,
                                color = if (active) colors.btnTintedText else colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Entity Tabs Bar (All + all 9 KKSearchTypes in Global Search)
            if (state.availableTabs.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.availableTabs.forEachIndexed { index, tab ->
                        val selected = index == state.safeTabIndex
                        val tabFilterCount = state.appliedFilters.activeCountFor(
                            type = tab.searchType,
                            forLibrary = state.scope == KKSearchScope.library
                        )
                        Row(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeFull)
                                .background(if (selected) colors.tint else colors.bgSecondary)
                                .border(
                                    1.dp,
                                    if (selected) colors.tint else colors.borderPrimary,
                                    KurozoraDimens.ShapeFull
                                )
                                .clickable {
                                    keyboardController?.hide()
                                    viewModel.selectTab(index)
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = tab.label,
                                color = if (selected) colors.btnTintedText else colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                            if (tabFilterCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) colors.bgPrimary else colors.tint),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = tabFilterCount.toString(),
                                        color = if (selected) colors.tint else colors.btnTintedText,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Active Filter Indicator Strip (quick Clear Filters action)
            if (state.activeFilterCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.tint.copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${state.activeFilterCount} server filter${if (state.activeFilterCount == 1) "" else "s"} active on ${state.selectedTab.label}",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(R.string.search_clear_filters),
                        color = colors.tint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { viewModel.resetFiltersForActiveTab() }
                    )
                }
            }

            HorizontalDivider(color = colors.borderPrimary)
        }

        // --- Single-Level Results Body ---
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.requiresAuthForLibraryScope -> {
                    GuestLibraryScopePrompt(
                        onSignIn = { appState.navigate("/sign-in") },
                        onSwitchToGlobal = { viewModel.selectScope(KKSearchScope.kurozora) }
                    )
                }
                state.isLoading && !state.hasAnyResults -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.tint)
                    }
                }
                state.errorMessage != null && !state.hasAnyResults -> {
                    ErrorState(
                        message = state.errorMessage!!,
                        onRetry = { viewModel.retry() }
                    )
                }
                state.isStaticTaxonomyCatalog -> {
                    StaticTaxonomyGrid(
                        state = state,
                        appState = appState
                    )
                }
                state.isGlobalSearchMode && !state.hasExecutedSearch && state.query.isBlank() && state.activeFilterCount == 0 -> {
                    SearchEmptyDiscoveryContent(
                        recentSearches = state.recentSearches,
                        onTapRecent = { viewModel.submitSearch(it) },
                        onRemoveRecent = { viewModel.removeRecentSearch(it) },
                        onClearRecent = { viewModel.clearRecentSearches() },
                        onNavigate = { appState.navigate(it) },
                        appState = appState,
                    )
                }
                state.activeSearchType == null -> {
                    AllOverviewResultsList(
                        state = state,
                        appState = appState,
                        onSeeAll = { type -> viewModel.selectTab(SearchTab.forSearchType(type)) },
                        onClearFilters = { viewModel.clearAllFilters() },
                    )
                }
                else -> {
                    val activeType = state.activeSearchType!!
                    SingleTypePaginatedResults(
                        type = activeType,
                        state = state,
                        appState = appState,
                        onLoadMore = { viewModel.loadMore(activeType) },
                        onRequestHydration = { id -> viewModel.requestHydration(activeType, id) },
                        onClearFilters = { viewModel.resetFiltersForActiveTab() },
                    )
                }
            }
        }
    }

    // Real Server-Side Filter Bottom Sheet
    if (state.isFilterSheetOpen) {
        SearchFilterBottomSheet(
            activeType = state.activeSearchType,
            activeTabLabel = state.selectedTab.label,
            scope = state.scope,
            draft = state.draftFilters,
            onUpdateDraft = { viewModel.updateDraftFilters(it) },
            onReset = { viewModel.resetFiltersForActiveTab() },
            onApply = { viewModel.applyFilters() },
            onDismiss = { viewModel.dismissFilterSheet() },
            onSelectEntityType = { viewModel.selectEntityTypeFromFilterSheet(it) },
            allowNsfwFilter = allowNsfwFilter,
        )
    }
}

@Composable
private fun ScopeSegmentedToggle(
    selectedScope: KKSearchScope,
    onSelectScope: (KKSearchScope) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .clip(KurozoraDimens.ShapeFull)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(
            KKSearchScope.kurozora to stringResource(R.string.search_scope_kurozora),
            KKSearchScope.library to stringResource(R.string.search_scope_library),
        ).forEach { (scope, label) ->
            val selected = selectedScope == scope
            Box(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeFull)
                    .background(if (selected) colors.tint else colors.bgSecondary)
                    .clickable { onSelectScope(scope) }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = label,
                    color = if (selected) colors.btnTintedText else colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun SearchSuggestionsDropdown(
    suggestions: List<String>,
    isLoading: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.search_suggestions).uppercase(),
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            if (isLoading) {
                CircularProgressIndicator(
                    color = colors.tint,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp)
                )
            } else {
                Text(
                    text = stringResource(R.string.feed_hide),
                    color = colors.tint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onDismiss)
                )
            }
        }
        suggestions.take(6).forEachIndexed { idx, suggestion ->
            if (idx > 0) HorizontalDivider(color = colors.borderPrimary.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(suggestion) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = suggestion,
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = colors.textSecondary.copy(alpha = 0.6f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun GuestLibraryScopePrompt(
    onSignIn: () -> Unit,
    onSwitchToGlobal: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeXl)
                .background(colors.bgSecondary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(colors.tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = stringResource(R.string.search_library_sign_in_title),
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.search_library_sign_in_message),
                color = colors.textSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.tint)
                    .clickable(onClick = onSignIn)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.nav_sign_in),
                    color = colors.btnTintedText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.bgPrimary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                    .clickable(onClick = onSwitchToGlobal)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.search_catalog_instead),
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchEmptyDiscoveryContent(
    recentSearches: List<String>,
    onTapRecent: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
    onNavigate: (String) -> Unit,
    appState: KurozoraAppState,
) {
    val colors = LocalKurozoraColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        if (recentSearches.isNotEmpty()) {
            item(key = "recent-searches", contentType = "recent_searches") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.search_recent),
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.action_clear),
                            color = colors.tint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable(onClick = onClearRecent)
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        recentSearches.forEach { term ->
                            Row(
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeFull)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
                                    .clickable { onTapRecent(term) }
                                    .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = term,
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.search_remove_recent_cd, term),
                                    tint = colors.textSecondary,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { onRemoveRecent(term) }
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "quick-browse-header", contentType = "quick_browse") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.search_browse_categories),
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                BrowseCategoriesGrid.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { category ->
                            BrowseCategoryCard(
                                title = category.title,
                                drawableRes = category.drawableRes,
                                onClick = { onNavigate(category.route) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item(key = "empty-discovery-footer", contentType = "global_footer") {
            KurozoraGlobalFooter(
                onNavigate = { appState.navigate(it) }
            )
        }
    }
}

private data class BrowseCategoryItem(
    val title: String,
    @param:DrawableRes val drawableRes: Int,
    val route: String,
)

private val BrowseCategoriesGrid = listOf(
    BrowseCategoryItem("Anime", R.drawable.browse_shows, "/anime"),
    BrowseCategoryItem("Manga", R.drawable.browse_literatures, "/manga"),
    BrowseCategoryItem("Games", R.drawable.browse_games, "/games"),
    BrowseCategoryItem("Episodes", R.drawable.browse_episodes, "/charts/episodes"),
    BrowseCategoryItem("Songs", R.drawable.browse_songs, "/songs"),
    BrowseCategoryItem("Characters", R.drawable.browse_characters, "/characters"),
    BrowseCategoryItem("People", R.drawable.browse_people, "/people"),
    BrowseCategoryItem("Studios", R.drawable.browse_studios, "/studios"),
)

@Composable
private fun BrowseCategoryCard(
    title: String,
    @DrawableRes drawableRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .aspectRatio(1.6f)
            .shadow(elevation = 2.dp, shape = shape)
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Image(
            painter = painterResource(drawableRes),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.45f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.75f),
                    )
                )
        )
        Text(
            text = title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
        )
    }
}

@Composable
private fun AllOverviewResultsList(
    state: SearchState,
    appState: KurozoraAppState,
    onSeeAll: (KKSearchType) -> Unit,
    onClearFilters: () -> Unit,
) {
    val nonEmptyTypes = SearchTab.allEntityTypes.filter { type ->
        state.pageFor(type).ids.isNotEmpty()
    }

    if (nonEmptyTypes.isEmpty()) {
        EmptySearchResultsView(
            query = state.query,
            tabLabel = stringResource(R.string.search_all_categories),
            activeFilterCount = state.activeFilterCount,
            onClearFilters = onClearFilters,
            canSuggestNew = appState.canContribute && state.scope == KKSearchScope.kurozora && state.query.isNotBlank(),
            onSuggestNewKind = { kind -> appState.navigate("/contributions/new/${kind.rawValue}") },
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        nonEmptyTypes.forEach { type ->
            val page = state.pageFor(type)
            val tab = SearchTab.forSearchType(type)
            item(key = "overview-section-${type.name}", contentType = "overview_section_${type.name}") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val countLabel = if (page.hasMore) "${page.ids.size}+" else "${page.ids.size}"
                        Text(
                            text = "${tab.label} ($countLabel)",
                            color = LocalKurozoraColors.current.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .clickable { onSeeAll(type) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_see_all),
                                color = LocalKurozoraColors.current.tint,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = stringResource(R.string.search_see_all_cd, tab.label),
                                tint = LocalKurozoraColors.current.tint,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = page.ids,
                            key = { id -> "overview-${type.name}-$id" },
                            contentType = { "overview_${type.name}" },
                        ) { id ->
                            OverviewEntityCard(
                                type = type,
                                id = id,
                                state = state,
                                appState = appState
                            )
                        }
                    }
                }
            }
        }

        item(key = "overview-footer", contentType = "global_footer") {
            KurozoraGlobalFooter(
                onNavigate = { appState.navigate(it) }
            )
        }
    }
}

@Composable
private fun OverviewEntityCard(
    type: KKSearchType,
    id: String,
    state: SearchState,
    appState: KurozoraAppState,
) {
    when (type) {
        KKSearchType.shows -> {
            val show = state.showsById[id]
            if (show == null) {
                ListMediaShimmerCard()
            } else {
                AnimeCard(
                    show = show,
                    libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.SHOWS, show.id, show.attributes.library?.status),
                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, show.id, it) },
                    onClick = { appState.navigateToEntity(show) },
                    viewMode = MediaCardViewMode.List,
                )
            }
        }
        KKSearchType.literatures -> {
            val lit = state.literaturesById[id]
            if (lit == null) {
                ListMediaShimmerCard()
            } else {
                LiteratureCard(
                    literature = lit,
                    libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, lit.attributes.library?.status),
                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, it) },
                    onClick = { appState.navigateToEntity(lit) },
                    viewMode = MediaCardViewMode.List,
                )
            }
        }
        KKSearchType.games -> {
            val game = state.gamesById[id]
            if (game == null) {
                ListMediaShimmerCard()
            } else {
                GameCard(
                    game = game,
                    libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.GAMES, game.id, game.attributes.library?.status),
                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.GAMES, game.id, it) },
                    onClick = { appState.navigateToEntity(game) },
                    viewMode = MediaCardViewMode.List,
                )
            }
        }
        KKSearchType.episodes -> {
            val ep = state.episodesById[id]
            if (ep == null) {
                ShimmerCard(modifier = Modifier.width(300.dp).height(240.dp))
            } else {
                val watched = appState.watchedEpisodes[ep.id] ?: (ep.attributes.watchStatus == WatchStatus.watched)
                EpisodeCard(
                    episode = ep,
                    isWatched = watched,
                    onToggleWatched = { appState.toggleEpisodeWatched(ep.id) },
                    onClick = { appState.navigateToEntity(ep) },
                )
            }
        }
        KKSearchType.songs -> {
            val song = state.songsById[id]
            if (song == null) {
                ShimmerCard(modifier = Modifier.width(196.dp).height(244.dp))
            } else {
                SongCard(
                    song = song,
                    isPlaying = appState.nowPlayingSong?.id == song.id && appState.isSongPlaying,
                    onPlayPause = { appState.playOrPauseSong(song) },
                    onClick = { appState.navigateToEntity(song) },
                )
            }
        }
        KKSearchType.characters -> {
            val ch = state.charactersById[id]
            if (ch == null) {
                ShimmerCard(modifier = Modifier.width(116.dp).height(148.dp))
            } else {
                CharacterCard(character = ch, onClick = { appState.navigateToEntity(ch) })
            }
        }
        KKSearchType.people -> {
            val person = state.peopleById[id]
            if (person == null) {
                ShimmerCard(modifier = Modifier.width(116.dp).height(148.dp))
            } else {
                PersonCard(person = person, onClick = { appState.navigateToEntity(person) })
            }
        }
        KKSearchType.studios -> {
            val studio = state.studiosById[id]
            if (studio == null) {
                ShimmerCard(modifier = Modifier.width(296.dp).height(214.dp))
            } else {
                StudioCard(studio = studio, onClick = { appState.navigateToEntity(studio) })
            }
        }
        KKSearchType.users -> {
            val user = state.usersById[id]
            if (user == null) {
                ShimmerCard(modifier = Modifier.width(260.dp).height(72.dp))
            } else {
                UserCard(
                    user = user,
                    onClick = { appState.navigateToEntity(user) },
                    modifier = Modifier.width(260.dp)
                )
            }
        }
    }
}

@Composable
private fun SingleTypePaginatedResults(
    type: KKSearchType,
    state: SearchState,
    appState: KurozoraAppState,
    onLoadMore: () -> Unit,
    onRequestHydration: (String) -> Unit,
    onClearFilters: () -> Unit,
) {
    val page = state.pageFor(type)
    val orderedIds = resolveDisplayIds(type, state)
    val tabLabel = SearchTab.forSearchType(type).label

    if (orderedIds.isEmpty() && !page.isLoading && !state.isLoading) {
        EmptySearchResultsView(
            query = state.query,
            tabLabel = tabLabel,
            activeFilterCount = state.activeFilterCount,
            onClearFilters = onClearFilters,
        )
        return
    }

    val useWideList = type == KKSearchType.users

    val countCaption = if (page.hasMore) {
        "${orderedIds.size}+ $tabLabel loaded"
    } else {
        "${orderedIds.size} $tabLabel"
    }

    if (useWideList) {
        val listState = rememberLazyListState()
        InfiniteListScrollHandler(
            listState = listState,
            hasMore = page.hasMore,
            isLoadingMore = page.isLoadingMore,
            isInitialLoading = page.isLoading || state.isLoading,
            buffer = 4,
            onLoadMore = onLoadMore,
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "count-header-${type.name}", contentType = "count_header") {
                Text(
                    text = countCaption,
                    color = LocalKurozoraColors.current.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            itemsIndexed(
                items = orderedIds,
                key = { index, id -> "list-${type.name}-${id}_$index" },
                contentType = { _, _ -> "list_${type.name}" },
            ) { _, id ->
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    SingleTabEntityCard(
                        type = type,
                        id = id,
                        state = state,
                        appState = appState,
                        onRequestHydration = onRequestHydration,
                    )
                }
            }

            item(key = "pagination-footer-${type.name}", contentType = "pagination_footer") {
                PaginationFooter(
                    isLoadingMore = page.isLoadingMore,
                    loadMoreError = page.loadMoreError,
                    hasMore = page.hasMore,
                    onRetry = onLoadMore,
                    showEndReached = orderedIds.isNotEmpty(),
                )
            }

            item(key = "global-footer-${type.name}", contentType = "global_footer") {
                KurozoraGlobalFooter(
                    onNavigate = { appState.navigate(it) }
                )
            }
        }
    } else {
        val gridState = rememberLazyGridState()
        InfiniteGridScrollHandler(
            gridState = gridState,
            hasMore = page.hasMore,
            isLoadingMore = page.isLoadingMore,
            isInitialLoading = page.isLoading || state.isLoading,
            buffer = 6,
            onLoadMore = onLoadMore,
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val supportsMediaDisplaySwitch = type in setOf(KKSearchType.shows, KKSearchType.literatures, KKSearchType.games)
            var overrideViewMode by remember(type, appState.activeSettingsScope) { mutableStateOf<MediaCardViewMode?>(null) }
            var overrideColumns by remember(type, appState.activeSettingsScope) { mutableStateOf<Int?>(null) }
            val defaultBrowseMode = appState.defaultBrowseViewMode ?: MediaCardViewMode.List
            val effectiveMediaViewMode = overrideViewMode ?: defaultBrowseMode
            val defaultBrowseCols = resolveBrowseDefaultColumns(
                browseSettingCols = appState.defaultBrowseGridColumns,
                viewMode = effectiveMediaViewMode,
                maxWidthDp = maxWidth.value,
            )
            val effectiveMediaCols = overrideColumns ?: defaultBrowseCols

            val gridColumns = when (type) {
                KKSearchType.episodes -> GridCells.Fixed(episodeGridColumns(maxWidth.value))
                KKSearchType.studios -> GridCells.Fixed(studioGridColumns(maxWidth.value))
                KKSearchType.songs -> GridCells.Fixed(songGridColumns(maxWidth.value))
                KKSearchType.characters, KKSearchType.people -> GridCells.Fixed(portraitGridColumns(maxWidth.value))
                KKSearchType.games -> GridCells.Fixed(
                    if (effectiveMediaViewMode == MediaCardViewMode.List || effectiveMediaViewMode == MediaCardViewMode.Detailed) {
                        gameListGridColumns(maxWidth.value)
                    } else {
                        resolveMediaGridColumns(
                            viewMode = effectiveMediaViewMode,
                            preferredColumns = effectiveMediaCols,
                            maxWidthDp = maxWidth.value,
                            isGame = true,
                        )
                    }
                )
                KKSearchType.shows, KKSearchType.literatures -> GridCells.Fixed(
                    resolveMediaGridColumns(
                        viewMode = effectiveMediaViewMode,
                        preferredColumns = effectiveMediaCols,
                        maxWidthDp = maxWidth.value,
                        isGame = false,
                    )
                )
                else -> GridCells.Fixed(episodeGridColumns(maxWidth.value))
            }
            val horizontalGap = if (type == KKSearchType.characters || type == KKSearchType.people) 8.dp else 12.dp

            LazyVerticalGrid(
                columns = gridColumns,
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(horizontalGap),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(
                    key = "count-header-${type.name}",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "count_header",
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = countCaption,
                            color = LocalKurozoraColors.current.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (supportsMediaDisplaySwitch) {
                            MediaDisplayModeButton(
                                viewMode = effectiveMediaViewMode,
                                columns = effectiveMediaCols,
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
                        }
                    }
                }

                itemsIndexed(
                    items = orderedIds,
                    key = { index, id -> "grid-${type.name}-${id}_$index" },
                    contentType = { _, _ -> "grid_${type.name}" },
                ) { _, id ->
                    SingleTabEntityCard(
                        type = type,
                        id = id,
                        state = state,
                        appState = appState,
                        onRequestHydration = onRequestHydration,
                        mediaViewMode = effectiveMediaViewMode,
                    )
                }

                item(
                    key = "pagination-footer-${type.name}",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "pagination_footer",
                ) {
                    PaginationFooter(
                        isLoadingMore = page.isLoadingMore,
                        loadMoreError = page.loadMoreError,
                        hasMore = page.hasMore,
                        onRetry = onLoadMore,
                        showEndReached = orderedIds.isNotEmpty(),
                    )
                }

                item(
                    key = "global-footer-${type.name}",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "global_footer",
                ) {
                    KurozoraGlobalFooter(
                        onNavigate = { appState.navigate(it) }
                    )
                }
            }
        }
    }
}

private fun resolveDisplayIds(type: KKSearchType, state: SearchState): List<String> {
    val rawIds = state.pageFor(type).ids
    if (state.selectedSort == SearchSortOption.RELEVANCE) return rawIds
    val sortedHydratedIds = when (type) {
        KKSearchType.shows -> state.shows.map { it.id }
        KKSearchType.literatures -> state.literatures.map { it.id }
        KKSearchType.games -> state.games.map { it.id }
        KKSearchType.episodes -> state.episodes.map { it.id }
        KKSearchType.songs -> state.songs.map { it.id }
        KKSearchType.characters -> state.characters.map { it.id }
        KKSearchType.people -> state.people.map { it.id }
        KKSearchType.studios -> state.studios.map { it.id }
        KKSearchType.users -> state.users.map { it.id }
    }
    if (sortedHydratedIds.size == rawIds.size) return sortedHydratedIds
    val seen = sortedHydratedIds.toHashSet()
    return sortedHydratedIds + rawIds.filterNot { it in seen }
}

@Composable
private fun SingleTabEntityCard(
    type: KKSearchType,
    id: String,
    state: SearchState,
    appState: KurozoraAppState,
    onRequestHydration: (String) -> Unit,
    mediaViewMode: MediaCardViewMode = MediaCardViewMode.List,
) {
    val isListMediaMode = mediaViewMode == MediaCardViewMode.List || mediaViewMode == MediaCardViewMode.Detailed
    when (type) {
        KKSearchType.shows -> {
            val show = state.showsById[id]
            LaunchedEffect(id, show == null) { if (show == null) onRequestHydration(id) }
            if (show == null) {
                if (isListMediaMode) {
                    ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                } else {
                    PosterShimmerCard(
                        aspectRatio = if (mediaViewMode == MediaCardViewMode.Big) 4f / 5f else 2f / 3f,
                        cornerRadius = if (mediaViewMode == MediaCardViewMode.Big) 12.dp else 8.dp,
                    )
                }
            } else {
                AnimeCard(
                    show = show,
                    libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.SHOWS, show.id, show.attributes.library?.status),
                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, show.id, it) },
                    onClick = { appState.navigateToEntity(show) },
                    modifier = Modifier.fillMaxWidth(),
                    viewMode = mediaViewMode,
                )
            }
        }
        KKSearchType.literatures -> {
            val lit = state.literaturesById[id]
            LaunchedEffect(id, lit == null) { if (lit == null) onRequestHydration(id) }
            if (lit == null) {
                if (isListMediaMode) {
                    ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                } else {
                    PosterShimmerCard(
                        aspectRatio = if (mediaViewMode == MediaCardViewMode.Big) 4f / 5f else 2f / 3f,
                        cornerRadius = if (mediaViewMode == MediaCardViewMode.Big) 12.dp else 8.dp,
                    )
                }
            } else {
                LiteratureCard(
                    literature = lit,
                    libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, lit.attributes.library?.status),
                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, it) },
                    onClick = { appState.navigateToEntity(lit) },
                    modifier = Modifier.fillMaxWidth(),
                    viewMode = mediaViewMode,
                )
            }
        }
        KKSearchType.games -> {
            val game = state.gamesById[id]
            LaunchedEffect(id, game == null) { if (game == null) onRequestHydration(id) }
            if (game == null) {
                if (isListMediaMode) {
                    ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                } else {
                    PosterShimmerCard(aspectRatio = 1f, cornerRadius = 16.dp)
                }
            } else {
                GameCard(
                    game = game,
                    libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.GAMES, game.id, game.attributes.library?.status),
                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.GAMES, game.id, it) },
                    onClick = { appState.navigateToEntity(game) },
                    modifier = Modifier.fillMaxWidth(),
                    viewMode = mediaViewMode,
                )
            }
        }
        KKSearchType.episodes -> {
            val ep = state.episodesById[id]
            LaunchedEffect(id, ep == null) { if (ep == null) onRequestHydration(id) }
            if (ep == null) {
                ShimmerCard(modifier = Modifier.fillMaxWidth().height(190.dp))
            } else {
                val watched = appState.watchedEpisodes[ep.id] ?: (ep.attributes.watchStatus == WatchStatus.watched)
                EpisodeCard(
                    episode = ep,
                    isWatched = watched,
                    onToggleWatched = { appState.toggleEpisodeWatched(ep.id) },
                    onClick = { appState.navigateToEntity(ep) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        KKSearchType.songs -> {
            val song = state.songsById[id]
            LaunchedEffect(id, song == null) { if (song == null) onRequestHydration(id) }
            if (song == null) {
                PosterShimmerCard(aspectRatio = 1f, cornerRadius = 20.dp)
            } else {
                SongCard(
                    song = song,
                    isPlaying = appState.nowPlayingSong?.id == song.id && appState.isSongPlaying,
                    onPlayPause = { appState.playOrPauseSong(song) },
                    onClick = { appState.navigateToEntity(song) },
                    compactRow = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        KKSearchType.characters -> {
            val ch = state.charactersById[id]
            LaunchedEffect(id, ch == null) { if (ch == null) onRequestHydration(id) }
            if (ch == null) {
                ShimmerCard(modifier = Modifier.fillMaxWidth().height(148.dp))
            } else {
                CharacterCard(
                    character = ch,
                    onClick = { appState.navigateToEntity(ch) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        KKSearchType.people -> {
            val person = state.peopleById[id]
            LaunchedEffect(id, person == null) { if (person == null) onRequestHydration(id) }
            if (person == null) {
                ShimmerCard(modifier = Modifier.fillMaxWidth().height(148.dp))
            } else {
                PersonCard(
                    person = person,
                    onClick = { appState.navigateToEntity(person) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        KKSearchType.studios -> {
            val studio = state.studiosById[id]
            LaunchedEffect(id, studio == null) { if (studio == null) onRequestHydration(id) }
            if (studio == null) {
                PosterShimmerCard(aspectRatio = 16f / 9f, cornerRadius = 10.dp)
            } else {
                StudioCard(
                    studio = studio,
                    onClick = { appState.navigateToEntity(studio) },
                    compactRow = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        KKSearchType.users -> {
            val user = state.usersById[id]
            LaunchedEffect(id, user == null) { if (user == null) onRequestHydration(id) }
            if (user == null) {
                ShimmerCard(modifier = Modifier.fillMaxWidth().height(74.dp))
            } else {
                UserCard(
                    user = user,
                    onClick = { appState.navigateToEntity(user) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun StaticTaxonomyGrid(
    state: SearchState,
    appState: KurozoraAppState,
) {
    val isGenres = state.catalogType == "genres"
    val isEmpty = if (isGenres) state.genres.isEmpty() else state.themes.isEmpty()
    if (isEmpty && !state.isLoading) {
        EmptySearchResultsView(
            query = state.query,
            tabLabel = state.title,
            activeFilterCount = 0,
            onClearFilters = {}
        )
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isGenres) {
            items(state.genres, key = { "genre-${it.id}" }, contentType = { "genre_card" }) { genre ->
                GenreCard(
                    genre = genre,
                    onClick = { appState.navigate("/genres/${genre.id}?title=${Uri.encode(genre.attributes.name)}") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            items(state.themes, key = { "theme-${it.id}" }, contentType = { "theme_card" }) { theme ->
                ThemeCard(
                    theme = theme,
                    onClick = { appState.navigate("/themes/${theme.id}?title=${Uri.encode(theme.attributes.name)}") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item(
            key = "taxonomy-footer",
            span = { GridItemSpan(maxLineSpan) },
            contentType = "global_footer",
        ) {
            KurozoraGlobalFooter(
                onNavigate = { appState.navigate(it) }
            )
        }
    }
}

@Composable
private fun EmptySearchResultsView(
    query: String,
    tabLabel: String,
    activeFilterCount: Int,
    onClearFilters: () -> Unit,
    canSuggestNew: Boolean = false,
    onSuggestNewKind: (ContributionEntryKind) -> Unit = {},
) {
    val colors = LocalKurozoraColors.current
    var suggestMenuOpen by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.5f),
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = if (query.isNotBlank()) {
                    "No $tabLabel found for \"${query.trim()}\""
                } else {
                    "No $tabLabel match your filters"
                },
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (activeFilterCount > 0) {
                Text(
                    text = "$activeFilterCount active server filter${if (activeFilterCount == 1) "" else "s"} applied.",
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.tint)
                        .clickable(onClick = onClearFilters)
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = stringResource(R.string.search_clear_filters),
                        color = colors.btnTintedText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (canSuggestNew) {
                Text(
                    text = stringResource(R.string.contrib_search_missing_hint),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Box {
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.tint)
                            .clickable { suggestMenuOpen = true }
                            .padding(horizontal = 18.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.contrib_suggest_something_new),
                            color = colors.btnTintedText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = suggestMenuOpen,
                        onDismissRequest = { suggestMenuOpen = false },
                        containerColor = colors.bgSecondary,
                    ) {
                        ContributionEntryKind.suggestibleKinds.forEach { kind ->
                            val labelRes = when (kind) {
                                ContributionEntryKind.SHOW -> R.string.contrib_kind_show
                                ContributionEntryKind.LITERATURE -> R.string.contrib_kind_literature
                                ContributionEntryKind.GAME -> R.string.contrib_kind_game
                                ContributionEntryKind.PERSON -> R.string.contrib_kind_person
                                else -> R.string.contrib_kind_character
                            }
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(stringResource(labelRes), color = colors.textPrimary) },
                                onClick = {
                                    suggestMenuOpen = false
                                    onSuggestNewKind(kind)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
