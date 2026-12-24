package app.kurozora.ui.screens.notification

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.kurozora.core.util.categoryLabel
import app.kurozora.core.util.formatRelativeOrMediumDate
import app.kurozora.core.util.isReadUi
import app.kurozora.core.util.localizedCategoryLabel
import app.kurozora.core.util.targetRoute
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteListScrollHandler
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.ShimmerCard
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.models.user.notification.UserNotification

/**
 * `NotificationScreen` (`/notifications`) rendering direct SDK `UserNotification` models
 * with cursor pagination, Read/Unread toggle, Mark All Read, single & batch Delete, Clear All,
 * and live `appState.unreadNotificationsCount` badge sync.
 */
@Composable
fun NotificationScreen(
    appState: KurozoraAppState,
    viewModel: NotificationViewModel = kurozoraViewModel()
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()
    val paged = state.paged

    LaunchedEffect(appState.isAuthenticated) {
        if (appState.isAuthenticated) {
            viewModel.fetchNotifications()
        }
    }

    // Reload the open list when a notification arrives, or is read/deleted on another device.
    val revisionAtEntry = remember { appState.notificationsRevision }
    LaunchedEffect(appState.notificationsRevision) {
        if (appState.notificationsRevision != revisionAtEntry && appState.isAuthenticated) {
            viewModel.reloadAfterRealtimeChange()
        }
    }

    LaunchedEffect(state.unreadCount, appState.isAuthenticated) {
        if (appState.isAuthenticated) {
            appState.unreadNotificationsCount = state.unreadCount
        }
    }

    InfiniteListScrollHandler(
        listState = listState,
        hasMore = paged.hasMore,
        isLoadingMore = paged.isLoadingMore,
        isInitialLoading = paged.isLoading,
        onLoadMore = { viewModel.loadMore() }
    )

    val targets = state.selectedIds.ifEmpty { state.notifications.map { it.id }.toSet() }
    val anyUnreadInSelection = state.notifications.any { it.id in targets && !it.isReadUi }

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        enabled = appState.isAuthenticated,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize()
        ) {
        item(key = "notif_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.notifications_title),
                                color = colors.textPrimary,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (state.isSelectMode) {
                                Text(
                                    text = if (state.selectedIds.isEmpty()) stringResource(R.string.notifications_title) else "${state.selectedIds.size}",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp
                                )
                            } else if (appState.isAuthenticated && state.unreadCount > 0) {
                                Text(
                                    text = pluralStringResource(R.plurals.plural_unread_notifications, state.unreadCount, state.unreadCount),
                                    color = colors.tint,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (appState.isAuthenticated && state.notifications.isNotEmpty() && state.isSelectMode) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.notifications_cancel_select),
                                tint = colors.textSecondary,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clickable { viewModel.exitSelectMode() }
                            )
                        } else if (appState.isAuthenticated && !state.isSelectMode) {
                            // Weekly digest entry, like the iOS app's sparkles button in Notifications.
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeMd)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                    .clickable { appState.navigate("/digest") }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = colors.tint, modifier = Modifier.size(14.dp))
                                Text(stringResource(R.string.digest_title), color = colors.tint, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }

                    if (appState.isAuthenticated && state.notifications.isNotEmpty()) {
                        if (!state.isSelectMode) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (state.unreadCount > 0) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(KurozoraDimens.ShapeMd)
                                            .background(colors.bgSecondary)
                                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                            .clickable { viewModel.markAllRead() }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.DoneAll, contentDescription = null, tint = colors.tint, modifier = Modifier.size(14.dp))
                                        Text(stringResource(R.string.notifications_mark_all_read), color = colors.tint, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(KurozoraDimens.ShapeMd)
                                        .background(colors.bgSecondary)
                                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                        .clickable { viewModel.toggleSelectMode() }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(stringResource(R.string.action_select), color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                Box(
                                    modifier = Modifier
                                        .clip(KurozoraDimens.ShapeMd)
                                        .border(1.dp, colors.dangerRed.copy(alpha = 0.5f), KurozoraDimens.ShapeMd)
                                        .clickable { viewModel.requestClearAll() }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(stringResource(R.string.notifications_clear_all), color = colors.dangerRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (state.selectedIds.size == state.notifications.size) stringResource(R.string.action_deselect_all) else stringResource(R.string.action_select_all),
                                    color = colors.tint,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { viewModel.selectAll() }
                                )
                                Text(
                                    text = if (anyUnreadInSelection) stringResource(R.string.notifications_mark_read) else stringResource(R.string.notifications_mark_unread),
                                    color = if (state.selectedIds.isNotEmpty()) colors.tint else colors.tint.copy(alpha = 0.45f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable(enabled = state.selectedIds.isNotEmpty()) {
                                        viewModel.toggleSelectedReadStatus()
                                    }
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = stringResource(R.string.action_delete),
                                    color = if (state.selectedIds.isNotEmpty()) colors.dangerRed else colors.dangerRed.copy(alpha = 0.45f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable(enabled = state.selectedIds.isNotEmpty()) {
                                        viewModel.requestDeleteSelected()
                                    }
                                )
                            }
                        }
                    }
                }

                state.actionBanner?.let { banner ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.successGreen.copy(alpha = 0.14f))
                            .border(1.dp, colors.successGreen.copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(banner, color = colors.successGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_dismiss),
                            tint = colors.successGreen,
                            modifier = Modifier.size(16.dp).clickable { viewModel.clearBanners() }
                        )
                    }
                }

                state.actionError?.let { err ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.dangerRed.copy(alpha = 0.14f))
                            .border(1.dp, colors.dangerRed.copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(err, color = colors.dangerRed, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_dismiss),
                            tint = colors.dangerRed,
                            modifier = Modifier.size(16.dp).clickable { viewModel.clearBanners() }
                        )
                    }
                }
            }
        }

        when {
            !appState.isAuthenticated -> {
                item(key = "notif_guest") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .clip(KurozoraDimens.ShapeXl)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = colors.tint, modifier = Modifier.size(32.dp))
                        Text(stringResource(R.string.notifications_guest_title), color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = stringResource(R.string.notifications_guest_desc),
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
                            Text(stringResource(R.string.nav_sign_in).uppercase(), color = colors.btnTintedText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            paged.isLoading && paged.items.isEmpty() -> {
                item(key = "notif_loading") {
                    Box(modifier = Modifier.padding(horizontal = 20.dp)) { ShimmerCard() }
                }
            }
            paged.error != null && paged.items.isEmpty() -> {
                item(key = "notif_error") {
                    ErrorState(
                        message = paged.error.orEmpty(),
                        onRetry = { viewModel.fetchNotifications(forceRefresh = true) }
                    )
                }
            }
            paged.items.isEmpty() -> {
                item(key = "notif_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(34.dp))
                        Text(stringResource(R.string.notifications_empty_title), color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.notifications_empty), color = colors.textSecondary, fontSize = 13.sp)
                    }
                }
            }
            else -> {
                itemsIndexed(
                    items = paged.items,
                    key = { index, item -> "notif_${item.id}_$index" }
                ) { index, item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .background(colors.bgSecondary)
                    ) {
                        NotificationRow(
                            item = item,
                            isSelectMode = state.isSelectMode,
                            isSelected = item.id in state.selectedIds,
                            onClick = {
                                if (state.isSelectMode) {
                                    viewModel.toggleItemSelection(item.id)
                                } else {
                                    viewModel.markItemRead(item.id)
                                    appState.navigate(item.targetRoute)
                                }
                            },
                            onToggleRead = { viewModel.toggleNotificationRead(item.id) },
                            onDelete = { viewModel.deleteNotification(item.id) },
                        )
                        if (index < paged.items.lastIndex) {
                            HorizontalDivider(color = colors.borderPrimary)
                        }
                    }
                }

                item(key = "notif_pagination_footer") {
                    PaginationFooter(
                        isLoadingMore = paged.isLoadingMore,
                        loadMoreError = paged.loadMoreError,
                        hasMore = paged.hasMore,
                        onRetry = { viewModel.loadMore() },
                        showEndReached = paged.items.isNotEmpty()
                    )
                }
            }
        }

        item(key = "notif_footer") {
            KurozoraGlobalFooter(
                onNavigate = { appState.navigate(it) }
            )
            Spacer(modifier = Modifier.height(80.dp))
        }
        }
    }

    if (state.isDeleteConfirmOpen) {
        NotificationConfirmDialog(
            title = stringResource(R.string.notifications_delete_confirm_title),
            message = stringResource(R.string.notifications_delete_confirm_msg, state.selectedIds.size),
            confirmLabel = stringResource(R.string.action_delete).uppercase(),
            onDismiss = { viewModel.dismissDeleteConfirm() },
            onConfirm = { viewModel.confirmDeleteSelected() }
        )
    }

    if (state.isClearAllConfirmOpen) {
        NotificationConfirmDialog(
            title = stringResource(R.string.notifications_clear_confirm_title),
            message = stringResource(R.string.notifications_clear_confirm_msg),
            confirmLabel = stringResource(R.string.notifications_clear_all).uppercase(),
            onDismiss = { viewModel.dismissClearAll() },
            onConfirm = { viewModel.confirmClearAll() }
        )
    }
}

