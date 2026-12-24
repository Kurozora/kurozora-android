package app.kurozora.ui.screens.profile.subscreens

import androidx.compose.ui.res.stringResource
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.toKitReportReason
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteGridScrollHandler
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.ListMediaShimmerCard
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.reviewGridColumns
import app.kurozora.ui.components.cards.AnimeCard
import app.kurozora.ui.components.cards.CharacterCard
import app.kurozora.ui.components.cards.EpisodeCard
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.components.cards.LiteratureCard
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.components.cards.PersonCard
import app.kurozora.ui.components.cards.ReviewCard
import app.kurozora.ui.components.cards.SongCard
import app.kurozora.ui.components.cards.StudioCard
import app.kurozora.ui.screens.detail.BlockUserConfirmationDialog
import app.kurozora.ui.screens.detail.ReportReviewModal
import app.kurozora.ui.screens.profile.FannedPosterEmptyState
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.launch
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.WatchStatus
import kurozorakit.data.models.review.Review

/**
 * Dedicated paginated `ProfileReviewsScreen` (`/profile/{id}/reviews`, `/profile/{id}/ratings`,
 * `/me/reviews`, `/me/ratings`) featuring the Entity-First Review List design:
 * - Each review displays the reviewed entity's own redesigned card (`AnimeCard`, `LiteratureCard`,
 *   `GameCard`, `EpisodeCard`, `SongCard`, `CharacterCard`, `PersonCard`, or `StudioCard`) on top
 *   with direct tap navigation to its detail screen.
 * - Directly underneath, separated by a crisp divider, renders the user's star rating and review
 *   (`ReviewCard`) with live `Helpful`, `Unhelpful`, `Report`, and own `Delete` actions.
 */
