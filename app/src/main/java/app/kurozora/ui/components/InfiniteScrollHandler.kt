package app.kurozora.ui.components

import app.kurozora.ui.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Reusable infinite-scroll trigger for a single-level [LazyListState].
 *
 * Uses [snapshotFlow] with [distinctUntilChanged] to fire [onLoadMore] once whenever the last
 * visible item reaches within [buffer] items of the end, strictly guarded against concurrent loads.
 */
@Composable
fun InfiniteListScrollHandler(
    listState: LazyListState,
    hasMore: Boolean,
    isLoadingMore: Boolean,
    isInitialLoading: Boolean,
    buffer: Int = 4,
    onLoadMore: () -> Unit,
) {
    val latestOnLoadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(listState, hasMore, isLoadingMore, isInitialLoading, buffer) {
        if (!hasMore || isLoadingMore || isInitialLoading) return@LaunchedEffect
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            totalItems > 0 && lastVisible >= (totalItems - 1 - buffer).coerceAtLeast(0)
        }
            .distinctUntilChanged()
            .collect { shouldLoad ->
                if (shouldLoad) {
                    latestOnLoadMore()
                }
            }
    }
}

/**
 * Reusable infinite-scroll trigger for a single-level [LazyGridState].
 *
 * Uses [snapshotFlow] with [distinctUntilChanged] to fire [onLoadMore] once whenever the last
 * visible grid cell reaches within [buffer] items of the end, strictly guarded against concurrent loads.
 */
@Composable
fun InfiniteGridScrollHandler(
    gridState: LazyGridState,
    hasMore: Boolean,
    isLoadingMore: Boolean,
    isInitialLoading: Boolean,
    buffer: Int = 6,
    onLoadMore: () -> Unit,
) {
    val latestOnLoadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(gridState, hasMore, isLoadingMore, isInitialLoading, buffer) {
        if (!hasMore || isLoadingMore || isInitialLoading) return@LaunchedEffect
        snapshotFlow {
            val layoutInfo = gridState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            totalItems > 0 && lastVisible >= (totalItems - 1 - buffer).coerceAtLeast(0)
        }
            .distinctUntilChanged()
            .collect { shouldLoad ->
                if (shouldLoad) {
                    latestOnLoadMore()
                }
            }
    }
}

/**
 * Compact footer rendered at the bottom of paginated lists and grids:
 * - Shows a compact progress indicator while fetching the next page.
 * - Shows an inline error message + Retry button if a page fetch fails.
 * - Optionally displays an end-of-list caption when all pages have been loaded.
 */
@Composable
fun PaginationFooter(
    isLoadingMore: Boolean,
    loadMoreError: String?,
    hasMore: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    showEndReached: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    when {
        isLoadingMore -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    color = colors.tint,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.common_loading_more),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 10.dp)
                )
            }
        }
        loadMoreError != null -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .clip(KurozoraDimens.ShapeXl)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = loadMoreError,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.tint)
                        .clickable(onClick = onRetry)
                        .padding(horizontal = 16.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_retry),
                        color = colors.btnTintedText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        !hasMore && showEndReached -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.common_end_of_list),
                    color = colors.textSecondary.copy(alpha = 0.7f),
                    fontSize = 12.sp
                )
            }
        }
    }
}
