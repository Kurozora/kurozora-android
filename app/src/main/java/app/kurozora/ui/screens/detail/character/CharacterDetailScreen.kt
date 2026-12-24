package app.kurozora.ui.screens.detail.character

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
import app.kurozora.core.util.formatDisplayDate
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
import app.kurozora.ui.components.cards.PersonCard
import app.kurozora.ui.screens.contribution.components.CatalogDetailLoadEffect
import app.kurozora.ui.screens.contribution.components.SuggestEditActionButton
import app.kurozora.ui.screens.detail.DetailCollapsibleTextSection
import app.kurozora.ui.screens.detail.DetailInfoCardModel
import app.kurozora.ui.screens.detail.DetailStatModel
import app.kurozora.ui.screens.detail.DetailStatsStrip
import app.kurozora.ui.screens.detail.ResponsiveInfoGrid
import app.kurozora.ui.screens.detail.SecondaryDetailReviewsSection
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.KKLibrary
import java.util.Locale

/**
 * `CharacterDetailScreen` (`/characters/{id}`) rendering header, Biography/About,
 * `DetailStatsStrip`, live `Ratings & Reviews`, responsive `Information` grid,
 * cross-media shelves (`Voice Actors`, `Anime`, `Manga`, `Games`), and `"See All"` sub-routes.
 */
