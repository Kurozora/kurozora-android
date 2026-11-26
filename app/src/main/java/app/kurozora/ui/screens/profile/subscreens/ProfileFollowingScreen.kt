package app.kurozora.ui.screens.profile.subscreens

import androidx.compose.runtime.Composable
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.state.KurozoraAppState

/**
 * Dedicated paginated `ProfileFollowingScreen` (`/profile/{id}/following` & `/me/following`).
 */
@Composable
fun ProfileFollowingScreen(
    userId: String,
    appState: KurozoraAppState,
    viewModel: ProfileFollowListViewModel = kurozoraViewModel(key = "profile-following:$userId"),
) {
    ProfileFollowListContent(
        userId = userId,
        mode = ProfileFollowMode.FOLLOWING,
        appState = appState,
        viewModel = viewModel,
    )
}
