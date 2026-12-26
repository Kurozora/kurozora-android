package app.kurozora.ui.screens.feed.activity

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Insights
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.feed.contracts.FeedActivitySort
import app.kurozora.core.feed.contracts.FeedActivityTab
import app.kurozora.core.util.ExternalLinkUtils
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
 * `/feed/{id}/activity`: lists Quotes and Re-shares of a post, sortable by Recent or Top.
 */
@Composable
fun FeedActivityScreen(
    appState: KurozoraAppState,
    messageId: String,
    initialTab: FeedActivityTab = FeedActivityTab.QUOTES,
    initialSort: FeedActivitySort = FeedActivitySort.RECENT,
    viewModel: FeedActivityViewModel = kurozoraViewModel(key = "feed-activity:$messageId"),
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val topBannerState = LocalTopBannerState.current
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()
    var showSortMenu by remember { mutableStateOf(false) }

    LaunchedEffect(messageId, initialTab, initialSort) {
        viewModel.open(messageId, initialTab, initialSort)
    }
    LaunchedEffect(state.actionError) {
        state.actionError?.let {
            topBannerState?.showError(it)
            viewModel.clearError()
        }
    }

    val activePaged = state.activePaged
    InfiniteListScrollHandler(
        listState = listState,
        hasMore = activePaged.hasMore,
        isLoadingMore = activePaged.isLoadingMore,
        isInitialLoading = activePaged.isLoading,
        onLoadMore = { viewModel.loadMore() },
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top bar + sort dropdown
        Row(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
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
            Text(
                text = stringResource(R.string.feed_activity_title),
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Box {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { showSortMenu = true }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(
                            if (state.sort == FeedActivitySort.TOP) R.string.feed_activity_sort_top
                            else R.string.feed_activity_sort_recent
                        ),
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    modifier = Modifier
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl),
                ) {
                    FeedActivitySort.entries.forEach { sortOption ->
                        val label = stringResource(
                            if (sortOption == FeedActivitySort.TOP) R.string.feed_activity_sort_top
                            else R.string.feed_activity_sort_recent
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label,
                                    color = if (sortOption == state.sort) colors.tint else colors.textPrimary,
                                    fontWeight = if (sortOption == state.sort) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                showSortMenu = false
                                viewModel.selectSort(sortOption)
                            },
                        )
                    }
                }
            }
        }

        // Quotes | Re-shares tabs
        Row(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth(),
        ) {
            FeedActivityTab.entries.forEach { tab ->
                val isSelected = state.activeTab == tab
                val label = stringResource(
                    if (tab == FeedActivityTab.QUOTES) R.string.feed_activity_tab_quotes
                    else R.string.feed_activity_tab_reshares
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Tab) { viewModel.selectTab(tab) }
                        .semantics { selected = isSelected },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            color = if (isSelected) colors.textPrimary else colors.textSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.5f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(if (isSelected) colors.tint else Color.Transparent),
                    )
                }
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
                    !state.isAvailable -> {
                        item(key = "activity_unavailable") {
                            ActivityEmptyCard(
                                title = stringResource(R.string.feed_activity_title),
                                message = stringResource(R.string.feed_activity_unavailable),
                            )
                        }
                    }
                    activePaged.isLoading && activePaged.items.isEmpty() -> {
                        itemsIndexed(List(4) { it }, key = { _, idx -> "act_skel_$idx" }) { _, _ ->
                            FeedSkeletonCard(modifier = Modifier.widthIn(max = 600.dp))
                        }
                    }
                    activePaged.error != null && activePaged.items.isEmpty() -> {
                        item(key = "activity_error") {
                            Box(modifier = Modifier.widthIn(max = 600.dp)) {
                                ErrorState(
                                    message = activePaged.error.orEmpty(),
                                    onRetry = { viewModel.load(forceRefresh = true) },
                                )
                            }
                        }
                    }
                    activePaged.items.isEmpty() -> {
                        item(key = "activity_empty") {
                            ActivityEmptyCard(
                                title = stringResource(
                                    if (state.activeTab == FeedActivityTab.QUOTES) R.string.feed_activity_empty_quotes_title
                                    else R.string.feed_activity_empty_reshares_title
                                ),
                                message = stringResource(
                                    if (state.activeTab == FeedActivityTab.QUOTES) R.string.feed_activity_empty_quotes_message
                                    else R.string.feed_activity_empty_reshares_message
                                ),
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(
                            items = activePaged.items,
                            key = { _, msg -> "${state.activeTab.name}_${msg.id}" },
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
                                showSpoilersByDefault = appState.showSpoilersByDefault,
                                modifier = Modifier.widthIn(max = 600.dp),
                                onOpenThread = { appState.navigate("/feed/${msg.id}") },
                                onOpenQuotedPost = { quoted -> appState.navigate("/feed/${quoted.id}") },
                                onAuthorClick = { uid -> appState.navigate("/profile/$uid") },
                                onReplyClick = { appState.navigate("/feed/${msg.id}") },
                                onReshareClick = { appState.navigate("/feed/${msg.id}") },
                                onQuoteClick = { appState.navigate("/feed/${msg.id}") },
                                onHeartClick = {
                                    if (appState.isAuthenticated) viewModel.toggleHeart(msg.id)
                                    else appState.requireAuth("heart posts")
                                },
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
                        item(key = "activity_footer") {
                            PaginationFooter(
                                isLoadingMore = activePaged.isLoadingMore,
                                loadMoreError = activePaged.loadMoreError,
                                hasMore = activePaged.hasMore,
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
private fun ActivityEmptyCard(
    title: String,
    message: String,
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
        Icon(
            imageVector = Icons.Default.Insights,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(32.dp),
        )
        Text(title, color = colors.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(message, color = colors.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}
