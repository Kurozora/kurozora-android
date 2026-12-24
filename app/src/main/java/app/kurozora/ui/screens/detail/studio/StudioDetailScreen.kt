package app.kurozora.ui.screens.detail.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.formatDisplayDate
import app.kurozora.core.util.formatFoundedYear
import app.kurozora.core.util.formatNumber
import app.kurozora.core.util.isolateLtr
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.SectionHeaderRow
import app.kurozora.ui.components.ShimmerDetailBanner
import app.kurozora.ui.components.media.MediaLightboxItem
import app.kurozora.ui.components.cards.AnimeCard
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.components.cards.LiteratureCard
import app.kurozora.ui.components.cards.StudioCard
import app.kurozora.ui.screens.contribution.components.CatalogDetailLoadEffect
import app.kurozora.ui.screens.contribution.components.SuggestEditActionButton
import app.kurozora.ui.screens.detail.DetailCollapsibleTextSection
import app.kurozora.ui.screens.detail.DetailInfoCardModel
import app.kurozora.ui.screens.detail.DetailStatModel
import app.kurozora.ui.screens.detail.DetailStatsStrip
import app.kurozora.ui.screens.detail.ExternalLinksChipRow
import app.kurozora.ui.screens.detail.ResponsiveInfoGrid
import app.kurozora.ui.screens.detail.SecondaryDetailReviewsSection
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.KKLibrary
import java.util.Locale

