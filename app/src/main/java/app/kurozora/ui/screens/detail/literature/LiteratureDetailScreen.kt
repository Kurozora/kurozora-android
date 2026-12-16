package app.kurozora.ui.screens.detail.literature

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.ShimmerDetailBanner
import app.kurozora.ui.screens.detail.DetailContent
import app.kurozora.ui.state.KurozoraAppState

/**
 * `LiteratureDetailScreen` (`/manga/{id}`) displaying live `Literature` SDK details.
 */
@Composable
fun LiteratureDetailScreen(
    literatureId: String,
    appState: KurozoraAppState,
    viewModel: LiteratureDetailViewModel = kurozoraViewModel(key = "literature:$literatureId")
) {
    LaunchedEffect(literatureId) {
        viewModel.fetchLiteratureDetails(literatureId)
    }

    val state by viewModel.state.collectAsState()
    when (val current = state) {
        is LiteratureDetailState.Loading -> ShimmerDetailBanner()
        is LiteratureDetailState.Error -> ErrorState(
            message = current.message,
            onRetry = { viewModel.fetchLiteratureDetails(literatureId, forceRefresh = true) }
        )
        is LiteratureDetailState.Success -> DetailContent(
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
        )
    }
}
