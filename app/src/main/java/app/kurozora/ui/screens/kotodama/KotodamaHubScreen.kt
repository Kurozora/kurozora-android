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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.localizedErrorMessage
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.KotodamaGameStatus
import kurozorakit.data.models.kotodama.KotodamaGame

/**
 * Kotodama hub (`/kotodama`): today's daily puzzle card with countdown, streak and leaderboard
 * peek, plus entries to Unlimited, Archive, Leaderboards and Stats (mirrors iOS
 * `KotodamaHubCollectionViewController` and the web `minigames/kotodama/daily` page).
 */
@Composable
fun KotodamaHubScreen(
    appState: KurozoraAppState,
    viewModel: KotodamaHubViewModel = kurozoraViewModel(key = "kotodama_hub"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    var showHowToPlay by rememberSaveable { mutableStateOf(false) }
    val isAuthenticated = appState.isAuthenticated

    LaunchedEffect(isAuthenticated, appState.currentUserId) {
        viewModel.load(isAuthenticated = isAuthenticated)
    }

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.load(isAuthenticated = isAuthenticated, isRefresh = true) },
        enabled = isAuthenticated,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "kotodama_header") {
                KotodamaHeader(onHelp = { showHowToPlay = true })
            }

            item(key = "kotodama_daily") {
                Box(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    when {
                        state.requiresSignIn -> KotodamaSignInCard(onSignIn = { appState.navigate("/sign-in") })
                        state.isLoading && state.daily == null -> Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = colors.tint)
                        }
                        state.daily != null -> KotodamaDailyCard(
                            game = state.daily!!,
                            onPlay = { appState.navigate("/kotodama/daily") },
                        )
                        state.error != null -> ErrorState(
                            message = localizedErrorMessage(state.error!!),
                            onRetry = { viewModel.load(isAuthenticated = isAuthenticated) },
                        )
                    }
                }
            }

            if (isAuthenticated && state.daily != null) {
                item(key = "kotodama_streak") {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        KotodamaCard { KotodamaStreakRow(stats = state.stats) }
                    }
                }
                item(key = "kotodama_peek") {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        KotodamaLeaderboardPeek(
                            entries = state.topEntries,
                            onSeeAll = { appState.navigate("/kotodama/leaderboards") },
                            onUserClick = { appState.navigate("/profile/$it") },
                        )
                    }
                }
            }

            item(key = "kotodama_menu") {
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(KurozoraDimens.ShapeXl)
                        .background(colors.bgSecondary)
                ) {
                    KotodamaMenuRow(
                        icon = Icons.Filled.AllInclusive,
                        title = stringResource(R.string.kotodama_unlimited),
                        detail = stringResource(R.string.kotodama_unlimited_description),
                        onClick = { appState.navigate("/kotodama/unlimited") },
                    )
                    if (isAuthenticated) {
                        HorizontalDivider(color = colors.borderPrimary)
                        KotodamaMenuRow(
                            icon = Icons.Filled.CalendarMonth,
                            title = stringResource(R.string.kotodama_archive),
                            detail = stringResource(
                                if (appState.hasPremiumEntitlement) R.string.kotodama_archive_description
                                else R.string.kotodama_archive_locked
                            ),
                            locked = !appState.hasPremiumEntitlement,
                            onClick = {
                                if (appState.hasPremiumEntitlement) {
                                    appState.navigate("/kotodama/archive")
                                } else {
                                    appState.navigate("/kurozora-plus")
                                }
                            },
                        )
                    }
                    HorizontalDivider(color = colors.borderPrimary)
                    KotodamaMenuRow(
                        icon = Icons.Filled.EmojiEvents,
                        title = stringResource(R.string.kotodama_leaderboards),
                        detail = stringResource(R.string.kotodama_leaderboards_description),
                        onClick = { appState.navigate("/kotodama/leaderboards") },
                    )
                    if (isAuthenticated) {
                        HorizontalDivider(color = colors.borderPrimary)
                        KotodamaMenuRow(
                            icon = Icons.Filled.BarChart,
                            title = stringResource(R.string.kotodama_stats),
                            detail = stringResource(R.string.kotodama_stats_description),
                            onClick = { appState.navigate("/kotodama/me/stats") },
                        )
                    }
                }
            }

            item(key = "kotodama_footer") { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }

    if (showHowToPlay) {
        KotodamaHowToPlaySheet(onDismiss = { showHowToPlay = false })
    }
}

