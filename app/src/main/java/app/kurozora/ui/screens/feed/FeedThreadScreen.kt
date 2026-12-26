package app.kurozora.ui.screens.feed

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.config.FeatureFlags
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
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.screens.detail.BlockUserConfirmationDialog
import app.kurozora.ui.screens.detail.ReportReviewModal
import app.kurozora.ui.screens.feed.components.FeedSkeletonCard
import app.kurozora.ui.screens.feed.components.FeedThreadIndentPerLevel
import app.kurozora.ui.screens.feed.components.ThreadNoteStatsRow
import app.kurozora.ui.screens.feed.components.threadConnectorLines
import app.kurozora.ui.screens.feed.compose.ExpressionTab
import app.kurozora.ui.screens.feed.thread.FeedThreadViewModel
import app.kurozora.ui.screens.feed.thread.ThreadSortOrder
import app.kurozora.ui.screens.feed.thread.ThreadViewMode
import app.kurozora.ui.screens.moderation.canIssueTimeoutAgainst
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.launch
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.shared.KurozoraError
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * `/feed/{id}`: dedicated thread screen powered by [FeedThreadViewModel] with ancestor chain,
 * Bezier (`Tree`) / straight (`Linear`) connectors, selectable focal post + clickable stats strip,
 * sort/view controls, pull-to-refresh, and hybrid inline→fullscreen reply handoff.
 */
