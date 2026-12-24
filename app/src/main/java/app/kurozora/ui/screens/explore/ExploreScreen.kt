package app.kurozora.ui.screens.explore

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.di.kurozoraViewModel
import coil3.compose.AsyncImage
import java.util.Locale
import app.kurozora.ui.R
import app.kurozora.ui.components.BannerShimmerCard
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.ListMediaShimmerCard
import app.kurozora.ui.components.SectionHeader
import app.kurozora.ui.components.cards.AnimeCard
import app.kurozora.ui.components.cards.CharacterCard
import app.kurozora.ui.components.cards.EpisodeCard
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.components.cards.GenreCard
import app.kurozora.ui.components.cards.LiteratureCard
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.components.cards.PersonCard
import app.kurozora.ui.components.cards.RecapCard
import app.kurozora.ui.components.cards.SongCard
import app.kurozora.ui.components.cards.StudioCard
import app.kurozora.ui.components.cards.ThemeCard
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.WatchStatus
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.genre.Genre
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.recap.Recap
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.show.song.ShowSong
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.studio.Studio
import kurozorakit.data.models.theme.Theme

/**
 * `ExploreScreen` (`/`, `/genres/{id}`, `/themes/{id}`) rendering live `ExploreCategory` shelves
 * directly from `kurozorakit-android`.
 */
