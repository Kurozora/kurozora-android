package app.kurozora.ui.screens.contribution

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.util.ExternalLinkUtils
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
import app.kurozora.ui.screens.contribution.components.SourceLineRow
import app.kurozora.ui.screens.contribution.components.entryKindDetailRoute
import app.kurozora.ui.screens.contribution.components.formatContributionEpoch
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.ContributionChangeStatus
import kurozorakit.data.enums.ContributorTier
import kurozorakit.data.models.contribution.Contribution
import kurozorakit.data.models.contribution.ContributorProgress

@Composable
fun MyContributionsScreen(
    appState: KurozoraAppState,
    routeSessionId: String? = null,
    viewModel: MyContributionsViewModel = kurozoraViewModel(key = "my_contributions_${appState.currentUserId}"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()
    val includeProgress = !appState.canEditCatalog

    LaunchedEffect(appState.isAuthenticated, includeProgress, routeSessionId) {
        if (appState.isAuthenticated) {
            viewModel.load(includeProgress = includeProgress, silent = true)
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
            title = stringResource(R.string.contrib_your_contributions_title),
            onBack = { appState.navigateBack() },
        )
        HorizontalDivider(color = colors.borderPrimary)

        KurozoraPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.load(includeProgress = includeProgress, forceRefresh = true) },
            enabled = appState.isAuthenticated,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "my_contrib_top_anchor") {
                    Spacer(modifier = Modifier.height(2.dp))
                }
                val progress = state.progress
                if (includeProgress && progress != null) {
                    item(key = "contributor_progress_card") {
                        ContributorProgressCard(
                            progress = progress,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp),
                        )
                    }
                }

                when {
                    state.paged.isLoading && state.paged.items.isEmpty() -> {
                        items(4) { idx ->
                            ShimmerCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp)
                                    .padding(horizontal = 16.dp),
                            )
                        }
                    }
                    state.paged.error != null && state.paged.items.isEmpty() -> {
                        item(key = "my_contrib_error") {
                            ErrorState(
                                message = state.paged.error.orEmpty(),
                                onRetry = { viewModel.load(includeProgress = includeProgress, forceRefresh = true) },
                            )
                        }
                    }
                    state.paged.items.isEmpty() -> {
                        item(key = "my_contrib_empty") {
                            ContributionEmptyCard(
                                title = stringResource(R.string.contrib_empty_mine_title),
                                subtitle = stringResource(R.string.contrib_empty_mine_subtitle),
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(
                            items = state.paged.items,
                            key = { index, item -> "${item.id}_$index" },
                        ) { _, contribution ->
                            MyContributionCard(
                                contribution = contribution,
                                withdrawnIds = state.withdrawnChangeIds,
                                withdrawingIds = state.withdrawingChangeIds,
                                onOpenEntry = { route -> appState.navigate(route) },
                                onWithdraw = { changeId -> viewModel.withdrawChange(changeId) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        item(key = "my_contrib_footer") {
                            PaginationFooter(
                                isLoadingMore = state.paged.isLoadingMore,
                                loadMoreError = state.paged.loadMoreError,
                                hasMore = state.paged.hasMore,
                                onRetry = { viewModel.loadMore() },
                            )
                        }
                    }
                }

                item(key = "my_contrib_bottom_spacer") {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun ContributorProgressCard(
    progress: ContributorProgress,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val (tierBadgeNumber, tierAccent) = when (progress.tier) {
        ContributorTier.NEWCOMER -> "1" to Color(0xFF94A3B8)
        ContributorTier.CONTRIBUTOR -> "2" to Color(0xFFF59E0B)
        ContributorTier.TRUSTED -> "3" to Color(0xFF22C55E)
    }
    val currentTierSpec = progress.tiers.firstOrNull { it.tier == progress.tier }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tierAccent.copy(alpha = 0.18f))
                    .border(1.5.dp, tierAccent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = tierBadgeNumber,
                    color = tierAccent,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentTierSpec?.name ?: progress.tier.name,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
                if (!currentTierSpec?.summary.isNullOrBlank()) {
                    Text(
                        text = currentTierSpec?.summary.orEmpty(),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        if (!progress.nextStep.isNullOrBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { progress.progress.toFloat().coerceIn(0f, 1f) },
                    color = colors.tint,
                    trackColor = colors.borderPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                )
                Text(
                    text = progress.nextStep.orEmpty(),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                )
            }
        }

        if (progress.tiers.isNotEmpty()) {
            HorizontalDivider(color = colors.borderPrimary)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                progress.tiers.forEach { tier ->
                    val isCurrent = tier.tier == progress.tier
                    val isDone = tier.tier.rawValue < progress.tier.rawValue
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (isCurrent || isDone) Icons.Default.CheckCircle else Icons.Default.Lock,
                            contentDescription = null,
                            tint = when {
                                isCurrent -> colors.tint
                                isDone -> Color(0xFF22C55E)
                                else -> colors.textSecondary
                            },
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(16.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tier.name,
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                )
                                when {
                                    isCurrent -> Text(
                                        text = stringResource(R.string.contrib_tier_current),
                                        color = colors.tint,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    isDone -> Text(
                                        text = stringResource(R.string.contrib_tier_done),
                                        color = Color(0xFF22C55E),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            val body = listOfNotNull(tier.requirement, tier.summary)
                                .filter { it.isNotBlank() }
                                .joinToString(" ")
                            if (body.isNotBlank()) {
                                Text(
                                    text = body,
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (progress.guideURL.isNotBlank()) {
            HorizontalDivider(color = colors.borderPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        AndroidAppIconManager.suppressNextBackgroundApply()
                        ExternalLinkUtils.openExternalUrl(context, progress.guideURL)
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.contrib_how_contributing_works),
                    color = colors.tint,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun MyContributionCard(
    contribution: Contribution,
    withdrawnIds: Set<String>,
    withdrawingIds: Set<String>,
    onOpenEntry: (String) -> Unit,
    onWithdraw: (String) -> Unit,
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
                .then(
                    if (detailRoute != null) Modifier.clickable { onOpenEntry(detailRoute) } else Modifier,
                ),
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
                Text(
                    text = dateText,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                )
            }
        }

        if (!attrs.note.isNullOrBlank()) {
            Text(
                text = attrs.note.orEmpty(),
                color = colors.textSecondary,
                fontSize = 12.sp,
            )
        }

        if (!attrs.sourceURL.isNullOrBlank()) {
            SourceLineRow(sourceURL = attrs.sourceURL, sourceKind = attrs.sourceKind)
        }

        attrs.changes.forEachIndexed { idx, change ->
            if (idx > 0) HorizontalDivider(color = colors.borderPrimary)
            val isWithdrawn = change.id in withdrawnIds
            val isWithdrawing = change.id in withdrawingIds
            val canWithdraw = !isWithdrawn && change.status == ContributionChangeStatus.PENDING

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        text = ChangeStatusLabel(change = change, isLocallyWithdrawn = isWithdrawn),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                ContributionChangeDiffView(
                    oldValue = change.oldValue,
                    newValue = change.newValue,
                    oldImageURLs = change.oldImageURLs,
                    newImageURLs = change.newImageURLs,
                )

                if (!change.reviewNote.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.contrib_reason_fmt, change.reviewNote.orEmpty()),
                        color = Color(0xFFEF4444),
                        fontSize = 12.sp,
                    )
                }

                if (canWithdraw) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = { onWithdraw(change.id) },
                            enabled = !isWithdrawing,
                        ) {
                            if (isWithdrawing) {
                                CircularProgressIndicator(
                                    color = Color(0xFFEF4444),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = null,
                                    tint = Color(0xFFEF4444),
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(
                                    text = stringResource(R.string.contrib_action_withdraw),
                                    color = Color(0xFFEF4444),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