@Composable
fun FeedThreadScreen(
    appState: KurozoraAppState,
    messageId: String,
    viewModel: FeedThreadViewModel = kurozoraViewModel(key = "feed-thread:$messageId"),
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val topBannerState = LocalTopBannerState.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKurozoraHaptics()
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()
    var showSortMenu by remember { mutableStateOf(false) }
    var pendingBlockTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var isBlockingUser by remember { mutableStateOf(false) }

    val focal = state.focalMessage
    val blockedUserIds = appState.blockedUserIds.filterValues { it }.keys.toSet()
    val visibleReplies = remember(state.repliesPaged.items, blockedUserIds, state.mutedUserIds) {
        val seen = HashSet<String>(state.repliesPaged.items.size)
        state.repliesPaged.items.filter { msg ->
            val uid = msg.relationships.users.data.firstOrNull()?.id.orEmpty()
            val blocked = uid.isNotBlank() && uid in blockedUserIds
            val muted = uid.isNotBlank() && uid in state.mutedUserIds
            !blocked && !muted && seen.add(msg.id)
        }
    }
    val replyRows = remember(visibleReplies, messageId, state.viewMode, state.sortOrder) {
        FeedThreadViewModel.buildThreadRows(visibleReplies, messageId, state.viewMode, state.sortOrder)
    }
    val connectorColor = colors.borderPrimary

    LaunchedEffect(messageId) { viewModel.open(messageId) }
    LaunchedEffect(state.deletedFocalToken) {
        if (state.deletedFocalToken > 0L) appState.navigateBack()
    }
    LaunchedEffect(state.timedOutErrorToken) {
        if (state.timedOutErrorToken != 0L) {
            viewModel.consumeTimedOutError()
            appState.handleAccountTimedOutError(KurozoraError.ApiError(code = "40023", message = ""))
        }
    }
    LaunchedEffect(state.actionBanner, state.actionError, focal != null) {
        if (focal == null) return@LaunchedEffect
        state.actionBanner?.let { topBannerState?.showSuccess(it) }
        state.actionError?.let { topBannerState?.showError(it) }
        if (state.actionBanner != null || state.actionError != null) viewModel.clearBanners()
    }

    InfiniteListScrollHandler(
        listState = listState,
        hasMore = state.repliesPaged.hasMore,
        isLoadingMore = state.repliesPaged.isLoadingMore,
        isInitialLoading = state.repliesPaged.isLoading,
        onLoadMore = { viewModel.loadMoreReplies() },
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top bar (back + title + sort/view menu)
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
                text = stringResource(R.string.feed_thread_title),
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Box {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { showSortMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = colors.textSecondary,
                    )
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    modifier = Modifier
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl),
                ) {
                    listOf(
                        ThreadSortOrder.OLDEST to R.string.feed_thread_sort_oldest,
                        ThreadSortOrder.NEWEST to R.string.feed_thread_sort_newest,
                        ThreadSortOrder.TOP to R.string.feed_thread_sort_top,
                    ).forEach { (order, labelRes) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(labelRes),
                                    color = if (state.sortOrder == order) colors.tint else colors.textPrimary,
                                    fontWeight = if (state.sortOrder == order) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = { showSortMenu = false; viewModel.setSortOrder(order) },
                        )
                    }
                    HorizontalDivider(color = colors.borderPrimary)
                    listOf(
                        ThreadViewMode.TREE to R.string.feed_thread_view_tree,
                        ThreadViewMode.LINEAR to R.string.feed_thread_view_linear,
                    ).forEach { (mode, labelRes) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(labelRes),
                                    color = if (state.viewMode == mode) colors.tint else colors.textPrimary,
                                    fontWeight = if (state.viewMode == mode) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = { showSortMenu = false; viewModel.setViewMode(mode) },
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = colors.borderPrimary)

        if (focal == null) {
            FeedThreadPlaceholder(
                error = if (state.isLoadingFocal) null else state.actionError,
                onRetry = {
                    viewModel.clearBanners()
                    viewModel.open(messageId)
                },
            )
            return@Column
        }

        KurozoraPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Ancestor chain connected vertically into the focal post
                itemsIndexed(
                    items = state.ancestors,
                    key = { _, anc -> "ancestor_${anc.id}" },
                    contentType = { _, _ -> "feed_ancestor" },
                ) { idx, anc ->
                    val ancAuthor = anc.relationships.users.data.firstOrNull()
                    val ancName = ancAuthor?.attributes?.username?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.member_fallback_name)
                    val ancUrl = "https://kurozora.app/feed/${anc.id}"
                    FeedMessageCard(
                        message = anc,
                        showDivider = false,
                        showParentEmbed = false,
                        showSpoilersByDefault = appState.showSpoilersByDefault,
                        avatarGutterLayout = true,
                        threadConnectorAbove = idx > 0,
                        threadConnectorBelow = true,
                        threadConnectorColor = connectorColor,
                        modifier = Modifier.widthIn(max = 600.dp),
                        onOpenThread = {
                            viewModel.prepareThread(anc)
                            appState.navigate("/feed/${anc.id}")
                        },
                        onAuthorClick = { uid -> appState.navigate("/profile/$uid") },
                        onReplyClick = {
                            viewModel.prepareThread(anc)
                            appState.navigate("/feed/${anc.id}")
                        },
                        onReshareClick = { if (appState.isAuthenticated) viewModel.reshareMessage(anc.id) else appState.requireAuth("re-share posts") },
                        onQuoteClick = { if (appState.isAuthenticated) appState.openFeedComposer(ComposerMode.QUOTE, anc) else appState.requireAuth("quote posts") },
                        onHeartClick = { if (appState.isAuthenticated) viewModel.toggleHeart(anc.id) else appState.requireAuth("heart posts") },
                        onShareClick = { appState.activeShareUrl = resources.getString(R.string.feed_share_post_title, ancName) to ancUrl },
                        onReportClick = { if (appState.isAuthenticated) viewModel.openReportDialog(anc) else appState.requireAuth("report feed messages") },
                    )
                }

                // Emphasized selectable focal post + full date/time + clickable stats row
                item(key = "thread_focal_${focal.id}", contentType = "thread_focal") {
                    val focalAuthor = focal.relationships.users.data.firstOrNull()
                    val focalAuthorId = focalAuthor?.id.orEmpty()
                    val focalName = focalAuthor?.attributes?.username?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.member_fallback_name)
                    val isOwnFocal = appState.isAuthenticated &&
                        appState.currentUserId.isNotBlank() &&
                        focalAuthorId == appState.currentUserId
                    val focalUrl = "https://kurozora.app/feed/${focal.id}"
                    val fullDate = remember(focal.attributes.createdAtTimestamp) {
                        formatFullThreadTimestamp(focal.attributes.createdAtTimestamp)
                    }

                    Column(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .then(
                                if (state.ancestors.isNotEmpty()) {
                                    Modifier.threadConnectorLines(
                                        depth = 0,
                                        hasLineAbove = true,
                                        hasLineBelow = false,
                                        isTreeMode = false,
                                        lineColor = connectorColor,
                                    )
                                } else Modifier
                            ),
                    ) {
                        FeedMessageCard(
                            message = focal,
                            isOwnMessage = isOwnFocal,
                            canModerateDelete = !isOwnFocal && appState.isModerator,
                            showDivider = false,
                            showSpoilersByDefault = appState.showSpoilersByDefault,
                            isExpandableBody = false,
                            isSelectableBody = true,
                            avatarGutterLayout = false,
                            isBookmarked = state.bookmarkedIds[focal.id] == true,
                            isMutedAuthor = focalAuthorId.isNotBlank() && focalAuthorId in state.mutedUserIds,
                            isMutedConversation = focal.id in state.mutedConversationIds,
                            onOpenQuotedPost = { quoted ->
                                viewModel.prepareThread(quoted)
                                appState.navigate("/feed/${quoted.id}")
                            },
                            onAuthorClick = { uid -> appState.navigate("/profile/$uid") },
                            onHeartClick = { if (appState.isAuthenticated) viewModel.toggleHeart(focal.id) else appState.requireAuth("heart posts") },
                            onReshareClick = { if (appState.isAuthenticated) viewModel.reshareMessage(focal.id) else appState.requireAuth("re-share posts") },
                            onQuoteClick = { if (appState.isAuthenticated) appState.openFeedComposer(ComposerMode.QUOTE, focal) else appState.requireAuth("quote posts") },
                            onReplyClick = {
                                if (FeatureFlags.feedComposerV2) appState.openFeedComposer(ComposerMode.REPLY, focal)
                            },
                            onBookmarkClick = { if (appState.isAuthenticated) viewModel.toggleBookmark(focal.id) else appState.requireAuth("bookmark posts") },
                            onViewActivityClick = { appState.navigate("/feed/${focal.id}/activity") },
                            onCopyLinkClick = {
                                ExternalLinkUtils.copyToClipboard(context, focalName, focalUrl)
                                topBannerState?.showSuccess(resources.getString(R.string.feed_link_copied))
                            },
                            onFollowClick = if (!isOwnFocal && appState.isAuthenticated && focalAuthorId.isNotBlank()) {
                                { viewModel.toggleFollowUser(focalAuthorId) }
                            } else null,
                            onMuteUserClick = if (!isOwnFocal && appState.isAuthenticated && focalAuthorId.isNotBlank()) {
                                { viewModel.toggleMuteUser(focalAuthorId) }
                            } else null,
                            onMuteConversationClick = if (appState.isAuthenticated) {
                                { viewModel.toggleMuteConversation(focal.id) }
                            } else null,
                            onEditClick = if (isOwnFocal) {
                                { appState.openFeedComposer(ComposerMode.EDIT, focal) }
                            } else null,
                            onPinClick = if (isOwnFocal) { { viewModel.togglePin(focal.id) } } else null,
                            onDeleteClick = if (isOwnFocal || appState.isModerator) { { viewModel.requestDeleteMessage(focal) } } else null,
                            onShareClick = { appState.activeShareUrl = resources.getString(R.string.feed_share_post_title, focalName) to focalUrl },
                            onReportClick = { if (appState.isAuthenticated) viewModel.openReportDialog(focal) else appState.requireAuth("report feed messages") },
                            onBlockUser = if (!isOwnFocal && appState.isAuthenticated) {
                                { uid, name -> pendingBlockTarget = uid to name }
                            } else null,
                            onIssueTimeoutClick = if (!isOwnFocal && canIssueTimeoutAgainst(appState.currentUser, focalAuthor)) {
                                { target -> appState.activeIssueTimeoutTarget = target }
                            } else null,
                            onModerateUserClick = if (!isOwnFocal && (appState.isModerator || appState.canEditCatalog || appState.canAdminister)) {
                                { uid -> appState.navigate("/staff/users/$uid/moderation") }
                            } else null,
                        )
                        if (fullDate.isNotEmpty()) {
                            Text(
                                text = fullDate,
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                            )
                        }
                        ThreadNoteStatsRow(
                            quoteCount = null,
                            reShareCount = focal.attributes.metrics.reShareCount,
                            heartCount = focal.attributes.metrics.heartCount,
                            onOpenQuotes = { appState.navigate("/feed/${focal.id}/activity?tab=quotes") },
                            onOpenReShares = { appState.navigate("/feed/${focal.id}/activity?tab=reshares") },
                        )
                    }
                }

                // Replies section
                when {
                    state.repliesPaged.isLoading && replyRows.isEmpty() -> {
                        itemsIndexed(List(3) { it }, key = { _, idx -> "reply_skel_$idx" }) { _, _ ->
                            FeedSkeletonCard(modifier = Modifier.widthIn(max = 600.dp))
                        }
                    }
                    state.repliesPaged.error != null && replyRows.isEmpty() -> {
                        item(key = "replies_error") {
                            Box(modifier = Modifier.widthIn(max = 600.dp)) {
                                ErrorState(
                                    message = state.repliesPaged.error.orEmpty(),
                                    onRetry = { viewModel.refresh() },
                                )
                            }
                        }
                    }
                    replyRows.isEmpty() -> {
                        item(key = "replies_empty") {
                            Text(
                                text = stringResource(R.string.feed_no_replies),
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .widthIn(max = 600.dp)
                                    .fillMaxWidth()
                                    .padding(28.dp),
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(
                            items = replyRows,
                            key = { _, row -> "reply_${row.message.id}" },
                            contentType = { _, _ -> "feed_reply" },
                        ) { idx, row ->
                            val reply = row.message
                            val replyAuthor = reply.relationships.users.data.firstOrNull()
                            val replyAuthorId = replyAuthor?.id.orEmpty()
                            val replyName = replyAuthor?.attributes?.username?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.member_fallback_name)
                            val isOwnReply = appState.isAuthenticated &&
                                appState.currentUserId.isNotBlank() &&
                                replyAuthorId == appState.currentUserId
                            val replyUrl = "https://kurozora.app/feed/${reply.id}"
                            val startIndent = FeedThreadIndentPerLevel * row.depth
                            val hasDirectChildShown = idx < replyRows.lastIndex && replyRows[idx + 1].depth > row.depth
                            val showBranchDivider = idx == replyRows.lastIndex || replyRows[idx + 1].depth == 0

                            FeedMessageCard(
                                message = reply,
                                isOwnMessage = isOwnReply,
                                canModerateDelete = !isOwnReply && appState.isModerator,
                                showDivider = showBranchDivider,
                                showSpoilersByDefault = appState.showSpoilersByDefault,
                                showParentEmbed = false,
                                isBookmarked = state.bookmarkedIds[reply.id] == true,
                                avatarGutterLayout = true,
                                threadConnectorAbove = false,
                                threadConnectorBelow = hasDirectChildShown,
                                threadConnectorColor = connectorColor,
                                modifier = Modifier
                                    .widthIn(max = 600.dp)
                                    .then(
                                        if (row.depth > 0) {
                                            Modifier.threadConnectorLines(
                                                depth = row.depth,
                                                hasLineAbove = row.hasLineAbove,
                                                hasLineBelow = idx < replyRows.lastIndex && replyRows[idx + 1].depth >= row.depth,
                                                isTreeMode = state.viewMode == ThreadViewMode.TREE,
                                                lineColor = connectorColor,
                                            )
                                        } else Modifier
                                    )
                                    .padding(start = startIndent),
                                onOpenThread = {
                                    viewModel.prepareThread(reply)
                                    appState.navigate("/feed/${reply.id}")
                                },
                                onOpenQuotedPost = { quoted ->
                                    viewModel.prepareThread(quoted)
                                    appState.navigate("/feed/${quoted.id}")
                                },
                                onAuthorClick = { uid -> appState.navigate("/profile/$uid") },
                                onHeartClick = { if (appState.isAuthenticated) viewModel.toggleHeart(reply.id) else appState.requireAuth("heart replies") },
                                onReshareClick = { if (appState.isAuthenticated) viewModel.reshareMessage(reply.id) else appState.requireAuth("re-share replies") },
                                onQuoteClick = { if (appState.isAuthenticated) appState.openFeedComposer(ComposerMode.QUOTE, reply) else appState.requireAuth("quote replies") },
                                onReplyClick = {
                                    viewModel.prepareThread(reply)
                                    appState.navigate("/feed/${reply.id}")
                                },
                                onBookmarkClick = { if (appState.isAuthenticated) viewModel.toggleBookmark(reply.id) else appState.requireAuth("bookmark replies") },
                                onViewActivityClick = { appState.navigate("/feed/${reply.id}/activity") },
                                onCopyLinkClick = {
                                    ExternalLinkUtils.copyToClipboard(context, replyName, replyUrl)
                                    topBannerState?.showSuccess(resources.getString(R.string.feed_link_copied))
                                },
                                onEditClick = if (isOwnReply) { { appState.openFeedComposer(ComposerMode.EDIT, reply) } } else null,
                                onDeleteClick = if (isOwnReply || appState.isModerator) { { viewModel.requestDeleteMessage(reply) } } else null,
                                onShareClick = { appState.activeShareUrl = resources.getString(R.string.feed_share_reply_title, replyName) to replyUrl },
                                onReportClick = { if (appState.isAuthenticated) viewModel.openReportDialog(reply) else appState.requireAuth("report feed messages") },
                                onBlockUser = if (!isOwnReply && appState.isAuthenticated) { { uid, name -> pendingBlockTarget = uid to name } } else null,
                                onIssueTimeoutClick = if (!isOwnReply && canIssueTimeoutAgainst(appState.currentUser, replyAuthor)) {
                                    { target -> appState.activeIssueTimeoutTarget = target }
                                } else null,
                                onModerateUserClick = if (!isOwnReply && (appState.isModerator || appState.canEditCatalog || appState.canAdminister)) {
                                    { uid -> appState.navigate("/staff/users/$uid/moderation") }
                                } else null,
                            )
                        }

                        item(key = "replies_footer") {
                            PaginationFooter(
                                isLoadingMore = state.repliesPaged.isLoadingMore,
                                loadMoreError = state.repliesPaged.loadMoreError,
                                hasMore = state.repliesPaged.hasMore,
                                onRetry = { viewModel.loadMoreReplies() },
                                showEndReached = false,
                                modifier = Modifier.widthIn(max = 600.dp),
                            )
                        }
                    }
                }

                // Bottom anchor spacer so the focal post / last reply stays comfortably readable above the reply bar.
                item(key = "thread_bottom_spacer") {
                    Spacer(modifier = Modifier.height(140.dp))
                }
            }
        }

        // Fixed hybrid inline → fullscreen reply bar
        HorizontalDivider(color = colors.borderPrimary)
        if (appState.isAuthenticated) {
            ThreadInlineReplyBar(
                draft = state.replyDraft,
                selectionStart = state.replySelectionStart,
                selectionEnd = state.replySelectionEnd,
                isPosting = state.isPostingReply,
                error = state.replyError,
                onValueChange = { text, start, end -> viewModel.updateReplyDraft(text, start, end) },
                onSend = {
                    haptics.confirm()
                    viewModel.postInlineReply()
                },
                onExpand = { tab, openPoll ->
                    appState.openFeedComposer(
                        mode = ComposerMode.REPLY,
                        target = focal,
                        prefillText = state.replyDraft,
                        prefillSelectionStart = state.replySelectionStart,
                        prefillSelectionEnd = state.replySelectionEnd,
                        prefillIsNSFW = state.replyIsNSFW,
                        prefillIsSpoiler = state.replyIsSpoiler,
                        prefillExpressionTab = tab,
                        openPollEditor = openPoll,
                    )
                },
            )
        } else {
            Row(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .background(colors.bgSecondary)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.feed_reply_sign_in), color = colors.textSecondary, fontSize = 13.sp)
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.tint)
                        .clickable(role = Role.Button) { appState.navigate("/sign-in") }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.nav_sign_in).uppercase(currentAppLocale()),
                        color = colors.btnTintedText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }

    pendingBlockTarget?.let { (targetUserId, targetUsername) ->
        BlockUserConfirmationDialog(
            username = targetUsername,
            isBlocking = isBlockingUser,
            onDismiss = { pendingBlockTarget = null },
            onConfirm = {
                isBlockingUser = true
                scope.launch {
                    val err = viewModel.blockUser(targetUserId, targetUsername)
                    isBlockingUser = false
                    pendingBlockTarget = null
                    if (err == null) {
                        appState.blockedUserIds[targetUserId] = true
                        topBannerState?.showSuccess(resources.getString(R.string.block_user_success, targetUsername))
                    } else {
                        topBannerState?.showError(err)
                    }
                }
            },
        )
    }

    state.reportingMessage?.let { target ->
        val authorName = target.relationships.users.data.firstOrNull()?.attributes?.username ?: "User"
        ReportReviewModal(
            authorDisplayName = authorName,
            title = stringResource(R.string.feed_report_title),
            reasons = FeedReportReasons,
            onDismiss = { viewModel.dismissReportDialog() },
            onSubmit = { reason, details -> viewModel.submitReport(target.id, reason, details) },
        )
    }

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
private fun ThreadInlineReplyBar(
    draft: String,
    selectionStart: Int,
    selectionEnd: Int,
    isPosting: Boolean,
    error: String?,
    onValueChange: (text: String, selStart: Int, selEnd: Int) -> Unit,
    onSend: () -> Unit,
    onExpand: (ExpressionTab?, openPoll: Boolean) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val tfv = TextFieldValue(
        text = draft,
        selection = TextRange(
            selectionStart.coerceIn(0, draft.length),
            selectionEnd.coerceIn(0, draft.length),
        ),
    )
    val canSend = draft.isNotBlank() && !isPosting

    Column(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .background(colors.bgSecondary)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (!error.isNullOrBlank()) {
            Text(text = error, color = colors.dangerRed, fontSize = 12.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.bgPrimary)
                    .border(1.dp, colors.borderPrimary, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = stringResource(R.string.feed_reply_placeholder),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                    )
                }
                BasicTextField(
                    value = tfv,
                    onValueChange = { next ->
                        onValueChange(next.text, next.selection.start, next.selection.end)
                    },
                    textStyle = TextStyle(color = colors.textPrimary, fontSize = 14.sp, lineHeight = 20.sp),
                    cursorBrush = SolidColor(colors.tint),
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (canSend) colors.tint else colors.bgTertiary)
                    .clickable(enabled = canSend, role = Role.Button, onClick = onSend),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.action_reply),
                    tint = if (canSend) colors.btnTintedText else colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.Outlined.Mood, stringResource(R.string.feed_composer_tab_emoji)) { onExpand(ExpressionTab.Emoji, false) }
                IconAction(Icons.Outlined.GifBox, stringResource(R.string.feed_composer_tab_gifs)) { onExpand(ExpressionTab.Gifs, false) }
                IconAction(Icons.Outlined.Poll, stringResource(R.string.feed_poll_add)) { onExpand(null, true) }
            }
            IconAction(Icons.Outlined.OpenInFull, stringResource(R.string.feed_thread_expand_composer)) { onExpand(null, false) }
        }
    }
}

@Composable
private fun IconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun FeedThreadPlaceholder(error: String?, onRetry: () -> Unit) {
    val colors = LocalKurozoraColors.current
    if (error == null) {
        Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
            repeat(3) { FeedSkeletonCard() }
        }
    } else {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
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

private fun formatFullThreadTimestamp(epochSeconds: Long): String {
    if (epochSeconds <= 0L) return ""
    return runCatching {
        val zoned = Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault())
        zoned.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
    }.getOrDefault("")
}
