package app.kurozora.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.formatNumber
import app.kurozora.ui.components.RemoveRatingConfirmDialog
import app.kurozora.ui.components.SectionHeaderRow
import app.kurozora.ui.components.cards.RatingsAndReviewsCard
import app.kurozora.ui.R
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.cards.ReviewCard
import app.kurozora.ui.components.cards.ReviewExpandMode
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.EmojiScore
import kotlinx.coroutines.launch
import kurozorakit.data.models.review.Review
import kotlin.math.roundToInt

/**
 * Shared interactive Ratings & Reviews section for secondary detail screens
 * (`Episode`, `Song`, `Character`, `Person`, `Studio`), wired to:
 * - [RatingsAndReviewsCard] + `"Write a Review"` -> [WriteReviewModal]
 * - Target-scoped `submittedReviewsByTarget` merged with live SDK `reviews`
 * - Interactive [ReviewCard] (`Helpful`/`Unhelpful` -> `voteReview`, `Edit`, `Delete`, `Report`)
 * - `"See All"` paginated sub-route navigation.
 */
@Composable
fun SecondaryDetailReviewsSection(
    targetId: String,
    targetKind: String,
    targetTitle: String,
    score: Double,
    ratingCount: Int,
    reviews: List<Review>,
    reviewsError: String?,
    seeAllRoute: String,
    appState: KurozoraAppState,
    onRefreshReviews: () -> Unit,
    onVoteReview: suspend (reviewId: String, isHelpful: Boolean) -> String?,
    onDeleteReview: suspend (reviewId: String) -> String?,
    horizontalCardPadding: androidx.compose.ui.unit.Dp = 16.dp,
    headerHorizontalPadding: androidx.compose.ui.unit.Dp = KurozoraDimens.PagePaddingHorizontal,
    showHorizontalList: Boolean = true,
    givenRating: Double? = null,
    givenReview: String? = null,
) {
    val colors = LocalKurozoraColors.current
    val resources = LocalResources.current
    val topBannerState = LocalTopBannerState.current
    val scope = rememberCoroutineScope()
    val positivePercent = if (score > 0.0) ((score / 5.0) * 100.0).roundToInt().coerceIn(0, 100) else 0

    var isWriteReviewOpen by remember(targetKind, targetId) { mutableStateOf(false) }
    var editingReview by remember(targetKind, targetId) { mutableStateOf<Review?>(null) }
    var reportingReview by remember(targetKind, targetId) { mutableStateOf<Review?>(null) }
    var pendingBlockTarget by remember(targetKind, targetId) { mutableStateOf<Pair<String, String>?>(null) }
    var isBlockingUser by remember(targetKind, targetId) { mutableStateOf(false) }
    var localSubmittedRating by remember(targetKind, targetId, givenRating) { mutableStateOf<Double?>(null) }
    var localSubmittedReviewText by remember(targetKind, targetId, givenReview) { mutableStateOf<String?>(null) }
    var localClearedOwnRating by remember(targetKind, targetId, givenRating) { mutableStateOf(false) }

    val localSubmitted = appState.getSubmittedReviewsFor(targetKind, targetId)
    val mergedReviews = remember(localSubmitted, reviews) {
        val seen = LinkedHashSet<String>()
        buildList {
            localSubmitted.forEach { rev ->
                if (seen.add(rev.id)) add(rev)
            }
            reviews.forEach { rev ->
                if (seen.add(rev.id)) add(rev)
            }
        }
    }.filterNot { rev ->
        val authorId = rev.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
        authorId.isNotBlank() && appState.blockedUserIds[authorId] == true
    }

    fun isOwn(rev: Review): Boolean {
        val authorId = rev.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
        return rev.id.startsWith("rev-local-") ||
            (appState.isAuthenticated && appState.currentUserId.isNotBlank() && authorId == appState.currentUserId)
    }

    val ownReview = mergedReviews.firstOrNull { isOwn(it) }
    val fallbackRating = if (localClearedOwnRating) null else (localSubmittedRating ?: givenRating)
    val fallbackReview = if (localClearedOwnRating) null else (localSubmittedReviewText ?: givenReview)
    val effectiveUserRating = ownReview?.attributes?.score?.takeIf { it > 0.0 }
        ?: fallbackRating?.takeIf { it > 0.0 }
    val effectiveHasUserReview = !ownReview?.attributes?.description.isNullOrBlank() ||
        !fallbackReview.isNullOrBlank()

    // 3-tier rating style: Detailed falls back to Standard here, since these kinds have no rating categories.
    val ratingStyle = appState.ratingStyleFor(targetKind)
    val ratingFailedTitle = stringResource(R.string.rating_failed_title)
    var isQuickRating by remember(targetKind, targetId) { mutableStateOf(false) }
    var isConfirmingRatingRemoval by remember(targetKind, targetId) { mutableStateOf(false) }

    fun removeOwnRating() {
        scope.launch {
            isQuickRating = true
            val err = appState.deleteOwnRatingAsync(targetKind, targetId)
            isQuickRating = false
            if (err != null) {
                appState.presentAlert(ratingFailedTitle, err)
            } else {
                localClearedOwnRating = true
                localSubmittedRating = null
                localSubmittedReviewText = null
                onRefreshReviews()
            }
        }
    }

    fun onQuickReaction(reaction: EmojiScore) {
        if (!(appState.isAuthenticated || appState.isMockKitMode)) {
            appState.presentAlert("Sign In Required", "Sign in with your Kurozora Account to rate.")
            appState.navigate("/sign-in")
            return
        }
        if (isQuickRating) return
        if (EmojiScore.fromRating(effectiveUserRating) == reaction) {
            if (effectiveHasUserReview) isConfirmingRatingRemoval = true else removeOwnRating()
            return
        }
        scope.launch {
            isQuickRating = true
            val err = appState.quickRateAsync(targetKind, targetId, reaction)
            isQuickRating = false
            if (err != null) {
                appState.presentAlert(ratingFailedTitle, err)
            } else {
                localClearedOwnRating = false
                localSubmittedRating = reaction.score
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeaderRow(
            title = stringResource(R.string.detail_ratings_reviews),
            subtitle = if (score > 0.0) "${String.format("%.1f", score)} out of 5" else null,
            seeAllText = if (mergedReviews.isNotEmpty()) "See All" else null,
            onSeeAllClick = if (mergedReviews.isNotEmpty()) {
                { appState.navigate(seeAllRoute) }
            } else null,
            modifier = Modifier.padding(horizontal = (headerHorizontalPadding - KurozoraDimens.PagePaddingHorizontal).coerceAtLeast(0.dp))
        )

        Box(modifier = Modifier.padding(horizontal = horizontalCardPadding)) {
            RatingsAndReviewsCard(
                score = score,
                ratingsCount = "${formatNumber(ratingCount)} Ratings",
                positivePercent = positivePercent,
                userRating = effectiveUserRating,
                hasUserReview = effectiveHasUserReview,
                ratingStyle = ratingStyle,
                onQuickReaction = ::onQuickReaction,
                isQuickReactionEnabled = !isQuickRating,
                onWriteReviewClick = {
                    if (appState.isAuthenticated || appState.isMockKitMode) {
                        editingReview = ownReview
                        isWriteReviewOpen = true
                    } else {
                        appState.presentAlert("Sign In Required", "Sign in with your Kurozora Account to write a review.")
                        appState.navigate("/sign-in")
                    }
                }
            )
        }

        if (reviewsError != null && mergedReviews.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalCardPadding)
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                    .padding(14.dp)
            ) {
                Text(
                    text = reviewsError,
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
            }
        } else if (mergedReviews.isEmpty()) {
            Text(
                text = stringResource(R.string.detail_no_written_reviews),
                color = colors.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = horizontalCardPadding)
            )
        } else if (showHorizontalList) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalCardPadding, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = mergedReviews,
                    key = { index, rev -> "sec-rev_${targetKind}_${targetId}_${rev.id}_$index" }
                ) { _, rev ->
                    val authorId = rev.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
                    val isOwn = rev.id.startsWith("rev-local-") ||
                        (appState.isAuthenticated && appState.currentUserId.isNotBlank() && authorId == appState.currentUserId)
                    Box(modifier = Modifier.width(304.dp)) {
                        ReviewCard(
                            review = rev,
                            isSpoilerDismissed = appState.showSpoilersByDefault || appState.dismissedSpoilers[rev.id] == true,
                            onDismissSpoiler = { appState.dismissedSpoilers[rev.id] = true },
                            isOwnReview = isOwn,
                            canModerateDelete = !isOwn && appState.isModerator,
                            expandMode = ReviewExpandMode.BottomSheet,
                            onAuthorClick = { id -> if (id.isNotBlank()) appState.navigate("/profile/$id") },
                            onVoteHelpful = {
                                if (appState.isAuthenticated || appState.isMockKitMode) {
                                    scope.launch {
                                        val err = onVoteReview(rev.id, true)
                                        if (err != null) appState.presentAlert("Vote Failed", err)
                                    }
                                } else {
                                    appState.presentAlert("Sign In Required", "Sign in with your Kurozora Account to vote on reviews.")
                                    appState.navigate("/sign-in")
                                }
                            },
                            onVoteUnhelpful = {
                                if (appState.isAuthenticated || appState.isMockKitMode) {
                                    scope.launch {
                                        val err = onVoteReview(rev.id, false)
                                        if (err != null) appState.presentAlert("Vote Failed", err)
                                    }
                                } else {
                                    appState.presentAlert("Sign In Required", "Sign in with your Kurozora Account to vote on reviews.")
                                    appState.navigate("/sign-in")
                                }
                            },
                            onEditClick = {
                                editingReview = rev
                                isWriteReviewOpen = true
                            },
                            onDeleteClick = {
                                if (appState.isAuthenticated || appState.isMockKitMode) {
                                    scope.launch {
                                        val err = onDeleteReview(rev.id)
                                        if (err != null) {
                                            appState.presentAlert("Delete Failed", err)
                                        } else {
                                            appState.removeSubmittedReview(targetKind, targetId, rev.id)
                                            localClearedOwnRating = true
                                            localSubmittedRating = null
                                            localSubmittedReviewText = null
                                            onRefreshReviews()
                                        }
                                    }
                                } else {
                                    appState.navigate("/sign-in")
                                }
                            },
                            onReportClick = {
                                if (appState.isAuthenticated || appState.isMockKitMode) {
                                    reportingReview = rev
                                } else {
                                    appState.presentAlert("Sign In Required", "Sign in with your Kurozora Account to report reviews.")
                                    appState.navigate("/sign-in")
                                }
                            },
                            onBlockUser = if (!isOwn && appState.isAuthenticated) {
                                { userId, username -> pendingBlockTarget = userId to username }
                            } else null,
                            onElevateToggleClick = if (appState.isModerator) {
                                {
                                    scope.launch {
                                        val err = appState.toggleElevateReviewAsync(rev.id)
                                        if (err != null) appState.presentAlert("Moderation", err) else onRefreshReviews()
                                    }
                                }
                            } else null,
                            onIssueTimeoutClick = if (!isOwn && appState.isModerator && authorId.isNotBlank()) {
                                { uid -> appState.openIssueTimeoutForUserId(uid) }
                            } else null,
                            onModerateUserClick = if (!isOwn && (appState.isModerator || appState.canEditCatalog || appState.canAdminister) && authorId.isNotBlank()) {
                                { uid -> appState.navigate("/staff/users/$uid/moderation") }
                            } else null,
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalCardPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                mergedReviews.take(5).forEach { rev ->
                    val authorId = rev.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
                    val isOwn = rev.id.startsWith("rev-local-") ||
                        (appState.isAuthenticated && appState.currentUserId.isNotBlank() && authorId == appState.currentUserId)
                    ReviewCard(
                        review = rev,
                        isSpoilerDismissed = appState.showSpoilersByDefault || appState.dismissedSpoilers[rev.id] == true,
                        onDismissSpoiler = { appState.dismissedSpoilers[rev.id] = true },
                        isOwnReview = isOwn,
                        canModerateDelete = !isOwn && appState.isModerator,
                        onAuthorClick = { id -> if (id.isNotBlank()) appState.navigate("/profile/$id") },
                        onVoteHelpful = {
                            if (appState.isAuthenticated || appState.isMockKitMode) {
                                scope.launch {
                                    val err = onVoteReview(rev.id, true)
                                    if (err != null) appState.presentAlert("Vote Failed", err)
                                }
                            } else {
                                appState.presentAlert("Sign In Required", "Sign in with your Kurozora Account to vote on reviews.")
                                appState.navigate("/sign-in")
                            }
                        },
                        onVoteUnhelpful = {
                            if (appState.isAuthenticated || appState.isMockKitMode) {
                                scope.launch {
                                    val err = onVoteReview(rev.id, false)
                                    if (err != null) appState.presentAlert("Vote Failed", err)
                                }
                            } else {
                                appState.presentAlert("Sign In Required", "Sign in with your Kurozora Account to vote on reviews.")
                                appState.navigate("/sign-in")
                            }
                        },
                        onEditClick = {
                            editingReview = rev
                            isWriteReviewOpen = true
                        },
                        onDeleteClick = {
                            if (appState.isAuthenticated || appState.isMockKitMode) {
                                scope.launch {
                                    val err = onDeleteReview(rev.id)
                                    if (err != null) {
                                        appState.presentAlert("Delete Failed", err)
                                    } else {
                                        appState.removeSubmittedReview(targetKind, targetId, rev.id)
                                        localClearedOwnRating = true
                                        localSubmittedRating = null
                                        localSubmittedReviewText = null
                                        onRefreshReviews()
                                    }
                                }
                            } else {
                                appState.navigate("/sign-in")
                            }
                        },
                        onReportClick = {
                            if (appState.isAuthenticated || appState.isMockKitMode) {
                                reportingReview = rev
                            } else {
                                appState.presentAlert("Sign In Required", "Sign in with your Kurozora Account to report reviews.")
                                appState.navigate("/sign-in")
                            }
                        },
                        onBlockUser = if (!isOwn && appState.isAuthenticated) {
                            { userId, username -> pendingBlockTarget = userId to username }
                        } else null,
                    )
                }
            }
        }
    }

    if (isWriteReviewOpen) {
        val edit = editingReview
        val hasExisting = edit != null || effectiveUserRating != null || effectiveHasUserReview
        WriteReviewModal(
            targetTitle = targetTitle,
            initialScore = edit?.attributes?.score?.takeIf { it > 0.0 }
                ?: effectiveUserRating,
            initialReviewText = edit?.attributes?.description?.takeIf { it.isNotBlank() }
                ?: fallbackReview.orEmpty(),
            initialRecommendation = edit?.attributes?.recommendation?.displayName ?: "Recommended",
            initialIsSpoiler = edit?.attributes?.isSpoiler ?: false,
            initialPrivateNotes = appState.getPrivateNoteFor(targetKind, targetId),
            isEditing = hasExisting,
            ratingStyle = ratingStyle,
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
                )
                if (err == null) {
                    localClearedOwnRating = false
                    localSubmittedRating = submission.score
                    localSubmittedReviewText = submission.reviewText.ifBlank { null }
                    onRefreshReviews()
                }
                err
            }
        )
    }

    if (isConfirmingRatingRemoval) {
        RemoveRatingConfirmDialog(
            onConfirm = {
                isConfirmingRatingRemoval = false
                removeOwnRating()
            },
            onDismiss = { isConfirmingRatingRemoval = false },
        )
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

/**
 * Clickable external website & social links row launching real Android `Intent.ACTION_VIEW`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExternalLinksChipRow(
    title: String,
    urls: List<String>,
    appState: KurozoraAppState,
    modifier: Modifier = Modifier,
) {
    val cleanUrls = urls.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    if (cleanUrls.isEmpty()) return

    val colors = LocalKurozoraColors.current
    val context = LocalContext.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeaderRow(title = title, seeAllText = null, onSeeAllClick = null)
        FlowRow(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            cleanUrls.forEach { rawUrl ->
                val label = ExternalLinkUtils.formatExternalHostLabel(rawUrl)
                Row(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeFull)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
                        .clickable {
                            val opened = ExternalLinkUtils.openExternalUrl(context, rawUrl)
                            if (!opened) {
                                appState.presentAlert("Unable to Open Link", "Could not open:\n$rawUrl")
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = label,
                        color = colors.tint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.detail_open_link_cd, label),
                        tint = colors.tint,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}
