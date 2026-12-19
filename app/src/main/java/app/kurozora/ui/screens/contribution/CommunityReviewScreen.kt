package app.kurozora.ui.screens.contribution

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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import app.kurozora.ui.screens.contribution.components.ContributionChangeDiffView
import app.kurozora.ui.screens.contribution.components.ContributionEmptyCard
import app.kurozora.ui.screens.contribution.components.ContributionTopBar
import app.kurozora.ui.screens.contribution.components.ReasonPromptDialog
import app.kurozora.ui.screens.contribution.components.SourceLineRow
import app.kurozora.ui.screens.contribution.components.entryKindDetailRoute
import app.kurozora.ui.screens.contribution.components.formatContributionEpoch
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.models.contribution.Contribution

@Composable
fun CommunityReviewScreen(
    appState: KurozoraAppState,
    routeSessionId: String? = null,
    viewModel: CommunityReviewViewModel = kurozoraViewModel(key = "community_review_${appState.currentUserId}"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(appState.isAuthenticated, routeSessionId) {
        if (appState.isAuthenticated) {
            viewModel.load(silent = true)
        }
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
    ) {
        ContributionTopBar(
            title = stringResource(R.string.contrib_community_review_title),
            subtitle = stringResource(R.string.contrib_community_review_hint),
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
                item(key = "community_review_top_spacer") {
                    Spacer(modifier = Modifier.height(4.dp))
                }

                when {
                    state.paged.isLoading && state.paged.items.isEmpty() -> {
                        items(4) {
                            ShimmerCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .padding(horizontal = 16.dp),
                            )
                        }
                    }
                    state.paged.error != null && state.paged.items.isEmpty() -> {
                        item(key = "cr_error") {
                            ErrorState(
                                message = state.paged.error.orEmpty(),
                                onRetry = { viewModel.load(forceRefresh = true) },
                            )
                        }
                    }
                    state.paged.items.isEmpty() -> {
                        item(key = "cr_empty") {
                            ContributionEmptyCard(
                                title = stringResource(R.string.contrib_community_empty_title),
                                subtitle = stringResource(R.string.contrib_community_empty_subtitle),
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(
                            items = state.paged.items,
                            key = { index, item -> "${item.id}_$index" },
                        ) { _, contribution ->
                            CommunityReviewCard(
                                contribution = contribution,
                                votingIds = state.votingChangeIds,
                                onOpenEntry = { appState.navigate(it) },
                                onApprove = { changeId -> viewModel.vote(changeId, isApproved = true) },
                                onReject = { changeId -> viewModel.openRejectPrompt(changeId) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        item(key = "cr_footer") {
                            PaginationFooter(
                                isLoadingMore = state.paged.isLoadingMore,
                                loadMoreError = state.paged.loadMoreError,
                                hasMore = state.paged.hasMore,
                                onRetry = { viewModel.loadMore() },
                            )
                        }
                    }
                }

                item(key = "community_review_bottom_spacer") {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    val rejectChangeId = state.pendingRejectChangeId
    if (rejectChangeId != null) {
        ReasonPromptDialog(
            title = stringResource(R.string.contrib_reject_title),
            message = stringResource(R.string.contrib_reject_optional_message),
            placeholder = stringResource(R.string.contrib_reject_placeholder),
            confirmLabel = stringResource(R.string.contrib_action_reject),
            isRequired = false,
            isDestructive = true,
            isSubmitting = rejectChangeId in state.votingChangeIds,
            onDismiss = { viewModel.dismissRejectPrompt() },
            onConfirm = { note ->
                viewModel.vote(
                    changeId = rejectChangeId,
                    isApproved = false,
                    note = note.ifBlank { null },
                )
            },
        )
    }
}

@Composable
private fun CommunityReviewCard(
    contribution: Contribution,
    votingIds: Set<String>,
    onOpenEntry: (String) -> Unit,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val attrs = contribution.attributes
    val detailRoute = entryKindDetailRoute(attrs.entryKind, attrs.entryID)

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
            val dateText = formatContributionEpoch(attrs.createdAt)
            if (dateText.isNotBlank()) {
                Text(text = dateText, color = colors.textSecondary, fontSize = 11.sp)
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
            val isVoting = change.id in votingIds
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = change.name.ifBlank { change.field },
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                ContributionChangeDiffView(
                    oldValue = change.currentValue ?: change.oldValue,
                    newValue = change.newValue,
                    oldImageURLs = change.oldImageURLs,
                    newImageURLs = change.newImageURLs,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { onReject(change.id) },
                        enabled = !isVoting,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = stringResource(R.string.contrib_action_reject),
                            color = Color(0xFFEF4444),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Button(
                        onClick = { onApprove(change.id) },
                        enabled = !isVoting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF22C55E),
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        if (isVoting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = stringResource(R.string.contrib_action_approve),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}
