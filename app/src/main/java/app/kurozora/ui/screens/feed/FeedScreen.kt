package app.kurozora.ui.screens.feed

import app.kurozora.core.util.currentAppLocale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.ui.screens.feed.components.FeedMediaUrlPreLoader
import app.kurozora.ui.screens.feed.components.FeedSkeletonCard
import app.kurozora.ui.screens.feed.components.FeedTabBar
import app.kurozora.ui.screens.feed.components.NewPostsPill
import java.util.Locale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kurozora.di.kurozoraViewModel
import app.kurozora.core.config.FeatureFlags
import app.kurozora.ui.screens.feed.compose.FeedComposerFab
import app.kurozora.ui.screens.feed.compose.rememberFeedComposerFabState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteListScrollHandler
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.ShimmerCard
import app.kurozora.ui.components.cards.FeedMessageCard
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.screens.detail.BlockUserConfirmationDialog
import app.kurozora.ui.screens.detail.ReportReviewModal
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.launch
import kurozorakit.data.models.feed.message.FeedMessage
import app.kurozora.ui.screens.moderation.canIssueTimeoutAgainst

internal val FeedReportReasons = listOf(
    "Spam or advertising",
    "Unmarked spoilers",
    "Hate, harassment or threats",
    "Inappropriate content",
    "Piracy or unauthorized links",
    "Self-harm",
    "Something else",
)

/**
 * `FeedScreen` (`/feed`) rendering live Explore & Home feeds with cursor pagination,
 * full Post/Reply/Quote/Reshare/Edit/Delete/Heart/Pin/Report mutations, and Replies thread sheet.
 */
