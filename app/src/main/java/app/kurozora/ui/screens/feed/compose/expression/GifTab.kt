package app.kurozora.ui.screens.feed.compose.expression

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed as staggeredItemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.feed.gifs.FeedGif
import app.kurozora.core.feed.gifs.GifPicker
import app.kurozora.core.feed.gifs.GifPickerState
import app.kurozora.core.feed.gifs.GifSource
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage

/**
 * The GIF tab: search field (with clear button), Favorites + Trending GIFs + category tiles,
 * aspect-ratio-clamped staggered results grid, page 2+ retry footer, and provider attribution.
 */
@Composable
internal fun GifTab(
    picker: GifPicker,
    onPick: (FeedGif) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by picker.state.collectAsState()
    LaunchedEffect(picker) { picker.refreshFavorites() }

    Column(modifier) {
        if (state.canSearch) {
            PanelSearchField(state.query, picker::setQuery, stringResource(R.string.feed_composer_gifs_search), onFocusChange)
        }
        when {
            state.isShowingFavorites -> {
                SubpageHeader(stringResource(R.string.feed_composer_gifs_favorites), onBack = { picker.showFavorites(false) })
                FavoriteGrid(state, picker, onPick, Modifier.weight(1f))
            }
            state.isShowingTrending -> {
                SubpageHeader(stringResource(R.string.feed_composer_gifs_trending), onBack = picker::closeTrending)
                SearchResults(state, picker, onPick, Modifier.weight(1f), isTrending = true)
            }
            !state.canSearch -> FavoriteGrid(state, picker, onPick, Modifier.weight(1f), searchUnavailable = true)
            state.query.isBlank() -> CategoryTiles(state, picker, Modifier.weight(1f))
            else -> SearchResults(state, picker, onPick, Modifier.weight(1f))
        }
        state.providerName?.takeIf { it.isNotBlank() }?.let { provider ->
            Text(
                text = stringResource(R.string.feed_composer_gifs_powered_by, provider),
                color = LocalKurozoraColors.current.textSecondary,
                fontSize = 10.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun SubpageHeader(title: String, onBack: () -> Unit) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onBack)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.action_back),
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun FavoriteGrid(
    state: GifPickerState,
    picker: GifPicker,
    onPick: (FeedGif) -> Unit,
    modifier: Modifier = Modifier,
    searchUnavailable: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    if (state.favorites.isEmpty()) {
        Column(
            modifier = modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Outlined.GifBox, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(40.dp))
            Spacer(Modifier.size(8.dp))
            if (searchUnavailable) PanelNote(stringResource(R.string.feed_composer_gifs_unavailable))
            PanelNote(stringResource(R.string.feed_composer_gifs_star_hint))
        }
        return
    }
    GifGrid(
        gifs = state.favorites,
        favorites = state.favorites,
        onPick = onPick,
        onToggleFavorite = picker::toggleFavorite,
        modifier = modifier,
        header = if (searchUnavailable) {
            { PanelNote(stringResource(R.string.feed_composer_gifs_unavailable), Modifier.padding(bottom = 4.dp)) }
        } else {
            null
        },
    )
}

@Composable
private fun PanelNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = LocalKurozoraColors.current.textSecondary,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun CategoryTiles(state: GifPickerState, picker: GifPicker, modifier: Modifier = Modifier) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier,
    ) {
        item(key = "favorites") {
            GifTile(
                label = stringResource(R.string.feed_composer_gifs_favorites),
                previewUrl = state.favorites.firstOrNull()?.previewUrl,
                icon = Icons.Filled.Star,
                onClick = { picker.showFavorites(true) },
            )
        }
        item(key = "trending") {
            GifTile(
                label = stringResource(R.string.feed_composer_gifs_trending),
                previewUrl = null,
                icon = Icons.AutoMirrored.Filled.TrendingUp,
                onClick = picker::openTrending,
            )
        }
        itemsIndexed(GifSource.categories, key = { index, word -> "${word}_$index" }) { _, word ->
            GifTile(label = stringResource(categoryLabel(word)), previewUrl = null, onClick = { picker.openCategory(word) })
        }
    }
}

private fun categoryLabel(word: String): Int = when (word) {
    "wave" -> R.string.feed_gif_category_wave
    "hug" -> R.string.feed_gif_category_hug
    "pat" -> R.string.feed_gif_category_pat
    "kiss" -> R.string.feed_gif_category_kiss
    "dance" -> R.string.feed_gif_category_dance
    "cry" -> R.string.feed_gif_category_cry
    "blush" -> R.string.feed_gif_category_blush
    else -> R.string.feed_gif_category_laugh
}

