package app.kurozora.ui.screens.detail.show

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.ShimmerDetailBanner
import app.kurozora.ui.screens.contribution.components.CatalogDetailLoadEffect
import app.kurozora.ui.screens.detail.DetailContent
import app.kurozora.ui.state.KurozoraAppState
import kurozorakit.data.enums.ContributionEntryKind

/**
 * `ShowDetailScreen` (`/anime/{id}`) displaying live `Show` SDK details.
 */
@Composable
fun ShowDetailScreen(
    showId: String,
    appState: KurozoraAppState,
    viewModel: ShowDetailViewModel = kurozoraViewModel(key = "show:$showId")
) {
    val state by viewModel.state.collectAsState()
    CatalogDetailLoadEffect(
        appState = appState,
        kind = ContributionEntryKind.SHOW,
        entryId = showId,
        resolvedId = (state as? ShowDetailState.Success)?.detail?.id,
    ) { forceRefresh ->
        viewModel.fetchShowDetails(showId, forceRefresh = forceRefresh)
    }
    when (val current = state) {
        is ShowDetailState.Loading -> ShimmerDetailBanner()
        is ShowDetailState.Error -> ErrorState(
            message = current.message,
            onRetry = { viewModel.fetchShowDetails(showId, forceRefresh = true) }
        )
        is ShowDetailState.Success -> DetailContent(
            detail = current.detail,
            appState = appState,
            onFavoriteClick = {
                viewModel.updateFavoriteStatus(
                    isAuthenticated = appState.isAuthenticated || appState.isMockKitMode,
                    onSync = { appState.syncLocalFavorite(current.detail.id, it) }
                )
            },
            onRemindClick = {
                viewModel.updateReminderStatus(
                    isAuthenticated = appState.isAuthenticated || appState.isMockKitMode,
                    onSync = { appState.syncLocalReminder(current.detail.id, it) }
                )
            },
            onRefreshReviews = { viewModel.refreshReviews() },
            onReviewSubmitted = { score, reviewText -> viewModel.updateOwnRatingAndReview(score, reviewText) },
            onOwnReviewDeleted = { viewModel.updateOwnRatingAndReview(null, null) },
            onVoteReview = { reviewId, isHelpful -> viewModel.voteReview(reviewId, isHelpful) },
            onDeleteReview = { reviewId -> viewModel.deleteReview(reviewId) },
            onLanguagesClick = { viewModel.loadSupportedLanguages() },
            onCastLanguageSelected = { viewModel.selectCastLanguage(it) },
        )
    }
}
