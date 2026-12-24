package app.kurozora.ui.screens.list

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import app.kurozora.ui.components.ChoiceChipRow
import app.kurozora.ui.components.ChoiceChip
import android.net.Uri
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.formatNumber
import app.kurozora.core.util.usableImageUrl
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteGridScrollHandler
import app.kurozora.ui.components.InfiniteListScrollHandler
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.ListMediaShimmerCard
import app.kurozora.ui.components.MediaDisplayModeButton
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.PosterShimmerCard
import app.kurozora.ui.components.ShimmerCard
import app.kurozora.ui.components.castGridColumns
import app.kurozora.ui.components.episodeGridColumns
import app.kurozora.ui.components.gameListGridColumns
import app.kurozora.ui.components.portraitGridColumns
import app.kurozora.ui.components.resolveBrowseDefaultColumns
import app.kurozora.ui.components.resolveMediaGridColumns
import app.kurozora.ui.components.reviewGridColumns
import app.kurozora.ui.components.songGridColumns
import app.kurozora.ui.components.studioGridColumns
import app.kurozora.ui.components.cards.AnimeCard
import app.kurozora.ui.components.cards.CastCard
import app.kurozora.ui.components.cards.CharacterCard
import app.kurozora.ui.components.cards.EpisodeCard
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.components.cards.GenreCard
import app.kurozora.ui.components.cards.LiteratureCard
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.components.cards.PersonCard
import app.kurozora.ui.components.cards.RatingsAndReviewsCard
import app.kurozora.ui.components.cards.RecapCard
import app.kurozora.ui.components.cards.ReviewCard
import app.kurozora.ui.components.cards.SeasonCard
import app.kurozora.ui.components.cards.SongCard
import app.kurozora.ui.components.cards.StudioCard
import app.kurozora.ui.components.cards.ThemeCard
import app.kurozora.ui.components.cards.UserCard
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.screens.detail.BlockUserConfirmationDialog
import app.kurozora.ui.screens.detail.ReportReviewModal
import app.kurozora.ui.screens.detail.WriteReviewModal
import app.kurozora.ui.screens.explore.ItemType
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.WatchStatus
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.genre.Genre
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.museum.MuseumItem
import kurozorakit.data.models.museum.MuseumYear
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.recap.Recap
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.season.Season
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.show.cast.Cast
import kurozorakit.data.models.show.related.RelatedGame
import kurozorakit.data.models.show.related.RelatedLiterature
import kurozorakit.data.models.show.related.RelatedShow
import kurozorakit.data.models.show.song.ShowSong
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.staff.Staff
import kurozorakit.data.models.studio.Studio
import kurozorakit.data.models.theme.Theme
import kurozorakit.data.models.user.User
import kurozorakit.data.models.video.Video

/**
 * Real paginated `ItemListScreen` supporting Explore categories, Upcoming/Adapted indexes,
 * Trailers, Museum overviews & year archives, and extensible detail sub-lists.
 *
 * Uses a single-level [LazyVerticalGrid] (for poster/card items) or [LazyColumn] (for wide rows)
 * with cursor-based infinite scroll and non-cancelling batch hydration.
 */
