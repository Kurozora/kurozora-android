package app.kurozora.ui.screens.library

import app.kurozora.core.util.currentAppLocale
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.displayName
import app.kurozora.core.util.labelFor
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteGridScrollHandler
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.LibraryStatusTabStrip
import app.kurozora.ui.components.ListMediaShimmerCard
import app.kurozora.ui.components.MediaDisplayModeButton
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.PosterShimmerCard
import app.kurozora.ui.components.resolveMediaGridColumns
import app.kurozora.ui.components.cards.AnimeCard
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.components.cards.LiteratureCard
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.KKLibrary

/**
 * `LibraryScreen` (`/library`, `/animelist`, `/mangalist`, `/gamelist`) using a single-level
 * paginated `LazyVerticalGrid` with server sorting, in-library search, and single-call mutations.
 */
@Composable
fun LibraryScreen(
    initialKind: KKLibrary.Kind? = null,
    appState: KurozoraAppState,
    viewModel: LibraryViewModel = kurozoraViewModel()
) {
    LaunchedEffect(initialKind, appState.isAuthenticated) {
        viewModel.loadLibrary(kind = initialKind ?: viewModel.state.value.selectedKind)
    }

    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val gridState = rememberLazyGridState()
    var isSortMenuOpen by remember { mutableStateOf(false) }
    var hasLocalViewOverride by remember(appState.activeSettingsScope) { mutableStateOf(false) }
    var hasLocalColumnsOverride by remember(appState.activeSettingsScope) { mutableStateOf(false) }

    LaunchedEffect(appState.defaultLibraryViewMode, appState.defaultLibraryGridColumns, appState.activeSettingsScope) {
        if (!hasLocalViewOverride) {
            viewModel.updateCardViewMode(appState.defaultLibraryViewMode)
        }
        if (!hasLocalColumnsOverride) {
            viewModel.updateColumnCount(appState.defaultLibraryGridColumns)
        }
    }

    InfiniteGridScrollHandler(
        gridState = gridState,
        hasMore = state.hasMore,
        isLoadingMore = state.isLoadingMore,
        isInitialLoading = state.isLoading,
        onLoadMore = { viewModel.loadMore() }
    )

    val isSignedIn = appState.isAuthenticated || appState.isMockKitMode
    val hasItems = when (state.selectedKind) {
        KKLibrary.Kind.SHOWS -> state.shows.isNotEmpty()
        KKLibrary.Kind.LITERATURES -> state.literatures.isNotEmpty()
        KKLibrary.Kind.GAMES -> state.games.isNotEmpty()
    }

    val isListMode = state.mediaCard == MediaCardViewMode.List || state.mediaCard == MediaCardViewMode.Detailed

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        enabled = isSignedIn,
        modifier = Modifier.fillMaxSize(),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val resolvedColumns = resolveMediaGridColumns(
                viewMode = state.mediaCard,
                preferredColumns = state.columnCount,
                maxWidthDp = maxWidth.value,
                isGame = state.selectedKind == KKLibrary.Kind.GAMES,
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(resolvedColumns),
                state = gridState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
        item(
            key = "library_header",
            span = { GridItemSpan(maxLineSpan) },
            contentType = "library_header",
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeKindLabel = when (state.selectedKind) {
                        KKLibrary.Kind.SHOWS -> stringResource(R.string.nav_anime)
                        KKLibrary.Kind.LITERATURES -> stringResource(R.string.nav_manga)
                        KKLibrary.Kind.GAMES -> stringResource(R.string.nav_games)
                    }
                    Text(
                        text = "$activeKindLabel · ${stringResource(R.string.library_title)}",
                        color = colors.textPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isSignedIn) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, CircleShape)
                                    .clickable { appState.navigate("/favorites") },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FavoriteBorder,
                                    contentDescription = stringResource(R.string.nav_favorites),
                                    tint = colors.tint,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, CircleShape)
                                    .clickable { appState.navigate("/reminders") },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Notifications,
                                    contentDescription = stringResource(R.string.nav_reminders),
                                    tint = colors.tint,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .background(colors.tint)
                                .clickable { appState.navigate("/sign-in") }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                stringResource(R.string.nav_sign_in).uppercase(),
                                color = colors.btnTintedText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Media Kind Switcher (Anime / Manga / Games)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(KKLibrary.Kind.SHOWS, KKLibrary.Kind.LITERATURES, KKLibrary.Kind.GAMES).forEach { kind ->
                        val active = state.selectedKind == kind
                        val kindLabel = when (kind) {
                            KKLibrary.Kind.SHOWS -> stringResource(R.string.nav_anime)
                            KKLibrary.Kind.LITERATURES -> stringResource(R.string.nav_manga)
                            KKLibrary.Kind.GAMES -> stringResource(R.string.nav_games)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(KurozoraDimens.ShapeLg)
                                .background(if (active) colors.tint else colors.bgSecondary)
                                .border(1.dp, if (active) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeLg)
                                .clickable { viewModel.selectKind(kind) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                kindLabel,
                                color = if (active) colors.btnTintedText else colors.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (isSignedIn) {
                    // Unified underlined status tabs (cleared selection hint when searching entire library)
                    LibraryStatusTabStrip(
                        kind = state.selectedKind,
                        selectedStatus = if (state.isSearchActive) null else state.selectedStatus,
                        onStatusSelected = { tabStatus ->
                            if (state.isSearchActive) {
                                viewModel.clearQuery()
                            }
                            viewModel.selectStatus(tabStatus)
                        },
                    )

                    // In-Library Search + Server Sort Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(KurozoraDimens.ShapeLg)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.library_search_cd), tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (state.query.isEmpty()) {
                                    Text(stringResource(R.string.library_search_placeholder), color = colors.textSecondary, fontSize = 13.sp)
                                }
                                BasicTextField(
                                    value = state.query,
                                    onValueChange = { viewModel.updateQuery(it) },
                                    singleLine = true,
                                    textStyle = TextStyle(color = colors.textPrimary, fontSize = 13.sp),
                                    cursorBrush = SolidColor(colors.tint),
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

                        // Sort Type selector
                        Box {
                            Row(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(KurozoraDimens.ShapeLg)
                                    .background(colors.bgSecondary)
                                    .border(
                                        1.dp,
                                        if (state.sortType != KKLibrary.SortType.NONE) colors.tint else colors.borderPrimary,
                                        KurozoraDimens.ShapeLg
                                    )
                                    .clickable { isSortMenuOpen = true }
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.SwapVert, contentDescription = stringResource(R.string.library_sort), tint = colors.tint, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (state.sortType == KKLibrary.SortType.NONE) "Sort" else state.sortType.stringValue,
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                            }
                            DropdownMenu(
                                expanded = isSortMenuOpen,
                                onDismissRequest = { isSortMenuOpen = false },
                                modifier = Modifier
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                            ) {
                                (listOf(KKLibrary.SortType.NONE) + KKLibrary.SortType.all).forEach { sortType ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (sortType == KKLibrary.SortType.NONE) "Default Order" else sortType.stringValue,
                                                color = if (state.sortType == sortType) colors.tint else colors.textPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = if (state.sortType == sortType) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            viewModel.selectSort(sortType)
                                            isSortMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        // Sort Direction toggle when a sort type is active
                        if (state.sortType != KKLibrary.SortType.NONE && state.sortType.optionValue.size >= 2) {
                            Box(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(KurozoraDimens.ShapeLg)
                                    .background(colors.tint.copy(alpha = 0.16f))
                                    .border(1.dp, colors.tint, KurozoraDimens.ShapeLg)
                                    .clickable { viewModel.toggleSortDirection() }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = state.sortOption.stringValue,
                                    color = colors.tint,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Temporary per-screen Card View Mode & Grid Column Switcher
                        MediaDisplayModeButton(
                            viewMode = state.mediaCard,
                            columns = state.columnCount,
                            isOverridden = hasLocalViewOverride || hasLocalColumnsOverride,
                            onViewModeSelected = { nextMode ->
                                hasLocalViewOverride = nextMode != appState.defaultLibraryViewMode
                                viewModel.updateCardViewMode(nextMode)
                            },
                            onColumnsSelected = { nextCols ->
                                hasLocalColumnsOverride = nextCols != appState.defaultLibraryGridColumns
                                viewModel.updateColumnCount(nextCols)
                            },
                            onResetToDefault = {
                                hasLocalViewOverride = false
                                hasLocalColumnsOverride = false
                                viewModel.updateCardViewMode(appState.defaultLibraryViewMode)
                                viewModel.updateColumnCount(appState.defaultLibraryGridColumns)
                            },
                        )
                    }

                    // Compact Sync & Media-Type Breakdown Strip
                    val isEffectivelyOffline = state.isOffline || state.activePage.isOffline
                    val showSyncStrip = state.isSyncingLocal ||
                        state.pendingOutboxCount > 0 ||
                        state.lastSyncedAtEpoch != null ||
                        state.mediaTypeBreakdown.isNotEmpty() ||
                        isEffectivelyOffline
                    if (showSyncStrip) {
                        LibrarySyncAndBreakdownStrip(
                            isOffline = isEffectivelyOffline,
                            isSyncing = state.isSyncingLocal,
                            pendingOutboxCount = state.pendingOutboxCount,
                            lastSyncedAtEpoch = state.lastSyncedAtEpoch,
                            mediaTypeBreakdown = state.mediaTypeBreakdown,
                            onTriggerSync = { viewModel.triggerSync() },
                        )
                    }

                    // Live Library Import Progress Banner (WebSocket broadcast)
                    val importProcessed = state.importProcessedCount
                    val importTotal = state.importTotalCount
                    if (importProcessed != null && importTotal != null && importTotal > 0) {
                        LibraryImportProgressBanner(
                            processed = importProcessed,
                            total = importTotal,
                        )
                    }

                    state.actionError?.let { err ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeMd)
                                .background(Color(0xFFEF4444).copy(alpha = 0.14f))
                                .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(err, color = Color(0xFFFCA5A5), fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text(
                                "Dismiss",
                                color = colors.tint,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { viewModel.clearActionError() }
                            )
                        }
                    }
                }
            }
        }

        when {
            !isSignedIn -> {
                item(
                    key = "library_guest",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "guest_guard",
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Sign in to view your Kurozora Library",
                            color = colors.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "Track every Anime, Manga, and Game you watch, read, or play across all your devices.",
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeLg)
                                .background(colors.tint)
                                .clickable { appState.navigate("/sign-in") }
                                .padding(horizontal = 22.dp, vertical = 10.dp)
                        ) {
                            Text(stringResource(R.string.nav_sign_in).uppercase(currentAppLocale()), color = colors.btnTintedText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            state.isLoading && !hasItems -> {
                if (!isListMode) {
                    val aspectRatio = when {
                        state.selectedKind == KKLibrary.Kind.GAMES -> 1f
                        state.mediaCard == MediaCardViewMode.Big -> 4f / 5f
                        else -> 2f / 3f
                    }
                    val radius = when {
                        state.selectedKind == KKLibrary.Kind.GAMES -> 16.dp
                        state.mediaCard == MediaCardViewMode.Big -> 12.dp
                        else -> 8.dp
                    }
                    items(6, key = { "shimmer_$it" }, contentType = { "shimmer_poster" }) {
                        PosterShimmerCard(aspectRatio = aspectRatio, cornerRadius = radius)
                    }
                } else {
                    items(
                        count = 4,
                        key = { "shimmer_list_$it" },
                        contentType = { "shimmer_list" },
                    ) {
                        ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            state.errorMessage != null && !hasItems -> {
                item(
                    key = "library_error",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "error",
                ) {
                    ErrorState(
                        message = state.errorMessage.orEmpty(),
                        onRetry = { viewModel.loadLibrary(forceRefresh = true) }
                    )
                }
            }

            !hasItems -> {
                item(
                    key = "library_empty",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "empty",
                ) {
                    val emptyIllustrationRes = when (state.selectedKind) {
                        KKLibrary.Kind.SHOWS -> R.drawable.empty_anime_library
                        KKLibrary.Kind.LITERATURES -> R.drawable.empty_manga_library
                        KKLibrary.Kind.GAMES -> R.drawable.empty_game_library
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(emptyIllustrationRes),
                            contentDescription = stringResource(R.string.library_empty_illustration_cd),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp)
                        )
                        Text(
                            text = if (state.isSearchActive) {
                                "No matching titles for \"${state.query.trim()}\""
                            } else {
                                "No items in ${state.selectedStatus.labelFor(state.selectedKind)} yet"
                            },
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (state.isSearchActive) {
                                "Try a different title or clear the search filter."
                            } else {
                                "Tap Add on any Anime, Manga, or Game card to track it in your library."
                            },
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            else -> {
                when (state.selectedKind) {
                    KKLibrary.Kind.SHOWS -> {
                        itemsIndexed(
                            items = state.shows,
                            key = { idx, show -> "show_${show.id}_$idx" },
                            contentType = { _, _ -> "show_${state.mediaCard.name}" },
                        ) { _, show ->
                            AnimeCard(
                                show = show,
                                libraryStatus = appState.getLibraryStatus(
                                    KKLibrary.Kind.SHOWS,
                                    show.id,
                                    show.attributes.library?.status ?: state.selectedStatus
                                ),
                                onStatusSelected = { newStatus ->
                                    viewModel.updateStatus(show.id, KKLibrary.Kind.SHOWS, newStatus) { synced ->
                                        appState.syncLocalLibraryStatus(KKLibrary.Kind.SHOWS, show.id, synced)
                                    }
                                },
                                onClick = { appState.navigate("/anime/${show.id}") },
                                viewMode = state.mediaCard,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    KKLibrary.Kind.LITERATURES -> {
                        itemsIndexed(
                            items = state.literatures,
                            key = { idx, lit -> "lit_${lit.id}_$idx" },
                            contentType = { _, _ -> "lit_${state.mediaCard.name}" },
                        ) { _, lit ->
                            LiteratureCard(
                                literature = lit,
                                libraryStatus = appState.getLibraryStatus(
                                    KKLibrary.Kind.LITERATURES,
                                    lit.id,
                                    lit.attributes.library?.status ?: state.selectedStatus
                                ),
                                onStatusSelected = { newStatus ->
                                    viewModel.updateStatus(lit.id, KKLibrary.Kind.LITERATURES, newStatus) { synced ->
                                        appState.syncLocalLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, synced)
                                    }
                                },
                                onClick = { appState.navigate("/manga/${lit.id}") },
                                viewMode = state.mediaCard,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    KKLibrary.Kind.GAMES -> {
                        itemsIndexed(
                            items = state.games,
                            key = { idx, game -> "game_${game.id}_$idx" },
                            contentType = { _, _ -> "game_${state.mediaCard.name}" },
                        ) { _, game ->
                            GameCard(
                                game = game,
                                libraryStatus = appState.getLibraryStatus(
                                    KKLibrary.Kind.GAMES,
                                    game.id,
                                    game.attributes.library?.status ?: state.selectedStatus
                                ),
                                onStatusSelected = { newStatus ->
                                    viewModel.updateStatus(game.id, KKLibrary.Kind.GAMES, newStatus) { synced ->
                                        appState.syncLocalLibraryStatus(KKLibrary.Kind.GAMES, game.id, synced)
                                    }
                                },
                                onClick = { appState.navigate("/games/${game.id}") },
                                viewMode = state.mediaCard,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        if (isSignedIn) {
            item(
                key = "library_pagination_footer",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "pagination_footer",
            ) {
                PaginationFooter(
                    isLoadingMore = state.isLoadingMore,
                    loadMoreError = state.loadMoreError,
                    hasMore = state.hasMore,
                    onRetry = { viewModel.loadMore() },
                    showEndReached = hasItems
                )
            }
        }

        item(
            key = "library_global_footer",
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

@Composable
private fun LibrarySyncAndBreakdownStrip(
    isOffline: Boolean,
    isSyncing: Boolean,
    pendingOutboxCount: Int,
    lastSyncedAtEpoch: Long?,
    mediaTypeBreakdown: Map<String, Int>,
    onTriggerSync: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val breakdownText = remember(mediaTypeBreakdown) {
        mediaTypeBreakdown.entries
            .filter { it.value > 0 && it.key.isNotBlank() }
            .sortedByDescending { it.value }
            .take(4)
            .joinToString(" · ") { "${it.value} ${it.key}" }
    }
    val leftText = if (isOffline) {
        stringResource(R.string.library_sync_status_offline_cached)
    } else {
        breakdownText
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = leftText,
            color = if (isOffline) colors.tint else colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = if (isOffline) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                isSyncing -> {
                    CircularProgressIndicator(
                        strokeWidth = 1.5.dp,
                        color = colors.tint,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = stringResource(R.string.library_sync_status_syncing),
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
                pendingOutboxCount > 0 -> {
                    Text(
                        text = stringResource(R.string.library_sync_status_pending, pendingOutboxCount),
                        color = colors.tint,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                lastSyncedAtEpoch != null && lastSyncedAtEpoch > 0L -> {
                    Text(
                        text = formatLibrarySyncedRelative(lastSyncedAtEpoch),
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isSyncing, onClick = onTriggerSync),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Sync,
                    contentDescription = stringResource(R.string.settings_sync_now),
                    tint = if (isSyncing) colors.textSecondary.copy(alpha = 0.4f) else colors.textSecondary,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
private fun LibraryImportProgressBanner(
    processed: Int,
    total: Int,
) {
    val colors = LocalKurozoraColors.current
    val safeProcessed = processed.coerceIn(0, total)
    val fraction = (safeProcessed.toFloat() / total.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeMd)
            .background(colors.bgSecondary)
            .border(1.dp, colors.tint.copy(alpha = 0.35f), KurozoraDimens.ShapeMd)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(R.string.library_import_progress, safeProcessed, total),
            color = colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        LinearProgressIndicator(
            progress = { fraction },
            color = colors.tint,
            trackColor = colors.bgTertiary,
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape),
        )
    }
}

@Composable
private fun formatLibrarySyncedRelative(lastSyncedAtEpoch: Long): String {
    val nowSec = System.currentTimeMillis() / 1000L
    val diffSec = (nowSec - lastSyncedAtEpoch).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> stringResource(R.string.library_sync_status_synced_just_now)
        diffSec < 3600L -> stringResource(
            R.string.library_sync_status_synced_minutes_ago,
            (diffSec / 60L).toInt().coerceAtLeast(1),
        )
        diffSec < 86_400L -> stringResource(
            R.string.library_sync_status_synced_hours_ago,
            (diffSec / 3600L).toInt().coerceAtLeast(1),
        )
        else -> stringResource(
            R.string.library_sync_status_synced_days_ago,
            (diffSec / 86_400L).toInt().coerceAtLeast(1),
        )
    }
}
