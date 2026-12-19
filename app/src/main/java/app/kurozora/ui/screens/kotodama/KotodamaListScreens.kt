package app.kurozora.ui.screens.kotodama

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteListScrollHandler
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import java.util.Locale

@Composable
private fun KotodamaScreenTitle(title: String, subtitle: String? = null) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = title, color = colors.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        if (subtitle != null) {
            Text(text = subtitle, color = colors.textSecondary, fontSize = 14.sp)
        }
    }
}

@Composable
private fun KotodamaEmptyText(text: String) {
    val colors = LocalKurozoraColors.current
    Text(
        text = text,
        color = colors.textSecondary,
        fontSize = 14.sp,
        modifier = Modifier.padding(32.dp),
    )
}

@Composable
private fun KotodamaCenteredProgress() {
    val colors = LocalKurozoraColors.current
    Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = colors.tint)
    }
}

// region Archive

/**
 * Kotodama archive (`/kotodama/archive`): past daily puzzles with solved/finished badges,
 * Pro/Kurozora+ only (the API answers others with an error that is shown as is).
 */
@Composable
fun KotodamaArchiveScreen(
    appState: KurozoraAppState,
    viewModel: KotodamaArchiveViewModel = kurozoraViewModel(key = "kotodama_archive"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val paged = state.paged
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        if (paged.items.isEmpty()) viewModel.load()
    }

    InfiniteListScrollHandler(
        listState = listState,
        hasMore = paged.hasMore,
        isLoadingMore = paged.isLoadingMore,
        isInitialLoading = paged.isLoading,
        onLoadMore = { viewModel.loadMore() },
    )

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "archive_header") {
                KotodamaScreenTitle(
                    title = stringResource(R.string.kotodama_archive),
                    subtitle = stringResource(R.string.kotodama_archive_description),
                )
            }
            when {
                paged.isLoading && paged.items.isEmpty() -> item(key = "archive_loading") { KotodamaCenteredProgress() }
                paged.error != null && paged.items.isEmpty() -> item(key = "archive_error") {
                    ErrorState(message = paged.error, onRetry = { viewModel.load() })
                }
                paged.items.isEmpty() -> item(key = "archive_empty") {
                    KotodamaEmptyText(stringResource(R.string.kotodama_no_archive))
                }
                else -> itemsIndexed(paged.items, key = { index, entry -> "${entry.id}_$index" }) { _, entry ->
                    val attrs = entry.attributes
                    Row(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.bgSecondary)
                            .clickable(enabled = isValidKotodamaDate(attrs.puzzleDate)) {
                                appState.navigate("/kotodama/archive/${attrs.puzzleDate}")
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.kotodama_daily_puzzle_number, attrs.puzzleNumber),
                                color = colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(text = attrs.puzzleDate, color = colors.textSecondary, fontSize = 12.sp)
                        }
                        val (icon, tint, label) = when {
                            attrs.isSolved -> Triple(Icons.Filled.CheckCircle, KotodamaPalette.hit, stringResource(R.string.kotodama_solved))
                            attrs.isFinished -> Triple(Icons.Filled.Cancel, colors.textSecondary, stringResource(R.string.kotodama_unsolved))
                            else -> Triple(Icons.Filled.RadioButtonUnchecked, colors.textSecondary, stringResource(R.string.kotodama_play))
                        }
                        Text(text = label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                    }
                }
            }
            if (paged.items.isNotEmpty()) {
                item(key = "archive_footer") {
                    PaginationFooter(
                        isLoadingMore = paged.isLoadingMore,
                        loadMoreError = paged.loadMoreError,
                        hasMore = paged.hasMore,
                        onRetry = { viewModel.loadMore() },
                    )
                }
            }
        }
    }
}

// endregion

// region Leaderboards

/**
 * Kotodama leaderboards (`/kotodama/leaderboards`): today's fastest solvers and the longest
 * daily streaks.
 */