@Composable
fun FeedScreen(
    appState: KurozoraAppState,
    initialMessageId: String? = null,
    initialTabKey: String? = null,
    viewModel: FeedViewModel = kurozoraViewModel()
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val topBannerState = LocalTopBannerState.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKurozoraHaptics()
    val state by viewModel.state.collectAsState()
    val exploreListState = rememberLazyListState()
    val homeListState = rememberLazyListState()
    val listState = if (state.activeTab == FeedTab.HOME) homeListState else exploreListState
    val activePaged = state.activePaged
    val maxChars = FeedMessage.maxCharacterLimit
    val remainingChars = maxChars - state.composer.content.length
    var pendingBlockTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    val fabState = rememberFeedComposerFabState()
    val blockedUserIds = appState.blockedUserIds.filterValues { it }.keys.toSet()
    val visibleFeedItems = remember(
        activePaged.items,
        blockedUserIds,
        state.mutedUserIds,
        state.mutedConversationIds,
    ) {
        val seen = HashSet<String>(activePaged.items.size)
        activePaged.items.filter { msg ->
            val authorId = msg.relationships.users.data.firstOrNull()?.id.orEmpty()
            val parentAuthorId = msg.relationships.parent?.data?.firstOrNull()
                ?.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
            val blocked = (authorId.isNotBlank() && authorId in blockedUserIds) ||
                (parentAuthorId.isNotBlank() && parentAuthorId in blockedUserIds)
            val muted = (authorId.isNotBlank() && authorId in state.mutedUserIds) ||
                msg.id in state.mutedConversationIds
            !blocked && !muted && seen.add(msg.id)
        }
    }

    LaunchedEffect(initialTabKey) {
        when (initialTabKey) {
            FeedTab.HOME.tabKey -> viewModel.selectTab(FeedTab.HOME)
            FeedTab.EXPLORE.tabKey -> viewModel.selectTab(FeedTab.EXPLORE)
        }
    }

    LaunchedEffect(Unit) {
        if (state.explorePaged.items.isEmpty()) {
            viewModel.loadExploreFeed()
        }
    }

    FeedMediaUrlPreLoader(
        listState = listState,
        messages = visibleFeedItems,
    )

    LaunchedEffect(initialMessageId) {
        if (!initialMessageId.isNullOrBlank()) {
            viewModel.openMessageById(initialMessageId)
        }
    }

    LaunchedEffect(state.actionBanner, state.actionError) {
        val banner = state.actionBanner
        val error = state.actionError
        if (banner == null && error == null) return@LaunchedEffect
        banner?.let { topBannerState?.showSuccess(it) }
        error?.let { topBannerState?.showError(it) }
        viewModel.clearBanners()
    }

    LaunchedEffect(state.timedOutErrorToken) {
        if (state.timedOutErrorToken != 0L) {
            viewModel.consumeTimedOutError()
            appState.handleAccountTimedOutError(
                kurozorakit.shared.KurozoraError.ApiError(code = "40023", message = "")
            )
        }
    }

    LaunchedEffect(appState.isAuthenticated, state.activeTab) {
        if (state.activeTab == FeedTab.HOME && appState.isAuthenticated && state.isHomeRequiresAuth) {
            viewModel.loadHomeFeed()
        }
    }

    InfiniteListScrollHandler(
        listState = listState,
        hasMore = activePaged.hasMore,
        isLoadingMore = activePaged.isLoadingMore,
        isInitialLoading = activePaged.isLoading,
        onLoadMore = { viewModel.loadMore() }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary),
    ) {
        FeedTabBar(
            activeTab = state.activeTab,
            onSelectTab = { viewModel.selectTab(it) },
            onOpenBookmarks = { appState.navigate("/feed/bookmarks") },
            isShowingOfflineSnapshot = state.isActiveShowingSnapshot,
        )

        KurozoraPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refreshActiveFeed() },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(if (FeatureFlags.feedComposerV2) Modifier.nestedScroll(fabState.connection) else Modifier),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
        // Inline Composer (when authenticated); the full-screen composer replaces it behind a flag
        if (appState.isAuthenticated && !FeatureFlags.feedComposerV2) {
            item(key = "feed_composer", contentType = "feed_composer") {
                Column(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    state.composer.targetMessage?.let { target ->
                        val targetHandle = target.relationships.users.data.firstOrNull()?.attributes?.slug
                            ?.takeIf { it.isNotBlank() } ?: stringResource(R.string.member_fallback_name)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (state.composer.mode) {
                                    ComposerMode.REPLY -> stringResource(R.string.feed_compose_replying_to, targetHandle)
                                    ComposerMode.QUOTE -> stringResource(R.string.feed_compose_quoting, targetHandle)
                                    ComposerMode.EDIT -> stringResource(R.string.feed_compose_editing_post)
                                    ComposerMode.NEW_MESSAGE -> stringResource(R.string.feed_compose_new_post_label)
                                },
                                color = colors.tint,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.action_cancel),
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.clickable { viewModel.closeComposer() }
                            )
                        }
                    }

                    state.composer.errorMessage?.let { err ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeMd)
                                .background(colors.dangerRed.copy(alpha = 0.14f))
                                .border(1.dp, colors.dangerRed.copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(err, color = colors.dangerRed, fontSize = 12.sp)
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.tint),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = appState.currentUserDisplayName.take(1).uppercase(),
                                color = colors.btnTintedText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 72.dp)
                                .clip(KurozoraDimens.ShapeLg)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                                .padding(12.dp)
                        ) {
                            if (state.composer.content.isEmpty()) {
                                val placeholder = when (state.composer.mode) {
                                    ComposerMode.REPLY -> stringResource(R.string.feed_reply_placeholder)
                                    ComposerMode.QUOTE -> stringResource(R.string.feed_compose_quote_hint)
                                    ComposerMode.EDIT -> stringResource(R.string.feed_compose_edit_hint)
                                    ComposerMode.NEW_MESSAGE -> stringResource(R.string.feed_compose_placeholder)
                                }
                                Text(placeholder, color = colors.textSecondary, fontSize = 14.sp)
                            }
                            BasicTextField(
                                value = state.composer.content,
                                onValueChange = { viewModel.updateComposerContent(it) },
                                textStyle = TextStyle(color = colors.textPrimary, fontSize = 14.sp, lineHeight = 20.sp),
                                cursorBrush = SolidColor(colors.tint),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ComposerFlagToggle(
                                label = stringResource(R.string.feed_nsfw),
                                checked = state.composer.isNSFW,
                                activeColor = colors.dangerRed,
                                onClick = { viewModel.toggleComposerNSFW() }
                            )
                            ComposerFlagToggle(
                                label = stringResource(R.string.feed_spoiler),
                                checked = state.composer.isSpoiler,
                                activeColor = colors.tint,
                                onClick = { viewModel.toggleComposerSpoiler() }
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$remainingChars",
                                color = if (remainingChars < 20) colors.dangerRed else colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            val canPost = state.composer.content.isNotBlank() && !state.composer.isPosting
                            val activeLocale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
                            val buttonLabel = when {
                                state.composer.isPosting && state.composer.mode == ComposerMode.EDIT -> stringResource(R.string.feed_status_saving)
                                state.composer.isPosting -> stringResource(R.string.feed_status_posting)
                                state.composer.mode == ComposerMode.EDIT -> stringResource(R.string.action_save).uppercase(activeLocale)
                                state.composer.mode == ComposerMode.REPLY -> stringResource(R.string.action_reply).uppercase(activeLocale)
                                state.composer.mode == ComposerMode.QUOTE -> stringResource(R.string.action_quote).uppercase(activeLocale)
                                else -> stringResource(R.string.action_post).uppercase(activeLocale)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeMd)
                                    .background(if (canPost) colors.tint else colors.bgSecondary)
                                    .clickable(enabled = canPost) {
                                        haptics.confirm()
                                        viewModel.postMessage()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = buttonLabel,
                                    color = if (canPost) colors.btnTintedText else colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = colors.borderPrimary)
            }
        }

        // Feed Body
        when {
            state.activeTab == FeedTab.HOME && (!appState.isAuthenticated || state.isHomeRequiresAuth) -> {
                item(key = "home_guest_guard", contentType = "guest_guard") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                            .clip(KurozoraDimens.ShapeXl)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = colors.tint,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = stringResource(R.string.feed_home_sign_in_title),
                            color = colors.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.feed_home_sign_in_message),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .background(colors.tint)
                                .clickable { appState.navigate("/sign-in") }
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            Text(stringResource(R.string.nav_sign_in).uppercase(currentAppLocale()), color = colors.btnTintedText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            activePaged.isLoading && activePaged.items.isEmpty() -> {
                itemsIndexed(
                    items = List(4) { it },
                    key = { _, idx -> "feed_skel_$idx" },
                    contentType = { _, _ -> "shimmer" },
                ) { _, _ ->
                    FeedSkeletonCard(modifier = Modifier.widthIn(max = 600.dp))
                }
            }
            activePaged.error != null && activePaged.items.isEmpty() -> {
                item(key = "feed_error", contentType = "error") {
                    Box(modifier = Modifier.widthIn(max = 600.dp)) {
                        ErrorState(
                            message = activePaged.error.orEmpty(),
                            onRetry = { viewModel.refreshActiveFeed() }
                        )
                    }
                }
            }
            activePaged.items.isEmpty() -> {
                item(key = "feed_empty", contentType = "empty") {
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
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (state.activeTab == FeedTab.HOME) R.string.feed_home_empty_title
                                else R.string.feed_explore_empty_title
                            ),
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(
                                if (state.activeTab == FeedTab.HOME) R.string.feed_home_empty_message
                                else R.string.feed_explore_empty_message
                            ),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            else -> {
                itemsIndexed(
                    items = visibleFeedItems,
                    // Deduplicated above so stable keys stay unique across prepends/pagination without index churn.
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
                    val authorId = author?.id.orEmpty()
                    FeedMessageCard(
                        message = msg,
                        isOwnMessage = isOwn,
                        canModerateDelete = !isOwn && appState.isModerator,
                        showSpoilersByDefault = appState.showSpoilersByDefault,
                        isBookmarked = state.bookmarkedIds[msg.id] == true,
                        isMutedAuthor = authorId.isNotBlank() && authorId in state.mutedUserIds,
                        isMutedConversation = msg.id in state.mutedConversationIds,
                        modifier = Modifier.widthIn(max = 600.dp),
                        onOpenThread = { openFeedThread(appState, viewModel, msg) },
                        onOpenQuotedPost = { quoted -> openFeedThread(appState, viewModel, quoted) },
                        onAuthorClick = { userId -> appState.navigate("/profile/$userId") },
                        onHeartClick = {
                            if (appState.isAuthenticated) viewModel.toggleHeart(msg.id)
                            else appState.requireAuth("heart posts")
                        },
                        onReshareClick = {
                            if (appState.isAuthenticated) viewModel.reshareMessage(msg.id)
                            else appState.requireAuth("re-share posts")
                        },
                        onQuoteClick = {
                            if (appState.isAuthenticated) openFeedComposer(appState, viewModel, ComposerMode.QUOTE, msg)
                            else appState.requireAuth("quote posts")
                        },
                        onReplyClick = {
                            openFeedThread(appState, viewModel, msg)
                        },
                        onBookmarkClick = {
                            if (appState.isAuthenticated) viewModel.toggleBookmark(msg.id)
                            else appState.requireAuth("bookmark posts")
                        },
                        onViewActivityClick = {
                            appState.navigate("/feed/${msg.id}/activity")
                        },
                        onCopyLinkClick = {
                            ExternalLinkUtils.copyToClipboard(context, authorName, postUrl)
                            topBannerState?.showSuccess(resources.getString(R.string.feed_link_copied))
                        },
                        onFollowClick = if (!isOwn && appState.isAuthenticated && authorId.isNotBlank()) {
                            { viewModel.toggleFollowUser(authorId) }
                        } else null,
                        onMuteUserClick = if (!isOwn && appState.isAuthenticated && authorId.isNotBlank()) {
                            { viewModel.toggleMuteUser(authorId) }
                        } else null,
                        onMuteConversationClick = if (appState.isAuthenticated) {
                            { viewModel.toggleMuteConversation(msg.id) }
                        } else null,
                        onEditClick = if (isOwn) {
                            { openFeedComposer(appState, viewModel, ComposerMode.EDIT, msg) }
                        } else null,
                        onPinClick = if (isOwn) {
                            { viewModel.togglePin(msg.id) }
                        } else null,
                        onDeleteClick = if (isOwn || appState.isModerator) {
                            { viewModel.requestDeleteMessage(msg) }
                        } else null,
                        onShareClick = {
                            appState.activeShareUrl = resources.getString(R.string.feed_share_post_title, authorName) to postUrl
                        },
                        onReportClick = {
                            if (appState.isAuthenticated) viewModel.openReportDialog(msg)
                            else appState.requireAuth("report feed messages")
                        },
                        onBlockUser = if (!isOwn && appState.isAuthenticated) {
                            { userId, username -> pendingBlockTarget = userId to username }
                        } else null,
                        onIssueTimeoutClick = if (!isOwn && canIssueTimeoutAgainst(appState.currentUser, author)) {
                            { targetAuthor -> appState.activeIssueTimeoutTarget = targetAuthor }
                        } else null,
                        onModerateUserClick = if (!isOwn && (appState.isModerator || appState.canEditCatalog || appState.canAdminister)) {
                            { uid -> appState.navigate("/staff/users/$uid/moderation") }
                        } else null,
                    )
                }

                item(key = "feed_pagination_footer", contentType = "pagination_footer") {
                    PaginationFooter(
                        isLoadingMore = activePaged.isLoadingMore,
                        loadMoreError = activePaged.loadMoreError,
                        hasMore = activePaged.hasMore,
                        onRetry = { viewModel.loadMore() },
                        showEndReached = activePaged.items.isNotEmpty(),
                        modifier = Modifier.widthIn(max = 600.dp),
                    )
                }
            }
        }

        item(key = "feed_footer", contentType = "global_footer") {
            KurozoraGlobalFooter(
                onNavigate = { appState.navigate(it) }
            )
            Spacer(modifier = Modifier.height(80.dp))
        }
        }

        NewPostsPill(
            hint = state.activeNewPostsHint,
            onClick = {
                scope.launch { listState.animateScrollToItem(0) }
                viewModel.applyNewPostsRefresh()
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp),
        )

        if (FeatureFlags.feedComposerV2) {
            FeedComposerFab(
                state = fabState,
                isGuest = !appState.isAuthenticated,
                onClick = {
                    if (appState.isAuthenticated) appState.openFeedComposer(ComposerMode.NEW_MESSAGE)
                    else appState.navigate("/sign-in")
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            )
        }
        }
    }

    val closeThread: () -> Unit = {
        viewModel.closeRepliesSheet()
        if (!initialMessageId.isNullOrBlank() && appState.canNavigateBack()) {
            appState.navigateBack()
        }
    }

    // Replies Thread Modal (edge-to-edge full screen on compact mobile; centered modal on tablet/desktop)
    state.activeThreadMessage?.let { parent ->
        FeedRepliesThreadModal(
            parent = parent,
            state = state,
            appState = appState,
            viewModel = viewModel,
            onRequestBlockUser = { userId, username -> pendingBlockTarget = userId to username },
            onClose = closeThread,
        )
    }

    FeedMessageActionDialogs(
        appState = appState,
        state = state,
        viewModel = viewModel,
        pendingBlockTarget = pendingBlockTarget,
        onBlockTargetHandled = { pendingBlockTarget = null },
    )
}


