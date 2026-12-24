package app.kurozora.ui.screens.trailers

import app.kurozora.core.util.currentAppLocale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.formatNumber
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.R
import app.kurozora.ui.components.InfiniteGridScrollHandler
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPosterArtwork
import app.kurozora.ui.components.KurozoraPosterRatingBadge
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.LibraryStatusPillButton
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.ShimmerCard
import app.kurozora.ui.components.trailerGridColumns
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.video.Video

/**
 * Native In-App Anime Trailers screen:
 * - Featured top [InAppTrailerPlayer] with Now Playing metadata bar, `"View Anime Details"`, and `"Open in YouTube ↗"` fallback.
 * - Paginated `"More Anime Trailers"` feed styled identically to `Long Time Favorites` (`MediaCardViewMode.Detailed`)
 *   with a centered frosted Video Play icon (or `"NOW PLAYING"` pill on the active trailer) over the top banner.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrailersScreen(
    appState: KurozoraAppState,
    initialShowId: String? = null,
    initialVideoUrl: String? = null,
    initialTitle: String? = null,
    viewModel: TrailersViewModel = kurozoraViewModel(key = "trailers:${initialShowId.orEmpty()}:${initialVideoUrl.orEmpty()}"),
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    val isMetered by viewModel.isMetered.collectAsState()
    val gridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(initialShowId, initialVideoUrl, initialTitle) {
        viewModel.loadInitial(
            initialShowId = initialShowId,
            initialVideoUrl = initialVideoUrl,
            initialTitle = initialTitle,
        )
    }

    val page = state.trailersPage

    InfiniteGridScrollHandler(
        gridState = gridState,
        hasMore = page.hasMore,
        isLoadingMore = page.isLoadingMore,
        isInitialLoading = page.isLoading,
        buffer = 4,
        onLoadMore = { viewModel.loadMore() },
    )

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val columns = trailerGridColumns(maxWidth.value)

            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Top Bar
                item(
                    key = "trailers-top-bar",
                    span = { GridItemSpan(maxLineSpan) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .clickable {
                                    if (!appState.navigateBack()) appState.navigate("/")
                                }
                                .padding(vertical = 4.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = colors.tint,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.action_back),
                                color = colors.tint,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Text(
                            text = stringResource(R.string.trailers_title),
                            color = colors.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

            // 2. Top Featured In-App Player + Now Playing Metadata Bar
            item(
                key = "trailer-player",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                val selected = state.selectedTrailer
                if (selected != null) {
                    val watchUrl = selected.videoUrl
                        ?: selected.videoId?.let { buildYouTubeWatchUrl(it) }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        InAppTrailerPlayer(
                            videoId = selected.videoId,
                            thumbnailUrl = selected.thumbnailUrl,
                            title = selected.title,
                            autoPlay = appState.trailerAutoPlay,
                            warnOnCellular = appState.warnTrailersOnCellular,
                            isMetered = isMetered,
                            onOpenExternalFallback = watchUrl?.let { url ->
                                { ExternalLinkUtils.openExternalUrl(context, url) }
                            }
                        )

                        // Now Playing Metadata Bar
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = selected.title.ifBlank { "Anime Trailer" },
                                color = colors.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                lineHeight = 22.sp,
                                overflow = TextOverflow.Ellipsis
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                TrailerMetaChip(
                                    text = selected.trailerType.ifBlank { "Official Trailer" },
                                    background = colors.bgSecondary,
                                    textColor = colors.textPrimary,
                                    borderColor = colors.borderPrimary
                                )
                                if (selected.isSub) {
                                    TrailerMetaChip(
                                        text = "SUB",
                                        background = colors.tint.copy(alpha = 0.16f),
                                        textColor = colors.tint,
                                        borderColor = colors.tint.copy(alpha = 0.45f)
                                    )
                                }
                                if (selected.isDub) {
                                    TrailerMetaChip(
                                        text = "DUB",
                                        background = Color(0xFF6366F1).copy(alpha = 0.18f),
                                        textColor = Color(0xFFA5B4FC),
                                        borderColor = Color(0xFF6366F1).copy(alpha = 0.45f)
                                    )
                                }
                                if (selected.viewCount > 0) {
                                    TrailerMetaChip(
                                        text = "${formatNumber(selected.viewCount)} views",
                                        background = colors.bgSecondary,
                                        textColor = colors.textSecondary,
                                        borderColor = colors.borderPrimary
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val showId = selected.showId
                                if (!showId.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(KurozoraDimens.ShapeMd)
                                            .background(colors.tint)
                                            .clickable { appState.navigate("/anime/$showId") }
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.trailers_view_details),
                                            color = colors.btnTintedText,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                if (!watchUrl.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(KurozoraDimens.ShapeMd)
                                            .background(colors.bgSecondary)
                                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                            .clickable {
                                                ExternalLinkUtils.openExternalUrl(context, watchUrl)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.trailers_open_youtube),
                                            color = colors.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (page.isLoading) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ShimmerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                        )
                        ShimmerCard(
                            modifier = Modifier
                                .fillMaxWidth(0.65f)
                                .height(22.dp)
                        )
                    }
                }
            }

            // 3. More Anime Trailers Section Header
            item(
                key = "more-trailers-header",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.trailers_more),
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (page.items.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeFull)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = if (page.hasMore) "${page.items.size}+" else "${page.items.size}",
                                color = colors.tint,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 4. Initial Loading / Error / Empty / Trailer Cards
            when {
                page.isLoading && page.items.isEmpty() -> {
                    items(4, key = { "trailer-shimmer-$it" }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ShimmerCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(176.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ShimmerCard(
                                    modifier = Modifier
                                        .width(104.dp)
                                        .height(150.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ShimmerCard(modifier = Modifier.fillMaxWidth(0.8f).height(18.dp))
                                    ShimmerCard(modifier = Modifier.fillMaxWidth().height(42.dp))
                                    ShimmerCard(modifier = Modifier.width(100.dp).height(28.dp))
                                }
                            }
                        }
                    }
                }

                page.error != null && page.items.isEmpty() -> {
                    item(
                        key = "trailers-error",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp)
                                .clip(KurozoraDimens.ShapeXl)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = page.error,
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            Box(
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeMd)
                                    .background(colors.tint)
                                    .clickable { viewModel.refresh() }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.action_retry),
                                    color = colors.btnTintedText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                !page.isLoading && page.items.isEmpty() -> {
                    item(
                        key = "trailers-empty",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.trailers_empty),
                                color = colors.textSecondary,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                else -> {
                    itemsIndexed(
                        items = page.items,
                        key = { index, video -> "${videoStableKey(video)}_$index" }
                    ) { _, video ->
                        val parentShowId = video.parentShowId()
                        val parentShow = parentShowId?.let { state.hydratedShows[it] }
                        val videoId = extractYouTubeVideoId(video.attributes.code)
                            ?: extractYouTubeVideoId(video.attributes.url)
                            ?: extractYouTubeVideoId(parentShow?.attributes?.videoUrl)

                        val selected = state.selectedTrailer
                        val isSelected = selected != null && (
                            (video.id.isNotBlank() && selected.id == video.id) ||
                                (videoId != null && selected.videoId == videoId) ||
                                (selected.videoId == null && parentShowId != null && selected.showId == parentShowId)
                            )

                        DetailedAnimeTrailerCard(
                            video = video,
                            videoId = videoId,
                            parentShow = parentShow,
                            isSelected = isSelected,
                            appState = appState,
                            onPlayTrailer = {
                                viewModel.selectTrailer(video)
                                coroutineScope.launch {
                                    gridState.animateScrollToItem(0)
                                }
                            },
                            onOpenShow = { showId ->
                                appState.navigate("/anime/$showId")
                            }
                        )
                    }
                }
            }

            // 5. Pagination Footer
            item(
                key = "trailers-pagination-footer",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                PaginationFooter(
                    isLoadingMore = page.isLoadingMore,
                    loadMoreError = page.loadMoreError,
                    hasMore = page.hasMore,
                    onRetry = { viewModel.loadMore() },
                    showEndReached = page.items.isNotEmpty()
                )
            }

            // 6. Minimal Copyright Footer
            item(
                key = "trailers-global-footer",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                KurozoraGlobalFooter(onNavigate = { appState.navigate(it) })
            }
        }
        }
    }
}

/**
 * `Detailed`-style Anime Trailer Card matching `Long Time Favorites` (`MediaCardViewMode.Detailed`)
 * with a centered frosted Video Play icon (or `"NOW PLAYING"` pill) over the top banner.
 */
