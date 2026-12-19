package app.kurozora.ui.screens.detail.game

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
 * `GameDetailScreen` (`/games/{id}`) displaying live `Game` SDK details.
 */
@Composable
fun GameDetailScreen(
    gameId: String,
    appState: KurozoraAppState,
    viewModel: GameDetailViewModel = kurozoraViewModel(key = "game:$gameId")
) {
    val state by viewModel.state.collectAsState()
    CatalogDetailLoadEffect(
        appState = appState,
        kind = ContributionEntryKind.GAME,
        entryId = gameId,
        resolvedId = (state as? GameDetailState.Success)?.detail?.id,
    ) { forceRefresh ->
        viewModel.fetchGameDetails(gameId, forceRefresh = forceRefresh)
    }
    when (val current = state) {
        is GameDetailState.Loading -> ShimmerDetailBanner()
        is GameDetailState.Error -> ErrorState(
            message = current.message,
            onRetry = { viewModel.fetchGameDetails(gameId, forceRefresh = true) }
        )
        is GameDetailState.Success -> DetailContent(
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
