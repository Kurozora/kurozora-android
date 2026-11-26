package app.kurozora.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.theme.LocalKurozoraColors

sealed class ItemListViewMode {
    data class Grid(val columns: Int = 2) : ItemListViewMode()
    data object Horizontal : ItemListViewMode()
    data object Vertical : ItemListViewMode()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ItemList(
    items: List<T>,
    viewMode: ItemListViewMode = ItemListViewMode.Horizontal,
    modifier: Modifier = Modifier,
    itemSpacing: Dp = 12.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
    itemContent: @Composable (T) -> Unit,
    isLoadingMore: Boolean = false,
    emptyMessage: String = "No items found.",
) {
    val colors = LocalKurozoraColors.current
    if (items.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = emptyMessage,
                color = colors.textSecondary,
                fontSize = 14.sp
            )
        }
        return
    }

    when (viewMode) {
        ItemListViewMode.Horizontal -> {
            LazyRow(
                modifier = modifier.fillMaxWidth(),
                contentPadding = contentPadding,
                horizontalArrangement = Arrangement.spacedBy(itemSpacing)
            ) {
                items(items) { item ->
                    itemContent(item)
                }
                if (isLoadingMore) {
                    item {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(16.dp),
                            color = colors.tint
                        )
                    }
                }
            }
        }
        ItemListViewMode.Vertical, is ItemListViewMode.Grid -> {
            FlowRow(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                horizontalArrangement = Arrangement.spacedBy(itemSpacing),
                verticalArrangement = Arrangement.spacedBy(itemSpacing)
            ) {
                items.forEach { item ->
                    itemContent(item)
                }
            }
        }
    }
}