@Composable
private fun GifTile(
    label: String,
    previewUrl: String?,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(colors.bgTertiary, colors.bgSecondary)
                )
            )
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (previewUrl != null) {
            AsyncImage(model = previewUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.65f)))
                )
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = colors.tint, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(4.dp))
            }
            Text(
                text = label,
                color = if (previewUrl != null) Color.White else colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun SearchResults(
    state: GifPickerState,
    picker: GifPicker,
    onPick: (FeedGif) -> Unit,
    modifier: Modifier = Modifier,
    isTrending: Boolean = false,
) {
    when {
        state.hasFailed && state.results.isEmpty() -> Column(
            modifier = modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            PanelNote(stringResource(R.string.feed_composer_gifs_failed))
            TextButton(onClick = picker::retry) { Text(stringResource(R.string.action_retry)) }
        }
        state.results.isEmpty() && state.isLoading -> Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = LocalKurozoraColors.current.tint, modifier = Modifier.size(28.dp))
        }
        state.results.isEmpty() -> Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            PanelNote(
                if (isTrending) stringResource(R.string.feed_composer_gifs_failed)
                else stringResource(R.string.feed_composer_gifs_no_results, state.query.trim())
            )
        }
        else -> GifGrid(
            gifs = state.results,
            favorites = state.favorites,
            onPick = onPick,
            onToggleFavorite = picker::toggleFavorite,
            onNearEnd = picker::loadMore,
            isLoadingMore = state.isLoadingMore,
            hasLoadMoreError = state.hasLoadMoreError,
            onRetryLoadMore = picker::retryLoadMore,
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GifGrid(
    gifs: List<FeedGif>,
    favorites: List<FeedGif>,
    onPick: (FeedGif) -> Unit,
    onToggleFavorite: (FeedGif) -> Unit,
    modifier: Modifier = Modifier,
    onNearEnd: () -> Unit = {},
    isLoadingMore: Boolean = false,
    hasLoadMoreError: Boolean = false,
    onRetryLoadMore: () -> Unit = {},
    header: (@Composable () -> Unit)? = null,
) {
    val colors = LocalKurozoraColors.current
    val gridState = rememberLazyStaggeredGridState()
    val favoriteUrls = remember(favorites) { favorites.mapTo(HashSet()) { it.url } }
    val isNearEnd by remember(gifs) {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            gifs.isNotEmpty() && last >= gifs.size - 6
        }
    }
    LaunchedEffect(isNearEnd) { if (isNearEnd) onNearEnd() }

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        state = gridState,
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalItemSpacing = 6.dp,
        modifier = modifier,
    ) {
        header?.let { content ->
            item(key = "header", span = StaggeredGridItemSpan.FullLine) { content() }
        }
        staggeredItemsIndexed(gifs, key = { index, gif -> "${gif.url}_$index" }) { _, gif ->
            val isFavorite = gif.url in favoriteUrls
            val clampedRatio = gif.aspectRatio.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.5f, 2.5f) ?: 1.33f
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(clampedRatio)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.bgTertiary)
                    .combinedClickable(
                        role = Role.Button,
                        onClick = { onPick(gif) },
                        onLongClick = { onToggleFavorite(gif) },
                    ),
            ) {
                AsyncImage(
                    model = gif.previewUrl,
                    contentDescription = gif.description.ifBlank { null },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                FavoriteStar(
                    isFavorite = isFavorite,
                    onToggle = { onToggleFavorite(gif) },
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                )
            }
        }
        if (isLoadingMore) {
            item(key = "loading_more", span = StaggeredGridItemSpan.FullLine) {
                Box(Modifier.fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.tint, modifier = Modifier.size(22.dp))
                }
            }
        } else if (hasLoadMoreError) {
            item(key = "load_more_error", span = StaggeredGridItemSpan.FullLine) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PanelNote(stringResource(R.string.feed_composer_gifs_load_more_error))
                    TextButton(onClick = onRetryLoadMore) {
                        Text(stringResource(R.string.action_retry), color = colors.tint)
                    }
                }
            }
        }
    }
}

/** The star on a GIF: fills when it is a favourite, as Discord's does. */
@Composable
fun FavoriteStar(isFavorite: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(
        if (isFavorite) R.string.feed_composer_gif_favorite_remove else R.string.feed_composer_gif_favorite_add
    )
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
            contentDescription = label,
            tint = if (isFavorite) Color(0xFFFFC53D) else Color.White,
            modifier = Modifier.size(18.dp),
        )
    }
}