@Composable
private fun NotificationConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeXl)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(text = message, color = colors.textSecondary, fontSize = 13.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(R.string.action_cancel).uppercase(), color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.dangerRed)
                        .clickable(onClick = onConfirm)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(confirmLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(
    item: UserNotification,
    isSelectMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onToggleRead: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val categoryKey = item.categoryLabel
    val categoryLabel = item.localizedCategoryLabel()
    val (badgeIcon, badgeBg) = when (categoryKey) {
        "NEW SESSION" -> Icons.Default.History to Color(0xFF3B82F6)
        "NEW FOLLOWER" -> Icons.Default.PersonAdd to Color(0xFF10B981)
        "NEW EPISODE" -> Icons.Default.Tv to Color(0xFFFF9300)
        "CONTRIBUTIONS" -> Icons.Default.Verified to Color(0xFFF97316)
        "MODERATION" -> Icons.Default.Gavel to Color(0xFFEF4444)
        else -> Icons.Default.Notifications to Color(0xFF6366F1)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (isSelectMode) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(16.dp)
                    .clip(KurozoraDimens.ShapeMd)
                    .background(if (isSelected) colors.tint else Color.White)
                    .border(1.dp, if (isSelected) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeMd),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = colors.btnTintedText, modifier = Modifier.size(12.dp))
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .padding(top = 9.dp)
                    .size(8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (!item.isReadUi) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.tint)
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(KurozoraDimens.ShapeMd)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(badgeIcon, contentDescription = categoryLabel, tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                    Text(
                        text = categoryLabel,
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item.attributes.createdAt?.let { date ->
                        Text(formatRelativeOrMediumDate(date), color = colors.textSecondary, fontSize = 11.sp)
                    }
                    if (!isSelectMode) {
                        Icon(
                            imageVector = if (item.isReadUi) Icons.Default.MarkEmailUnread else Icons.Default.MarkEmailRead,
                            contentDescription = if (item.isReadUi) stringResource(R.string.notifications_mark_as_unread) else stringResource(R.string.notifications_mark_as_read),
                            tint = colors.textSecondary,
                            modifier = Modifier
                                .size(17.dp)
                                .clickable { onToggleRead() }
                        )
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.notifications_delete_item),
                            tint = colors.dangerRed.copy(alpha = 0.85f),
                            modifier = Modifier
                                .size(17.dp)
                                .clickable { onDelete() }
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(15.dp))
                }
            }

            Text(
                text = item.attributes.description,
                color = if (item.isReadUi) colors.textSecondary else colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = if (item.isReadUi) FontWeight.Normal else FontWeight.Medium,
                lineHeight = 18.sp,
                modifier = Modifier.padding(start = 32.dp)
            )
        }
    }
}
