package app.kurozora.ui.screens.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.shared.KurozoraError

/**
 * `/feed/{id}`: a message and its replies as a screen of their own, like the web's thread
 * page, instead of a dialog over the feed. Each thread keeps its own [FeedViewModel], and
 * [FeedMessageSync] keeps hearts, edits and deletions in step with the feed behind it.
 */
@Composable
fun FeedThreadScreen(
    appState: KurozoraAppState,
    messageId: String,
    viewModel: FeedViewModel = kurozoraViewModel(key = "feed-thread:$messageId"),
) {
    val colors = LocalKurozoraColors.current
    val topBannerState = LocalTopBannerState.current
    val state by viewModel.state.collectAsState()
    var pendingBlockTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    // Set once the message has shown, so its deletion closes the screen instead of erroring.
    var hasShownMessage by rememberSaveable(messageId) { mutableStateOf(false) }
    val parent = state.activeThreadMessage?.takeIf { it.id == messageId }

    LaunchedEffect(messageId) {
        if (state.activeThreadMessage?.id != messageId) viewModel.openMessageById(messageId)
    }
    LaunchedEffect(parent != null) {
        if (parent != null) {
            hasShownMessage = true
        } else if (hasShownMessage) {
            appState.navigateBack()
        }
    }
    LaunchedEffect(state.timedOutErrorToken) {
        if (state.timedOutErrorToken != 0L) {
            viewModel.consumeTimedOutError()
            appState.handleAccountTimedOutError(KurozoraError.ApiError(code = "40023", message = ""))
        }
    }
    // Before the message loads, its error is shown in place; after that, as a banner.
    LaunchedEffect(state.actionBanner, state.actionError, parent != null) {
        if (parent == null) return@LaunchedEffect
        state.actionBanner?.let { topBannerState?.showSuccess(it) }
        state.actionError?.let { topBannerState?.showError(it) }
        if (state.actionBanner != null || state.actionError != null) viewModel.clearBanners()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary),
    ) {
        if (parent != null) {
            FeedThreadBody(
                parent = parent,
                state = state,
                appState = appState,
                viewModel = viewModel,
                onRequestBlockUser = { userId, username -> pendingBlockTarget = userId to username },
                onClose = { appState.navigateBack() },
                isMobileFullScreen = true,
                onOpenThread = { message -> openFeedThread(appState, viewModel, message) },
                onDismissForNavigation = {},
            )
        } else {
            FeedThreadPlaceholder(
                error = state.actionError,
                onRetry = {
                    viewModel.clearBanners()
                    viewModel.openMessageById(messageId)
                },
            )
        }
    }

    FeedMessageActionDialogs(
        appState = appState,
        state = state,
        viewModel = viewModel,
        pendingBlockTarget = pendingBlockTarget,
        onBlockTargetHandled = { pendingBlockTarget = null },
    )
}

@Composable
private fun FeedThreadPlaceholder(error: String?, onRetry: () -> Unit) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (error == null) {
            CircularProgressIndicator(color = colors.tint)
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(text = error, color = colors.textSecondary, textAlign = TextAlign.Center)
                TextButton(onClick = onRetry) {
                    Text(text = stringResource(R.string.action_retry), color = colors.tint)
                }
            }
        }
    }
}
