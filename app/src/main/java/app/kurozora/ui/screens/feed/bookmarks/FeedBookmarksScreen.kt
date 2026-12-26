package app.kurozora.ui.screens.feed.bookmarks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.currentAppLocale
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteListScrollHandler
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.cards.FeedMessageCard
import app.kurozora.ui.screens.feed.components.FeedSkeletonCard
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * `/feed/bookmarks`: private list of saved feed messages.
 */
@Composable
fun FeedBookmarksScreen(
    appState: KurozoraAppState,
    viewModel: FeedBookmarksViewModel = kurozoraViewModel(),
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val topBannerState = LocalTopBannerState.current
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(state.actionBanner, state.actionError) {
        if (state.actionBanner == null && state.actionError == null) return@LaunchedEffect
        state.actionBanner?.let { topBannerState?.showSuccess(it) }
        state.actionError?.let { topBannerState?.showError(it) }
        viewModel.clearBanners()
    }

    InfiniteListScrollHandler(
        listState = listState,
        hasMore = state.paged.hasMore,
        isLoadingMore = state.paged.isLoadingMore,
        isInitialLoading = state.paged.isLoading,
        onLoadMore = { viewModel.loadMore() },
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Header
        Row(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { appState.navigateBack() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = colors.textPrimary,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.feed_bookmarks_title),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.feed_bookmarks_subtitle),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                )
            }
        }
        HorizontalDivider(color = colors.borderPrimary)

        KurozoraPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.load(forceRefresh = true) },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    !appState.isAuthenticated || state.requiresAuth -> {
                        item(key = "bookmarks_guest") {
                            BookmarksInfoCard(
                                icon = {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = colors.tint, modifier = Modifier.size(32.dp))
                                },
                                title = stringResource(R.string.feed_home_sign_in_title),
                                message = stringResource(R.string.feed_bookmarks_subtitle),
                                actionLabel = stringResource(R.string.nav_sign_in).uppercase(currentAppLocale()),
                                onAction = { appState.navigate("/sign-in") },
                            )
                        }
                    }
                    !state.isAvailable -> {
                        item(key = "bookmarks_unavailable") {
                            BookmarksInfoCard(
                                icon = {
                                    Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(34.dp))
                                },
                                title = stringResource(R.string.feed_bookmarks_title),
                                message = stringResource(R.string.feed_bookmarks_unavailable),
                            )
                        }
                    }
                    state.paged.isLoading && state.paged.items.isEmpty() -> {
                        itemsIndexed(List(4) { it }, key = { _, idx -> "bm_skel_$idx" }) { _, _ ->
                            FeedSkeletonCard(modifier = Modifier.widthIn(max = 600.dp))
                        }
                    }
                    state.paged.error != null && state.paged.items.isEmpty() -> {
                        item(key = "bookmarks_error") {
                            Box(modifier = Modifier.widthIn(max = 600.dp)) {
                                ErrorState(
                                    message = state.paged.error.orEmpty(),
                                    onRetry = { viewModel.load(forceRefresh = true) },
                                )
                            }
                        }
                    }
                    state.paged.items.isEmpty() -> {
                        item(key = "bookmarks_empty") {
                            BookmarksInfoCard(
                                icon = {
                                    Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(34.dp))
                                },
                                title = stringResource(R.string.feed_bookmarks_empty_title),
                                message = stringResource(R.string.feed_bookmarks_empty_message),
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(
                            items = state.paged.items,
                            key = { _, msg -> "bookmark_${msg.id}" },
                            contentType = { _, _ -> "feed_message" },
                        ) { _, msg ->
                            val author = msg.relationships.users.data.firstOrNull()
                            val authorName = author?.attributes?.username?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.member_fallback_name)
                            val isOwn = appState.isAuthenticated &&
                                appState.currentUserId.isNotBlank() &&
                                author?.id == appState.currentUserId
                            val postUrl = "https://kurozora.app/feed/${msg.id}"

                            FeedMessageCard(
                                message = msg,
                                isOwnMessage = isOwn,
                                isBookmarked = true,
                                showSpoilersByDefault = appState.showSpoilersByDefault,
                                modifier = Modifier
                                    .animateItem()
                                    .widthIn(max = 600.dp),
                                onOpenThread = { appState.navigate("/feed/${msg.id}") },
                                onOpenQuotedPost = { quoted -> appState.navigate("/feed/${quoted.id}") },
                                onAuthorClick = { uid -> appState.navigate("/profile/$uid") },
                                onReplyClick = { appState.navigate("/feed/${msg.id}") },
                                onReshareClick = { appState.navigate("/feed/${msg.id}") },
                                onQuoteClick = { appState.navigate("/feed/${msg.id}") },
                                onHeartClick = { viewModel.toggleHeart(msg.id) },
                                onBookmarkClick = { viewModel.removeBookmark(msg.id) },
                                onViewActivityClick = { appState.navigate("/feed/${msg.id}/activity") },
                                onCopyLinkClick = {
                                    ExternalLinkUtils.copyToClipboard(context, authorName, postUrl)
                                    topBannerState?.showSuccess(resources.getString(R.string.feed_link_copied))
                                },
                                onShareClick = {
                                    appState.activeShareUrl = resources.getString(R.string.feed_share_post_title, authorName) to postUrl
                                },
                                onReportClick = { appState.navigate("/feed/${msg.id}") },
                            )
                        }
                        item(key = "bookmarks_footer") {
                            PaginationFooter(
                                isLoadingMore = state.paged.isLoadingMore,
                                loadMoreError = state.paged.loadMoreError,
                                hasMore = state.paged.hasMore,
                                onRetry = { viewModel.loadMore() },
                                showEndReached = true,
                                modifier = Modifier.widthIn(max = 600.dp),
                            )
                            Spacer(modifier = Modifier.height(32.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarksInfoCard(
    icon: @Composable () -> Unit,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .padding(24.dp)
            .clip(KurozoraDimens.ShapeLg)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        icon()
        Text(title, color = colors.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(message, color = colors.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Box(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeMd)
                    .background(colors.tint)
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Text(actionLabel, color = colors.btnTintedText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