@Composable
private fun DetailedAnimeTrailerCard(
    video: Video,
    videoId: String?,
    parentShow: Show?,
    isSelected: Boolean,
    appState: KurozoraAppState,
    onPlayTrailer: () -> Unit,
    onOpenShow: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val attrs = video.attributes
    val showAttrs = parentShow?.attributes
    val primaryColor = parseHexColor(
        showAttrs?.poster?.backgroundColor ?: showAttrs?.banner?.backgroundColor,
        Color(0xFF1D4ED8)
    )
    val secondaryColor = Color(0xFF0F172A)
    val accentColor = parseHexColor(showAttrs?.poster?.textColor1, colors.tint)
    val bannerArtworkUrl = showAttrs?.banner.usableImageUrl()
        ?: videoId?.let { buildYouTubeThumbnailUrl(it) }
        ?: showAttrs?.poster.usableImageUrl()
    var bannerLoadFailed by remember(bannerArtworkUrl) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        // Top Banner (176.dp, RoundedCornerShape(12.dp)) with Play overlay
        val bannerShape = RoundedCornerShape(12.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(bannerShape)
                .background(Brush.linearGradient(listOf(primaryColor, secondaryColor)))
                .border(
                    width = if (isSelected) 2.dp else 0.5.dp,
                    color = if (isSelected) colors.tint else colors.borderPrimary,
                    shape = bannerShape
                )
                .clickable(onClick = onPlayTrailer),
            contentAlignment = Alignment.Center
        ) {
            if (!bannerArtworkUrl.isNullOrBlank() && !bannerLoadFailed) {
                AsyncImage(
                    model = bannerArtworkUrl,
                    contentDescription = showAttrs?.title ?: attrs.type ?: "Anime Trailer",
                    contentScale = ContentScale.Crop,
                    onError = { bannerLoadFailed = true },
                    onSuccess = { bannerLoadFailed = false },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Subtle dark center vignette for Play overlay contrast
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.22f),
                            0.5f to Color.Black.copy(alpha = 0.34f),
                            1.0f to Color.Black.copy(alpha = 0.45f)
                        )
                    )
            )

            // Centered Play Icon OR Active NOW PLAYING Pill
            if (isSelected) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(colors.tint)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.trailers_now_playing),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.trailers_now_playing).uppercase(currentAppLocale()),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.detail_play_trailer),
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            // Top-start micro-pills (type, SUB, DUB)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val trailerLabel = attrs.type?.takeIf { it.isNotBlank() }
                if (trailerLabel != null) {
                    BannerMicroPill(
                        text = trailerLabel,
                        background = Color.Black.copy(alpha = 0.72f)
                    )
                }
                if (attrs.isSub) {
                    BannerMicroPill(
                        text = "SUB",
                        background = colors.tint.copy(alpha = 0.92f)
                    )
                }
                if (attrs.isDub) {
                    BannerMicroPill(
                        text = "DUB",
                        background = Color(0xFF6366F1).copy(alpha = 0.92f)
                    )
                }
            }

            // Bottom-end view count
            if (attrs.viewCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                ) {
                    BannerMicroPill(
                        text = "${formatNumber(attrs.viewCount)} views",
                        background = Color.Black.copy(alpha = 0.70f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Middle Row matching MediaCardViewMode.Detailed (104x150 poster + title/synopsis/library pill)
        if (parentShow != null && showAttrs != null) {
            LaunchedEffect(parentShow.id, showAttrs.library?.status) {
                appState.seedLibraryStatus(KKLibrary.Kind.SHOWS, parentShow.id, showAttrs.library?.status)
            }

            val libraryStatus = appState.getLibraryStatus(
                kind = KKLibrary.Kind.SHOWS,
                itemId = parentShow.id,
                fallback = showAttrs.library?.status
            )
            val resolvedSynopsis = showAttrs.synopsis?.takeIf { it.isNotBlank() }
                ?: showAttrs.genres?.take(3)?.joinToString(", ")?.takeIf { it.isNotBlank() }
                ?: listOfNotNull(
                    showAttrs.type.name.takeIf { it.isNotBlank() },
                    showAttrs.airSeason?.takeIf { it.isNotBlank() } ?: showAttrs.status.name.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
            val score = showAttrs.stats?.ratingAverage ?: 0.0

            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .width(104.dp)
                        .height(150.dp)
                        .clickable { onOpenShow(parentShow.id) }
                ) {
                    KurozoraPosterArtwork(
                        title = showAttrs.title,
                        posterUrl = showAttrs.poster.usableImageUrl(),
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                        accentColor = accentColor,
                        isBookCover = false,
                        cornerRadius = 8.dp,
                        modifier = Modifier.matchParentSize()
                    )
                    KurozoraPosterRatingBadge(
                        score = score,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(150.dp)
                        .padding(vertical = 2.dp)
                ) {
                    Text(
                        text = showAttrs.title.ifBlank { "Untitled" },
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        lineHeight = 20.sp,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { onOpenShow(parentShow.id) }
                    )

                    if (resolvedSynopsis.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = resolvedSynopsis,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 3,
                            lineHeight = 16.sp,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    LibraryStatusPillButton(
                        kind = KKLibrary.Kind.SHOWS,
                        currentStatus = libraryStatus,
                        onStatusSelected = { status ->
                            appState.setLibraryStatus(KKLibrary.Kind.SHOWS, parentShow.id, status)
                        },
                        compact = true
                    )
                }
            }

            val bottomTagline = showAttrs.tagline?.takeIf { it.isNotBlank() }
            if (bottomTagline != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = bottomTagline,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            // Compact fallback while parent Show hydrates or if parent metadata is absent
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = attrs.type?.takeIf { it.isNotBlank() } ?: "Official Trailer",
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildList {
                        if (attrs.isSub) add("SUB")
                        if (attrs.isDub) add("DUB")
                        if (attrs.viewCount > 0) add("${formatNumber(attrs.viewCount)} views")
                    }.joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.tint.copy(alpha = 0.16f))
                        .border(1.dp, colors.tint, KurozoraDimens.ShapeMd)
                        .clickable(onClick = onPlayTrailer)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (isSelected) "Playing" else "Watch Trailer",
                        color = colors.tint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun BannerMicroPill(
    text: String,
    background: Color,
) {
    Box(
        modifier = Modifier
            .clip(KurozoraDimens.ShapeMd)
            .background(background)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun TrailerMetaChip(
    text: String,
    background: Color,
    textColor: Color,
    borderColor: Color,
) {
    Box(
        modifier = Modifier
            .clip(KurozoraDimens.ShapeMd)
            .background(background)
            .border(0.75.dp, borderColor, KurozoraDimens.ShapeMd)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