@Composable
fun ExploreScreen(
    appState: KurozoraAppState,
    genreId: String? = null,
    themeId: String? = null,
    initialFilterTitle: String? = null,
    viewModel: ExploreViewModel = kurozoraViewModel(
        key = "explore:${genreId.orEmpty()}:${themeId.orEmpty()}"
    )
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.uiState.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    val featured = state.featuredShows
    val isFilteredMode = !genreId.isNullOrBlank() || !themeId.isNullOrBlank()
    val heroPagerState = rememberPagerState(
        initialPage = state.activeHeroSlide.coerceIn(0, (featured.size - 1).coerceAtLeast(0)),
        pageCount = { featured.size.coerceAtLeast(1) }
    )

    LaunchedEffect(genreId, themeId, initialFilterTitle) {
        viewModel.ensureLoaded(
            genreId = genreId,
            themeId = themeId,
            filterTitle = initialFilterTitle,
        )
    }

    // Keep indicator dots in sync with manual swipes on the hero pager
    LaunchedEffect(heroPagerState, featured.size) {
        if (featured.isNotEmpty()) {
            snapshotFlow { heroPagerState.currentPage }
                .distinctUntilChanged()
                .collect { page ->
                    if (page in featured.indices && page != state.activeHeroSlide) {
                        viewModel.selectHeroSlide(page)
                    }
                }
        }
    }

    // Auto-scroll hero pager cleanly, pausing automatically while user drags
    LaunchedEffect(state.isHeroAutoPlaying, featured.size) {
        if (state.isHeroAutoPlaying && featured.size > 1) {
            while (true) {
                delay(5000L)
                if (!heroPagerState.isScrollInProgress && featured.size > 1) {
                    val next = (heroPagerState.currentPage + 1) % featured.size
                    viewModel.selectHeroSlide(next)
                    heroPagerState.animateScrollToPage(next)
                }
            }
        }
    }

    if (state.isLoading && state.categories.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = colors.tint)
        }
        return
    }

    if (state.error != null && state.categories.isEmpty()) {
        ErrorState(
            message = state.error.orEmpty(),
            onRetry = {
                viewModel.fetchExploreByIds(
                    genreId = genreId,
                    themeId = themeId,
                    filterTitle = state.filterTitle ?: initialFilterTitle,
                    forceRefresh = true
                )
            }
        )
        return
    }

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
        // Active Genre / Theme filter header banner
        val activeFilterLabel = state.filterTitle
            ?: state.genre?.attributes?.name
            ?: state.theme?.attributes?.name
            ?: initialFilterTitle
            ?: genreId?.let { "Genre #$it" }
            ?: themeId?.let { "Theme #$it" }

        if (isFilteredMode || state.genre != null || state.theme != null) {
            item(key = "active-filter", contentType = "filter_banner") {
                val isThemeFilter = !themeId.isNullOrBlank() || state.theme != null
                ExploreActiveFilterBanner(
                    isThemeFilter = isThemeFilter,
                    title = activeFilterLabel.orEmpty(),
                    description = state.genre?.attributes?.description ?: state.theme?.attributes?.description,
                    symbolUrl = (state.genre?.attributes?.symbol ?: state.theme?.attributes?.symbol).usableImageUrl(),
                    backgroundColor1Hex = state.genre?.attributes?.backgroundColor1 ?: state.theme?.attributes?.backgroundColor1,
                    backgroundColor2Hex = state.genre?.attributes?.backgroundColor2 ?: state.theme?.attributes?.backgroundColor2,
                    textColor1Hex = state.genre?.attributes?.textColor1 ?: state.theme?.attributes?.textColor1,
                    textColor2Hex = state.genre?.attributes?.textColor2 ?: state.theme?.attributes?.textColor2,
                    onClearFilter = {
                        if (isFilteredMode) {
                            appState.navigate("/")
                        } else {
                            viewModel.fetchExplore(forceRefresh = true)
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        }

        // 1. Featured Hero Pager (16:9 full-bleed cards matching kurozora-android MediaBannerPager)
        if (!isFilteredMode) {
            item(key = "hero-carousel", contentType = "hero_carousel") {
                if (featured.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        BannerShimmerCard()
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalPager(
                            state = heroPagerState,
                            pageSpacing = 12.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { page ->
                            val show = featured[page]
                            val status = appState.getLibraryStatus(
                                KKLibrary.Kind.SHOWS,
                                show.id,
                                show.attributes.library?.status
                            )
                            AnimeCard(
                                show = show,
                                libraryStatus = status,
                                onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, show.id, it) },
                                onClick = { appState.navigateToEntity(show) },
                                viewMode = MediaCardViewMode.Banner,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                featured.take(8).forEachIndexed { idx, _ ->
                                    val isActive = idx == heroPagerState.currentPage
                                    val slideLabel = stringResource(R.string.explore_hero_slide_cd, idx + 1)
                                    Box(
                                        modifier = Modifier
                                            .semantics { contentDescription = slideLabel }
                                            .clip(CircleShape)
                                            .clickable {
                                                viewModel.selectHeroSlide(idx)
                                                coroutineScope.launch {
                                                    heroPagerState.animateScrollToPage(idx)
                                                }
                                            }
                                            .padding(vertical = 4.dp, horizontal = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .height(6.dp)
                                                .width(if (isActive) 22.dp else 6.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isActive) colors.tint else colors.textSecondary.copy(alpha = 0.35f)
                                                )
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeFull)
                                    .background(colors.bgSecondary.copy(alpha = 0.7f))
                                    .border(0.5.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
                                    .clickable { viewModel.toggleHeroAutoPlay() }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (state.isHeroAutoPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = stringResource(R.string.explore_toggle_autoscroll),
                                    tint = colors.tint,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (state.isHeroAutoPlaying) stringResource(R.string.explore_auto) else stringResource(R.string.explore_paused),
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Dynamic ExploreCategory Shelves directly from KurozoraKit
        val shelfCategories = if (isFilteredMode) {
            state.categories
        } else {
            state.categories.filterNot {
                it.attributes.slug.equals("featured", ignoreCase = true) ||
                    it.attributes.title.equals("Featured", ignoreCase = true)
            }
        }
        itemsIndexed(
            items = shelfCategories,
            key = { idx, cat -> "cat-${cat.id}-$idx" },
            contentType = { _, cat -> "shelf_${cat.attributes.type}" },
        ) { _, category ->
            val itemIds = state.categoryItemIdentities[category.id].orEmpty()
            if (itemIds.isEmpty()) return@itemsIndexed
            val hydrated = state.categoryItems[category.id].orEmpty()
            val isUpcomingCategory = category.attributes.slug.contains("upcoming", true) ||
                category.attributes.title.contains("upcoming", true)
            val isDetailedCategory = category.attributes.slug.contains("favorite", true) ||
                category.attributes.title.contains("long time favorite", true)

            Column(modifier = Modifier.fillMaxWidth().padding(top = 18.dp)) {
                SectionHeader(
                    title = category.attributes.title,
                    subtitle = category.attributes.description,
                    seeAllText = stringResource(R.string.action_see_all),
                    onSeeAllClick = {
                        appState.navigate(resolveExploreCategorySeeAllRoute(category))
                    }
                )

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(
                        items = itemIds,
                        key = { idx, itemId -> "${category.id}-$itemId-$idx" },
                        contentType = { _, itemId -> hydrated[itemId]?.javaClass?.simpleName ?: "shimmer" },
                    ) { _, itemId ->
                        val item = hydrated[itemId]
                        LaunchedEffect(category.id, itemId) {
                            if (item == null) {
                                viewModel.determineItemType(category, itemId)?.let { type ->
                                    viewModel.fetchItemDetail(category.id, itemId, type)
                                }
                            }
                        }

                        when (item) {
                            is Show -> {
                                val cardMode = when {
                                    isUpcomingCategory -> MediaCardViewMode.Big
                                    isDetailedCategory -> MediaCardViewMode.Detailed
                                    else -> MediaCardViewMode.List
                                }
                                AnimeCard(
                                    show = item,
                                    libraryStatus = appState.getLibraryStatus(
                                        KKLibrary.Kind.SHOWS,
                                        item.id,
                                        item.attributes.library?.status
                                    ),
                                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, item.id, it) },
                                    onClick = { appState.navigateToEntity(item) },
                                    viewMode = cardMode,
                                    isReminded = appState.isReminded(item.id, item.attributes.library?.isReminded == true),
                                    onReminderClick = if (isUpcomingCategory) {
                                        { appState.toggleReminder(item.id, KKLibrary.Kind.SHOWS) }
                                    } else {
                                        null
                                    }
                                )
                            }
                            is Literature -> {
                                val cardMode = when {
                                    isUpcomingCategory -> MediaCardViewMode.Big
                                    isDetailedCategory -> MediaCardViewMode.Detailed
                                    else -> MediaCardViewMode.List
                                }
                                LiteratureCard(
                                    literature = item,
                                    libraryStatus = appState.getLibraryStatus(
                                        KKLibrary.Kind.LITERATURES,
                                        item.id,
                                        item.attributes.library?.status
                                    ),
                                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.LITERATURES, item.id, it) },
                                    onClick = { appState.navigateToEntity(item) },
                                    viewMode = cardMode,
                                    isReminded = appState.isReminded(item.id, item.attributes.library?.isReminded == true),
                                    onReminderClick = if (isUpcomingCategory) {
                                        { appState.toggleReminder(item.id, KKLibrary.Kind.LITERATURES) }
                                    } else {
                                        null
                                    }
                                )
                            }
                            is Game -> {
                                val cardMode = when {
                                    isUpcomingCategory -> MediaCardViewMode.Big
                                    else -> MediaCardViewMode.List
                                }
                                GameCard(
                                    game = item,
                                    libraryStatus = appState.getLibraryStatus(
                                        KKLibrary.Kind.GAMES,
                                        item.id,
                                        item.attributes.library?.status
                                    ),
                                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.GAMES, item.id, it) },
                                    onClick = { appState.navigateToEntity(item) },
                                    viewMode = cardMode,
                                    isReminded = appState.isReminded(item.id, item.attributes.library?.isReminded == true),
                                    onReminderClick = if (isUpcomingCategory) {
                                        { appState.toggleReminder(item.id, KKLibrary.Kind.GAMES) }
                                    } else {
                                        null
                                    }
                                )
                            }
                            is Character -> CharacterCard(
                                character = item,
                                onClick = { appState.navigateToEntity(item) }
                            )
                            is Person -> PersonCard(
                                person = item,
                                onClick = { appState.navigateToEntity(item) }
                            )
                            is Studio -> StudioCard(
                                studio = item,
                                onClick = { appState.navigateToEntity(item) }
                            )
                            is Genre -> GenreCard(
                                genre = item,
                                onClick = {
                                    val encoded = Uri.encode(item.attributes.name)
                                    appState.navigate("/genres/${item.id}?title=$encoded")
                                }
                            )
                            is Theme -> ThemeCard(
                                theme = item,
                                onClick = {
                                    val encoded = Uri.encode(item.attributes.name)
                                    appState.navigate("/themes/${item.id}?title=$encoded")
                                }
                            )
                            is ShowSong -> SongCard(
                                song = item.song,
                                isPlaying = appState.nowPlayingSong?.id == item.song.id && appState.isSongPlaying,
                                onPlayPause = { appState.playOrPauseSong(item.song) },
                                onClick = { appState.navigateToEntity(item) },
                                subtitleOverride = "${item.attributes.type.stringValue} #${item.attributes.position}"
                            )
                            is Song -> SongCard(
                                song = item,
                                isPlaying = appState.nowPlayingSong?.id == item.id && appState.isSongPlaying,
                                onPlayPause = { appState.playOrPauseSong(item) },
                                onClick = { appState.navigateToEntity(item) }
                            )
                            is Episode -> EpisodeCard(
                                episode = item,
                                isWatched = appState.watchedEpisodes[item.id] ?: (item.attributes.watchStatus == WatchStatus.watched),
                                onToggleWatched = { appState.toggleEpisodeWatched(item.id) },
                                onClick = { appState.navigateToEntity(item) }
                            )
                            is Recap -> RecapCard(
                                recap = item,
                                onClick = { appState.navigate("/recap?year=${item.attributes.year}&month=${item.attributes.month}") }
                            )
                            else -> ListMediaShimmerCard()
                        }
                    }
                }
            }
        }

        if (!isFilteredMode) {
            // 3. Re:CAP Banner
            item(key = "recap-banner", contentType = "recap_banner") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 22.dp)
                        .clip(KurozoraDimens.Shape2Xl)
                        .background(Brush.linearGradient(listOf(Color(0xFFFF9300), Color(0xFFDB2777), Color(0xFF6366F1))))
                        .clickable { appState.navigate("/recap") }
                ) {
                    Image(
                        painter = painterResource(R.drawable.kurozora_recap_banner),
                        contentDescription = "Kurozora Re:CAP",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color(0xFF0F172A).copy(alpha = 0.78f),
                                        Color(0xFFDB2777).copy(alpha = 0.56f),
                                        Color(0xFFFF9300).copy(alpha = 0.62f),
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.explore_recap_eyebrow),
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.explore_recap_subtitle),
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = stringResource(R.string.explore_recap_cta),
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // 4. More to Explore
            item(key = "more-to-explore", contentType = "more_to_explore") {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.explore_more_to_explore),
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    state.moreToExploreLinks.forEach { (label, route) ->
                        val displayLabel = when (route) {
                            "/anime/seasons" -> stringResource(R.string.explore_more_seasons)
                            "/charts" -> stringResource(R.string.explore_more_charts)
                            "/trailers" -> stringResource(R.string.explore_more_trailers)
                            "/museum/anime" -> stringResource(R.string.explore_more_museum)
                            "/random/anime" -> stringResource(R.string.explore_more_surprise)
                            else -> label
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeLg)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                                .clickable { appState.navigate(route) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(displayLabel, color = colors.tint, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // 5. Global Footer
        item(key = "global-footer", contentType = "global_footer") {
            Spacer(modifier = Modifier.height(24.dp))
            KurozoraGlobalFooter(
                onNavigate = { appState.navigate(it) }
            )
        }
        }
    }
}

@Composable
private fun ExploreActiveFilterBanner(
    isThemeFilter: Boolean,
    title: String,
    description: String?,
    symbolUrl: String?,
    backgroundColor1Hex: String?,
    backgroundColor2Hex: String?,
    textColor1Hex: String?,
    textColor2Hex: String?,
    onClearFilter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val defaultBg1 = if (isThemeFilter) Color(0xFF0A84FF) else Color(0xFFE11D48)
    val defaultBg2 = if (isThemeFilter) Color(0xFF0040DD) else Color(0xFF881337)
    val bgColor1 = parseHexColor(backgroundColor1Hex, defaultBg1)
    val bgColor2 = parseHexColor(backgroundColor2Hex, defaultBg2)
    val avgBgLuminance = (bgColor1.luminance() + bgColor2.luminance()) / 2f

    // Keep text and close button high-contrast even when API returns very bright gradient stops.
    val parsedText1 = parseHexColor(textColor1Hex, Color.White)
    val parsedText2 = parseHexColor(textColor2Hex, Color.White.copy(alpha = 0.88f))
    val scrimAlpha = if (avgBgLuminance > 0.45f) 0.30f else 0.14f
    val primaryTextColor = if (parsedText1.luminance() > 0.55f) parsedText1 else Color.White
    val secondaryTextColor = if (parsedText2.luminance() > 0.55f) {
        parsedText2.copy(alpha = 0.88f)
    } else {
        Color.White.copy(alpha = 0.88f)
    }

    var symbolLoadFailed by remember(symbolUrl) { mutableStateOf(false) }
    val bannerShape = RoundedCornerShape(16.dp)
    val configuration = LocalConfiguration.current
    val activeLocale = remember(configuration) {
        configuration.locales.get(0) ?: Locale.getDefault()
    }
    val eyebrow = stringResource(
        if (isThemeFilter) R.string.explore_filter_theme else R.string.explore_filter_genre
    ).uppercase(activeLocale)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(bannerShape)
            .background(Brush.linearGradient(colors = listOf(bgColor1, bgColor2)))
            .background(Color.Black.copy(alpha = scrimAlpha))
            .border(1.dp, Color.White.copy(alpha = 0.16f), bannerShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Left: 48.dp rounded translucent emblem box
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                if (!symbolUrl.isNullOrBlank() && !symbolLoadFailed) {
                    AsyncImage(
                        model = symbolUrl,
                        contentDescription = "$title symbol",
                        contentScale = ContentScale.Fit,
                        onError = { symbolLoadFailed = true },
                        onSuccess = { symbolLoadFailed = false },
                        modifier = Modifier.size(32.dp),
                    )
                } else {
                    Text(
                        text = title.trim().take(1).uppercase(activeLocale).ifBlank { "?" },
                        color = primaryTextColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                    )
                }
            }

            // Center: eyebrow, bold title, optional description
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = eyebrow,
                    color = primaryTextColor.copy(alpha = 0.84f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = title,
                    color = primaryTextColor,
                    fontSize = 21.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!description.isNullOrBlank()) {
                    Text(
                        text = description,
                        color = secondaryTextColor,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Right: circular 36.dp clear-filter close button
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.24f))
                    .clickable(role = Role.Button, onClick = onClearFilter),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_clear_filter),
                    tint = primaryTextColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
