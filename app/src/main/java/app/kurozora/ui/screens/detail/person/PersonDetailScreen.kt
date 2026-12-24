package app.kurozora.ui.screens.detail.person

import kurozorakit.data.enums.WatchStatus
import app.kurozora.ui.components.cards.EpisodeCard
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.formatPersonDateParts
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
import app.kurozora.ui.components.cards.CharacterCard
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.components.cards.LiteratureCard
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
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.KKLibrary
import java.util.Locale

/**
 * `PersonDetailScreen` (`/people/{id}`) rendering header, Biography, `DetailStatsStrip`,
 * live `Ratings & Reviews`, responsive `Information` grid, clickable `websiteURLs`,
 * cross-media shelves (`Voiced Characters`, `Anime`, `Manga`, `Games`), and `"See All"` sub-routes.
 */
@Composable
fun PersonDetailScreen(
    personId: String,
    appState: KurozoraAppState,
    viewModel: PersonDetailViewModel = kurozoraViewModel(key = "person:$personId")
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val state by viewModel.state.collectAsState()
    CatalogDetailLoadEffect(
        appState = appState,
        kind = kurozorakit.data.enums.ContributionEntryKind.PERSON,
        entryId = personId,
        resolvedId = state.person?.id,
    ) { forceRefresh ->
        viewModel.fetchPersonDetails(personId, forceRefresh = forceRefresh)
    }
    if (state.isLoading && state.person == null) {
        ShimmerDetailBanner()
        return
    }
    if (state.errorMessage != null && state.person == null) {
        ErrorState(
            message = state.errorMessage.orEmpty(),
            onRetry = { viewModel.fetchPersonDetails(personId, forceRefresh = true) }
        )
        return
    }
    val person = state.person ?: return
    val attrs = person.attributes
    val avatarColor = parseHexColor(attrs.profile?.backgroundColor, Color(0xFF7C3AED))
    val imageUrl = attrs.profile.usableImageUrl()
    val birthDate = formatPersonDateParts(
        year = attrs.birthYear,
        month = attrs.birthMonth,
        day = attrs.birthDay,
        legacyDate = attrs.birthdate,
        locale = locale,
    )
    val deceasedDate = formatPersonDateParts(
        year = attrs.deceasedYear,
        month = attrs.deceasedMonth,
        day = attrs.deceasedDay,
        legacyDate = attrs.deceasedDate,
        locale = locale,
    )
    val score = attrs.stats?.ratingAverage ?: 0.0
    val ratingCount = attrs.stats?.ratingCount?.toInt() ?: 0
    val reviewsCount = state.reviews.size + appState.getSubmittedReviewsFor("person", person.id).size
    val bio = attrs.about?.takeIf { it.isNotBlank() }
    val reviewsStatLabel = stringResource(R.string.detail_stat_reviews_fmt, formatNumber(maxOf(ratingCount, reviewsCount), locale))
    val chartStatLabel = stringResource(R.string.detail_stat_chart)

    val statsItems = remember(person.id, score, ratingCount, reviewsCount, attrs.stats?.rankGlobal, birthDate, attrs.age, attrs.astrologicalSign, locale, reviewsStatLabel, chartStatLabel) {
        buildList {
            add(
                DetailStatModel(
                    label = reviewsStatLabel,
                    value = if (score > 0.0) isolateLtr(String.format(locale, "%.1f", score)) else "NR",
                    iconKey = "review",
                    onClick = { appState.navigate("/people/${person.id}/reviews") }
                )
            )
            attrs.stats?.rankGlobal?.takeIf { it > 0 }?.let { rank ->
                add(
                    DetailStatModel(
                        label = chartStatLabel,
                        value = isolateLtr("#$rank"),
                        iconKey = "chart",
                        onClick = { appState.navigate("/charts/people") }
                    )
                )
            }
            if (!birthDate.isNullOrBlank()) {
                add(
                    DetailStatModel(
                        label = "Born",
                        value = birthDate,
                        iconKey = "born"
                    )
                )
            }
            attrs.age?.takeIf { it.isNotBlank() }?.let { age ->
                add(
                    DetailStatModel(
                        label = "Age",
                        value = age,
                        iconKey = "age"
                    )
                )
            }
            attrs.astrologicalSign?.takeIf { it.isNotBlank() }?.let { zodiac ->
                add(
                    DetailStatModel(
                        label = "Zodiac",
                        value = zodiac,
                        iconKey = "zodiac"
                    )
                )
            }
        }
    }

    val topPeopleLabel = stringResource(R.string.person_top_people)
    val infoCards = remember(person.id, attrs, birthDate, deceasedDate) {
        buildList {
            add(DetailInfoCardModel("Birth Date", birthDate ?: "—"))
            if (!deceasedDate.isNullOrBlank()) {
                add(DetailInfoCardModel("Deceased", deceasedDate))
            }
            add(DetailInfoCardModel("Age", attrs.age?.takeIf { it.isNotBlank() } ?: "—"))
            add(DetailInfoCardModel("Zodiac", attrs.astrologicalSign?.takeIf { it.isNotBlank() } ?: "—"))
            attrs.stats?.rankGlobal?.takeIf { it > 0 }?.let { rank ->
                add(
                    DetailInfoCardModel(
                        title = "Chart Rank",
                        value = "#$rank",
                        subtitle = topPeopleLabel,
                        onClick = { appState.navigate("/charts/people") }
                    )
                )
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

        // 2. Header (Centered 128.dp circular portrait, Name, Native Name/Subtitle)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val portraitSubtitle = stringResource(R.string.lightbox_portrait)
            KurozoraCircularPortrait(
                name = attrs.fullName,
                imageUrl = imageUrl,
                primaryColor = avatarColor,
                size = 128.dp,
                fallbackRes = R.drawable.placeholder_person_poster,
                modifier = Modifier
                    .border(2.dp, colors.borderPrimary, CircleShape)
                    .then(
                        if (!imageUrl.isNullOrBlank()) {
                            Modifier.clickable {
                                appState.openMediaLightbox(
                                    items = listOf(
                                        MediaLightboxItem(
                                            url = imageUrl,
                                            title = attrs.fullName,
                                            subtitle = portraitSubtitle,
                                        )
                                    )
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
            )
            Text(attrs.fullName, color = colors.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            val sub = listOfNotNull(attrs.fullGivenName, attrs.shortDescription)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (sub.isNotBlank()) {
                Text(sub, color = colors.textSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
            }
            if (appState.canContribute) {
                SuggestEditActionButton(onClick = { appState.navigate("/people/${person.id}/edit") })
            }
        }

        // 3. Biography / About
        if (!bio.isNullOrBlank()) {
            DetailCollapsibleTextSection(
                title = stringResource(R.string.detail_biography),
                text = bio,
                key = "person-bio-${person.id}"
            )
        }

        // 4. Shared Reference DetailStatsStrip
        DetailStatsStrip(stats = statsItems)

        // 5. Live Ratings & Reviews (before Information & media shelves)
        SecondaryDetailReviewsSection(
            targetId = person.id,
            targetKind = "person",
            targetTitle = attrs.fullName,
            score = score,
            ratingCount = ratingCount,
            reviews = state.reviews,
            reviewsError = state.reviewsError,
            seeAllRoute = "/people/${person.id}/reviews",
            appState = appState,
            onRefreshReviews = { viewModel.refreshReviews() },
            onVoteReview = { revId, helpful -> viewModel.voteReview(revId, helpful) },
            onDeleteReview = { revId -> viewModel.deleteReview(revId) },
            showHorizontalList = true,
            givenRating = attrs.givenRating,
            givenReview = attrs.givenReview,
        )

        // 6. Information (ResponsiveInfoGrid)
        ResponsiveInfoGrid(
            title = stringResource(R.string.detail_information),
            items = infoCards
        )

        // 7. Clickable Official Websites / Social URLs
        ExternalLinksChipRow(
            title = stringResource(R.string.person_websites_links),
            urls = attrs.websiteURLs.orEmpty(),
            appState = appState
        )

        // 8. Cross-Media & Relationship Shelves
        // Voiced Characters
        if (state.voicedCharacters.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.detail_characters),
                seeAllText = stringResource(R.string.action_see_all),
                onSeeAllClick = { appState.navigate("/people/${person.id}/characters") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.voicedCharacters,
                    key = { idx, ch -> "person-char_${person.id}_${ch.id}_$idx" }
                ) { _, ch ->
                    CharacterCard(
                        character = ch,
                        onClick = { appState.navigate("/characters/${ch.id}") }
                    )
                }
            }
        }

        // Anime
        if (state.shows.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.nav_anime),
                seeAllText = stringResource(R.string.action_see_all),
                onSeeAllClick = { appState.navigate("/people/${person.id}/anime") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.shows,
                    key = { idx, show -> "person-show_${person.id}_${show.id}_$idx" }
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
                onSeeAllClick = { appState.navigate("/people/${person.id}/manga") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.literatures,
                    key = { idx, lit -> "person-lit_${person.id}_${lit.id}_$idx" }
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
                onSeeAllClick = { appState.navigate("/people/${person.id}/games") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.games,
                    key = { idx, game -> "person-game_${person.id}_${game.id}_$idx" }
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

        // Episodes
        if (state.episodes.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.detail_episode_credits),
                seeAllText = stringResource(R.string.action_see_all),
                onSeeAllClick = { appState.navigate("/people/${person.id}/episodes") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.episodes,
                    key = { idx, ep -> "person-ep_${person.id}_${ep.id}_$idx" }
                ) { _, ep ->
                    EpisodeCard(
                        episode = ep,
                        isWatched = appState.watchedEpisodes[ep.id] ?: (ep.attributes.watchStatus == WatchStatus.watched),
                        onToggleWatched = { appState.toggleEpisodeWatched(ep.id) },
                        onClick = { appState.navigate("/episodes/${ep.id}") }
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