@Composable
fun ProfileReviewsScreen(
    userId: String,
    appState: KurozoraAppState,
    viewModel: ProfileReviewsViewModel = kurozoraViewModel(key = "profile-reviews:$userId"),
) {
    LaunchedEffect(userId, appState.isAuthenticated) {
        viewModel.loadReviews(userId)
    }

    val colors = LocalKurozoraColors.current
    val resources = LocalResources.current
    val topBannerState = LocalTopBannerState.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    val gridState = rememberLazyGridState()
    val page = state.reviewsPage
    var reportingReview by remember(userId) { mutableStateOf<Review?>(null) }
    var pendingBlockTarget by remember(userId) { mutableStateOf<Pair<String, String>?>(null) }
    var isBlockingUser by remember(userId) { mutableStateOf(false) }

    InfiniteGridScrollHandler(
        gridState = gridState,
        hasMore = page.hasMore,
        isLoadingMore = page.isLoadingMore,
        isInitialLoading = page.isLoading,
        onLoadMore = { viewModel.loadMore() }
    )

    fun handleBack() {
        if (appState.canNavigateBack()) {
            appState.navigateBack()
        } else {
            val targetId = state.userId.ifBlank { userId }
            appState.navigate(if (targetId == "me") "/me" else "/profile/$targetId")
        }
    }

    val visibleReviews = state.filteredReviews.filterNot { rev ->
        val authorId = rev.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
        authorId.isNotBlank() && appState.blockedUserIds[authorId] == true
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = reviewGridColumns(maxWidth.value)

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(
                key = "rev_top_bar",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProfileSubScreenTopBar(
                        title = stringResource(R.string.profile_reviews),
                        countBadge = "${state.resolvedTotalCount} Reviews",
                        subtitle = state.ownerDisplayName.takeIf { it.isNotBlank() },
                        onBack = { handleBack() }
                    )

                    // Scrollable entity-type filter chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReviewEntityFilter.entries.forEach { filter ->
                            val active = state.selectedFilter == filter
                            Box(
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeMd)
                                    .background(if (active) colors.tint else colors.bgSecondary)
                                    .border(
                                        1.dp,
                                        if (active) colors.tint else colors.borderPrimary,
                                        KurozoraDimens.ShapeMd
                                    )
                                    .clickable { viewModel.selectFilter(filter) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = filter.label,
                                    color = if (active) colors.btnTintedText else colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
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
                                text = stringResource(R.string.action_dismiss),
                                color = colors.tint,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { viewModel.clearActionError() }
                            )
                        }
                    }
                }
            }

            when {
                page.isLoading && state.reviews.isEmpty() -> {
                    items(4, key = { "rev_shimmer_$it" }) {
                        ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                    }
                }

                page.error != null && state.reviews.isEmpty() -> {
                    item(
                        key = "rev_error",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        ErrorState(
                            message = page.error.orEmpty(),
                            onRetry = { viewModel.loadReviews(userId, forceRefresh = true) }
                        )
                    }
                }

                visibleReviews.isEmpty() -> {
                    item(
                        key = "rev_empty",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        val ownerLabel = state.ownerDisplayName.ifBlank { "This user" }
                        val subtitle = if (state.selectedFilter == ReviewEntityFilter.ALL) {
                            "$ownerLabel has not written any reviews yet."
                        } else {
                            "No ${state.selectedFilter.label.lowercase()} reviews found on loaded pages."
                        }
                        FannedPosterEmptyState(
                            title = stringResource(R.string.profile_reviews_empty),
                            subtitle = subtitle
                        )
                    }
                }

                else -> {
                    itemsIndexed(visibleReviews, key = { idx, review -> "${review.id}_$idx" }) { _, review ->
                        val authorId = review.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
                        val isOwnReview = state.isSelf ||
                            (appState.isAuthenticated && appState.currentUserId.isNotBlank() && authorId == appState.currentUserId)

                        EntityFirstReviewCard(
                            review = review,
                            state = state,
                            appState = appState,
                            isOwnReview = isOwnReview,
                            onVoteHelpful = {
                                if (appState.requireAuth("vote on reviews")) {
                                    scope.launch {
                                        val err = viewModel.voteReview(review.id, true)
                                        if (err != null) appState.presentAlert("Vote Failed", err)
                                    }
                                }
                            },
                            onVoteUnhelpful = {
                                if (appState.requireAuth("vote on reviews")) {
                                    scope.launch {
                                        val err = viewModel.voteReview(review.id, false)
                                        if (err != null) appState.presentAlert("Vote Failed", err)
                                    }
                                }
                            },
                            onReportClick = {
                                if (appState.requireAuth("report a review")) {
                                    reportingReview = review
                                }
                            },
                            onDeleteClick = if (isOwnReview) {
                                {
                                    if (appState.requireAuth("delete your review")) {
                                        scope.launch {
                                            val err = viewModel.deleteReview(review.id)
                                            if (err != null) appState.presentAlert("Delete Failed", err)
                                        }
                                    }
                                }
                            } else null,
                            onBlockUser = if (!isOwnReview && appState.isAuthenticated) {
                                { targetUserId, targetUsername ->
                                    pendingBlockTarget = targetUserId to targetUsername
                                }
                            } else null,
                        )
                    }
                }
            }

            item(
                key = "rev_pagination_footer",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                PaginationFooter(
                    isLoadingMore = page.isLoadingMore,
                    loadMoreError = page.loadMoreError,
                    hasMore = page.hasMore,
                    onRetry = { viewModel.loadMore() },
                    showEndReached = visibleReviews.isNotEmpty()
                )
            }

            item(
                key = "rev_global_footer",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Column {
                    KurozoraGlobalFooter(
                        onNavigate = { appState.navigate(it) }
                    )
                    Spacer(modifier = Modifier.height(76.dp))
                }
            }
        }
    }

    reportingReview?.let { target ->
        val authorName = target.relationships?.users?.data?.firstOrNull()?.attributes?.username
            ?: state.ownerDisplayName.ifBlank { "Kurozora Member" }
        val reportSubmittedTitle = stringResource(R.string.report_submitted_title)
        val reportSubmittedMessage = stringResource(R.string.review_report_submitted_message)
        ReportReviewModal(
            authorDisplayName = authorName,
            onDismiss = { reportingReview = null },
            onSubmit = { reason, details ->
                val err = viewModel.reportReview(
                    reviewId = target.id,
                    reason = reason.toKitReportReason(),
                    details = details,
                )
                if (err == null) {
                    appState.presentAlert(
                        title = reportSubmittedTitle,
                        message = reportSubmittedMessage,
                    )
                }
                err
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

/**
 * Unified Entity-First review container rendering:
 * 1. Top: the reviewed entity's own redesigned card (or shimmer while hydrating) with tap navigation
 * 2. Divider
 * 3. Bottom: the user's rating & review via [ReviewCard]
 */
@Composable
private fun EntityFirstReviewCard(
    review: Review,
    state: ProfileReviewsState,
    appState: KurozoraAppState,
    isOwnReview: Boolean,
    onVoteHelpful: () -> Unit,
    onVoteUnhelpful: () -> Unit,
    onReportClick: () -> Unit,
    onDeleteClick: (() -> Unit)?,
    onBlockUser: ((userId: String, username: String) -> Unit)? = null,
) {
    val colors = LocalKurozoraColors.current
    val targetRef = review.targetEntityRef()

    val hasResolvedEntity = when (targetRef?.filter) {
        ReviewEntityFilter.SHOW -> state.shows[targetRef.id] != null
        ReviewEntityFilter.LITERATURE -> state.literatures[targetRef.id] != null
        ReviewEntityFilter.GAME -> state.games[targetRef.id] != null
        ReviewEntityFilter.EPISODE -> state.episodes[targetRef.id] != null
        ReviewEntityFilter.SONG -> state.songs[targetRef.id] != null
        ReviewEntityFilter.CHARACTER -> state.characters[targetRef.id] != null
        ReviewEntityFilter.PERSON -> state.people[targetRef.id] != null
        ReviewEntityFilter.STUDIO -> state.studios[targetRef.id] != null
        else -> false
    }

    val showEntityHeader = targetRef != null && (hasResolvedEntity || state.isHydratingEntities)

    if (!showEntityHeader) {
        val authorId = review.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
        ReviewCard(
            review = review,
            isSpoilerDismissed = appState.showSpoilersByDefault || appState.dismissedSpoilers[review.id] == true,
            onDismissSpoiler = { appState.dismissedSpoilers[review.id] = true },
            onAuthorClick = { uid -> appState.navigate("/profile/$uid") },
            isOwnReview = isOwnReview,
            canModerateDelete = !isOwnReview && appState.isModerator,
            onVoteHelpful = onVoteHelpful,
            onVoteUnhelpful = onVoteUnhelpful,
            onReportClick = onReportClick,
            onDeleteClick = onDeleteClick,
            onBlockUser = onBlockUser,
            onIssueTimeoutClick = if (!isOwnReview && appState.isModerator && authorId.isNotBlank()) {
                { uid -> appState.openIssueTimeoutForUserId(uid) }
            } else null,
            onModerateUserClick = if (!isOwnReview && (appState.isModerator || appState.canEditCatalog || appState.canAdminister) && authorId.isNotBlank()) {
                { uid -> appState.navigate("/staff/users/$uid/moderation") }
            } else null,
            modifier = Modifier.fillMaxWidth()
        )
        return
    }

    val containerShape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape)
            .background(colors.bgSecondary.copy(alpha = 0.25f))
            .border(1.dp, colors.borderPrimary.copy(alpha = 0.6f), containerShape)
            .padding(10.dp)
    ) {
        // Top: Reviewed Entity's Own Redesigned Card (or shimmer while hydrating)
        when (targetRef.filter) {
            ReviewEntityFilter.SHOW -> {
                val show = state.shows[targetRef.id]
                if (show != null) {
                    AnimeCard(
                        show = show,
                        libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.SHOWS, show.id, show.attributes.library?.status),
                        onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, show.id, it) },
                        onClick = { appState.navigate("/anime/${show.id}") },
                        viewMode = MediaCardViewMode.List,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                }
            }
            ReviewEntityFilter.LITERATURE -> {
                val lit = state.literatures[targetRef.id]
                if (lit != null) {
                    LiteratureCard(
                        literature = lit,
                        libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, lit.attributes.library?.status),
                        onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, it) },
                        onClick = { appState.navigate("/manga/${lit.id}") },
                        viewMode = MediaCardViewMode.List,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                }
            }
            ReviewEntityFilter.GAME -> {
                val game = state.games[targetRef.id]
                if (game != null) {
                    GameCard(
                        game = game,
                        libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.GAMES, game.id, game.attributes.library?.status),
                        onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.GAMES, game.id, it) },
                        onClick = { appState.navigate("/games/${game.id}") },
                        viewMode = MediaCardViewMode.List,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                }
            }
            ReviewEntityFilter.EPISODE -> {
                val episode = state.episodes[targetRef.id]
                if (episode != null) {
                    val isWatched = appState.watchedEpisodes[episode.id] ?: (episode.attributes.watchStatus == WatchStatus.watched)
                    EpisodeCard(
                        episode = episode,
                        isWatched = isWatched,
                        onToggleWatched = { appState.toggleEpisodeWatched(episode.id) },
                        onClick = { appState.navigate("/episodes/${episode.id}") },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                }
            }
            ReviewEntityFilter.SONG -> {
                val song = state.songs[targetRef.id]
                if (song != null) {
                    SongCard(
                        song = song,
                        isPlaying = appState.isSongPlaying && appState.nowPlayingSong?.id == song.id,
                        onPlayPause = { appState.playOrPauseSong(song) },
                        onClick = { appState.navigate("/songs/${song.id}") },
                        compactRow = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                }
            }
            ReviewEntityFilter.CHARACTER -> {
                val character = state.characters[targetRef.id]
                if (character != null) {
                    CharacterCard(
                        character = character,
                        onClick = { appState.navigate("/characters/${character.id}") },
                        compactRow = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                }
            }
            ReviewEntityFilter.PERSON -> {
                val person = state.people[targetRef.id]
                if (person != null) {
                    PersonCard(
                        person = person,
                        onClick = { appState.navigate("/people/${person.id}") },
                        compactRow = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                }
            }
            ReviewEntityFilter.STUDIO -> {
                val studio = state.studios[targetRef.id]
                if (studio != null) {
                    StudioCard(
                        studio = studio,
                        onClick = { appState.navigate("/studios/${studio.id}") },
                        compactRow = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                }
            }
            ReviewEntityFilter.ALL -> Unit
        }

        HorizontalDivider(
            color = colors.borderPrimary,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        // Bottom: User's Star Rating & Review
        val authorId = review.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
        ReviewCard(
            review = review,
            isSpoilerDismissed = appState.showSpoilersByDefault || appState.dismissedSpoilers[review.id] == true,
            onDismissSpoiler = { appState.dismissedSpoilers[review.id] = true },
            onAuthorClick = { uid -> appState.navigate("/profile/$uid") },
            isOwnReview = isOwnReview,
            canModerateDelete = !isOwnReview && appState.isModerator,
            onVoteHelpful = onVoteHelpful,
            onVoteUnhelpful = onVoteUnhelpful,
            onReportClick = onReportClick,
            onDeleteClick = onDeleteClick,
            onBlockUser = onBlockUser,
            onIssueTimeoutClick = if (!isOwnReview && appState.isModerator && authorId.isNotBlank()) {
                { uid -> appState.openIssueTimeoutForUserId(uid) }
            } else null,
            onModerateUserClick = if (!isOwnReview && (appState.isModerator || appState.canEditCatalog || appState.canAdminister) && authorId.isNotBlank()) {
                { uid -> appState.navigate("/staff/users/$uid/moderation") }
            } else null,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