@Composable
private fun KotodamaHeader(onHelp: () -> Unit) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.kotodama_title),
                color = colors.textPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = stringResource(R.string.kotodama_tagline),
                color = colors.textSecondary,
                fontSize = 14.sp,
            )
        }
        IconButton(onClick = onHelp) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                contentDescription = stringResource(R.string.kotodama_how_to_play),
                tint = colors.tint,
            )
        }
    }
}

@Composable
private fun KotodamaDailyCard(game: KotodamaGame, onPlay: () -> Unit) {
    val colors = LocalKurozoraColors.current
    val attrs = game.attributes
    val countdown = rememberKotodamaCountdown(game.dailyPuzzle?.attributes?.nextPuzzleAt)
    val board = KotodamaBoardState.from(game, pendingGuess = "")

    KotodamaCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = game.puzzleNumber?.let { stringResource(R.string.kotodama_daily_puzzle_number, it) }
                            ?: stringResource(R.string.kotodama_title),
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    game.puzzleDate?.let {
                        Text(text = it, color = colors.textSecondary, fontSize = 12.sp)
                    }
                }
                KotodamaMiniGrid(board = board)
            }

            val status = when (attrs.status) {
                KotodamaGameStatus.won -> stringResource(R.string.kotodama_solved_in, attrs.guessCount, attrs.maxGuesses)
                KotodamaGameStatus.lost -> stringResource(R.string.kotodama_unsolved)
                KotodamaGameStatus.abandoned -> stringResource(R.string.kotodama_abandoned)
                KotodamaGameStatus.inProgress -> if (attrs.guessCount > 0) {
                    stringResource(R.string.kotodama_guesses_spent, attrs.guessCount, attrs.maxGuesses)
                } else {
                    null
                }
            }
            status?.let { Text(text = it, color = colors.textSecondary, fontSize = 14.sp) }

            Button(
                onClick = onPlay,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = colors.tint, contentColor = colors.btnTintedText),
            ) {
                Text(
                    text = stringResource(
                        when {
                            game.isFinished -> R.string.kotodama_view_result
                            attrs.guessCount > 0 -> R.string.kotodama_continue
                            else -> R.string.kotodama_play
                        }
                    ),
                    fontWeight = FontWeight.Bold,
                )
            }

            if (game.isFinished && countdown != null) {
                Text(
                    text = stringResource(R.string.kotodama_next_in, countdown),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

/** Small colored-squares preview of the daily board. */
@Composable
private fun KotodamaMiniGrid(board: KotodamaBoardState) {
    val colors = LocalKurozoraColors.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        board.rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                row.forEach { tile ->
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(KurozoraDimens.ShapeMd)
                            .background(
                                (tile as? KotodamaTile.Revealed)?.let { KotodamaPalette.color(it.state) }
                                    ?: colors.bgTertiary
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun KotodamaSignInCard(onSignIn: () -> Unit) {
    val colors = LocalKurozoraColors.current
    KotodamaCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.kotodama_sign_in_required),
                color = colors.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.kotodama_sign_in_required_description),
                color = colors.textSecondary,
                fontSize = 14.sp,
            )
            Button(
                onClick = onSignIn,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = colors.tint, contentColor = colors.btnTintedText),
            ) {
                Text(text = stringResource(R.string.nav_sign_in), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun KotodamaMenuRow(
    icon: ImageVector,
    title: String,
    detail: String,
    onClick: () -> Unit,
    locked: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(colors.tint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = colors.tint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(text = detail, color = colors.textSecondary, fontSize = 12.sp)
        }
        Icon(
            imageVector = if (locked) Icons.Filled.Lock else Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}
