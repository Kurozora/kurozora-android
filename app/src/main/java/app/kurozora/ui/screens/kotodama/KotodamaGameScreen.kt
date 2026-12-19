package app.kurozora.ui.screens.kotodama

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.usableImageUrl
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.localizedErrorMessage
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kurozorakit.data.enums.KotodamaGameMode
import kurozorakit.data.enums.KotodamaGameStatus
import kurozorakit.data.models.kotodama.KotodamaGame

/**
 * Kotodama game screen (`/kotodama/daily`, `/kotodama/unlimited`, `/kotodama/archive/{date}`,
 * `/kotodama/versus/{seed}`): board, on-screen and hardware keyboard, progressive hints,
 * result card with share grid, and the daily streak and leaderboard peek.
 */
@Composable
fun KotodamaGameScreen(
    puzzle: KotodamaPuzzle,
    appState: KurozoraAppState,
    viewModel: KotodamaGameViewModel = kurozoraViewModel(key = "kotodama_game:${puzzle.key}"),
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    val isAuthenticated = appState.isAuthenticated
    val focusRequester = remember { FocusRequester() }

    if (puzzle.requiresAccount && !isAuthenticated) {
        Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.kotodama_sign_in_required),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.kotodama_sign_in_required_description),
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                )
                Button(
                    onClick = { appState.navigate("/sign-in") },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.tint, contentColor = colors.btnTintedText),
                ) {
                    Text(stringResource(R.string.nav_sign_in), fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    LaunchedEffect(puzzle, isAuthenticated) {
        viewModel.start(puzzle, isAuthenticated)
    }

    LaunchedEffect(state.game?.id) {
        if (state.game != null) runCatching { focusRequester.requestFocus() }
    }

    when {
        state.isLoading && state.game == null -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.tint)
            }
            return
        }
        state.game == null -> {
            ErrorState(
                message = state.loadError?.let { localizedErrorMessage(it) },
                onRetry = { viewModel.retry() },
            )
            return
        }
    }

    val game = state.game ?: return
    val board = state.board ?: return
    val shareText = game.shareGrid
    val kotodamaTitle = stringResource(R.string.kotodama_title)
    val copiedMessage = stringResource(R.string.kotodama_copied)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.Enter, Key.NumPadEnter -> { viewModel.submitGuess(); true }
                    Key.Backspace, Key.Delete -> { viewModel.deleteLetter(); true }
                    else -> {
                        val char = event.utf16CodePoint.toChar()
                        if (char.isLetter() && char.uppercaseChar() in 'A'..'Z') {
                            viewModel.typeLetter(char)
                            true
                        } else {
                            false
                        }
                    }
                }
            }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        KotodamaGameTitle(game = game, puzzle = state.puzzle)

        KotodamaBoardView(board = board, shakeCount = state.shakeCount, modifier = Modifier.fillMaxWidth())

        val message = state.message ?: state.messageRes?.let { stringResource(it) }
        if (message != null) {
            Text(
                text = message,
                color = colors.dangerRed,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }

        if (!game.isFinished) {
            KotodamaHintCard(game = game)
            KotodamaKeyboardView(
                keyStates = board.keyboard,
                enabled = !state.isSubmitting,
                onLetter = viewModel::typeLetter,
                onDelete = viewModel::deleteLetter,
                onSubmit = viewModel::submitGuess,
            )
        } else {
            KotodamaResultCard(
                game = game,
                shareText = shareText,
                isStartingNewWord = state.isStartingNewWord,
                onSubjectClick = { route -> appState.navigate(route) },
                onShare = {
                    ExternalLinkUtils.shareText(context, kotodamaTitle, shareText)
                },
                onCopy = {
                    if (ExternalLinkUtils.copyToClipboard(context, kotodamaTitle, shareText)) {
                        appState.presentAlert(title = kotodamaTitle, message = copiedMessage)
                    }
                },
                onNewWord = viewModel::startNewWord,
                onPlayUnlimited = { appState.navigate("/kotodama/unlimited") },
            )
        }

        game.challenger?.let { challenger -> KotodamaChallengerCard(challenger = challenger) }

        if (state.isDaily && isAuthenticated) {
            KotodamaCard(modifier = Modifier.widthIn(max = 640.dp)) { KotodamaStreakRow(stats = state.stats) }
            KotodamaLeaderboardPeek(
                entries = state.topEntries,
                onSeeAll = { appState.navigate("/kotodama/leaderboards") },
                onUserClick = { appState.navigate("/profile/$it") },
                modifier = Modifier.widthIn(max = 640.dp),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun KotodamaGameTitle(game: KotodamaGame, puzzle: KotodamaPuzzle) {
    val colors = LocalKurozoraColors.current
    val title = when {
        game.attributes.mode == KotodamaGameMode.daily && game.puzzleNumber != null ->
            stringResource(R.string.kotodama_daily_puzzle_number, game.puzzleNumber!!)
        game.attributes.mode == KotodamaGameMode.archive && game.puzzleDate != null ->
            stringResource(R.string.kotodama_archive_puzzle_title, game.puzzleNumber ?: 0, game.puzzleDate!!)
        game.attributes.mode == KotodamaGameMode.versus || puzzle is KotodamaPuzzle.Versus ->
            stringResource(R.string.kotodama_versus)
        else -> stringResource(R.string.kotodama_unlimited)
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, color = colors.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            text = kotodamaSubjectKindLabel(game.subjectType),
            color = colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Localized label for the answer's catalog kind (`shows`, `characters`, ...). */
@Composable
fun kotodamaSubjectKindLabel(subjectType: String?): String = stringResource(
    when (subjectType?.lowercase()) {
        "shows", "anime" -> R.string.kotodama_subject_anime
        "literatures", "manga" -> R.string.kotodama_subject_manga
        "games" -> R.string.kotodama_subject_game
        "characters" -> R.string.kotodama_subject_character
        "people", "persons" -> R.string.kotodama_subject_person
        "studios" -> R.string.kotodama_subject_studio
        "songs" -> R.string.kotodama_subject_song
        else -> R.string.kotodama_subject_word
    }
)

@Composable
private fun KotodamaHintCard(game: KotodamaGame) {
    val colors = LocalKurozoraColors.current
    val posterUrl = game.poster.usableImageUrl()
    val hints = game.hints

    KotodamaCard(modifier = Modifier.widthIn(max = 640.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (posterUrl != null) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = stringResource(R.string.kotodama_hint_image),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(56.dp)
                        .height(80.dp)
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.bgTertiary),
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Lightbulb,
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.kotodama_hint),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (hints.isEmpty()) {
                    Text(
                        text = stringResource(R.string.kotodama_hint_locked),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                    )
                } else {
                    hints.forEach { Text(text = it, color = colors.textPrimary, fontSize = 14.sp) }
                }
            }
        }
    }
}

@Composable
private fun KotodamaResultCard(
    game: KotodamaGame,
    shareText: String,
    isStartingNewWord: Boolean,
    onSubjectClick: (String) -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onNewWord: () -> Unit,
    onPlayUnlimited: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val attrs = game.attributes
    val headline = when (attrs.status) {
        KotodamaGameStatus.won -> stringResource(R.string.kotodama_solved_in, attrs.guessCount, attrs.maxGuesses)
        KotodamaGameStatus.lost -> stringResource(R.string.kotodama_out_of_guesses, game.answer?.uppercase().orEmpty())
        else -> stringResource(R.string.kotodama_abandoned)
    }
    val subjectRoute = kotodamaSubjectRoute(game.subject?.type, game.subject?.id)
    val posterUrl = game.poster.usableImageUrl()
    val isPractice = attrs.mode == KotodamaGameMode.unlimited || attrs.mode == KotodamaGameMode.versus

    KotodamaCard(modifier = Modifier.widthIn(max = 640.dp)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = headline,
                color = colors.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            game.answer?.let { answer ->
                Text(
                    text = answer.uppercase(),
                    color = KotodamaPalette.hit,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 6.sp,
                )
            }
            game.hints.forEach {
                Text(text = it, color = colors.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
            }

            if (subjectRoute != null) {
                Row(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.bgTertiary)
                        .clickable { onSubjectClick(subjectRoute) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (posterUrl != null) {
                        AsyncImage(
                            model = posterUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(40.dp)
                                .height(56.dp)
                                .clip(KurozoraDimens.ShapeMd),
                        )
                    }
                    Column {
                        Text(
                            text = kotodamaSubjectKindLabel(game.subject?.type ?: game.subjectType),
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                        )
                        Text(
                            text = stringResource(R.string.kotodama_view_details),
                            color = colors.tint,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            KotodamaShareGridPreview(text = shareText)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onShare,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.tint, contentColor = colors.btnTintedText),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_share), fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onCopy) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = colors.tint, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_copy), color = colors.tint)
                }
            }

            OutlinedButton(
                onClick = if (isPractice) onNewWord else onPlayUnlimited,
                enabled = !isStartingNewWord,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(if (isPractice) R.string.kotodama_new_word else R.string.kotodama_play_unlimited),
                    color = colors.tint,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun KotodamaChallengerCard(challenger: KotodamaGame) {
    val colors = LocalKurozoraColors.current
    val attrs = challenger.attributes
    val text = when (attrs.status) {
        KotodamaGameStatus.won -> stringResource(R.string.kotodama_versus_challenger_solved, attrs.guessCount, attrs.maxGuesses)
        KotodamaGameStatus.inProgress -> stringResource(R.string.kotodama_versus_challenger_playing)
        else -> stringResource(R.string.kotodama_versus_challenger_unsolved)
    }
    KotodamaCard(modifier = Modifier.widthIn(max = 640.dp)) {
        Text(text = text, color = colors.textPrimary, fontSize = 14.sp)
    }
}