@Composable
fun KotodamaLeaderboardsScreen(
    appState: KurozoraAppState,
    viewModel: KotodamaLeaderboardsViewModel = kurozoraViewModel(key = "kotodama_leaderboards"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()

    LaunchedEffect(Unit) {
        if (!state.hasLoadedCurrentTab) viewModel.load()
    }

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            item(key = "leaderboards_header") {
                KotodamaScreenTitle(title = stringResource(R.string.kotodama_leaderboards))
            }
            item(key = "leaderboards_tabs") {
                Row(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(KurozoraDimens.ShapeFull)
                        .background(colors.bgSecondary)
                        .padding(4.dp),
                ) {
                    KotodamaLeaderboardTab.entries.forEach { tab ->
                        val selected = state.tab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(KurozoraDimens.ShapeFull)
                                .background(if (selected) colors.tint else colors.bgSecondary)
                                .clickable { viewModel.selectTab(tab) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(
                                    if (tab == KotodamaLeaderboardTab.DAILY) R.string.kotodama_todays_fastest
                                    else R.string.kotodama_leaderboard_streaks
                                ),
                                color = if (selected) colors.btnTintedText else colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
            item(key = "leaderboards_spacer") { Spacer(Modifier.height(8.dp)) }

            when {
                state.isLoading && !state.hasLoadedCurrentTab -> item(key = "leaderboards_loading") { KotodamaCenteredProgress() }
                state.currentError != null && !state.hasLoadedCurrentTab -> item(key = "leaderboards_error") {
                    ErrorState(message = state.currentError, onRetry = { viewModel.load() })
                }
                state.tab == KotodamaLeaderboardTab.DAILY -> {
                    val entries = state.daily.orEmpty()
                    if (entries.isEmpty()) {
                        item(key = "daily_empty") { KotodamaEmptyText(stringResource(R.string.kotodama_no_solves)) }
                    } else {
                        itemsIndexed(entries, key = { index, entry -> "${entry.id}_$index" }) { index, entry ->
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 640.dp)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                            ) {
                                KotodamaLeaderboardRow(
                                    rank = entry.attributes.rank.takeIf { it > 0 } ?: (index + 1),
                                    entry = entry,
                                    onClick = { entry.user?.id?.let { appState.navigate("/profile/$it") } },
                                )
                            }
                        }
                    }
                }
                else -> {
                    val entries = state.streak.orEmpty()
                    if (entries.isEmpty()) {
                        item(key = "streak_empty") { KotodamaEmptyText(stringResource(R.string.kotodama_no_streaks)) }
                    } else {
                        itemsIndexed(entries, key = { index, entry -> "${entry.id}_$index" }) { index, entry ->
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 640.dp)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                            ) {
                                KotodamaUserRow(
                                    rank = entry.attributes.rank.takeIf { it > 0 } ?: (index + 1),
                                    user = entry.user,
                                    detail = stringResource(
                                        R.string.kotodama_streak_detail,
                                        entry.attributes.maxStreak,
                                        entry.attributes.currentStreak,
                                    ),
                                    trailing = entry.attributes.currentStreak.toString(),
                                    onClick = { entry.user?.id?.let { appState.navigate("/profile/$it") } },
                                )
                            }
                        }
                    }
                }
            }
            item(key = "leaderboards_bottom") { Spacer(Modifier.height(32.dp)) }
        }
    }
}

// endregion

// region Stats

/**
 * Signed-in player's Kotodama stats (`/kotodama/me/stats`): played, win rate, streaks,
 * averages and the guess distribution.
 */
@Composable
fun KotodamaStatsScreen(
    appState: KurozoraAppState,
    viewModel: KotodamaStatsViewModel = kurozoraViewModel(key = "kotodama_stats"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()

    LaunchedEffect(appState.currentUserId) { viewModel.load() }

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            item(key = "stats_header") { KotodamaScreenTitle(title = stringResource(R.string.kotodama_stats)) }

            val stats = state.stats
            when {
                state.isLoading && stats == null -> item(key = "stats_loading") { KotodamaCenteredProgress() }
                state.error != null && stats == null -> item(key = "stats_error") {
                    ErrorState(message = state.error, onRetry = { viewModel.load() })
                }
                stats == null || stats.attributes.gamesPlayed == 0 -> item(key = "stats_empty") {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.kotodama_no_stats),
                            color = colors.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.kotodama_no_stats_description),
                            color = colors.textSecondary,
                            fontSize = 14.sp,
                        )
                    }
                }
                else -> {
                    val attrs = stats.attributes
                    item(key = "stats_grid") {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 640.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatTile(stringResource(R.string.kotodama_games_played), attrs.gamesPlayed.toString(), Modifier.weight(1f))
                                StatTile(
                                    stringResource(R.string.kotodama_win_rate),
                                    "${(attrs.winRate * 100).toInt()}%",
                                    Modifier.weight(1f),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatTile(stringResource(R.string.kotodama_current_streak), attrs.currentStreak.toString(), Modifier.weight(1f))
                                StatTile(stringResource(R.string.kotodama_best_streak), attrs.maxStreak.toString(), Modifier.weight(1f))
                            }
                            if (attrs.gamesWon > 0) {
                                Text(
                                    text = stringResource(
                                        R.string.kotodama_average_guesses,
                                        String.format(Locale.getDefault(), "%.1f", attrs.averageGuesses),
                                    ),
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                            formatKotodamaDuration(attrs.averageDurationMs)?.let {
                                Text(
                                    text = stringResource(R.string.kotodama_average_time, it),
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                    item(key = "stats_distribution") {
                        KotodamaCard(
                            modifier = Modifier
                                .widthIn(max = 640.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(R.string.kotodama_guess_distribution),
                                    color = colors.textPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                val counts = (1..KOTODAMA_MAX_GUESSES).map { attrs.winsInGuesses(it) }
                                val busiest = counts.maxOrNull()?.coerceAtLeast(1) ?: 1
                                counts.forEachIndexed { index, count ->
                                    DistributionBar(
                                        guesses = index + 1,
                                        count = count,
                                        fraction = count.toFloat() / busiest,
                                        highlighted = count == busiest && count > 0,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item(key = "stats_bottom") { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = modifier
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = value, color = colors.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text(text = label, color = colors.textSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun DistributionBar(guesses: Int, count: Int, fraction: Float, highlighted: Boolean) {
    val colors = LocalKurozoraColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = guesses.toString(),
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(14.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.08f, 1f))
                    .clip(KurozoraDimens.ShapeMd)
                    .background(if (highlighted) KotodamaPalette.hit else colors.bgTertiary)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = count.toString(),
                    color = if (highlighted) KotodamaPalette.revealedLetter else colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

// endregion