/** Block, report and delete dialogs for the messages a [FeedViewModel] shows. */
@Composable
internal fun FeedMessageActionDialogs(
    appState: KurozoraAppState,
    state: FeedState,
    viewModel: FeedViewModel,
    pendingBlockTarget: Pair<String, String>?,
    onBlockTargetHandled: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val resources = LocalResources.current
    val topBannerState = LocalTopBannerState.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKurozoraHaptics()
    var isBlockingUser by remember { mutableStateOf(false) }

    pendingBlockTarget?.let { (targetUserId, targetUsername) ->
        BlockUserConfirmationDialog(
            username = targetUsername,
            isBlocking = isBlockingUser,
            onDismiss = onBlockTargetHandled,
            onConfirm = {
                isBlockingUser = true
                scope.launch {
                    val err = viewModel.blockUser(targetUserId, targetUsername)
                    isBlockingUser = false
                    onBlockTargetHandled()
                    if (err == null) {
                        appState.blockedUserIds[targetUserId] = true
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

    // Report Feed Message Modal
    state.reportingMessage?.let { target ->
        val authorName = target.relationships.users.data.firstOrNull()?.attributes?.username ?: "User"
        ReportReviewModal(
            authorDisplayName = authorName,
            title = stringResource(R.string.feed_report_title),
            reasons = FeedReportReasons,
            onDismiss = { viewModel.dismissReportDialog() },
            onSubmit = { reason, details ->
                viewModel.submitReport(target.id, reason, details)
            }
        )
    }

    // Delete Confirmation Dialog
    state.deletingMessage?.let {
        FeedDeleteConfirmationDialog(
            isDeleting = state.isDeleting,
            onDismiss = { viewModel.dismissDeleteMessage() },
            onConfirm = {
                haptics.reject()
                viewModel.confirmDeleteMessage()
            },
        )
    }
}

@Composable
internal fun FeedDeleteConfirmationDialog(
    isDeleting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Dialog(onDismissRequest = { if (!isDeleting) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeXl)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.feed_delete_title), color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                text = stringResource(R.string.feed_delete_message),
                color = colors.textSecondary,
                fontSize = 13.sp
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                        .clickable(enabled = !isDeleting) { onDismiss() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(R.string.action_cancel).uppercase(currentAppLocale()), color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(if (isDeleting) colors.dangerRed.copy(alpha = 0.55f) else colors.dangerRed)
                        .clickable(enabled = !isDeleting) { onConfirm() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (isDeleting) {
                            stringResource(R.string.feed_status_deleting)
                        } else {
                            stringResource(R.string.action_delete).uppercase(currentAppLocale())
                        },
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposerFlagToggle(
    label: String,
    checked: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = Modifier
            .clip(KurozoraDimens.ShapeMd)
            .background(if (checked) activeColor.copy(alpha = 0.16f) else colors.bgSecondary)
            .border(1.dp, if (checked) activeColor else colors.borderPrimary, KurozoraDimens.ShapeMd)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = if (checked) "✓ $label" else label,
            color = if (checked) activeColor else colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun FeedRepliesThreadModal(
    parent: FeedMessage,
    state: FeedState,
    appState: KurozoraAppState,
    viewModel: FeedViewModel,
    onRequestBlockUser: (userId: String, username: String) -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val isMobileFullScreen = LocalConfiguration.current.screenWidthDp < 840

    val dialogProperties = if (isMobileFullScreen) {
        DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    } else {
        DialogProperties(usePlatformDefaultWidth = false)
    }
    val containerModifier = if (isMobileFullScreen) {
        Modifier
            .fillMaxSize()
            .background(colors.bgPrimary)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    } else {
        Modifier
            .padding(14.dp)
            .widthIn(max = 680.dp)
            .fillMaxWidth()
            .fillMaxHeight(0.86f)
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgPrimary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
    }

    Dialog(
        onDismissRequest = onClose,
        properties = dialogProperties
    ) {
        Column(modifier = containerModifier) {
            FeedThreadBody(
                parent = parent,
                state = state,
                appState = appState,
                viewModel = viewModel,
                onRequestBlockUser = onRequestBlockUser,
                onClose = onClose,
                isMobileFullScreen = isMobileFullScreen,
            )
        }
    }
}

/**
 * The replies thread: the message, its replies and the reply bar. Shown in a dialog by the
 * inline composer's feed and as the `/feed/{id}` screen behind [FeatureFlags.feedComposerV2].
 * [isMobileFullScreen] picks the back-arrow header over the closable sheet header.
 */
@Composable
internal fun ColumnScope.FeedThreadBody(
    parent: FeedMessage,
    state: FeedState,
    appState: KurozoraAppState,
    viewModel: FeedViewModel,
    onRequestBlockUser: (userId: String, username: String) -> Unit,
    onClose: () -> Unit,
    isMobileFullScreen: Boolean,
    onOpenThread: (FeedMessage) -> Unit = viewModel::openRepliesSheet,
    onDismissForNavigation: () -> Unit = viewModel::closeRepliesSheet,
) {
    val colors = LocalKurozoraColors.current
    val resources = LocalResources.current
    val repliesListState = rememberLazyListState()
    val repliesPaged = state.repliesPaged
    val uniqueReplies = remember(repliesPaged.items, state.mutedUserIds) {
        val seen = HashSet<String>(repliesPaged.items.size)
        repliesPaged.items.filter { reply ->
            val uid = reply.relationships.users.data.firstOrNull()?.id.orEmpty()
            val muted = uid.isNotBlank() && uid in state.mutedUserIds
            !muted && seen.add(reply.id)
        }
    }
    val maxChars = FeedMessage.maxCharacterLimit
    val remaining = maxChars - state.replyDraft.length

    InfiniteListScrollHandler(
        listState = repliesListState,
        hasMore = repliesPaged.hasMore,
        isLoadingMore = repliesPaged.isLoadingMore,
        isInitialLoading = repliesPaged.isLoading,
        onLoadMore = { viewModel.loadMoreReplies() }
    )

    if (isMobileFullScreen) {
        // Full-screen native Top Bar on mobile (< 840dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgSecondary)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = "${stringResource(R.string.feed_replies)} (${parent.attributes.metrics.replyCount})",
                color = colors.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }
    } else {
        // Centered floating modal Sheet Header on tablet/desktop (>= 840dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgSecondary)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${stringResource(R.string.feed_replies)} (${parent.attributes.metrics.replyCount})",
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.feed_close_replies),
                tint = colors.textSecondary,
                modifier = Modifier
                    .size(22.dp)
                    .clickable(onClick = onClose)
            )
        }
    }
    HorizontalDivider(color = colors.borderPrimary)

    // Single-level LazyColumn with parent post + paginated replies
    LazyColumn(
        state = repliesListState,
        modifier = Modifier.weight(1f)
    ) {
        item(key = "thread_parent_${parent.id}", contentType = "thread_parent") {
            val parentAuthor = parent.relationships.users.data.firstOrNull()
            val isOwnParent = appState.isAuthenticated &&
                appState.currentUserId.isNotBlank() &&
                parentAuthor?.id == appState.currentUserId
            FeedMessageCard(
                message = parent,
                isOwnMessage = isOwnParent,
                canModerateDelete = !isOwnParent && appState.isModerator,
                showSpoilersByDefault = appState.showSpoilersByDefault,
                showParentEmbed = true,
                onOpenQuotedPost = { quoted -> onOpenThread(quoted) },
                onAuthorClick = { uid ->
                    onDismissForNavigation()
                    appState.navigate("/profile/$uid")
                },
                onHeartClick = {
                    if (appState.isAuthenticated) viewModel.toggleHeart(parent.id)
                    else appState.requireAuth("heart posts")
                },
                onReshareClick = {
                    if (appState.isAuthenticated) viewModel.reshareMessage(parent.id)
                    else appState.requireAuth("re-share posts")
                },
                onQuoteClick = {
                    if (appState.isAuthenticated) openFeedComposer(appState, viewModel, ComposerMode.QUOTE, parent, fromThread = true)
                    else appState.requireAuth("quote posts")
                },
                onReplyClick = {},
                onEditClick = if (isOwnParent) {
                    {
                        openFeedComposer(appState, viewModel, ComposerMode.EDIT, parent, fromThread = true)
                    }
                } else null,
                onPinClick = if (isOwnParent) {
                    { viewModel.togglePin(parent.id) }
                } else null,
                onDeleteClick = if (isOwnParent || appState.isModerator) {
                    { viewModel.requestDeleteMessage(parent) }
                } else null,
                onShareClick = {
                    val name = parentAuthor?.attributes?.username?.takeIf { it.isNotBlank() }
                        ?: resources.getString(R.string.member_fallback_name)
                    appState.activeShareUrl = resources.getString(R.string.feed_share_post_title, name) to "https://kurozora.app/feed/${parent.id}"
                },
                onReportClick = {
                    if (appState.isAuthenticated) viewModel.openReportDialog(parent)
                    else appState.requireAuth("report feed messages")
                },
                onBlockUser = if (!isOwnParent && appState.isAuthenticated) {
                    { uid, name -> onRequestBlockUser(uid, name) }
                } else null,
                onIssueTimeoutClick = if (!isOwnParent && canIssueTimeoutAgainst(appState.currentUser, parentAuthor)) {
                    { targetAuthor -> appState.activeIssueTimeoutTarget = targetAuthor }
                } else null,
                onModerateUserClick = if (!isOwnParent && (appState.isModerator || appState.canEditCatalog || appState.canAdminister)) {
                    { uid -> appState.navigate("/staff/users/$uid/moderation") }
                } else null,
            )
        }

        when {
            repliesPaged.isLoading && repliesPaged.items.isEmpty() -> {
                item(key = "replies_loading", contentType = "shimmer") {
                    Box(modifier = Modifier.padding(16.dp)) { ShimmerCard() }
                }
            }
            repliesPaged.error != null && repliesPaged.items.isEmpty() -> {
                item(key = "replies_error", contentType = "error") {
                    ErrorState(
                        message = repliesPaged.error.orEmpty(),
                        onRetry = { viewModel.openRepliesSheet(parent) }
                    )
                }
            }
            repliesPaged.items.isEmpty() -> {
                item(key = "replies_empty", contentType = "empty") {
                    Text(
                        text = stringResource(R.string.feed_no_replies),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    )
                }
            }
            else -> {
                itemsIndexed(
                    items = uniqueReplies,
                    key = { _, reply -> "reply_${reply.id}" },
                    contentType = { _, _ -> "feed_reply" },
                ) { _, reply ->
                    val replyAuthor = reply.relationships.users.data.firstOrNull()
                    val isOwnReply = appState.isAuthenticated &&
                        appState.currentUserId.isNotBlank() &&
                        replyAuthor?.id == appState.currentUserId
                    FeedMessageCard(
                        message = reply,
                        isOwnMessage = isOwnReply,
                        canModerateDelete = !isOwnReply && appState.isModerator,
                        showSpoilersByDefault = appState.showSpoilersByDefault,
                        showParentEmbed = false,
                        modifier = Modifier.padding(start = 12.dp),
                        onOpenThread = { onOpenThread(reply) },
                        onOpenQuotedPost = { quoted -> onOpenThread(quoted) },
                        onAuthorClick = { uid ->
                            onDismissForNavigation()
                            appState.navigate("/profile/$uid")
                        },
                        onHeartClick = {
                            if (appState.isAuthenticated) viewModel.toggleHeart(reply.id)
                            else appState.requireAuth("heart replies")
                        },
                        onReshareClick = {
                            if (appState.isAuthenticated) viewModel.reshareMessage(reply.id)
                            else appState.requireAuth("re-share replies")
                        },
                        onQuoteClick = {
                            if (appState.isAuthenticated) openFeedComposer(appState, viewModel, ComposerMode.QUOTE, reply, fromThread = true)
                            else appState.requireAuth("quote replies")
                        },
                        onReplyClick = { onOpenThread(reply) },
                        onEditClick = if (isOwnReply) {
                            {
                                openFeedComposer(appState, viewModel, ComposerMode.EDIT, reply, fromThread = true)
                            }
                        } else null,
                        onDeleteClick = if (isOwnReply || appState.isModerator) {
                            { viewModel.requestDeleteMessage(reply) }
                        } else null,
                        onShareClick = {
                            val name = replyAuthor?.attributes?.username?.takeIf { it.isNotBlank() }
                                ?: resources.getString(R.string.member_fallback_name)
                            appState.activeShareUrl = resources.getString(R.string.feed_share_reply_title, name) to "https://kurozora.app/feed/${reply.id}"
                        },
                        onReportClick = {
                            if (appState.isAuthenticated) viewModel.openReportDialog(reply)
                            else appState.requireAuth("report feed messages")
                        },
                        onBlockUser = if (!isOwnReply && appState.isAuthenticated) {
                            { uid, name -> onRequestBlockUser(uid, name) }
                        } else null,
                        onIssueTimeoutClick = if (!isOwnReply && canIssueTimeoutAgainst(appState.currentUser, replyAuthor)) {
                            { targetAuthor -> appState.activeIssueTimeoutTarget = targetAuthor }
                        } else null,
                        onModerateUserClick = if (!isOwnReply && (appState.isModerator || appState.canEditCatalog || appState.canAdminister)) {
                            { uid -> appState.navigate("/staff/users/$uid/moderation") }
                        } else null,
                    )
                }

                item(key = "replies_pagination_footer", contentType = "pagination_footer") {
                    PaginationFooter(
                        isLoadingMore = repliesPaged.isLoadingMore,
                        loadMoreError = repliesPaged.loadMoreError,
                        hasMore = repliesPaged.hasMore,
                        onRetry = { viewModel.loadMoreReplies() },
                        showEndReached = false
                    )
                }
            }
        }
    }

    // Inline Reply Composer Bar; behind the flag it opens the full-screen composer instead
    HorizontalDivider(color = colors.borderPrimary)
    if (appState.isAuthenticated && FeatureFlags.feedComposerV2) {
        FeedComposerReplyPrompt(onClick = { appState.openFeedComposer(ComposerMode.REPLY, parent) })
    } else if (appState.isAuthenticated) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgSecondary)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.replyError?.let { err ->
                Text(err, color = colors.dangerRed, fontSize = 12.sp)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(KurozoraDimens.ShapeMd)
                    .background(colors.bgPrimary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                if (state.replyDraft.isEmpty()) {
                    Text(stringResource(R.string.feed_reply_placeholder), color = colors.textSecondary, fontSize = 13.sp)
                }
                BasicTextField(
                    value = state.replyDraft,
                    onValueChange = { viewModel.updateReplyDraft(it) },
                    textStyle = TextStyle(color = colors.textPrimary, fontSize = 13.sp),
                    cursorBrush = SolidColor(colors.tint),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ComposerFlagToggle(
                        label = stringResource(R.string.feed_nsfw),
                        checked = state.replyIsNSFW,
                        activeColor = colors.dangerRed,
                        onClick = { viewModel.toggleReplyNSFW() }
                    )
                    ComposerFlagToggle(
                        label = stringResource(R.string.feed_spoiler),
                        checked = state.replyIsSpoiler,
                        activeColor = colors.tint,
                        onClick = { viewModel.toggleReplySpoiler() }
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$remaining",
                        color = if (remaining < 20) colors.dangerRed else colors.textSecondary,
                        fontSize = 11.sp
                    )
                    val canReply = state.replyDraft.isNotBlank() && !state.isPostingReply
                    val replyHaptics = rememberKurozoraHaptics()
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .background(if (canReply) colors.tint else colors.bgPrimary)
                            .clickable(enabled = canReply) {
                                replyHaptics.confirm()
                                viewModel.postInlineReply()
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        val replyActiveLocale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
                        Text(
                            text = if (state.isPostingReply) {
                                stringResource(R.string.feed_status_replying)
                            } else {
                                stringResource(R.string.action_reply).uppercase(replyActiveLocale)
                            },
                            color = if (canReply) colors.btnTintedText else colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgSecondary)
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.feed_reply_sign_in), color = colors.textSecondary, fontSize = 13.sp)
            Box(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeMd)
                    .background(colors.tint)
                    .clickable {
                        onDismissForNavigation()
                        appState.navigate("/sign-in")
                    }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(stringResource(R.string.nav_sign_in).uppercase(currentAppLocale()), color = colors.btnTintedText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Opens [message]'s thread: its own `/feed/{id}` screen behind the flag, the dialog otherwise. */
internal fun openFeedThread(appState: KurozoraAppState, viewModel: FeedViewModel, message: FeedMessage) {
    if (FeatureFlags.feedComposerV2) {
        viewModel.prepareThread(message)
        appState.navigate("/feed/${message.id}")
    } else {
        viewModel.openRepliesSheet(message)
    }
}

/** Opens the full-screen composer behind its flag, and the inline one otherwise. */
private fun openFeedComposer(
    appState: KurozoraAppState,
    viewModel: FeedViewModel,
    mode: ComposerMode,
    target: FeedMessage,
    fromThread: Boolean = false,
) {
    if (FeatureFlags.feedComposerV2) {
        appState.openFeedComposer(mode, target)
    } else {
        if (fromThread) viewModel.closeRepliesSheet()
        viewModel.openComposer(mode, target)
    }
}

/** The thread's reply bar when replies are written in the full-screen composer. */
@Composable
private fun FeedComposerReplyPrompt(onClick: () -> Unit) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgSecondary)
            .padding(14.dp),
    ) {
        Text(
            text = stringResource(R.string.feed_reply_placeholder),
            color = colors.textSecondary,
            fontSize = 13.sp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(KurozoraDimens.ShapeMd)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 14.dp),
        )
    }
}