/**
 * `StudioDetailScreen` (`/studios/{id}`) rendering header, About, `DetailStatsStrip`,
 * live `Ratings & Reviews`, responsive `Information` grid, clickable `websiteURLs` & `socialURLs`,
 * `Predecessors`, `Successors`, `Anime`, `Manga`, `Games`, and `"See All"` sub-routes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioDetailScreen(
    studioId: String,
    appState: KurozoraAppState,
    viewModel: StudioDetailViewModel = kurozoraViewModel(key = "studio:$studioId")
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val state by viewModel.state.collectAsState()
    CatalogDetailLoadEffect(
        appState = appState,
        kind = kurozorakit.data.enums.ContributionEntryKind.STUDIO,
        entryId = studioId,
        resolvedId = state.studio?.id,
    ) { forceRefresh ->
        viewModel.fetchStudioDetails(studioId, forceRefresh = forceRefresh)
    }
    if (state.isLoading && state.studio == null) {
        ShimmerDetailBanner()
        return
    }
    if (state.errorMessage != null && state.studio == null) {
        ErrorState(
            message = state.errorMessage.orEmpty(),
            onRetry = { viewModel.fetchStudioDetails(studioId, forceRefresh = true) }
        )
        return
    }
    val studio = state.studio ?: return
    val attrs = studio.attributes
    val logoColor = parseHexColor(attrs.logo?.backgroundColor ?: attrs.profile?.backgroundColor, Color(0xFF2563EB))
    val logoUrl = attrs.logo.usableImageUrl() ?: attrs.profile.usableImageUrl()
    val studioType = when {
        attrs.isStudio == true -> "Anime Studio"
        attrs.isProducer == true -> "Producer"
        attrs.isLicensor == true -> "Licensor"
        else -> "Studio"
    }
    val foundedYear = formatFoundedYear(attrs.foundedAtTimestamp)
    val foundedDisplay = formatDisplayDate(attrs.foundedAtTimestamp, locale) ?: foundedYear
    val defunctDisplay = formatDisplayDate(attrs.defunctAtTimestamp, locale) ?: formatFoundedYear(attrs.defunctAtTimestamp)
    val score = attrs.stats?.ratingAverage ?: 0.0
    val ratingCount = attrs.stats?.ratingCount?.toInt() ?: 0
    val reviewsCount = state.reviews.size + appState.getSubmittedReviewsFor("studio", studio.id).size
    val about = attrs.about?.takeIf { it.isNotBlank() }
    val combinedLinks = (attrs.websiteURLs.orEmpty() + attrs.socialURLs.orEmpty())
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
    val reviewsStatLabel = stringResource(R.string.detail_stat_reviews_fmt, formatNumber(maxOf(ratingCount, reviewsCount), locale))
    val chartStatLabel = stringResource(R.string.detail_stat_chart)
    val ratedStatLabel = stringResource(R.string.detail_stat_rated)

    val statsItems = remember(studio.id, score, ratingCount, reviewsCount, attrs.stats?.rankGlobal, studioType, foundedYear, attrs.tvRating.name, locale, reviewsStatLabel, chartStatLabel, ratedStatLabel) {
        buildList {
            add(
                DetailStatModel(
                    label = reviewsStatLabel,
                    value = if (score > 0.0) isolateLtr(String.format(locale, "%.1f", score)) else "NR",
                    iconKey = "review",
                    onClick = { appState.navigate("/studios/${studio.id}/reviews") }
                )
            )
            attrs.stats?.rankGlobal?.takeIf { it > 0 }?.let { rank ->
                add(
                    DetailStatModel(
                        label = chartStatLabel,
                        value = isolateLtr("#$rank"),
                        iconKey = "chart",
                        onClick = { appState.navigate("/charts/studios") }
                    )
                )
            }
            add(
                DetailStatModel(
                    label = "Studio Type",
                    value = studioType,
                    iconKey = "studio"
                )
            )
            if (!foundedYear.isNullOrBlank()) {
                add(
                    DetailStatModel(
                        label = "Founded",
                        value = foundedYear,
                        iconKey = "founded"
                    )
                )
            }
            attrs.tvRating.name.takeIf { it.isNotBlank() }?.let { rating ->
                add(
                    DetailStatModel(
                        label = ratedStatLabel,
                        value = rating,
                        iconKey = "rated"
                    )
                )
            }
        }
    }

    val topStudiosLabel = stringResource(R.string.studio_top_studios)
    val infoCards = remember(studio.id, attrs, studioType, foundedDisplay, defunctDisplay) {
        buildList {
            add(DetailInfoCardModel("Studio Type", studioType))
            add(DetailInfoCardModel("Headquarters", attrs.address?.takeIf { it.isNotBlank() } ?: "—"))
            attrs.stats?.rankGlobal?.takeIf { it > 0 }?.let { rank ->
                add(
                    DetailInfoCardModel(
                        title = "Chart Rank",
                        value = "#$rank",
                        subtitle = topStudiosLabel,
                        onClick = { appState.navigate("/charts/studios") }
                    )
                )
            }
            add(
                DetailInfoCardModel(
                    title = "Rating",
                    value = attrs.tvRating.name.ifBlank { "—" },
                    subtitle = attrs.tvRating.description
                )
            )
            if (!foundedDisplay.isNullOrBlank()) {
                add(DetailInfoCardModel("Founded", foundedDisplay))
            }
            if (!defunctDisplay.isNullOrBlank()) {
                add(DetailInfoCardModel("Defunct", defunctDisplay))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Back row
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .clickable { appState.navigateBack() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = colors.tint,
                modifier = Modifier.size(16.dp)
            )
            Text(stringResource(R.string.action_back), color = colors.tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }

        // 2. Header (Centered 128.dp circular logo, Name, Japanese Name, Founded Year)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val logoSubtitle = stringResource(R.string.lightbox_logo)
            val portraitSubtitle = stringResource(R.string.lightbox_portrait)
            val studioLightboxItems = remember(attrs.logo, attrs.profile, attrs.name, logoSubtitle, portraitSubtitle) {
                buildList {
                    attrs.logo.usableImageUrl()?.let { url ->
                        add(MediaLightboxItem(url = url, title = attrs.name, subtitle = logoSubtitle))
                    }
                    attrs.profile.usableImageUrl()?.let { url ->
                        add(MediaLightboxItem(url = url, title = attrs.name, subtitle = portraitSubtitle))
                    }
                }
            }
            KurozoraCircularPortrait(
                name = attrs.name,
                imageUrl = logoUrl,
                primaryColor = logoColor,
                size = 128.dp,
                fallbackRes = R.drawable.placeholder_studio_profile,
                modifier = Modifier
                    .border(2.dp, colors.borderPrimary, CircleShape)
                    .then(
                        if (!logoUrl.isNullOrBlank() && studioLightboxItems.isNotEmpty()) {
                            Modifier.clickable {
                                appState.openMediaLightbox(
                                    items = studioLightboxItems,
                                    preferredUrl = logoUrl,
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
            )
            Text(attrs.name, color = colors.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            attrs.japaneseName?.takeIf { it.isNotBlank() && it != attrs.name }?.let { jp ->
                Text(jp, color = colors.textSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
            }
            if (!foundedYear.isNullOrBlank()) {
                Text(stringResource(R.string.studio_founded_year, foundedYear), color = colors.textSecondary, fontSize = 13.sp)
            }
            if (appState.canContribute) {
                SuggestEditActionButton(onClick = { appState.navigate("/studios/${studio.id}/edit") })
            }
        }

        // 3. About / Synopsis
        if (!about.isNullOrBlank()) {
            DetailCollapsibleTextSection(
                title = stringResource(R.string.detail_about),
                text = about,
                key = "studio-about-${studio.id}"
            )
        }

        // 4. Shared Reference DetailStatsStrip
        DetailStatsStrip(stats = statsItems)

        // 5. Live Ratings & Reviews (before Information & media shelves)
        SecondaryDetailReviewsSection(
            targetId = studio.id,
            targetKind = "studio",
            targetTitle = attrs.name,
            score = score,
            ratingCount = ratingCount,
            reviews = state.reviews,
            reviewsError = state.reviewsError,
            seeAllRoute = "/studios/${studio.id}/reviews",
            appState = appState,
            onRefreshReviews = { viewModel.refreshReviews() },
            onVoteReview = { revId, helpful -> viewModel.voteReview(revId, helpful) },
            onDeleteReview = { revId -> viewModel.deleteReview(revId) },
            showHorizontalList = true,
            givenRating = attrs.library?.rating,
            givenReview = attrs.library?.review,
        )

        // 6. Information (ResponsiveInfoGrid)
        ResponsiveInfoGrid(
            title = stringResource(R.string.detail_information),
            items = infoCards
        )

        // 7. Clickable Websites & Social URLs
        ExternalLinksChipRow(
            title = stringResource(R.string.studio_websites_socials),
            urls = combinedLinks,
            appState = appState
        )

        // 8. Cross-Media & Relationship Shelves
        // Predecessors
        if (state.predecessors.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.studio_predecessors),
                seeAllText = stringResource(R.string.action_see_all),
                onSeeAllClick = { appState.navigate("/studios/${studio.id}/predecessors") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.predecessors,
                    key = { idx, pred -> "studio-pred_${studio.id}_${pred.id}_$idx" }
                ) { _, pred ->
                    StudioCard(
                        studio = pred,
                        onClick = { appState.navigate("/studios/${pred.id}") }
                    )
                }
            }
        } else if (attrs.predecessors.isNotEmpty()) {
            SectionHeaderRow(title = stringResource(R.string.studio_predecessors), seeAllText = null, onSeeAllClick = null)
            FlowRow(
                modifier = Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                attrs.predecessors.filter { it.isNotBlank() }.forEach { name ->
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeFull)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(name, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        // Successors
        if (state.successors.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.studio_successors),
                seeAllText = stringResource(R.string.action_see_all),
                onSeeAllClick = { appState.navigate("/studios/${studio.id}/successors") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.successors,
                    key = { idx, succ -> "studio-succ_${studio.id}_${succ.id}_$idx" }
                ) { _, succ ->
                    StudioCard(
                        studio = succ,
                        onClick = { appState.navigate("/studios/${succ.id}") }
                    )
                }
            }
        } else if (!attrs.successor.isNullOrBlank()) {
            SectionHeaderRow(title = stringResource(R.string.studio_successor), seeAllText = null, onSeeAllClick = null)
            Box(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .clip(KurozoraDimens.ShapeFull)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(attrs.successor.orEmpty(), color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }

        // Anime
        if (state.producedWorks.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.nav_anime),
                seeAllText = stringResource(R.string.action_see_all),
                onSeeAllClick = { appState.navigate("/studios/${studio.id}/anime") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.producedWorks,
                    key = { idx, show -> "studio-show_${studio.id}_${show.id}_$idx" }
                ) { _, show ->
                    AnimeCard(
                        show = show,
                        libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.SHOWS, show.id, show.attributes.library?.status),
                        onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, show.id, it) },
                        onClick = { appState.navigate("/anime/${show.id}") }
                    )
                }
            }
        }

        // Manga
        if (state.literatures.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.nav_manga),
                seeAllText = stringResource(R.string.action_see_all),
                onSeeAllClick = { appState.navigate("/studios/${studio.id}/manga") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.literatures,
                    key = { idx, lit -> "studio-lit_${studio.id}_${lit.id}_$idx" }
                ) { _, lit ->
                    LiteratureCard(
                        literature = lit,
                        libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, lit.attributes.library?.status),
                        onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, it) },
                        onClick = { appState.navigate("/manga/${lit.id}") }
                    )
                }
            }
        }

        // Games
        if (state.games.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.nav_games),
                seeAllText = stringResource(R.string.action_see_all),
                onSeeAllClick = { appState.navigate("/studios/${studio.id}/games") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.games,
                    key = { idx, game -> "studio-game_${studio.id}_${game.id}_$idx" }
                ) { _, game ->
                    GameCard(
                        game = game,
                        libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.GAMES, game.id, game.attributes.library?.status),
                        onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.GAMES, game.id, it) },
                        onClick = { appState.navigate("/games/${game.id}") }
                    )
                }
            }
        }

        // 9. Global Footer
        KurozoraGlobalFooter(
            onNavigate = { appState.navigate(it) }
        )
        Spacer(modifier = Modifier.height(80.dp))
    }
}
