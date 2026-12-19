package app.kurozora.ui.screens.digest

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.currentAppLocale
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.ListMediaShimmerCard
import app.kurozora.ui.components.SectionHeader
import app.kurozora.ui.components.cards.AnimeCard
import app.kurozora.ui.components.cards.EpisodeCard
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.components.cards.PersonCard
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.LocalKurozoraColors
import java.text.NumberFormat
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.WatchStatus
import kurozorakit.data.enums.WeeklyDigestSectionKind
import kurozorakit.data.models.digest.WeeklyDigestMomentum

/**
 * `/digest`: the signed-in user's weekly digest ("Your Week"), mirroring `kurozora.app/digest`
 * and the iOS digest screen: a hero pick, shelves of new episodes, releases, recommendations and
 * birthdays, the week's watch stats, and a note on catalog growth.
 */
@Composable
fun DigestScreen(
    appState: KurozoraAppState,
    viewModel: DigestViewModel = kurozoraViewModel(key = "digest:${appState.activeSettingsScope}"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val isSignedIn = appState.isAuthenticated || appState.isMockKitMode

    LaunchedEffect(isSignedIn) {
        if (isSignedIn) viewModel.loadIfNeeded()
    }

    if (!isSignedIn) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.digest_title), color = colors.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.digest_sign_in_message), color = colors.textSecondary, textAlign = TextAlign.Center)
            TextButton(onClick = { appState.navigate("/sign-in") }) {
                Text(stringResource(R.string.nav_sign_in), color = colors.tint, fontWeight = FontWeight.SemiBold)
            }
        }
        return
    }

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item(key = "digest-header") {
                Text(
                    text = stringResource(R.string.digest_title),
                    color = colors.textPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            when {
                state.isLoading && state.sections.isEmpty() -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.tint)
                    }
                }
                state.error != null && state.sections.isEmpty() -> item(key = "error") {
                    ErrorState(message = state.error, onRetry = { viewModel.retry() })
                }
                state.hasLoaded && state.sections.isEmpty() -> item(key = "empty") {
                    Text(
                        text = stringResource(R.string.digest_empty),
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
                    )
                }
                else -> state.sections.forEach { section ->
                    item(key = section.key) {
                        DigestSection(section = section, state = state, appState = appState)
                    }
                }
            }
        }
    }
}

@Composable
private fun DigestSection(section: DigestSectionUi, state: DigestState, appState: KurozoraAppState) {
    when (section.kind) {
        WeeklyDigestSectionKind.hero -> DigestHero(section, state, appState)
        WeeklyDigestSectionKind.momentum -> section.momentum?.let { DigestMomentumCard(it, onSeeRecap = { appState.navigate("/recap") }) }
        WeeklyDigestSectionKind.growth -> DigestCaption(section.subtitle.orEmpty())
        else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            section.title?.let { SectionHeader(title = it, subtitle = section.subtitle, showSeeAll = false) }
            DigestShelf(section, state, appState)
        }
    }
}

@Composable
private fun DigestHero(section: DigestSectionUi, state: DigestState, appState: KurozoraAppState) {
    val show = section.itemIds.firstOrNull()?.let { state.shows[it] }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (show != null) {
            AnimeCard(
                show = show,
                libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.SHOWS, show.id, show.attributes.library?.status),
                onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, show.id, it) },
                onClick = { appState.navigateToEntity(show) },
                viewMode = MediaCardViewMode.Banner,
                modifier = Modifier.widthIn(max = 720.dp),
            )
        }
        section.subtitle?.let { DigestCaption(it, horizontalPadding = 0) }
    }
}

@Composable
private fun DigestShelf(section: DigestSectionUi, state: DigestState, appState: KurozoraAppState) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(
            items = section.itemIds,
            key = { index, id -> "${section.kind.name}_${id}_$index" },
        ) { _, id ->
            when (section.itemKind) {
                DigestItemKind.SHOW -> state.shows[id]?.let { show ->
                    AnimeCard(
                        show = show,
                        libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.SHOWS, show.id, show.attributes.library?.status),
                        onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, show.id, it) },
                        onClick = { appState.navigateToEntity(show) },
                    )
                } ?: ListMediaShimmerCard()
                DigestItemKind.GAME -> state.games[id]?.let { game ->
                    GameCard(
                        game = game,
                        libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.GAMES, game.id, game.attributes.library?.status),
                        onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.GAMES, game.id, it) },
                        onClick = { appState.navigateToEntity(game) },
                    )
                } ?: ListMediaShimmerCard()
                DigestItemKind.EPISODE -> state.episodes[id]?.let { episode ->
                    EpisodeCard(
                        episode = episode,
                        isWatched = appState.watchedEpisodes[episode.id] ?: (episode.attributes.watchStatus == WatchStatus.watched),
                        onToggleWatched = { appState.toggleEpisodeWatched(episode.id) },
                        onClick = { appState.navigateToEntity(episode) },
                    )
                } ?: ListMediaShimmerCard()
                DigestItemKind.PERSON -> state.people[id]?.let { person ->
                    PersonCard(person = person, onClick = { appState.navigateToEntity(person) })
                } ?: ListMediaShimmerCard()
                DigestItemKind.NONE -> Unit
            }
        }
    }
}

@Composable
private fun DigestCaption(text: String, horizontalPadding: Int = 24) {
    val colors = LocalKurozoraColors.current
    Text(
        text = text,
        color = colors.textSecondary,
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DigestMomentumCard(momentum: WeeklyDigestMomentum, onSeeRecap: () -> Unit) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val numbers = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val stats = remember(momentum) { digestMomentumStats(momentum) }
    val notes = remember(momentum) { digestMomentumNotes(momentum) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.bgSecondary)
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(stringResource(R.string.digest_momentum_caption), color = colors.textSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)

        if (stats.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                stats.forEach { stat ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = when (stat.kind) {
                                DigestStatKind.TIME -> formatDigestDuration(stat.value, numbers)
                                else -> numbers.format(stat.value)
                            },
                            color = colors.textPrimary,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(
                                when (stat.kind) {
                                    DigestStatKind.EPISODES -> R.string.digest_momentum_episodes
                                    DigestStatKind.TIME -> R.string.digest_momentum_time
                                    DigestStatKind.FINISHED -> R.string.digest_momentum_finished
                                }
                            ),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        notes.forEach { note ->
            Text(
                text = when (note) {
                    is DigestNote.Milestone -> stringResource(R.string.digest_milestone, numbers.format(note.remaining), numbers.format(note.milestone))
                    is DigestNote.Streak -> stringResource(R.string.digest_week_streak, numbers.format(note.weeks))
                },
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }

        TextButton(onClick = onSeeRecap) {
            Text(stringResource(R.string.digest_see_recap), color = colors.tint, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun formatDigestDuration(seconds: Int, numbers: NumberFormat): String {
    val (hours, minutes) = digestDurationParts(seconds)
    return when {
        hours > 0 && minutes > 0 -> stringResource(R.string.digest_duration_hours_minutes, numbers.format(hours), numbers.format(minutes))
        hours > 0 -> stringResource(R.string.digest_duration_hours, numbers.format(hours))
        else -> stringResource(R.string.digest_duration_minutes, numbers.format(minutes))
    }
}