@Composable
fun CharacterDetailScreen(
    characterId: String,
    appState: KurozoraAppState,
    viewModel: CharacterDetailViewModel = kurozoraViewModel(key = "character:$characterId")
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val state by viewModel.state.collectAsState()
    CatalogDetailLoadEffect(
        appState = appState,
        kind = kurozorakit.data.enums.ContributionEntryKind.CHARACTER,
        entryId = characterId,
        resolvedId = state.character?.id,
    ) { forceRefresh ->
        viewModel.fetchCharacterDetails(characterId, forceRefresh = forceRefresh)
    }
    if (state.isLoading && state.character == null) {
        ShimmerDetailBanner()
        return
    }
    if (state.errorMessage != null && state.character == null) {
        ErrorState(
            message = state.errorMessage.orEmpty(),
            onRetry = { viewModel.fetchCharacterDetails(characterId, forceRefresh = true) }
        )
        return
    }
    val ch = state.character ?: return
    val attrs = ch.attributes
    val avatarColor = parseHexColor(attrs.profile?.backgroundColor, Color(0xFF2563EB))
    val imageUrl = attrs.profile.usableImageUrl()
    val score = attrs.stats?.ratingAverage ?: 0.0
    val ratingCount = attrs.stats?.ratingCount?.toInt() ?: 0
    val reviewsCount = state.reviews.size + appState.getSubmittedReviewsFor("character", ch.id).size
    val bio = attrs.about?.takeIf { it.isNotBlank() } ?: attrs.shortDescription?.takeIf { it.isNotBlank() }

    val reviewsStatLabel = stringResource(R.string.detail_stat_reviews_fmt, formatNumber(maxOf(ratingCount, reviewsCount), locale))
    val chartStatLabel = stringResource(R.string.detail_stat_chart)
    val statsItems = remember(ch.id, score, ratingCount, reviewsCount, attrs.stats?.rankGlobal, attrs.debut, attrs.age, attrs.status, locale, reviewsStatLabel, chartStatLabel) {
        buildList {
            add(
                DetailStatModel(
                    label = reviewsStatLabel,
                    value = if (score > 0.0) isolateLtr(String.format(locale, "%.1f", score)) else "NR",
                    iconKey = "review",
                    onClick = { appState.navigate("/characters/${ch.id}/reviews") }
                )
            )
            attrs.stats?.rankGlobal?.takeIf { it > 0 }?.let { rank ->
                add(
                    DetailStatModel(
                        label = chartStatLabel,
                        value = isolateLtr("#$rank"),
                        iconKey = "chart",
                        onClick = { appState.navigate("/charts/characters") }
                    )
                )
            }
            attrs.debut?.takeIf { it.isNotBlank() }?.let { debut ->
                add(
                    DetailStatModel(
                        label = "Debut",
                        value = debut,
                        iconKey = "debut"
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
            attrs.status?.takeIf { it.isNotBlank() }?.let { status ->
                add(
                    DetailStatModel(
                        label = "Status",
                        value = status,
                        iconKey = "status"
                    )
                )
            }
        }
    }

    val topCharactersLabel = stringResource(R.string.character_top_characters)
    val infoCards = remember(ch.id, attrs, locale) {
        buildList {
            add(DetailInfoCardModel("Debut", attrs.debut?.takeIf { it.isNotBlank() } ?: "—"))
            add(DetailInfoCardModel("Age", attrs.age?.takeIf { it.isNotBlank() } ?: "—"))
            val formattedBirthDate = attrs.birthdate?.takeIf { it.isNotBlank() }?.let { raw ->
                formatDisplayDate(raw, locale) ?: raw
            } ?: "—"
            add(DetailInfoCardModel("Birth Date", formattedBirthDate))
            add(DetailInfoCardModel("Height", attrs.height?.takeIf { it.isNotBlank() } ?: "—"))
            attrs.weight?.takeIf { it.isNotBlank() }?.let { weight ->
                add(DetailInfoCardModel("Weight", weight))
            }
            add(DetailInfoCardModel("Blood Type", attrs.bloodType?.takeIf { it.isNotBlank() } ?: "—"))
            add(DetailInfoCardModel("Status", attrs.status?.takeIf { it.isNotBlank() } ?: "—"))
            attrs.astrologicalSign?.takeIf { it.isNotBlank() }?.let { zodiac ->
                add(DetailInfoCardModel("Zodiac", zodiac))
            }
            attrs.favoriteFood?.takeIf { it.isNotBlank() }?.let { food ->
                add(DetailInfoCardModel("Favorite Food", food))
            }
            attrs.stats?.rankGlobal?.takeIf { it > 0 }?.let { rank ->
                add(
                    DetailInfoCardModel(
                        title = "Chart Rank",
                        value = "#$rank",
                        subtitle = topCharactersLabel,
                        onClick = { appState.navigate("/charts/characters") }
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

        // 2. Header (Centered 128.dp circular portrait, Name, Nicknames)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val portraitSubtitle = stringResource(R.string.lightbox_portrait)
            KurozoraCircularPortrait(
                name = attrs.name,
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
                                            title = attrs.name,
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
            Text(attrs.name, color = colors.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            attrs.nicknames?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }?.let { nicks ->
                Text(nicks.joinToString(" · "), color = colors.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
            if (appState.canContribute) {
                SuggestEditActionButton(onClick = { appState.navigate("/characters/${ch.id}/edit") })
            }
        }

        // 3. About / Biography
        if (!bio.isNullOrBlank()) {
            DetailCollapsibleTextSection(
                title = stringResource(R.string.detail_about),
                text = bio,
                key = "character-about-${ch.id}"
            )
        }

        // 4. Shared Reference DetailStatsStrip
        DetailStatsStrip(stats = statsItems)

        // 5. Live Ratings & Reviews (before Information & media shelves)
        SecondaryDetailReviewsSection(
            targetId = ch.id,
            targetKind = "character",
            targetTitle = attrs.name,
            score = score,
            ratingCount = ratingCount,
            reviews = state.reviews,
            reviewsError = state.reviewsError,
            seeAllRoute = "/characters/${ch.id}/reviews",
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

        // 8. Cross-Media & Relationship Shelves
        // Voice Actors / People
        if (state.people.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.recap_cat_voices),
                seeAllText = stringResource(R.string.action_see_all),
                onSeeAllClick = { appState.navigate("/characters/${ch.id}/people") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.people,
                    key = { idx, person -> "char-people_${ch.id}_${person.id}_$idx" }
                ) { _, person ->
                    PersonCard(
                        person = person,
                        onClick = { appState.navigate("/people/${person.id}") }
                    )
                }
            }
        }

        // Anime
        if (state.appearances.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.nav_anime),
                seeAllText = stringResource(R.string.action_see_all),
                onSeeAllClick = { appState.navigate("/characters/${ch.id}/anime") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.appearances,
                    key = { idx, show -> "char-show_${ch.id}_${show.id}_$idx" }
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
                onSeeAllClick = { appState.navigate("/characters/${ch.id}/manga") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.literatures,
                    key = { idx, lit -> "char-lit_${ch.id}_${lit.id}_$idx" }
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
                onSeeAllClick = { appState.navigate("/characters/${ch.id}/games") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.games,
                    key = { idx, game -> "char-game_${ch.id}_${game.id}_$idx" }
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
                title = stringResource(R.string.detail_episode_appearances),
                seeAllText = stringResource(R.string.action_see_all),
                onSeeAllClick = { appState.navigate("/characters/${ch.id}/episodes") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.episodes,
                    key = { idx, ep -> "character-ep_${ch.id}_${ep.id}_$idx" }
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