@Composable
fun ItemListScreen(
    source: ItemListSource,
    title: String = "",
    subtitle: String = "",
    appState: KurozoraAppState,
    viewModel: ItemListViewModel = kurozoraViewModel(key = "itemlist:${source.cacheKey}")
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val topBannerState = LocalTopBannerState.current
    val activeLocale = currentAppLocale()
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    var reportingReview by remember(source.cacheKey) { mutableStateOf<Review?>(null) }
    var pendingBlockTarget by remember(source.cacheKey) { mutableStateOf<Pair<String, String>?>(null) }
    var isBlockingUser by remember(source.cacheKey) { mutableStateOf(false) }
    var isWriteReviewOpen by remember(source.cacheKey) { mutableStateOf(false) }
    var editingReview by remember(source.cacheKey) { mutableStateOf<Review?>(null) }
    var overrideViewMode by remember(source.cacheKey, appState.activeSettingsScope) { mutableStateOf<MediaCardViewMode?>(null) }
    var overrideColumns by remember(source.cacheKey, appState.activeSettingsScope) { mutableStateOf<Int?>(null) }

    val supportsMediaDisplaySwitch = state.itemType in setOf(ItemType.Show, ItemType.Literature, ItemType.Game)
    val screenDefaultMediaMode = if (state.itemType == ItemType.Game) MediaCardViewMode.List else MediaCardViewMode.Big
    val effectiveMediaViewMode = overrideViewMode ?: appState.defaultBrowseViewMode ?: screenDefaultMediaMode

    LaunchedEffect(source.cacheKey) {
        viewModel.loadSource(source = source, title = title, subtitle = subtitle)
    }

    val useWideList = when (state.itemType) {
        ItemType.Video,
        ItemType.User -> true
        else -> false
    }

    val handleVoteReview: (String, Boolean) -> Unit = { reviewId, isHelpful ->
        if (appState.isAuthenticated || appState.isMockKitMode) {
            scope.launch {
                val err = viewModel.voteReview(reviewId, isHelpful)
                if (err != null) appState.presentAlert("Vote Failed", err)
            }
        } else {
            appState.presentAlert("Sign In Required", "Sign in with your Kurozora Account to vote on reviews.")
            appState.navigate("/sign-in")
        }
    }
    val handleDeleteReview: (String) -> Unit = { reviewId ->
        if (appState.isAuthenticated || appState.isMockKitMode) {
            scope.launch {
                val err = viewModel.deleteReview(reviewId)
                if (err != null) appState.presentAlert("Delete Failed", err)
            }
        } else {
            appState.navigate("/sign-in")
        }
    }
    val handleReportReview: (Review) -> Unit = { rev ->
        if (appState.isAuthenticated || appState.isMockKitMode) {
            reportingReview = rev
        } else {
            appState.presentAlert("Sign In Required", "Sign in with your Kurozora Account to report reviews.")
            appState.navigate("/sign-in")
        }
    }
    val handleBlockUser: (String, String) -> Unit = { userId, username ->
        if (appState.requireAuth("block $username")) {
            pendingBlockTarget = userId to username
        }
    }
    val visibleItemIds = if (state.itemType == ItemType.Review) {
        state.itemIds.filterNot { id ->
            val review = state.items[id] as? Review
            val authorId = review?.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
            authorId.isNotBlank() && appState.blockedUserIds[authorId] == true
        }
    } else {
        state.itemIds
    }
    val handleWatchVideoUrl: (String) -> Unit = { url ->
        val opened = ExternalLinkUtils.openExternalUrl(context, url)
        if (!opened) {
            appState.presentAlert("Unable to Open Video", "No app was found to open:\n$url")
        }
    }

    val ownReview = remember(state.itemIds, state.items, state.itemType, appState.isAuthenticated, appState.currentUserId) {
        if (state.itemType != ItemType.Review) {
            null
        } else {
            state.itemIds.asSequence()
                .mapNotNull { state.items[it] as? Review }
                .firstOrNull { rev ->
                    val authorId = rev.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
                    rev.id.startsWith("rev-local-") ||
                        (appState.isAuthenticated && appState.currentUserId.isNotBlank() && authorId == appState.currentUserId)
                }
        }
    }
    val fallbackReviewTarget = remember(source, state.title, title) {
        val resolvedTitle = state.title.ifBlank { title }.ifBlank { "Reviews" }
        when (source) {
            is ItemListSource.ShowSubList -> Triple(source.showId, "show", resolvedTitle)
            is ItemListSource.LiteratureSubList -> Triple(source.literatureId, "literature", resolvedTitle)
            is ItemListSource.GameSubList -> Triple(source.gameId, "game", resolvedTitle)
            is ItemListSource.EpisodeReviews -> Triple(source.episodeId, "episode", resolvedTitle)
            is ItemListSource.SongReviews -> Triple(source.songId, "song", resolvedTitle)
            is ItemListSource.CharacterReviews -> Triple(source.characterId, "character", resolvedTitle)
            is ItemListSource.PersonReviews -> Triple(source.personId, "person", resolvedTitle)
            is ItemListSource.StudioReviews -> Triple(source.studioId, "studio", resolvedTitle)
            else -> null
        }
    }
    val openWriteReviewModal: (Review?) -> Unit = { targetReview ->
        if (appState.isAuthenticated || appState.isMockKitMode) {
            editingReview = targetReview ?: ownReview
            isWriteReviewOpen = true
        } else {
            appState.presentAlert("Sign In Required", "Sign in with your Kurozora Account to write a review.")
            appState.navigate("/sign-in")
        }
    }

    if (state.isLoading && state.itemIds.isEmpty()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ItemListHeader(
                source = source,
                castLanguages = state.castLanguages,
                selectedCastLanguage = state.selectedCastLanguage,
                onCastLanguageSelected = viewModel::selectCastLanguage,
                title = state.title.ifBlank { title },
                subtitle = state.subtitle.ifBlank { subtitle },
                itemCount = 0,
                hasMore = false,
                appState = appState
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.tint)
            }
        }
        return
    }

    if (state.error != null && state.itemIds.isEmpty()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ItemListHeader(
                source = source,
                castLanguages = state.castLanguages,
                selectedCastLanguage = state.selectedCastLanguage,
                onCastLanguageSelected = viewModel::selectCastLanguage,
                title = state.title.ifBlank { title },
                subtitle = state.subtitle.ifBlank { subtitle },
                itemCount = 0,
                hasMore = false,
                appState = appState
            )
            ErrorState(
                message = state.error.orEmpty(),
                onRetry = { viewModel.refresh() }
            )
        }
        return
    }

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.fillMaxSize(),
    ) {
        if (useWideList) {
            val listState = rememberLazyListState()
            InfiniteListScrollHandler(
                listState = listState,
                hasMore = state.hasMore,
                isLoadingMore = state.isLoadingMore,
                isInitialLoading = state.isLoading,
                buffer = 4,
                onLoadMore = { viewModel.loadMore() }
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "header-${source.cacheKey}") {
                    ItemListHeader(
                        source = source,
                        castLanguages = state.castLanguages,
                        selectedCastLanguage = state.selectedCastLanguage,
                        onCastLanguageSelected = viewModel::selectCastLanguage,
                        title = state.title.ifBlank { title },
                        subtitle = state.subtitle.ifBlank { subtitle },
                        itemCount = state.itemIds.size,
                        hasMore = state.hasMore,
                        appState = appState
                    )
                }

                if (state.itemIds.isEmpty() && !state.isLoading) {
                    item(key = "empty-${source.cacheKey}") {
                        EmptyListBanner(message = stringResource(R.string.list_empty))
                    }
                } else {
                    itemsIndexed(
                        items = state.itemIds,
                        key = { index, id -> "${source.cacheKey}_${id}_$index" }
                    ) { _, itemId ->
                        val item = state.items[itemId]
                        LaunchedEffect(itemId, state.itemType) {
                            if (item == null) {
                                viewModel.requestItemHydration(itemId)
                            }
                        }
                        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            RenderItemListEntry(
                                item = item,
                                itemType = state.itemType,
                                source = source,
                                isGrid = false,
                                appState = appState,
                                onVoteReview = handleVoteReview,
                                onEditReview = { openWriteReviewModal(it) },
                                onDeleteReview = handleDeleteReview,
                                onReportReview = handleReportReview,
                                onBlockUser = handleBlockUser,
                                onWatchVideoUrl = handleWatchVideoUrl
                            )
                        }
                    }
                }

                item(key = "pagination-footer-${source.cacheKey}") {
                    PaginationFooter(
                        isLoadingMore = state.isLoadingMore,
                        loadMoreError = state.loadMoreError,
                        hasMore = state.hasMore,
                        onRetry = { viewModel.loadMore() },
                        showEndReached = state.itemIds.isNotEmpty()
                    )
                }

                item(key = "global-footer-${source.cacheKey}") {
                    KurozoraGlobalFooter(
                        onNavigate = { appState.navigate(it) }
                    )
                }
            }
        } else {
            val gridState = rememberLazyGridState()
            InfiniteGridScrollHandler(
                gridState = gridState,
                hasMore = state.hasMore,
                isLoadingMore = state.isLoadingMore,
                isInitialLoading = state.isLoading,
                buffer = 6,
                onLoadMore = { viewModel.loadMore() }
            )

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val defaultBrowseCols = resolveBrowseDefaultColumns(
                    browseSettingCols = appState.defaultBrowseGridColumns,
                    viewMode = effectiveMediaViewMode,
                    maxWidthDp = maxWidth.value,
                )
                val effectiveMediaCols = overrideColumns ?: defaultBrowseCols
                val gridColumns = when (state.itemType) {
                    ItemType.Episode -> GridCells.Fixed(episodeGridColumns(maxWidth.value))
                    ItemType.Cast -> GridCells.Fixed(castGridColumns(maxWidth.value))
                    ItemType.Studio -> GridCells.Fixed(studioGridColumns(maxWidth.value))
                    ItemType.Review -> GridCells.Fixed(reviewGridColumns(maxWidth.value))
                    ItemType.Song -> GridCells.Fixed(songGridColumns(maxWidth.value))
                    ItemType.Game -> GridCells.Fixed(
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
                    ItemType.Show, ItemType.Literature -> GridCells.Fixed(
                        resolveMediaGridColumns(
                            viewMode = effectiveMediaViewMode,
                            preferredColumns = effectiveMediaCols,
                            maxWidthDp = maxWidth.value,
                            isGame = false,
                        )
                    )
                    ItemType.Character, ItemType.Person, ItemType.Staff -> GridCells.Fixed(portraitGridColumns(maxWidth.value))
                    ItemType.Season -> GridCells.Adaptive(minSize = 310.dp)
                    ItemType.MuseumYear -> GridCells.Adaptive(minSize = 140.dp)
                    else -> GridCells.Adaptive(minSize = 164.dp)
                }
                val horizontalGap = if (state.itemType in setOf(ItemType.Character, ItemType.Person, ItemType.Staff)) 8.dp else 12.dp

                LazyVerticalGrid(
                    columns = gridColumns,
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(horizontalGap),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(
                        key = "header-${source.cacheKey}",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        ItemListHeader(
                            source = source,
                            castLanguages = state.castLanguages,
                            selectedCastLanguage = state.selectedCastLanguage,
                            onCastLanguageSelected = viewModel::selectCastLanguage,
                            title = state.title.ifBlank { title },
                            subtitle = state.subtitle.ifBlank { subtitle },
                            itemCount = state.itemIds.size,
                            hasMore = state.hasMore,
                            appState = appState,
                            horizontalPadding = 0.dp,
                            trailingAction = if (supportsMediaDisplaySwitch) {
                                {
                                    MediaDisplayModeButton(
                                        viewMode = effectiveMediaViewMode,
                                        columns = effectiveMediaCols,
                                        isOverridden = overrideViewMode != null || overrideColumns != null,
                                        onViewModeSelected = { mode ->
                                            val resolvedDefault = appState.defaultBrowseViewMode ?: screenDefaultMediaMode
                                            overrideViewMode = if (mode == resolvedDefault) null else mode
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
                            } else {
                                null
                            }
                        )
                    }

                    val reviewSummary = state.reviewSummary
                    if (state.itemType == ItemType.Review && reviewSummary != null) {
                        item(
                            key = "ratings-summary-${source.cacheKey}",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            val effectiveUserRating = reviewSummary.givenRating?.takeIf { it > 0.0 }
                                ?: ownReview?.attributes?.score?.takeIf { it > 0.0 }
                            val effectiveHasUserReview = !reviewSummary.givenReview.isNullOrBlank() ||
                                !ownReview?.attributes?.description.isNullOrBlank()
                            RatingsAndReviewsCard(
                                score = reviewSummary.score,
                                ratingsCount = stringResource(
                                    R.string.ratings_count_fmt,
                                    formatNumber(reviewSummary.ratingsCount, activeLocale)
                                ),
                                positivePercent = reviewSummary.positivePercent,
                                userRating = effectiveUserRating,
                                hasUserReview = effectiveHasUserReview,
                                onWriteReviewClick = { openWriteReviewModal(ownReview) },
                            )
                        }
                    }

                    if (state.itemIds.isEmpty() && !state.isLoading) {
                        item(
                            key = "empty-${source.cacheKey}",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            EmptyListBanner(message = stringResource(R.string.list_empty))
                        }
                    } else {
                        itemsIndexed(
                            items = visibleItemIds,
                            key = { index, id -> "${source.cacheKey}_${id}_$index" }
                        ) { _, itemId ->
                            val item = state.items[itemId]
                            LaunchedEffect(itemId, state.itemType) {
                                if (item == null) {
                                    viewModel.requestItemHydration(itemId)
                                }
                            }
                            RenderItemListEntry(
                                item = item,
                                itemType = state.itemType,
                                source = source,
                                isGrid = true,
                                mediaViewMode = effectiveMediaViewMode,
                                appState = appState,
                                onVoteReview = handleVoteReview,
                                onEditReview = { openWriteReviewModal(it) },
                                onDeleteReview = handleDeleteReview,
                                onReportReview = handleReportReview,
                                onBlockUser = handleBlockUser,
                                onWatchVideoUrl = handleWatchVideoUrl
                            )
                        }
                    }

                    item(
                        key = "pagination-footer-${source.cacheKey}",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        PaginationFooter(
                            isLoadingMore = state.isLoadingMore,
                            loadMoreError = state.loadMoreError,
                            hasMore = state.hasMore,
                            onRetry = { viewModel.loadMore() },
                            showEndReached = state.itemIds.isNotEmpty()
                        )
                    }

                    item(
                        key = "global-footer-${source.cacheKey}",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        KurozoraGlobalFooter(
                            onNavigate = { appState.navigate(it) }
                        )
                    }
                }
            }
        }
    }

    if (isWriteReviewOpen) {
        val summary = state.reviewSummary
        val targetId = summary?.targetId ?: fallbackReviewTarget?.first
        val targetKind = summary?.targetKind ?: fallbackReviewTarget?.second
        val targetTitle = summary?.targetTitle?.takeIf { it.isNotBlank() } ?: fallbackReviewTarget?.third.orEmpty()
        if (targetId != null && targetKind != null) {
            val editing = editingReview ?: ownReview
            val effectiveRating = editing?.attributes?.score?.takeIf { it > 0.0 }
                ?: summary?.givenRating?.takeIf { it > 0.0 }
            val effectiveReviewText = editing?.attributes?.description?.takeIf { it.isNotBlank() }
                ?: summary?.givenReview.orEmpty()
            val hasExisting = editing != null || effectiveRating != null || effectiveReviewText.isNotBlank()
            WriteReviewModal(
                targetTitle = targetTitle,
                initialScore = effectiveRating,
                initialReviewText = effectiveReviewText,
                initialRecommendation = editing?.attributes?.recommendation?.displayName ?: "Recommended",
                initialIsSpoiler = editing?.attributes?.isSpoiler ?: false,
                initialPrivateNotes = appState.getPrivateNoteFor(targetKind, targetId),
                isEditing = hasExisting,
                ratingStyle = appState.ratingStyleFor(targetKind),
                loadRatingCategories = { appState.loadRatingCategoriesAsync(targetKind, targetId) },
                onDismiss = {
                    isWriteReviewOpen = false
                    editingReview = null
                },
                onSubmit = { submission ->
                    val err = appState.submitReviewAsync(
                        targetId = targetId,
                        targetKind = targetKind,
                        score = submission.score,
                        reviewText = submission.reviewText,
                        recommendation = submission.recommendation,
                        hasSpoiler = submission.isSpoiler,
                        privateNotes = submission.privateNotes,
                        categoryScores = submission.categoryScores,
                    )
                    if (err == null) {
                        viewModel.updateLocalReviewSummary(submission.score, submission.reviewText)
                        viewModel.loadSource(
                            source = source,
                            title = state.title.ifBlank { title },
                            subtitle = state.subtitle.ifBlank { subtitle },
                            forceRefresh = true,
                        )
                    }
                    err
                }
            )
        }
    }

    reportingReview?.let { rev ->
        val authorName = rev.relationships?.users?.data?.firstOrNull()?.attributes?.username ?: "Kurozora Member"
        ReportReviewModal(
            authorDisplayName = authorName,
            onDismiss = { reportingReview = null },
            onSubmit = { reason, details ->
                appState.reportReviewAsync(rev.id, reason, details)
            }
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
}

@Composable
private fun ItemListHeader(
    source: ItemListSource,
    title: String,
    subtitle: String,
    itemCount: Int,
    hasMore: Boolean,
    appState: KurozoraAppState,
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
    trailingAction: (@Composable () -> Unit)? = null,
    castLanguages: List<kurozorakit.data.models.language.Language> = emptyList(),
    selectedCastLanguage: String? = null,
    onCastLanguageSelected: (String) -> Unit = {},
) {
    val colors = LocalKurozoraColors.current
    val castLanguageLabel = stringResource(R.string.cast_language_picker_label)
    val parentRoute = when (source) {
        is ItemListSource.ShowSubList -> "/anime/${source.showId}"
        is ItemListSource.LiteratureSubList -> "/manga/${source.literatureId}"
        is ItemListSource.GameSubList -> "/games/${source.gameId}"
        is ItemListSource.EpisodeReviews -> "/episodes/${source.episodeId}"
        is ItemListSource.SongShows -> "/songs/${source.songId}"
        is ItemListSource.SongGames -> "/songs/${source.songId}"
        is ItemListSource.SongReviews -> "/songs/${source.songId}"
        is ItemListSource.CharacterShows -> "/characters/${source.characterId}"
        is ItemListSource.CharacterLiteratures -> "/characters/${source.characterId}"
        is ItemListSource.CharacterGames -> "/characters/${source.characterId}"
        is ItemListSource.CharacterPeople -> "/characters/${source.characterId}"
        is ItemListSource.CharacterReviews -> "/characters/${source.characterId}"
        is ItemListSource.PersonCharacters -> "/people/${source.personId}"
        is ItemListSource.PersonShows -> "/people/${source.personId}"
        is ItemListSource.PersonLiteratures -> "/people/${source.personId}"
        is ItemListSource.PersonGames -> "/people/${source.personId}"
        is ItemListSource.PersonReviews -> "/people/${source.personId}"
        is ItemListSource.StudioShows -> "/studios/${source.studioId}"
        is ItemListSource.StudioLiteratures -> "/studios/${source.studioId}"
        is ItemListSource.StudioGames -> "/studios/${source.studioId}"
        is ItemListSource.StudioPredecessors -> "/studios/${source.studioId}"
        is ItemListSource.StudioSuccessors -> "/studios/${source.studioId}"
        is ItemListSource.StudioReviews -> "/studios/${source.studioId}"
        is ItemListSource.EpisodeSubList -> "/episodes/${source.episodeId}"
        is ItemListSource.CharacterEpisodes -> "/characters/${source.characterId}"
        is ItemListSource.PersonEpisodes -> "/people/${source.personId}"
        else -> null
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (parentRoute != null) {
            Row(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeMd)
                    .clickable {
                        if (!appState.navigateBack()) appState.navigate(parentRoute)
                    }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = colors.tint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.list_back_to_details),
                    color = colors.tint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title.ifBlank { "Browse" },
                    color = colors.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (itemCount > 0 || trailingAction != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (itemCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeFull)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (hasMore) "$itemCount+" else "$itemCount",
                                color = colors.tint,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    trailingAction?.invoke()
                }
            }
        }

        // Media switcher tabs for Museum routes
        when (source) {
            is ItemListSource.MuseumOverview -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("anime" to "Anime", "manga" to "Manga", "games" to "Games").forEach { (key, label) ->
                        val active = source.mediaType == key
                        FilterPill(
                            label = label,
                            selected = active,
                            onClick = { appState.navigate("/museum/$key") }
                        )
                    }
                }
            }
            else -> Unit
        }
        if (castLanguages.size > 1) {
            val selectedCode = selectedCastLanguage ?: castLanguages.first().code
            ChoiceChipRow(
                choices = castLanguages.map { ChoiceChip(it.code, it.name) },
                selected = selectedCode,
                onSelected = onCastLanguageSelected,
                modifier = Modifier.semantics { contentDescription = castLanguageLabel },
            )
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = Modifier
            .clip(KurozoraDimens.ShapeMd)
            .background(if (selected) colors.tint else colors.bgSecondary)
            .border(1.dp, if (selected) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeMd)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) colors.btnTintedText else colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun RenderItemListEntry(
    item: Any?,
    itemType: ItemType,
    source: ItemListSource,
    isGrid: Boolean,
    appState: KurozoraAppState,
    onVoteReview: (String, Boolean) -> Unit,
    onEditReview: (Review) -> Unit,
    onDeleteReview: (String) -> Unit,
    onReportReview: (Review) -> Unit,
    onBlockUser: (String, String) -> Unit,
    onWatchVideoUrl: (String) -> Unit,
    mediaViewMode: MediaCardViewMode = if (itemType == ItemType.Game) MediaCardViewMode.List else MediaCardViewMode.Big,
) {
    val colors = LocalKurozoraColors.current
    val resolvedMediaViewMode = if (isGrid) mediaViewMode else MediaCardViewMode.List
    when (item) {
        is Show -> AnimeCard(
            show = item,
            libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.SHOWS, item.id, item.attributes.library?.status),
            onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, item.id, it) },
            onClick = { appState.navigateToEntity(item) },
            viewMode = resolvedMediaViewMode,
            modifier = Modifier.fillMaxWidth()
        )
        is RelatedShow -> AnimeCard(
            show = item.show,
            libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.SHOWS, item.show.id, item.show.attributes.library?.status),
            onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, item.show.id, it) },
            onClick = { appState.navigateToEntity(item.show) },
            viewMode = resolvedMediaViewMode,
            relationLabel = item.attributes.relation.name,
            modifier = Modifier.fillMaxWidth()
        )
        is Literature -> LiteratureCard(
            literature = item,
            libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.LITERATURES, item.id, item.attributes.library?.status),
            onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.LITERATURES, item.id, it) },
            onClick = { appState.navigateToEntity(item) },
            viewMode = resolvedMediaViewMode,
            modifier = Modifier.fillMaxWidth()
        )
        is RelatedLiterature -> LiteratureCard(
            literature = item.literature,
            libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.LITERATURES, item.literature.id, item.literature.attributes.library?.status),
            onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.LITERATURES, item.literature.id, it) },
            onClick = { appState.navigateToEntity(item.literature) },
            viewMode = resolvedMediaViewMode,
            relationLabel = item.attributes.relation.name,
            modifier = Modifier.fillMaxWidth()
        )
        is Game -> GameCard(
            game = item,
            libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.GAMES, item.id, item.attributes.library?.status),
            onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.GAMES, item.id, it) },
            onClick = { appState.navigateToEntity(item) },
            viewMode = resolvedMediaViewMode,
            modifier = Modifier.fillMaxWidth()
        )
        is RelatedGame -> GameCard(
            game = item.game,
            libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.GAMES, item.game.id, item.game.attributes.library?.status),
            onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.GAMES, item.game.id, it) },
            onClick = { appState.navigateToEntity(item.game) },
            viewMode = resolvedMediaViewMode,
            relationLabel = item.attributes.relation.name,
            modifier = Modifier.fillMaxWidth()
        )
        is Episode -> EpisodeCard(
            episode = item,
            isWatched = appState.watchedEpisodes[item.id] ?: (item.attributes.watchStatus == WatchStatus.watched),
            onToggleWatched = { appState.toggleEpisodeWatched(item.id) },
            onClick = { appState.navigateToEntity(item) },
            modifier = Modifier.fillMaxWidth()
        )
        is ShowSong -> SongCard(
            song = item.song,
            isPlaying = appState.nowPlayingSong?.id == item.song.id && appState.isSongPlaying,
            onPlayPause = { appState.playOrPauseSong(item.song) },
            onClick = { appState.navigateToEntity(item) },
            subtitleOverride = "${item.attributes.type.stringValue} #${item.attributes.position}",
            compactRow = false,
            modifier = Modifier.fillMaxWidth()
        )
        is Song -> SongCard(
            song = item,
            isPlaying = appState.nowPlayingSong?.id == item.id && appState.isSongPlaying,
            onPlayPause = { appState.playOrPauseSong(item) },
            onClick = { appState.navigateToEntity(item) },
            compactRow = false,
            modifier = Modifier.fillMaxWidth()
        )
        is Character -> CharacterCard(
            character = item,
            onClick = { appState.navigateToEntity(item) },
            modifier = Modifier.fillMaxWidth()
        )
        is Person -> PersonCard(
            person = item,
            onClick = { appState.navigateToEntity(item) },
            modifier = Modifier.fillMaxWidth()
        )
        is Studio -> StudioCard(
            studio = item,
            onClick = { appState.navigateToEntity(item) },
            modifier = Modifier.fillMaxWidth()
        )
        is Genre -> GenreCard(
            genre = item,
            onClick = { appState.navigate("/genres/${item.id}?title=${Uri.encode(item.attributes.name)}") },
            modifier = Modifier.fillMaxWidth()
        )
        is Theme -> ThemeCard(
            theme = item,
            onClick = { appState.navigate("/themes/${item.id}?title=${Uri.encode(item.attributes.name)}") },
            modifier = Modifier.fillMaxWidth()
        )
        is Season -> SeasonCard(
            season = item,
            onClick = { appState.navigateToEntity(item) },
            modifier = Modifier.fillMaxWidth()
        )
        is Cast -> CastCard(
            cast = item,
            onCharacterClick = {
                item.relationships?.characters?.data?.firstOrNull()?.let { appState.navigateToEntity(it) }
            },
            onPersonClick = {
                item.relationships?.people?.data?.firstOrNull()?.let { appState.navigateToEntity(it) }
            },
            modifier = Modifier.fillMaxWidth()
        )
        is Staff -> {
            val person = item.relationships.person.data.firstOrNull()
            if (person != null) {
                PersonCard(
                    person = person,
                    onClick = { appState.navigateToEntity(person) },
                    subtitle = item.attributes.role.name,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        is Review -> {
            val authorId = item.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
            val isOwn = item.id.startsWith("rev-local-") ||
                (appState.isAuthenticated && appState.currentUserId.isNotBlank() && authorId == appState.currentUserId)
            ReviewCard(
                review = item,
                isSpoilerDismissed = appState.showSpoilersByDefault || appState.dismissedSpoilers[item.id] == true,
                onDismissSpoiler = { appState.dismissedSpoilers[item.id] = true },
                isOwnReview = isOwn,
                canModerateDelete = !isOwn && appState.isModerator,
                onVoteHelpful = { onVoteReview(item.id, true) },
                onVoteUnhelpful = { onVoteReview(item.id, false) },
                onEditClick = { onEditReview(item) },
                onDeleteClick = { onDeleteReview(item.id) },
                onReportClick = { onReportReview(item) },
                onBlockUser = if (!isOwn && appState.isAuthenticated) onBlockUser else null,
                onIssueTimeoutClick = if (!isOwn && appState.isModerator && authorId.isNotBlank()) {
                    { uid -> appState.openIssueTimeoutForUserId(uid) }
                } else null,
                onModerateUserClick = if (!isOwn && (appState.isModerator || appState.canEditCatalog || appState.canAdminister) && authorId.isNotBlank()) {
                    { uid -> appState.navigate("/staff/users/$uid/moderation") }
                } else null,
                onAuthorClick = { id -> if (id.isNotBlank()) appState.navigate("/profile/$id") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        is User -> UserCard(
            user = item,
            onClick = { appState.navigateToEntity(item) },
            modifier = Modifier.fillMaxWidth()
        )
        is Recap -> RecapCard(
            recap = item,
            onClick = { appState.navigate("/recap?year=${item.attributes.year}&month=${item.attributes.month}") },
            modifier = Modifier.fillMaxWidth()
        )
        is Video -> TrailerVideoCard(
            video = item,
            onWatchTrailer = {
                val url = item.attributes.url?.takeIf { it.isNotBlank() }
                    ?: item.attributes.code?.takeIf { it.isNotBlank() }?.let { "https://www.youtube.com/watch?v=$it" }
                if (url != null) {
                    onWatchVideoUrl(url)
                } else {
                    appState.presentAlert("Trailer Unavailable", "No playable video URL available.")
                }
            },
            onOpenParent = { parentId, parentType ->
                when (parentType.lowercase()) {
                    "games" -> appState.navigate("/games/$parentId")
                    "literatures", "manga" -> appState.navigate("/manga/$parentId")
                    else -> appState.navigate("/anime/$parentId")
                }
            }
        )
        is MuseumYear -> {
            val mediaType = (source as? ItemListSource.MuseumOverview)?.mediaType ?: "anime"
            MuseumYearCard(
                yearEntry = item,
                onClick = { appState.navigate("/museum/$mediaType/${item.year}") }
            )
        }
        is MuseumItem -> {
            val mediaType = (source as? ItemListSource.MuseumYear)?.mediaType ?: "anime"
            MuseumItemCard(
                museumItem = item,
                onClick = {
                    val prefix = when (mediaType) {
                        "manga" -> "/manga"
                        "games" -> "/games"
                        else -> "/anime"
                    }
                    appState.navigate("$prefix/${item.id}")
                }
            )
        }
        else -> {
            if (isGrid) {
                val isListMediaMode = resolvedMediaViewMode == MediaCardViewMode.List || resolvedMediaViewMode == MediaCardViewMode.Detailed
                when (itemType) {
                    ItemType.Song -> PosterShimmerCard(aspectRatio = 1f, cornerRadius = 20.dp)
                    ItemType.Game -> if (isListMediaMode) {
                        ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                    } else {
                        PosterShimmerCard(aspectRatio = 1f, cornerRadius = 16.dp)
                    }
                    ItemType.Show, ItemType.Literature -> when {
                        isListMediaMode -> ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                        resolvedMediaViewMode == MediaCardViewMode.Compact -> PosterShimmerCard(aspectRatio = 2f / 3f, cornerRadius = 8.dp)
                        else -> PosterShimmerCard(aspectRatio = 4f / 5f, cornerRadius = 12.dp)
                    }
                    ItemType.Studio, ItemType.Episode -> PosterShimmerCard(aspectRatio = 16f / 9f, cornerRadius = 10.dp)
                    ItemType.Cast -> ShimmerCard(modifier = Modifier.fillMaxWidth().height(126.dp))
                    ItemType.Review -> ShimmerCard(modifier = Modifier.fillMaxWidth().height(148.dp))
                    else -> PosterShimmerCard(aspectRatio = 4f / 5f, cornerRadius = 12.dp)
                }
            } else {
                ShimmerCard(modifier = Modifier.fillMaxWidth().height(92.dp))
            }
        }
    }
}

@Composable
private fun TrailerVideoCard(
    video: Video,
    onWatchTrailer: () -> Unit,
    onOpenParent: (String, String) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val attrs = video.attributes
    val parent = video.relationships?.parent?.data?.firstOrNull()
    val thumbUrl = attrs.code?.takeIf { it.length in 8..16 }?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .clickable(onClick = onWatchTrailer)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A)))),
            contentAlignment = Alignment.Center
        ) {
            if (thumbUrl != null) {
                AsyncImage(
                    model = thumbUrl,
                    contentDescription = attrs.type ?: "Trailer",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
            }
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(colors.tint.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.detail_play_trailer),
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!attrs.type.isNullOrBlank()) {
                    SmallBadge(text = attrs.type.orEmpty(), bg = Color.Black.copy(alpha = 0.72f))
                }
                if (attrs.isSub) SmallBadge(text = "SUB", bg = colors.tint.copy(alpha = 0.9f))
                if (attrs.isDub) SmallBadge(text = "DUB", bg = Color(0xFF6366F1))
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = attrs.type?.takeIf { it.isNotBlank() } ?: "Official Trailer",
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatNumber(attrs.viewCount)} views",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            if (parent != null) {
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.tint.copy(alpha = 0.16f))
                        .border(1.dp, colors.tint, KurozoraDimens.ShapeMd)
                        .clickable { onOpenParent(parent.id, parent.type) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = stringResource(R.string.list_view_title),
                        color = colors.tint,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallBadge(text: String, bg: Color) {
    Box(
        modifier = Modifier
            .clip(KurozoraDimens.ShapeMd)
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = text.uppercase(),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun MuseumYearCard(
    yearEntry: MuseumYear,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = yearEntry.year.toString(),
            color = colors.tint,
            fontSize = 24.sp,
            fontWeight = FontWeight.Black
        )
        Text(
            text = "${formatNumber(yearEntry.count)} titles",
            color = colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun MuseumItemCard(
    museumItem: MuseumItem,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val posterUrl = museumItem.attributes.poster.usableImageUrl()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(KurozoraDimens.ShapeLg)
                .background(Brush.verticalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF0F172A)))),
            contentAlignment = Alignment.Center
        ) {
            if (posterUrl != null) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = museumItem.attributes.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = museumItem.attributes.title.take(2).uppercase(),
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }
        Text(
            text = museumItem.attributes.title.ifBlank { "#${museumItem.id}" },
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EmptyListBanner(message: String) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            color = colors.textSecondary,
            fontSize = 14.sp
        )
    }
}
