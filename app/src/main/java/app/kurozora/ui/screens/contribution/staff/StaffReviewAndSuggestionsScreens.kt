package app.kurozora.ui.screens.contribution.staff

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteListScrollHandler
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.ShimmerCard
import app.kurozora.ui.screens.contribution.components.ChangeStatusLabel
import app.kurozora.ui.screens.contribution.components.ContributionChangeDiffView
import app.kurozora.ui.screens.contribution.components.ContributionEmptyCard
import app.kurozora.ui.screens.contribution.components.ContributionTopBar
import app.kurozora.ui.screens.contribution.components.ReasonPromptDialog
import app.kurozora.ui.screens.contribution.components.SourceLineRow
import app.kurozora.ui.screens.contribution.components.entryKindDetailRoute
import app.kurozora.ui.screens.contribution.components.formatContributionEpoch
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.ContributionChangeStatus
import kurozorakit.data.enums.ContributionEntryKind
import kurozorakit.data.models.contribution.Contribution
import kurozorakit.data.models.contribution.Suggestion

@Composable
fun StaffReviewQueueScreen(
    appState: KurozoraAppState,
    routeSessionId: String? = null,
    viewModel: StaffReviewViewModel = kurozoraViewModel(key = "staff_review_${appState.currentUserId}"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(appState.isAuthenticated, routeSessionId) {
        if (appState.isAuthenticated) viewModel.load(silent = true)
    }

    InfiniteListScrollHandler(
        listState = listState,
        hasMore = state.paged.hasMore,
        isLoadingMore = state.paged.isLoadingMore,
        isInitialLoading = state.paged.isLoading,
        onLoadMore = { viewModel.loadMore() },
    )

    Column(modifier = Modifier.fillMaxSize().background(colors.bgPrimary)) {
        ContributionTopBar(
            title = stringResource(R.string.contrib_staff_review_title),
            onBack = { appState.navigateBack() },
        )
        HorizontalDivider(color = colors.borderPrimary)

        KurozoraPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.load(forceRefresh = true) },
            enabled = appState.isAuthenticated,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "sr_top") { Spacer(modifier = Modifier.height(4.dp)) }
                when {
                    state.paged.isLoading && state.paged.items.isEmpty() -> {
                        items(4) { ShimmerCard(modifier = Modifier.fillMaxWidth().height(160.dp).padding(horizontal = 16.dp)) }
                    }
                    state.paged.error != null && state.paged.items.isEmpty() -> {
                        item(key = "sr_err") {
                            ErrorState(message = state.paged.error.orEmpty(), onRetry = { viewModel.load(forceRefresh = true) })
                        }
                    }
                    state.paged.items.isEmpty() -> {
                        item(key = "sr_empty") {
                            ContributionEmptyCard(
                                title = stringResource(R.string.contrib_staff_review_empty_title),
                                subtitle = stringResource(R.string.contrib_staff_review_empty_subtitle),
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(state.paged.items, key = { i, item -> "${item.id}_$i" }) { _, contrib ->
                            StaffReviewCard(
                                contribution = contrib,
                                isBusy = contrib.id in state.busyIds,
                                handledChangeIds = state.handledChangeIds,
                                onOpenEntry = { appState.navigate(it) },
                                onOpenAuthor = { appState.navigate("/profile/$it") },
                                onApprove = { ids ->
                                    viewModel.approve(contrib.id, ids) {
                                        appState.notifyCatalogMutated(contrib.attributes.entryKind, contrib.attributes.entryID)
                                    }
                                },
                                onReject = { ids -> viewModel.openRejectPrompt(contrib.id, ids) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        item(key = "sr_footer") {
                            PaginationFooter(
                                isLoadingMore = state.paged.isLoadingMore,
                                loadMoreError = state.paged.loadMoreError,
                                hasMore = state.paged.hasMore,
                                onRetry = { viewModel.loadMore() },
                            )
                        }
                    }
                }
                item(key = "sr_bottom") { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }

    if (state.pendingReject != null) {
        ReasonPromptDialog(
            title = stringResource(R.string.contrib_reject_title),
            message = stringResource(R.string.contrib_staff_reject_message),
            placeholder = stringResource(R.string.contrib_reject_placeholder),
            confirmLabel = stringResource(R.string.contrib_action_reject),
            isRequired = true,
            isDestructive = true,
            onDismiss = { viewModel.dismissDialogs() },
            onConfirm = { note -> viewModel.confirmReject(note) },
        )
    }

    val conflict = state.pendingConflictConfirm
    if (conflict != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDialogs() },
            containerColor = colors.bgSecondary,
            title = { Text(stringResource(R.string.contrib_conflict_replace_title), color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = conflict.message?.takeIf { it.isNotBlank() } ?: stringResource(R.string.contrib_conflict_replace_message),
                    color = colors.textSecondary,
                )
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDialogs() }) {
                    Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.approve(conflict.contributionId, conflict.changeIds, isConflictConfirmed = true) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.tint, contentColor = Color.White),
                ) {
                    Text(stringResource(R.string.contrib_action_replace), fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun StaffReviewCard(
    contribution: Contribution,
    isBusy: Boolean,
    handledChangeIds: Set<String>,
    onOpenEntry: (String) -> Unit,
    onOpenAuthor: (String) -> Unit,
    onApprove: (List<Int>) -> Unit,
    onReject: (List<Int>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val attrs = contribution.attributes
    val detailRoute = entryKindDetailRoute(attrs.entryKind, attrs.entryID)
    val author = contribution.relationships?.users?.data?.firstOrNull()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (detailRoute != null) Modifier.clickable { onOpenEntry(detailRoute) } else Modifier),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = attrs.entryName ?: stringResource(R.string.contrib_unknown_entry),
                color = if (detailRoute != null) colors.tint else colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatContributionEpoch(attrs.createdAt),
                color = colors.textSecondary,
                fontSize = 11.sp,
            )
        }

        if (author != null) {
            val record = attrs.authorRecord
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenAuthor(author.id) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = author.attributes.username.ifBlank { author.attributes.slug },
                    color = colors.tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (record != null) {
                    Text(
                        text = stringResource(
                            R.string.contrib_author_record_fmt,
                            record.acceptedCount,
                            record.rejectedOrRevertedCount,
                        ),
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                    )
                }
            }
        }

        if (!attrs.note.isNullOrBlank()) {
            Text(text = attrs.note.orEmpty(), color = colors.textSecondary, fontSize = 12.sp)
        }

        SourceLineRow(
            sourceURL = attrs.sourceURL,
            sourceKind = attrs.sourceKind,
            sourceRecord = attrs.sourceRecord,
        )

        attrs.changes.forEachIndexed { idx, change ->
            if (idx > 0) HorizontalDivider(color = colors.borderPrimary)
            val isHandled = change.id in handledChangeIds
            val isStale = change.currentValue != null && change.currentValue != change.oldValue

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = change.name.ifBlank { change.field },
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (isHandled) {
                        Text(
                            text = stringResource(R.string.contrib_status_done),
                            color = Color(0xFF22C55E),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                if (isStale) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(14.dp))
                        Text(
                            text = stringResource(R.string.contrib_stale_notice_fmt, change.oldValue.orEmpty()),
                            color = Color(0xFFF59E0B),
                            fontSize = 11.sp,
                        )
                    }
                }

                ContributionChangeDiffView(
                    oldValue = change.currentValue ?: change.oldValue,
                    newValue = change.newValue,
                    oldImageURLs = change.oldImageURLs,
                    newImageURLs = change.newImageURLs,
                )

                val votes = change.communityVotes
                if (votes != null && (votes.approvals > 0 || votes.rejections > 0)) {
                    Text(
                        text = stringResource(
                            R.string.contrib_community_votes_fmt,
                            votes.approvals,
                            votes.rejections,
                            votes.net / 100.0,
                        ),
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                    )
                }

                if (!isHandled && attrs.changes.size > 1) {
                    val intId = change.id.toIntOrNull()
                    if (intId != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onReject(listOf(intId)) }, enabled = !isBusy) {
                                Text(stringResource(R.string.contrib_action_reject), color = Color(0xFFEF4444), fontSize = 12.sp)
                            }
                            TextButton(onClick = { onApprove(listOf(intId)) }, enabled = !isBusy) {
                                Text(stringResource(R.string.contrib_action_approve), color = Color(0xFF22C55E), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = colors.borderPrimary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = { onReject(emptyList()) },
                enabled = !isBusy,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = if (attrs.changes.size > 1) stringResource(R.string.contrib_action_reject_all) else stringResource(R.string.contrib_action_reject),
                    color = Color(0xFFEF4444),
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Button(
                onClick = { onApprove(emptyList()) },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E), contentColor = Color.White),
                modifier = Modifier.weight(1f),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                } else {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = if (attrs.changes.size > 1) stringResource(R.string.contrib_action_approve_all) else stringResource(R.string.contrib_action_approve),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
fun ImporterSuggestionsScreen(
    appState: KurozoraAppState,
    routeSessionId: String? = null,
    viewModel: ImporterSuggestionsViewModel = kurozoraViewModel(key = "importer_suggestions_${appState.currentUserId}"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(appState.isAuthenticated, routeSessionId) {
        if (appState.isAuthenticated) viewModel.load(silent = true)
    }

    InfiniteListScrollHandler(
        listState = listState,
        hasMore = state.paged.hasMore,
        isLoadingMore = state.paged.isLoadingMore,
        isInitialLoading = state.paged.isLoading,
        onLoadMore = { viewModel.loadMore() },
    )

    Column(modifier = Modifier.fillMaxSize().background(colors.bgPrimary)) {
        ContributionTopBar(
            title = stringResource(R.string.contrib_suggestions_title),
            subtitle = stringResource(R.string.contrib_suggestions_subtitle),
            onBack = { appState.navigateBack() },
        )
        HorizontalDivider(color = colors.borderPrimary)

        KurozoraPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.load(forceRefresh = true) },
            enabled = appState.isAuthenticated,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "sug_top") { Spacer(modifier = Modifier.height(4.dp)) }
                when {
                    state.paged.isLoading && state.paged.items.isEmpty() -> {
                        items(4) { ShimmerCard(modifier = Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 16.dp)) }
                    }
                    state.paged.error != null && state.paged.items.isEmpty() -> {
                        item(key = "sug_err") {
                            ErrorState(message = state.paged.error.orEmpty(), onRetry = { viewModel.load(forceRefresh = true) })
                        }
                    }
                    state.paged.items.isEmpty() -> {
                        item(key = "sug_empty") {
                            ContributionEmptyCard(
                                title = stringResource(R.string.contrib_suggestions_empty_title),
                                subtitle = stringResource(R.string.contrib_suggestions_empty_subtitle),
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(state.paged.items, key = { i, item -> "${item.id}_$i" }) { _, sug ->
                            SuggestionCard(
                                suggestion = sug,
                                isBusy = sug.id in state.busyIds,
                                onAccept = { viewModel.accept(sug.id) },
                                onDismiss = { viewModel.dismiss(sug.id) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        item(key = "sug_footer") {
                            PaginationFooter(
                                isLoadingMore = state.paged.isLoadingMore,
                                loadMoreError = state.paged.loadMoreError,
                                hasMore = state.paged.hasMore,
                                onRetry = { viewModel.loadMore() },
                            )
                        }
                    }
                }
                item(key = "sug_bottom") { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun SuggestionCard(
    suggestion: Suggestion,
    isBusy: Boolean,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val attrs = suggestion.attributes
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = listOfNotNull(attrs.entryName, attrs.name.ifBlank { attrs.field }).joinToString(" · "),
            color = colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = attrs.importer,
            color = colors.textSecondary,
            fontSize = 12.sp,
        )
        ContributionChangeDiffView(
            oldValue = attrs.currentValue,
            newValue = attrs.suggestedValue,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(onClick = onDismiss, enabled = !isBusy, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.contrib_action_dismiss), color = colors.textSecondary)
            }
            Button(
                onClick = onAccept,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E), contentColor = Color.White),
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.contrib_action_accept), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun EntryHistoryScreen(
    appState: KurozoraAppState,
    kind: ContributionEntryKind,
    entryId: String,
    routeSessionId: String? = null,
    viewModel: EntryHistoryViewModel = kurozoraViewModel(key = "history_${kind.rawValue}_$entryId"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(kind, entryId, routeSessionId) {
        viewModel.load(kind, entryId, silent = true)
    }

    InfiniteListScrollHandler(
        listState = listState,
        hasMore = state.paged.hasMore,
        isLoadingMore = state.paged.isLoadingMore,
        isInitialLoading = state.paged.isLoading,
        onLoadMore = { viewModel.loadMore() },
    )

    Column(modifier = Modifier.fillMaxSize().background(colors.bgPrimary)) {
        ContributionTopBar(
            title = stringResource(R.string.contrib_history_title),
            onBack = { appState.navigateBack() },
        )
        HorizontalDivider(color = colors.borderPrimary)

        KurozoraPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.load(kind, entryId, forceRefresh = true) },
            enabled = true,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "hist_top") { Spacer(modifier = Modifier.height(4.dp)) }
                when {
                    state.paged.isLoading && state.paged.items.isEmpty() -> {
                        items(4) { ShimmerCard(modifier = Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 16.dp)) }
                    }
                    state.paged.error != null && state.paged.items.isEmpty() -> {
                        item(key = "hist_err") {
                            ErrorState(message = state.paged.error.orEmpty(), onRetry = { viewModel.load(kind, entryId, forceRefresh = true) })
                        }
                    }
                    state.paged.items.isEmpty() -> {
                        item(key = "hist_empty") {
                            ContributionEmptyCard(
                                title = stringResource(R.string.contrib_history_empty_title),
                                subtitle = stringResource(R.string.contrib_history_empty_subtitle),
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(state.paged.items, key = { i, item -> "${item.id}_$i" }) { _, contrib ->
                            val attrs = contrib.attributes
                            val author = contrib.relationships?.users?.data?.firstOrNull()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, RoundedCornerShape(14.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = listOfNotNull(
                                        author?.attributes?.username?.ifBlank { null } ?: attrs.importer,
                                        formatContributionEpoch(attrs.createdAt).ifBlank { null },
                                    ).joinToString(" · "),
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (!attrs.note.isNullOrBlank()) {
                                    Text(text = attrs.note.orEmpty(), color = colors.textSecondary, fontSize = 12.sp)
                                }
                                attrs.changes.forEachIndexed { idx, change ->
                                    if (idx > 0) HorizontalDivider(color = colors.borderPrimary)
                                    val isReverted = change.isReverted || change.id in state.revertedChangeIds
                                    val canRevert = change.status == ContributionChangeStatus.APPLIED && !isReverted
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = change.name.ifBlank { change.field },
                                            color = colors.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = ChangeStatusLabel(
                                                change = change.copy(isReverted = isReverted),
                                                isLocallyDone = change.id in state.revertedChangeIds,
                                            ),
                                            color = colors.textSecondary,
                                            fontSize = 11.sp,
                                        )
                                    }
                                    ContributionChangeDiffView(
                                        oldValue = change.oldValue,
                                        newValue = change.newValue,
                                        oldImageURLs = change.oldImageURLs,
                                        newImageURLs = change.newImageURLs,
                                    )
                                    if (canRevert) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            TextButton(
                                                onClick = { viewModel.openRevertPrompt(change.id) },
                                                enabled = change.id !in state.busyChangeIds,
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = Color(0xFFF97316), modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.size(4.dp))
                                                Text(stringResource(R.string.contrib_action_revert), color = Color(0xFFF97316), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "hist_footer") {
                            PaginationFooter(
                                isLoadingMore = state.paged.isLoadingMore,
                                loadMoreError = state.paged.loadMoreError,
                                hasMore = state.paged.hasMore,
                                onRetry = { viewModel.loadMore() },
                            )
                        }
                    }
                }
                item(key = "hist_bottom") { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }

    if (state.pendingRevertChangeId != null) {
        ReasonPromptDialog(
            title = stringResource(R.string.contrib_revert_title),
            message = stringResource(R.string.contrib_revert_message),
            placeholder = stringResource(R.string.contrib_revert_placeholder),
            confirmLabel = stringResource(R.string.contrib_action_revert),
            isRequired = true,
            isDestructive = true,
            onDismiss = { viewModel.dismissRevertPrompt() },
            onConfirm = { note ->
                viewModel.confirmRevert(note) {
                    appState.notifyCatalogMutated(kind, entryId)
                }
            },
        )
    }
}
