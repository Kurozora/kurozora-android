package app.kurozora.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import java.util.Locale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.config.FeatureFlags
import app.kurozora.core.util.displayName
import app.kurozora.core.util.formatNumber
import app.kurozora.core.util.isolateLtr
import app.kurozora.core.util.labelFor
import app.kurozora.core.util.localizedLabelFor
import app.kurozora.core.util.localizedName
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.toKitReportReason
import app.kurozora.core.util.usableImageUrl
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteGridScrollHandler
import app.kurozora.ui.components.InlineTranslateActionRow
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.LibraryStatusTabStrip
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.MediaDisplayModeButton
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.SectionHeaderRow
import app.kurozora.ui.components.ShimmerDetailBanner
import app.kurozora.ui.components.UserBadgeShelf
import app.kurozora.ui.components.focalPointAlignment
import app.kurozora.ui.components.rememberInlineTranslation
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.components.resolveMediaGridColumns
import app.kurozora.ui.components.cards.AnimeCard
import app.kurozora.ui.components.cards.FeedMessageCard
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.components.cards.LiteratureCard
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.components.media.MediaLightboxItem
import app.kurozora.ui.screens.detail.BlockUserConfirmationDialog
import app.kurozora.ui.screens.detail.ReportReviewModal
import app.kurozora.ui.screens.feed.ComposerMode
import app.kurozora.ui.screens.feed.FeedDeleteConfirmationDialog
import app.kurozora.ui.screens.detail.UserReportReasons
import app.kurozora.ui.screens.moderation.TimeoutBanner
import app.kurozora.ui.screens.moderation.TimeoutDetailsTarget
import app.kurozora.ui.screens.moderation.activeTimeout
import app.kurozora.ui.screens.moderation.canIssueTimeoutAgainst
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.data.models.user.User

private val AnimeFormatChips = listOf("ALL", "TV", "MOVIE", "OVA", "ONA", "SPECIAL", "MUSIC")
private val MangaFormatChips = listOf("ALL", "MANGA", "LIGHT NOVEL", "MANHWA", "MANHUA", "ONE-SHOT")
private val GameFormatChips = listOf("ALL", "FULL GAME", "DLC", "EXPANSION", "REMAKE", "REMASTER")

/**
 * Tabless `ProfileScreen` (`/profile/{userId}`, `/me`, and other-user Library/Favorites sub-pages)
 * rendering direct SDK `User` models:
 * - Clean header with 5-column interactive stats strip (`Reputation`, `Achievements`, `Following`,
 *   `Followers`, `Reviews`) navigating directly to dedicated standalone screens.
 * - 7 clean body sections: `Anime Library`, `Manga Library`, `Game Library`, `Favorite Anime`,
 *   `Favorite Manga`, `Favorite Games`, and `Feed`.
 * - Crisp `"Back to Profile"` header for viewing another user's Library or Favorites sub-pages.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    userId: String,
    subTab: String? = null,
    appState: KurozoraAppState,
    favoriteKindFilter: KKLibrary.Kind? = null,
    viewModel: ProfileViewModel = kurozoraViewModel(key = "profile:$userId")
) {
    LaunchedEffect(userId) {
        viewModel.fetchUserDetails(userId)
    }

    LaunchedEffect(favoriteKindFilter) {
        if (favoriteKindFilter != null) {
            viewModel.selectFavoriteKind(favoriteKindFilter)
        }
    }

    val colors = LocalKurozoraColors.current
    val resources = LocalResources.current
    val topBannerState = LocalTopBannerState.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKurozoraHaptics()
    val state by viewModel.state.collectAsState()
    var reportingFeedMessage by remember { mutableStateOf<FeedMessage?>(null) }
    var pendingBlockTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var isBlockingUser by remember { mutableStateOf(false) }
    val blockedUserIds = appState.blockedUserIds.filterValues { it }.keys.toSet()
    val visibleFeedMessages = remember(state.feedMessages, blockedUserIds) {
        val seen = HashSet<String>(state.feedMessages.size)
        state.feedMessages.filter { msg ->
            val authorId = msg.relationships.users.data.firstOrNull()?.id.orEmpty()
            val parentAuthorId = msg.relationships.parent?.data?.firstOrNull()
                ?.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
            val blocked = (authorId.isNotBlank() && authorId in blockedUserIds) ||
                (parentAuthorId.isNotBlank() && parentAuthorId in blockedUserIds)
            !blocked && seen.add(msg.id)
        }
    }

    LaunchedEffect(appState.timeoutRevision) {
        if (appState.timeoutRevision > 0) {
            viewModel.refresh(userId)
        }
    }
    LaunchedEffect(state.timedOutErrorToken) {
        if (state.timedOutErrorToken != 0L) {
            viewModel.consumeTimedOutError()
            appState.handleAccountTimedOutError(
                kurozorakit.shared.KurozoraError.ApiError(code = "40023", message = "")
            )
        }
    }
    LaunchedEffect(state.feedActionBanner) {
        state.feedActionBanner?.let { banner ->
            topBannerState?.showSuccess(banner)
            viewModel.clearFeedActionBanner()
        }
    }

    if (state.isLoading && state.user == null) {
        ShimmerDetailBanner()
        return
    }
    if (state.errorMessage != null && state.user == null) {
        ErrorState(
            message = state.errorMessage.orEmpty(),
            onRetry = { viewModel.fetchUserDetails(userId, forceRefresh = true) }
        )
        return
    }
    val rawUser = state.user ?: return
    val isOwnProfile = state.isSelf || (appState.isAuthenticated && rawUser.id == appState.currentUserId)
    val syncedSelfAttrs = if (isOwnProfile) {
        appState.currentUser?.takeIf { it.id == rawUser.id || rawUser.id.isBlank() }?.attributes
    } else {
        null
    }
    val user = if (syncedSelfAttrs != null) {
        rawUser.copy(
            attributes = rawUser.attributes.copy(
                username = syncedSelfAttrs.username.ifBlank { rawUser.attributes.username },
                slug = syncedSelfAttrs.slug.ifBlank { rawUser.attributes.slug },
                biography = syncedSelfAttrs.biography,
                profile = syncedSelfAttrs.profile,
                banner = syncedSelfAttrs.banner,
            )
        )
    } else {
        rawUser
    }
    val attrs = user.attributes
    val displayName = if (isOwnProfile && appState.currentUserDisplayName.isNotBlank() && appState.currentUserDisplayName != "Guest") {
        appState.currentUserDisplayName
    } else {
        attrs.username
    }
    val bioText = if (isOwnProfile) {
        attrs.biography ?: appState.currentUserBio
    } else {
        attrs.biography.orEmpty()
    }

    val normalizedSubPage = when (subTab?.lowercase()) {
        "anime", "manga", "games" -> subTab.lowercase()
        "favorites" -> "favorites"
        else -> "overview"
    }

    var subRouteSearchQuery by remember(normalizedSubPage) { mutableStateOf("") }
    var selectedFormatChip by remember(normalizedSubPage) { mutableStateOf("ALL") }
    var selectedLetter by remember(normalizedSubPage) { mutableStateOf("All") }
    var isSortMenuOpen by remember { mutableStateOf(false) }

    fun navigateBackToProfile() {
        if (appState.canNavigateBack()) {
            appState.navigateBack()
        } else {
            appState.navigate("/profile/${user.id}")
        }
    }

    fun resolveViewerStatus(
        kind: KKLibrary.Kind,
        itemId: String,
        payloadStatus: KKLibrary.Status?,
    ): KKLibrary.Status = if (isOwnProfile) {
        appState.getLibraryStatus(kind, itemId, payloadStatus)
    } else {
        appState.getLibraryStatus(
            kind,
            itemId,
            state.viewerLibraryStatuses["${kind.value}:$itemId"] ?: KKLibrary.Status.NONE,
        )
    }

    fun onViewerStatusSelected(
        kind: KKLibrary.Kind,
        itemId: String,
        newStatus: KKLibrary.Status,
    ) {
        appState.setLibraryStatus(kind, itemId, newStatus)
        if (!isOwnProfile && (appState.isAuthenticated || appState.isMockKitMode)) {
            viewModel.recordViewerLibraryStatus(kind, itemId, newStatus)
        }
    }

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh(userId) },
        modifier = Modifier.fillMaxSize(),
    ) {
    when (normalizedSubPage) {
        "anime", "manga", "games" -> {
            val targetKind = when (normalizedSubPage) {
                "manga" -> KKLibrary.Kind.LITERATURES
                "games" -> KKLibrary.Kind.GAMES
                else -> KKLibrary.Kind.SHOWS
            }
            val formatChips = when (targetKind) {
                KKLibrary.Kind.LITERATURES -> MangaFormatChips
                KKLibrary.Kind.GAMES -> GameFormatChips
                KKLibrary.Kind.SHOWS -> AnimeFormatChips
            }
            val page: app.kurozora.core.util.PagedState<*> = when (targetKind) {
                KKLibrary.Kind.SHOWS -> state.showsLibraryPage
                KKLibrary.Kind.LITERATURES -> state.literaturesLibraryPage
                KKLibrary.Kind.GAMES -> state.gamesLibraryPage
            }
            var libOverrideViewMode by remember(normalizedSubPage, appState.activeSettingsScope) {
                mutableStateOf<MediaCardViewMode?>(null)
            }
            var libOverrideColumns by remember(normalizedSubPage, appState.activeSettingsScope) {
                mutableStateOf<Int?>(null)
            }
            val libEffectiveViewMode = libOverrideViewMode ?: appState.defaultLibraryViewMode
            val libEffectiveColumns = libOverrideColumns ?: appState.defaultLibraryGridColumns
            val gridState = rememberLazyGridState()
            InfiniteGridScrollHandler(
                gridState = gridState,
                hasMore = page.hasMore,
                isLoadingMore = page.isLoadingMore,
                isInitialLoading = page.isLoading,
                onLoadMore = { viewModel.loadMoreLibrary(targetKind) }
            )

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val resolvedColumns = resolveMediaGridColumns(
                    viewMode = libEffectiveViewMode,
                    preferredColumns = libEffectiveColumns,
                    maxWidthDp = maxWidth.value,
                    isGame = targetKind == KKLibrary.Kind.GAMES,
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(resolvedColumns),
                    state = gridState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(
                        key = "other_library_header",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "library_header",
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            BackToProfileBar(
                                label = stringResource(R.string.profile_back_to, displayName),
                                onBack = { navigateBackToProfile() }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.profile_user_library_fmt, displayName, targetKind.localizedName()),
                                    color = colors.textPrimary,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                MediaDisplayModeButton(
                                    viewMode = libEffectiveViewMode,
                                    columns = libEffectiveColumns,
                                    isOverridden = libOverrideViewMode != null || libOverrideColumns != null,
                                    onViewModeSelected = { mode ->
                                        libOverrideViewMode = if (mode == appState.defaultLibraryViewMode) null else mode
                                    },
                                    onColumnsSelected = { cols ->
                                        libOverrideColumns = if (cols == appState.defaultLibraryGridColumns) null else cols
                                    },
                                    onResetToDefault = {
                                        libOverrideViewMode = null
                                        libOverrideColumns = null
                                    },
                                )
                            }

                        // Media Kind switcher
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                Triple(stringResource(R.string.nav_anime), "anime", KKLibrary.Kind.SHOWS),
                                Triple(stringResource(R.string.nav_manga), "manga", KKLibrary.Kind.LITERATURES),
                                Triple(stringResource(R.string.nav_games), "games", KKLibrary.Kind.GAMES),
                            ).forEach { (label, slug, kind) ->
                                val active = targetKind == kind
                                Box(
                                    modifier = Modifier
                                        .clip(KurozoraDimens.ShapeMd)
                                        .background(if (active) colors.tint else colors.bgSecondary)
                                        .border(1.dp, if (active) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeMd)
                                        .clickable { appState.navigate("/profile/${user.id}/$slug") }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(label, color = if (active) colors.btnTintedText else colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Status Tabs
                        LibraryStatusTabStrip(
                            kind = targetKind,
                            selectedStatus = state.selectedLibraryStatusTab,
                            onStatusSelected = { viewModel.selectLibraryStatusTab(it) },
                        )

                        Box {
                            CatalogSearchToolbarRow(
                                query = subRouteSearchQuery,
                                onQueryChange = { subRouteSearchQuery = it },
                                selectedLetter = selectedLetter,
                                onLetterSelected = { selectedLetter = it },
                                onSearchTipsClick = { appState.isSearchTipsModalOpen = true },
                                onRandomClick = { appState.navigate("/random/$normalizedSubPage") },
                                onSortClick = { isSortMenuOpen = true },
                                onFilterClick = { selectedFormatChip = "ALL" }
                            )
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
                                                text = if (sortType == KKLibrary.SortType.NONE) stringResource(R.string.profile_default_order) else sortType.stringValue,
                                                color = if (state.selectedLibrarySortType == sortType) colors.tint else colors.textPrimary,
                                                fontSize = 13.sp
                                            )
                                        },
                                        onClick = {
                                            viewModel.selectLibrarySort(sortType)
                                            isSortMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        OrangeOutlinedFilterChipRow(
                            options = formatChips,
                            selected = selectedFormatChip,
                            onSelect = { selectedFormatChip = it }
                        )
                    }
                }

                when (targetKind) {
                    KKLibrary.Kind.SHOWS -> {
                        val filtered = state.showsLibrary.filter { show ->
                            (subRouteSearchQuery.isBlank() || show.attributes.title.contains(subRouteSearchQuery, true)) &&
                                (selectedFormatChip == "ALL" || show.attributes.type.name.equals(selectedFormatChip, true)) &&
                                (selectedLetter == "All" || show.attributes.title.startsWith(selectedLetter, true))
                        }
                        if (filtered.isEmpty() && !page.isLoading) {
                            item(key = "lib_empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                                FannedPosterEmptyState(
                                    "No Anime in ${state.selectedLibraryStatusTab.labelFor(targetKind)}",
                                    "$displayName has no anime in this status yet."
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = filtered,
                                key = { idx, item -> "lib_show_${item.id}_$idx" },
                                contentType = { _, _ -> "show_card" },
                            ) { _, show ->
                                AnimeCard(
                                    show = show,
                                    libraryStatus = resolveViewerStatus(KKLibrary.Kind.SHOWS, show.id, show.attributes.library?.status),
                                    onStatusSelected = { onViewerStatusSelected(KKLibrary.Kind.SHOWS, show.id, it) },
                                    onClick = { appState.navigate("/anime/${show.id}") },
                                    viewMode = libEffectiveViewMode,
                                    ownerStatusLabel = resolveOwnerStatusLabel(
                                        isOwnProfile = isOwnProfile,
                                        kind = KKLibrary.Kind.SHOWS,
                                        payloadStatus = show.attributes.library?.status,
                                        fallbackTabStatus = state.selectedLibraryStatusTab,
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    KKLibrary.Kind.LITERATURES -> {
                        val filtered = state.literaturesLibrary.filter { lit ->
                            (subRouteSearchQuery.isBlank() || lit.attributes.title.contains(subRouteSearchQuery, true)) &&
                                (selectedFormatChip == "ALL" || lit.attributes.type.name.equals(selectedFormatChip, true)) &&
                                (selectedLetter == "All" || lit.attributes.title.startsWith(selectedLetter, true))
                        }
                        if (filtered.isEmpty() && !page.isLoading) {
                            item(key = "lib_empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                                FannedPosterEmptyState(
                                    "No Manga in ${state.selectedLibraryStatusTab.labelFor(targetKind)}",
                                    "$displayName has no manga in this status yet."
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = filtered,
                                key = { idx, item -> "lib_lit_${item.id}_$idx" },
                                contentType = { _, _ -> "lit_card" },
                            ) { _, lit ->
                                LiteratureCard(
                                    literature = lit,
                                    libraryStatus = resolveViewerStatus(KKLibrary.Kind.LITERATURES, lit.id, lit.attributes.library?.status),
                                    onStatusSelected = { onViewerStatusSelected(KKLibrary.Kind.LITERATURES, lit.id, it) },
                                    onClick = { appState.navigate("/manga/${lit.id}") },
                                    viewMode = libEffectiveViewMode,
                                    ownerStatusLabel = resolveOwnerStatusLabel(
                                        isOwnProfile = isOwnProfile,
                                        kind = KKLibrary.Kind.LITERATURES,
                                        payloadStatus = lit.attributes.library?.status,
                                        fallbackTabStatus = state.selectedLibraryStatusTab,
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    KKLibrary.Kind.GAMES -> {
                        val filtered = state.gamesLibrary.filter { game ->
                            (subRouteSearchQuery.isBlank() || game.attributes.title.contains(subRouteSearchQuery, true)) &&
                                (selectedFormatChip == "ALL" || game.attributes.type.name.equals(selectedFormatChip, true)) &&
                                (selectedLetter == "All" || game.attributes.title.startsWith(selectedLetter, true))
                        }
                        if (filtered.isEmpty() && !page.isLoading) {
                            item(key = "lib_empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                                FannedPosterEmptyState(
                                    "No Games in ${state.selectedLibraryStatusTab.labelFor(targetKind)}",
                                    "$displayName has no games in this status yet."
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = filtered,
                                key = { idx, item -> "lib_game_${item.id}_$idx" },
                                contentType = { _, _ -> "game_card" },
                            ) { _, game ->
                                GameCard(
                                    game = game,
                                    libraryStatus = resolveViewerStatus(KKLibrary.Kind.GAMES, game.id, game.attributes.library?.status),
                                    onStatusSelected = { onViewerStatusSelected(KKLibrary.Kind.GAMES, game.id, it) },
                                    onClick = { appState.navigate("/games/${game.id}") },
                                    viewMode = libEffectiveViewMode,
                                    ownerStatusLabel = resolveOwnerStatusLabel(
                                        isOwnProfile = isOwnProfile,
                                        kind = KKLibrary.Kind.GAMES,
                                        payloadStatus = game.attributes.library?.status,
                                        fallbackTabStatus = state.selectedLibraryStatusTab,
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                item(key = "pagination_footer", span = { GridItemSpan(maxLineSpan) }, contentType = "pagination_footer") {
                    PaginationFooter(
                        isLoadingMore = page.isLoadingMore,
                        loadMoreError = page.loadMoreError,
                        hasMore = page.hasMore,
                        onRetry = { viewModel.loadMoreLibrary(targetKind) },
                        showEndReached = page.items.isNotEmpty()
                    )
                }

                item(key = "global_footer", span = { GridItemSpan(maxLineSpan) }, contentType = "global_footer") {
                    KurozoraGlobalFooter(
                        onNavigate = { appState.navigate(it) }
                    )
                }
                }
            }
        }

        "favorites" -> {
            val targetKind = state.selectedFavoriteKind
            val page: app.kurozora.core.util.PagedState<*> = when (targetKind) {
                KKLibrary.Kind.SHOWS -> state.favoriteShowsPage
                KKLibrary.Kind.LITERATURES -> state.favoriteLiteraturesPage
                KKLibrary.Kind.GAMES -> state.favoriteGamesPage
            }
            var favOverrideViewMode by remember(appState.activeSettingsScope) {
                mutableStateOf<MediaCardViewMode?>(null)
            }
            var favOverrideColumns by remember(appState.activeSettingsScope) {
                mutableStateOf<Int?>(null)
            }
            val favEffectiveViewMode = favOverrideViewMode ?: appState.defaultLibraryViewMode
            val favEffectiveColumns = favOverrideColumns ?: appState.defaultLibraryGridColumns
            val gridState = rememberLazyGridState()
            InfiniteGridScrollHandler(
                gridState = gridState,
                hasMore = page.hasMore,
                isLoadingMore = page.isLoadingMore,
                isInitialLoading = page.isLoading,
                onLoadMore = { viewModel.loadMoreFavorites(targetKind) }
            )

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val resolvedColumns = resolveMediaGridColumns(
                    viewMode = favEffectiveViewMode,
                    preferredColumns = favEffectiveColumns,
                    maxWidthDp = maxWidth.value,
                    isGame = targetKind == KKLibrary.Kind.GAMES,
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(resolvedColumns),
                    state = gridState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(
                        key = "favorites_header",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "favorites_header",
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            BackToProfileBar(
                                label = stringResource(R.string.profile_back_to, displayName),
                                onBack = { navigateBackToProfile() }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "$displayName’s Favorite ${targetKind.displayName}",
                                    color = colors.textPrimary,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                MediaDisplayModeButton(
                                    viewMode = favEffectiveViewMode,
                                    columns = favEffectiveColumns,
                                    isOverridden = favOverrideViewMode != null || favOverrideColumns != null,
                                    onViewModeSelected = { mode ->
                                        favOverrideViewMode = if (mode == appState.defaultLibraryViewMode) null else mode
                                    },
                                    onColumnsSelected = { cols ->
                                        favOverrideColumns = if (cols == appState.defaultLibraryGridColumns) null else cols
                                    },
                                    onResetToDefault = {
                                        favOverrideViewMode = null
                                        favOverrideColumns = null
                                    },
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    KKLibrary.Kind.SHOWS to "Anime (${state.favoriteShows.size})",
                                    KKLibrary.Kind.LITERATURES to "Manga (${state.favoriteLiteratures.size})",
                                    KKLibrary.Kind.GAMES to "Games (${state.favoriteGames.size})",
                                ).forEach { (kind, label) ->
                                    val active = targetKind == kind
                                    Box(
                                        modifier = Modifier
                                            .clip(KurozoraDimens.ShapeMd)
                                            .background(if (active) colors.tint else colors.bgSecondary)
                                            .border(1.dp, if (active) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeMd)
                                            .clickable { viewModel.selectFavoriteKind(kind) }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            label,
                                            color = if (active) colors.btnTintedText else colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    when (targetKind) {
                        KKLibrary.Kind.SHOWS -> {
                            if (state.favoriteShows.isEmpty() && !page.isLoading) {
                                item(key = "fav_empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                                    FannedPosterEmptyState(
                                        "No Favorite Anime",
                                        "$displayName has not favorited any anime titles yet."
                                    )
                                }
                            } else {
                                itemsIndexed(
                                    items = state.favoriteShows,
                                    key = { idx, item -> "fav_show_${item.id}_$idx" },
                                    contentType = { _, _ -> "show_card" },
                                ) { _, show ->
                                    AnimeCard(
                                        show = show,
                                        libraryStatus = resolveViewerStatus(KKLibrary.Kind.SHOWS, show.id, show.attributes.library?.status),
                                        onStatusSelected = { onViewerStatusSelected(KKLibrary.Kind.SHOWS, show.id, it) },
                                        onClick = { appState.navigate("/anime/${show.id}") },
                                        viewMode = favEffectiveViewMode,
                                        ownerStatusLabel = resolveOwnerStatusLabel(isOwnProfile, KKLibrary.Kind.SHOWS, show.attributes.library?.status),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        KKLibrary.Kind.LITERATURES -> {
                            if (state.favoriteLiteratures.isEmpty() && !page.isLoading) {
                                item(key = "fav_empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                                    FannedPosterEmptyState(
                                        "No Favorite Manga",
                                        "$displayName has not favorited any manga titles yet."
                                    )
                                }
                            } else {
                                itemsIndexed(
                                    items = state.favoriteLiteratures,
                                    key = { idx, item -> "fav_lit_${item.id}_$idx" },
                                    contentType = { _, _ -> "lit_card" },
                                ) { _, lit ->
                                    LiteratureCard(
                                        literature = lit,
                                        libraryStatus = resolveViewerStatus(KKLibrary.Kind.LITERATURES, lit.id, lit.attributes.library?.status),
                                        onStatusSelected = { onViewerStatusSelected(KKLibrary.Kind.LITERATURES, lit.id, it) },
                                        onClick = { appState.navigate("/manga/${lit.id}") },
                                        viewMode = favEffectiveViewMode,
                                        ownerStatusLabel = resolveOwnerStatusLabel(isOwnProfile, KKLibrary.Kind.LITERATURES, lit.attributes.library?.status),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        KKLibrary.Kind.GAMES -> {
                            if (state.favoriteGames.isEmpty() && !page.isLoading) {
                                item(key = "fav_empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                                    FannedPosterEmptyState(
                                        "No Favorite Games",
                                        "$displayName has not favorited any game titles yet."
                                    )
                                }
                            } else {
                                itemsIndexed(
                                    items = state.favoriteGames,
                                    key = { idx, item -> "fav_game_${item.id}_$idx" },
                                    contentType = { _, _ -> "game_card" },
                                ) { _, game ->
                                    GameCard(
                                        game = game,
                                        libraryStatus = resolveViewerStatus(KKLibrary.Kind.GAMES, game.id, game.attributes.library?.status),
                                        onStatusSelected = { onViewerStatusSelected(KKLibrary.Kind.GAMES, game.id, it) },
                                        onClick = { appState.navigate("/games/${game.id}") },
                                        viewMode = favEffectiveViewMode,
                                        ownerStatusLabel = resolveOwnerStatusLabel(isOwnProfile, KKLibrary.Kind.GAMES, game.attributes.library?.status),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    item(key = "pagination_footer", span = { GridItemSpan(maxLineSpan) }, contentType = "pagination_footer") {
                        PaginationFooter(
                            isLoadingMore = page.isLoadingMore,
                            loadMoreError = page.loadMoreError,
                            hasMore = page.hasMore,
                            onRetry = { viewModel.loadMoreFavorites(targetKind) },
                            showEndReached = page.items.isNotEmpty()
                        )
                    }

                    item(key = "global_footer", span = { GridItemSpan(maxLineSpan) }, contentType = "global_footer") {
                        KurozoraGlobalFooter(
                            onNavigate = { appState.navigate(it) }
                        )
                    }
                }
            }
        }

        else -> {
            // Clean Tabless Profile Overview (single-level LazyColumn)
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 88.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "profile_header", contentType = "profile_header") {
                    ProfileHeader(
                        user = user,
                        displayName = displayName,
                        bioText = bioText,
                        isOwnProfile = isOwnProfile,
                        state = state,
                        appState = appState,
                        viewModel = viewModel
                    )
                }

                // 1. Anime Library
                if (state.showsLibrary.isNotEmpty()) {
                    item(key = "ov_anime_library", contentType = "media_shelf") {
                        SectionHeaderRow(
                            title = stringResource(R.string.profile_anime_library),
                            onSeeAllClick = {
                                appState.navigate(if (isOwnProfile) "/library" else "/profile/${user.id}/anime")
                            }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = state.showsLibrary,
                                key = { idx, show -> "ov_show_${show.id}_$idx" },
                                contentType = { _, _ -> "show_card" },
                            ) { _, show ->
                                AnimeCard(
                                    show = show,
                                    libraryStatus = resolveViewerStatus(KKLibrary.Kind.SHOWS, show.id, show.attributes.library?.status),
                                    onStatusSelected = { onViewerStatusSelected(KKLibrary.Kind.SHOWS, show.id, it) },
                                    onClick = { appState.navigate("/anime/${show.id}") },
                                    viewMode = MediaCardViewMode.List,
                                    ownerStatusLabel = resolveOwnerStatusLabel(
                                        isOwnProfile = isOwnProfile,
                                        kind = KKLibrary.Kind.SHOWS,
                                        payloadStatus = show.attributes.library?.status,
                                        fallbackTabStatus = state.selectedLibraryStatusTab,
                                    ),
                                )
                            }
                        }
                    }
                }

                // 2. Manga Library
                if (state.literaturesLibrary.isNotEmpty()) {
                    item(key = "ov_manga_library", contentType = "media_shelf") {
                        SectionHeaderRow(
                            title = stringResource(R.string.profile_manga_library),
                            onSeeAllClick = {
                                appState.navigate(if (isOwnProfile) "/mangalist" else "/profile/${user.id}/manga")
                            }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = state.literaturesLibrary,
                                key = { idx, lit -> "ov_lit_${lit.id}_$idx" },
                                contentType = { _, _ -> "lit_card" },
                            ) { _, lit ->
                                LiteratureCard(
                                    literature = lit,
                                    libraryStatus = resolveViewerStatus(KKLibrary.Kind.LITERATURES, lit.id, lit.attributes.library?.status),
                                    onStatusSelected = { onViewerStatusSelected(KKLibrary.Kind.LITERATURES, lit.id, it) },
                                    onClick = { appState.navigate("/manga/${lit.id}") },
                                    viewMode = MediaCardViewMode.List,
                                    ownerStatusLabel = resolveOwnerStatusLabel(
                                        isOwnProfile = isOwnProfile,
                                        kind = KKLibrary.Kind.LITERATURES,
                                        payloadStatus = lit.attributes.library?.status,
                                        fallbackTabStatus = state.selectedLibraryStatusTab,
                                    ),
                                )
                            }
                        }
                    }
                }

                // 3. Game Library
                if (state.gamesLibrary.isNotEmpty()) {
                    item(key = "ov_game_library", contentType = "media_shelf") {
                        SectionHeaderRow(
                            title = stringResource(R.string.profile_game_library),
                            onSeeAllClick = {
                                appState.navigate(if (isOwnProfile) "/gamelist" else "/profile/${user.id}/games")
                            }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = state.gamesLibrary,
                                key = { idx, game -> "ov_game_${game.id}_$idx" },
                                contentType = { _, _ -> "game_card" },
                            ) { _, game ->
                                GameCard(
                                    game = game,
                                    libraryStatus = resolveViewerStatus(KKLibrary.Kind.GAMES, game.id, game.attributes.library?.status),
                                    onStatusSelected = { onViewerStatusSelected(KKLibrary.Kind.GAMES, game.id, it) },
                                    onClick = { appState.navigate("/games/${game.id}") },
                                    viewMode = MediaCardViewMode.List,
                                    ownerStatusLabel = resolveOwnerStatusLabel(
                                        isOwnProfile = isOwnProfile,
                                        kind = KKLibrary.Kind.GAMES,
                                        payloadStatus = game.attributes.library?.status,
                                        fallbackTabStatus = state.selectedLibraryStatusTab,
                                    ),
                                )
                            }
                        }
                    }
                }

                // 4. Favorite Anime
                if (state.favoriteShows.isNotEmpty()) {
                    item(key = "ov_fav_anime", contentType = "media_shelf") {
                        SectionHeaderRow(
                            title = stringResource(R.string.profile_favorite_anime),
                            onSeeAllClick = {
                                appState.navigate(if (isOwnProfile) "/favorites/anime" else "/profile/${user.id}/anime/favorites")
                            }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = state.favoriteShows,
                                key = { idx, show -> "ov_fav_show_${show.id}_$idx" },
                                contentType = { _, _ -> "show_card" },
                            ) { _, show ->
                                AnimeCard(
                                    show = show,
                                    libraryStatus = resolveViewerStatus(KKLibrary.Kind.SHOWS, show.id, show.attributes.library?.status),
                                    onStatusSelected = { onViewerStatusSelected(KKLibrary.Kind.SHOWS, show.id, it) },
                                    onClick = { appState.navigate("/anime/${show.id}") },
                                    viewMode = MediaCardViewMode.List,
                                    ownerStatusLabel = resolveOwnerStatusLabel(
                                        isOwnProfile = isOwnProfile,
                                        kind = KKLibrary.Kind.SHOWS,
                                        payloadStatus = show.attributes.library?.status,
                                    ),
                                )
                            }
                        }
                    }
                }

                // 5. Favorite Manga
                if (state.favoriteLiteratures.isNotEmpty()) {
                    item(key = "ov_fav_manga", contentType = "media_shelf") {
                        SectionHeaderRow(
                            title = stringResource(R.string.profile_favorite_manga),
                            onSeeAllClick = {
                                appState.navigate(if (isOwnProfile) "/favorites/manga" else "/profile/${user.id}/manga/favorites")
                            }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = state.favoriteLiteratures,
                                key = { idx, lit -> "ov_fav_lit_${lit.id}_$idx" },
                                contentType = { _, _ -> "lit_card" },
                            ) { _, lit ->
                                LiteratureCard(
                                    literature = lit,
                                    libraryStatus = resolveViewerStatus(KKLibrary.Kind.LITERATURES, lit.id, lit.attributes.library?.status),
                                    onStatusSelected = { onViewerStatusSelected(KKLibrary.Kind.LITERATURES, lit.id, it) },
                                    onClick = { appState.navigate("/manga/${lit.id}") },
                                    viewMode = MediaCardViewMode.List,
                                    ownerStatusLabel = resolveOwnerStatusLabel(
                                        isOwnProfile = isOwnProfile,
                                        kind = KKLibrary.Kind.LITERATURES,
                                        payloadStatus = lit.attributes.library?.status,
                                    ),
                                )
                            }
                        }
                    }
                }

                // 6. Favorite Games
                if (state.favoriteGames.isNotEmpty()) {
                    item(key = "ov_fav_games", contentType = "media_shelf") {
                        SectionHeaderRow(
                            title = stringResource(R.string.profile_favorite_games),
                            onSeeAllClick = {
                                appState.navigate(if (isOwnProfile) "/favorites/games" else "/profile/${user.id}/games/favorites")
                            }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = state.favoriteGames,
                                key = { idx, game -> "ov_fav_game_${game.id}_$idx" },
                                contentType = { _, _ -> "game_card" },
                            ) { _, game ->
                                GameCard(
                                    game = game,
                                    libraryStatus = resolveViewerStatus(KKLibrary.Kind.GAMES, game.id, game.attributes.library?.status),
                                    onStatusSelected = { onViewerStatusSelected(KKLibrary.Kind.GAMES, game.id, it) },
                                    onClick = { appState.navigate("/games/${game.id}") },
                                    viewMode = MediaCardViewMode.List,
                                    ownerStatusLabel = resolveOwnerStatusLabel(
                                        isOwnProfile = isOwnProfile,
                                        kind = KKLibrary.Kind.GAMES,
                                        payloadStatus = game.attributes.library?.status,
                                    ),
                                )
                            }
                        }
                    }
                }

                // 7. Feed
                if (visibleFeedMessages.isNotEmpty()) {
                    item(key = "ov_feed_header", contentType = "section_header") {
                        SectionHeaderRow(
                            title = stringResource(R.string.nav_feed),
                            seeAllText = stringResource(R.string.action_see_all),
                            onSeeAllClick = { appState.navigate("/feed") }
                        )
                    }
                    itemsIndexed(
                        items = visibleFeedMessages,
                        key = { _, msg -> "ov_feed_${msg.id}" },
                        contentType = { _, _ -> "feed_message" },
                    ) { _, msg ->
                        val msgAuthorId = msg.relationships.users.data.firstOrNull()?.id.orEmpty()
                        val isOwnMsg = isOwnProfile || (appState.isAuthenticated && appState.currentUserId.isNotBlank() && msgAuthorId == appState.currentUserId)
                        FeedMessageCard(
                            message = msg,
                            isOwnMessage = isOwnMsg,
                            canModerateDelete = !isOwnMsg && appState.isModerator,
                            showSpoilersByDefault = appState.showSpoilersByDefault,
                            onOpenThread = { appState.navigate("/feed/${msg.id}") },
                            onOpenQuotedPost = { quoted -> appState.navigate("/feed/${quoted.id}") },
                            onAuthorClick = { authorId -> appState.navigate("/profile/$authorId") },
                            onReplyClick = { appState.navigate("/feed/${msg.id}") },
                            onReshareClick = {
                                if (appState.isAuthenticated) viewModel.reshareFeedMessage(msg.id)
                                else appState.requireAuth("re-share posts")
                            },
                            onQuoteClick = {
                                if (appState.isAuthenticated) {
                                    if (FeatureFlags.feedComposerV2) appState.openFeedComposer(ComposerMode.QUOTE, msg)
                                    else appState.navigate("/feed/${msg.id}")
                                } else {
                                    appState.requireAuth("quote posts")
                                }
                            },
                            onHeartClick = {
                                if (appState.isAuthenticated) viewModel.toggleFeedHeart(msg.id)
                                else appState.requireAuth("heart posts")
                            },
                            onEditClick = if (isOwnMsg && FeatureFlags.feedComposerV2) {
                                { appState.openFeedComposer(ComposerMode.EDIT, msg) }
                            } else null,
                            onPinClick = if (isOwnMsg) {
                                { viewModel.toggleFeedPin(msg.id) }
                            } else null,
                            onDeleteClick = if (isOwnMsg || appState.isModerator) {
                                { viewModel.requestDeleteFeedMessage(msg) }
                            } else null,
                            onShareClick = {
                                appState.activeShareUrl = resources.getString(R.string.feed_share_post_title, displayName) to "https://kurozora.app/feed/${msg.id}"
                            },
                            onReportClick = {
                                if (appState.requireAuth("report feed messages")) {
                                    reportingFeedMessage = msg
                                }
                            },
                            onBlockUser = if (!isOwnMsg && appState.isAuthenticated) {
                                { targetUserId, targetUsername ->
                                    pendingBlockTarget = targetUserId to targetUsername
                                }
                            } else {
                                null
                            },
                            onIssueTimeoutClick = if (!isOwnMsg && canIssueTimeoutAgainst(appState.currentUser, msg.relationships.users.data.firstOrNull())) {
                                { targetAuthor -> appState.activeIssueTimeoutTarget = targetAuthor }
                            } else null,
                            onModerateUserClick = if (!isOwnMsg && (appState.isModerator || appState.canEditCatalog || appState.canAdminister)) {
                                { uid -> appState.navigate("/staff/users/$uid/moderation") }
                            } else null,
                        )
                    }
                }

                item(key = "global_footer", contentType = "global_footer") {
                    KurozoraGlobalFooter(
                        onNavigate = { appState.navigate(it) }
                    )
                }
            }
        }
    }
    }

    reportingFeedMessage?.let { targetMsg ->
        val authorName = targetMsg.relationships.users.data.firstOrNull()?.attributes?.username
            ?: displayName
        ReportReviewModal(
            authorDisplayName = authorName,
            title = stringResource(R.string.feed_report_post_title),
            onDismiss = { reportingFeedMessage = null },
            onSubmit = { reason, details ->
                val err = viewModel.reportFeedMessage(
                    messageId = targetMsg.id,
                    reason = reason.toKitReportReason(),
                    details = details,
                )
                if (err == null) {
                    topBannerState?.showSuccess(resources.getString(R.string.feed_report_submitted))
                }
                err
            },
        )
    }

    pendingBlockTarget?.let { (targetUserId, targetUsername) ->
        BlockUserConfirmationDialog(
            username = targetUsername,
            isBlocking = isBlockingUser,
            onDismiss = { pendingBlockTarget = null },
            onConfirm = {
                isBlockingUser = true
                scope.launch {
                    val err = appState.blockUser(targetUserId)
                    isBlockingUser = false
                    pendingBlockTarget = null
                    if (err == null) {
                        viewModel.removeFeedMessagesByAuthor(targetUserId)
                        topBannerState?.showSuccess(
                            resources.getString(R.string.block_user_success, targetUsername)
                        )
                    } else {
                        topBannerState?.showError(err)
                    }
                }
            },
        )
    }

    state.deletingFeedMessage?.let {
        FeedDeleteConfirmationDialog(
            isDeleting = state.isDeletingFeedMessage,
            onDismiss = { viewModel.dismissDeleteFeedMessage() },
            onConfirm = {
                haptics.reject()
                viewModel.confirmDeleteFeedMessage()
            },
        )
    }
}

@Composable
private fun resolveOwnerStatusLabel(
    isOwnProfile: Boolean,
    kind: KKLibrary.Kind,
    payloadStatus: KKLibrary.Status?,
    fallbackTabStatus: KKLibrary.Status? = null,
): String? {
    if (isOwnProfile) return null
    val status = (payloadStatus ?: fallbackTabStatus)
        ?.takeIf { it != KKLibrary.Status.NONE }
        ?: return null
    return status.localizedLabelFor(kind)
}

@Composable
internal fun BackToProfileBar(
    label: String,
    onBack: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .clip(KurozoraDimens.ShapeMd)
            .clickable(onClick = onBack)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = label,
            tint = colors.tint,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            color = colors.tint,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ProfileHeader(
    user: User,
    displayName: String,
    bioText: String,
    isOwnProfile: Boolean,
    state: ProfileState,
    appState: KurozoraAppState,
    viewModel: ProfileViewModel,
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val topBannerState = LocalTopBannerState.current
    val attrs = user.attributes
    val bannerColor = parseHexColor(attrs.banner?.backgroundColor, Color(0xFFFF9300))
    val avatarColor = parseHexColor(attrs.profile?.backgroundColor, Color(0xFF9CA3AF))
    val bannerUrl = attrs.banner.usableImageUrl()
    val avatarUrl = attrs.profile.usableImageUrl()
    val isOnline = attrs.activityStatus.equals("Online", ignoreCase = true)
    var isProfileMoreMenuOpen by remember { mutableStateOf(false) }
    var isReportUserModalOpen by remember { mutableStateOf(false) }
    val haptics = rememberKurozoraHaptics()
    val bannerSubtitle = stringResource(R.string.lightbox_banner)
    val avatarSubtitle = "@${attrs.slug}"
    val profileLightboxItems = remember(avatarUrl, bannerUrl, displayName, avatarSubtitle, bannerSubtitle) {
        buildList {
            avatarUrl?.takeIf { it.isNotBlank() }?.let { url ->
                add(MediaLightboxItem(url = url, title = displayName, subtitle = avatarSubtitle))
            }
            bannerUrl?.takeIf { it.isNotBlank() }?.let { url ->
                add(MediaLightboxItem(url = url, title = displayName, subtitle = bannerSubtitle))
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .background(bannerColor)
                    .then(
                        if (!bannerUrl.isNullOrBlank() && profileLightboxItems.isNotEmpty()) {
                            Modifier.clickable {
                                appState.openMediaLightbox(
                                    items = profileLightboxItems,
                                    preferredUrl = bannerUrl,
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                if (bannerUrl != null) {
                    AsyncImage(
                        model = bannerUrl,
                        contentDescription = displayName,
                        alignment = focalPointAlignment(attrs.banner),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp, end = 14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.48f))
                            .border(0.5.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .clickable { isProfileMoreMenuOpen = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreHoriz,
                            contentDescription = stringResource(R.string.cd_more_options),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = isProfileMoreMenuOpen,
                        onDismissRequest = { isProfileMoreMenuOpen = false },
                        modifier = Modifier
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_share), color = colors.textPrimary, fontSize = 13.sp) },
                            onClick = {
                                isProfileMoreMenuOpen = false
                                appState.activeShareUrl = "$displayName on Kurozora" to "https://kurozora.app/profile/${attrs.slug}"
                            }
                        )
                        if (isOwnProfile) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.profile_account_settings), color = colors.textPrimary, fontSize = 13.sp) },
                                onClick = {
                                    isProfileMoreMenuOpen = false
                                    appState.navigate("/profile/settings")
                                }
                            )
                        } else {
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.Flag, contentDescription = null, tint = colors.dangerRed, modifier = Modifier.size(16.dp))
                                        Text(
                                            stringResource(R.string.profile_report_user),
                                            color = colors.dangerRed,
                                            fontSize = 13.sp
                                        )
                                    }
                                },
                                onClick = {
                                    isProfileMoreMenuOpen = false
                                    if (appState.requireAuth("report $displayName")) {
                                        isReportUserModalOpen = true
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.Block, contentDescription = null, tint = colors.dangerRed, modifier = Modifier.size(16.dp))
                                        Text(
                                            if (state.isBlocked) stringResource(R.string.profile_unblock_user) else stringResource(R.string.profile_block_user),
                                            color = colors.dangerRed,
                                            fontSize = 13.sp
                                        )
                                    }
                                },
                                onClick = {
                                    isProfileMoreMenuOpen = false
                                    if (appState.requireAuth("block or unblock $displayName")) {
                                        if (state.isBlocked) haptics.confirm() else haptics.reject()
                                        viewModel.toggleBlock()
                                    }
                                }
                            )
                            val targetTimeout = user.activeTimeout
                            if (appState.isModerator && targetTimeout != null) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.timeout_details_title_admin),
                                            color = colors.dangerRed,
                                            fontSize = 13.sp,
                                        )
                                    },
                                    onClick = {
                                        isProfileMoreMenuOpen = false
                                        appState.activeTimeoutDetailsTarget = TimeoutDetailsTarget.Staff(
                                            user = user,
                                            timeout = targetTimeout,
                                        )
                                    }
                                )
                            } else if (canIssueTimeoutAgainst(appState.currentUser, user)) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.timeout_issue_title),
                                            color = colors.dangerRed,
                                            fontSize = 13.sp,
                                        )
                                    },
                                    onClick = {
                                        isProfileMoreMenuOpen = false
                                        appState.activeIssueTimeoutTarget = user
                                    }
                                )
                            }
                            if (appState.isModerator || appState.canEditCatalog || appState.canAdminister) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.mod_user_screen_title),
                                            color = colors.textPrimary,
                                            fontSize = 13.sp,
                                        )
                                    },
                                    onClick = {
                                        isProfileMoreMenuOpen = false
                                        appState.navigate("/staff/users/${user.id}/moderation")
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 144.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Box(modifier = Modifier.size(86.dp)) {
                        KurozoraCircularPortrait(
                            name = displayName,
                            imageUrl = avatarUrl,
                            primaryColor = avatarColor,
                            size = 86.dp,
                            fallbackRes = R.drawable.placeholder_user_profile,
                            focalX = attrs.profile?.focalX,
                            focalY = attrs.profile?.focalY,
                            modifier = Modifier
                                .border(3.dp, colors.bgPrimary, CircleShape)
                                .then(
                                    if (!avatarUrl.isNullOrBlank() && profileLightboxItems.isNotEmpty()) {
                                        Modifier.clickable {
                                            appState.openMediaLightbox(
                                                items = profileLightboxItems,
                                                preferredUrl = avatarUrl,
                                            )
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                        if (isOnline) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .align(Alignment.BottomEnd)
                                    .clip(CircleShape)
                                    .background(colors.successGreen)
                                    .border(3.dp, colors.bgPrimary, CircleShape)
                            )
                        }
                    }

                    if (!isOwnProfile) {
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(KurozoraDimens.ShapeLg)
                                .background(if (state.isFollowing) colors.bgSecondary else colors.tint)
                                .border(1.dp, if (state.isFollowing) colors.borderPrimary else colors.tint, KurozoraDimens.ShapeLg)
                                .clickable(enabled = !state.isFollowUpdating) {
                                    if (appState.requireAuth("follow $displayName")) {
                                        if (state.isFollowing) haptics.tap() else haptics.confirm()
                                        viewModel.toggleFollow()
                                    }
                                }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val activeLocale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
                            Text(
                                text = if (state.isFollowing) {
                                    stringResource(R.string.action_following).uppercase(activeLocale)
                                } else {
                                    stringResource(R.string.action_follow).uppercase(activeLocale)
                                },
                                color = if (state.isFollowing) colors.textPrimary else colors.btnTintedText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = displayName,
                            color = colors.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        UserBadgeShelf(
                            user = attrs,
                            iconSize = 20.dp,
                            interactive = true
                        )
                    }
                    Text(isolateLtr("@${attrs.slug}"), color = colors.textSecondary, fontSize = 13.sp)
                }

                if (!isOwnProfile && state.isBlocked) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.dangerRed.copy(alpha = 0.14f))
                            .border(1.dp, colors.dangerRed.copy(alpha = 0.4f), KurozoraDimens.ShapeMd)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.profile_blocked_banner, displayName), color = colors.textPrimary, fontSize = 12.sp)
                        Text(
                            stringResource(R.string.action_unblock),
                            color = colors.tint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                if (appState.requireAuth("unblock $displayName")) {
                                    haptics.confirm()
                                    viewModel.toggleBlock()
                                }
                            }
                        )
                    }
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
                            stringResource(R.string.action_dismiss),
                            color = colors.tint,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { viewModel.clearActionError() }
                        )
                    }
                }

                if (bioText.isNotBlank()) {
                    val bioTranslation = rememberInlineTranslation(originalText = bioText)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = bioTranslation.displayedText,
                            color = colors.textSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                        InlineTranslateActionRow(
                            controller = bioTranslation,
                            translateLabelRes = R.string.translate_bio,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }

                // 5-Column Interactive Stat Strip (routes directly to standalone sub-screens)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    val activeLocale = currentAppLocale()
                    listOf(
                        Triple(formatNumber(attrs.reputationCount, activeLocale), stringResource(R.string.leaderboard_sort_reputation), "/leaderboards"),
                        Triple(formatNumber(attrs.achievementsCount ?: state.achievements.size, activeLocale), stringResource(R.string.profile_achievements), "/profile/${user.id}/achievements"),
                        Triple(formatNumber(attrs.followingCount, activeLocale), stringResource(R.string.profile_following), "/profile/${user.id}/following"),
                        Triple(formatNumber(attrs.followerCount, activeLocale), stringResource(R.string.profile_followers), "/profile/${user.id}/followers"),
                        Triple(formatNumber(attrs.ratingsCount, activeLocale), stringResource(R.string.profile_reviews), "/profile/${user.id}/reviews")
                    ).forEach { (metric, label, route) ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(KurozoraDimens.ShapeMd)
                                .clickable { appState.navigate(route) }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(metric, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(label, color = colors.textSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        val visibleProfileTimeout = if (isOwnProfile) {
            appState.activeTimeout ?: user.activeTimeout
        } else if (appState.isModerator) {
            user.activeTimeout
        } else {
            null
        }
        if (visibleProfileTimeout != null) {
            TimeoutBanner(
                timeout = visibleProfileTimeout,
                subtitle = visibleProfileTimeout.attributes.reasonLabel.ifBlank { null },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                onClick = {
                    appState.activeTimeoutDetailsTarget = if (isOwnProfile) {
                        TimeoutDetailsTarget.Self(visibleProfileTimeout)
                    } else {
                        TimeoutDetailsTarget.Staff(user = user, timeout = visibleProfileTimeout)
                    }
                },
                onExpired = {
                    if (isOwnProfile) {
                        appState.triggerTimeoutRefreshAsync()
                    }
                    viewModel.refresh(user.id)
                },
            )
        }

        HorizontalDivider(color = colors.borderPrimary)
    }

    if (isReportUserModalOpen) {
        ReportReviewModal(
            authorDisplayName = displayName,
            title = stringResource(R.string.profile_report_user_title, displayName),
            reasons = UserReportReasons,
            onDismiss = { isReportUserModalOpen = false },
            onSubmit = { reason, details ->
                val userHandle = attrs.slug.ifBlank { displayName }
                val subject = "User Report: @$userHandle (ID: ${user.id}) — $reason"
                val body = buildString {
                    appendLine("Reported User: $displayName (@$userHandle)")
                    appendLine("User ID: ${user.id}")
                    appendLine("Profile URL: https://kurozora.app/profile/${attrs.slug.ifBlank { user.id }}")
                    appendLine("Reason: $reason")
                    if (details.isNotBlank()) {
                        appendLine()
                        appendLine("Additional Details:")
                        appendLine(details)
                    }
                }
                val opened = ExternalLinkUtils.openEmailComposer(
                    context = context,
                    recipient = "support@kurozora.app",
                    subject = subject,
                    body = body,
                )
                if (opened) {
                    topBannerState?.showSuccess(
                        resources.getString(R.string.profile_report_user_email_opened)
                    )
                    null
                } else {
                    resources.getString(R.string.profile_report_user_email_failed)
                }
            },
        )
    }
}

@Composable
internal fun CatalogSearchToolbarRow(
    query: String,
    onQueryChange: (String) -> Unit,
    selectedLetter: String,
    onLetterSelected: (String) -> Unit,
    onSearchTipsClick: () -> Unit,
    onRandomClick: () -> Unit,
    onSortClick: () -> Unit,
    onFilterClick: () -> Unit
) {
    val colors = LocalKurozoraColors.current
    var isLetterMenuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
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

        Icon(
            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
            contentDescription = stringResource(R.string.search_tips_title),
            tint = colors.textSecondary,
            modifier = Modifier
                .size(20.dp)
                .clickable { onSearchTipsClick() }
        )

        ToolbarCircleIcon(Icons.Default.SwapVert, "Sort", onSortClick)
        ToolbarCircleIcon(Icons.Default.FilterList, "Filter", onFilterClick)
        ToolbarCircleIcon(Icons.Default.Casino, "Random", onRandomClick)

        Box {
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(KurozoraDimens.ShapeMd)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                    .clickable { isLetterMenuOpen = true }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(selectedLetter, color = colors.textPrimary, fontSize = 12.sp)
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
            }
            DropdownMenu(
                expanded = isLetterMenuOpen,
                onDismissRequest = { isLetterMenuOpen = false },
                modifier = Modifier
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            ) {
                (listOf("All", "#") + ('A'..'Z').map { it.toString() }).forEach { letter ->
                    DropdownMenuItem(
                        text = { Text(letter, color = if (letter == selectedLetter) colors.tint else colors.textPrimary, fontSize = 13.sp) },
                        onClick = {
                            onLetterSelected(letter)
                            isLetterMenuOpen = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun ToolbarCircleIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .border(1.dp, colors.borderPrimary, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
    }
}

@Composable
internal fun OrangeOutlinedFilterChipRow(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            val active = option == selected
            Box(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeMd)
                    .background(if (active) colors.tint else Color.Transparent)
                    .border(1.dp, colors.tint, KurozoraDimens.ShapeMd)
                    .clickable { onSelect(option) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = option,
                    color = if (active) colors.btnTintedText else colors.tint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
internal fun FannedPosterEmptyState(
    title: String,
    subtitle: String
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.height(132.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .padding(end = 90.dp, top = 12.dp)
                    .rotate(-14f)
                    .size(width = 74.dp, height = 104.dp)
                    .clip(KurozoraDimens.ShapeLg)
                    .background(Color(0xFF7C3AED))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), KurozoraDimens.ShapeLg)
            )
            Box(
                modifier = Modifier
                    .padding(start = 90.dp, top = 12.dp)
                    .rotate(14f)
                    .size(width = 74.dp, height = 104.dp)
                    .clip(KurozoraDimens.ShapeLg)
                    .background(Color(0xFFDC2626))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), KurozoraDimens.ShapeLg)
            )
            Box(
                modifier = Modifier
                    .size(width = 78.dp, height = 112.dp)
                    .clip(KurozoraDimens.ShapeLg)
                    .background(Color(0xFF1D4ED8))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), KurozoraDimens.ShapeLg)
            )
        }
        Text(title, color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(subtitle, color = colors.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}
