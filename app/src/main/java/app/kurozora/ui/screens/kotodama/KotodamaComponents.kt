package app.kurozora.ui.screens.kotodama

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.delay
import kurozorakit.data.enums.KotodamaTileState
import kurozorakit.data.models.kotodama.KotodamaLeaderboardEntry
import kurozorakit.data.models.kotodama.KotodamaUserStats
import kotlin.math.roundToInt

/** Tile colors matching iOS `KotodamaPalette` and the web `.kotodama-tile-*` classes. */
object KotodamaPalette {
    val hit = Color(0xFFFF9300)
    val present = Color(0xFFA550CC)
    val miss = Color(0xFF000000)
    val revealedLetter = Color(0xFFFFFFFF)

    fun color(state: KotodamaTileState): Color = when (state) {
        KotodamaTileState.hit -> hit
        KotodamaTileState.present -> present
        KotodamaTileState.miss -> miss
    }
}

/** Formats a millisecond duration as `m:ss` (or `h:mm:ss` past an hour). */
fun formatKotodamaDuration(durationMs: Long?): String? {
    val ms = durationMs?.takeIf { it > 0 } ?: return null
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

@Composable
fun KotodamaTileView(
    tile: KotodamaTile,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val target = when (tile) {
        is KotodamaTile.Revealed -> KotodamaPalette.color(tile.state)
        else -> Color.Transparent
    }
    val background by animateColorAsState(target, animationSpec = tween(250), label = "kotodamaTile")
    val borderColor = when (tile) {
        KotodamaTile.Empty -> colors.borderPrimary
        is KotodamaTile.Pending -> colors.textSecondary
        is KotodamaTile.Revealed -> Color.Transparent
    }
    val letter = when (tile) {
        KotodamaTile.Empty -> ""
        is KotodamaTile.Pending -> tile.letter.toString()
        is KotodamaTile.Revealed -> tile.letter.toString()
    }
    val stateLabel = (tile as? KotodamaTile.Revealed)?.state?.let { kotodamaTileStateLabel(it) }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(KurozoraDimens.ShapeMd)
            .background(background)
            .border(2.dp, borderColor, KurozoraDimens.ShapeMd)
            .semantics { if (stateLabel != null) contentDescription = "$letter, $stateLabel" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter,
            color = if (tile is KotodamaTile.Revealed) KotodamaPalette.revealedLetter else colors.textPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun kotodamaTileStateLabel(state: KotodamaTileState): String = stringResource(
    when (state) {
        KotodamaTileState.hit -> R.string.kotodama_tile_hit
        KotodamaTileState.present -> R.string.kotodama_tile_present
        KotodamaTileState.miss -> R.string.kotodama_tile_miss
    }
)

/**
 * The 6×5 board. The active row shakes whenever [shakeCount] increases.
 */
@Composable
fun KotodamaBoardView(
    board: KotodamaBoardState,
    shakeCount: Int,
    modifier: Modifier = Modifier,
) {
    val shake = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(shakeCount) {
        if (shakeCount == 0) return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        listOf(14f, -14f, 10f, -10f, 5f, -5f, 0f).forEach { shake.animateTo(it, tween(40)) }
    }

    Column(
        modifier = modifier.widthIn(max = 340.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        board.rows.forEachIndexed { rowIndex, row ->
            val rowOffset = if (rowIndex == board.activeRowIndex) shake.value.roundToInt() else 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(rowOffset, 0) },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { tile ->
                    KotodamaTileView(tile = tile, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * QWERTY on-screen keyboard tinted with the strongest feedback for each letter.
 */
@Composable
fun KotodamaKeyboardView(
    keyStates: Map<Char, KotodamaTileState>,
    enabled: Boolean,
    onLetter: (Char) -> Unit,
    onDelete: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    BoxWithConstraints(modifier = modifier.widthIn(max = 520.dp).fillMaxWidth()) {
        val spacing = 4.dp
        val keyWidth = ((maxWidth - spacing * 9) / 10).coerceAtMost(44.dp)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            KotodamaKeyboardRows.forEachIndexed { index, letters ->
                Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    if (index == KotodamaKeyboardRows.lastIndex) {
                        KotodamaKey(
                            label = stringResource(R.string.kotodama_enter),
                            background = colors.tint,
                            foreground = colors.btnTintedText,
                            width = keyWidth * 1.5f,
                            enabled = enabled,
                            onClick = onSubmit,
                        )
                    }
                    letters.forEach { letter ->
                        val state = keyStates[letter]
                        KotodamaKey(
                            label = letter.toString(),
                            background = state?.let { KotodamaPalette.color(it) } ?: colors.bgTertiary,
                            foreground = if (state != null) KotodamaPalette.revealedLetter else colors.textPrimary,
                            width = keyWidth,
                            enabled = enabled,
                            contentDescription = state?.let { "$letter, ${kotodamaTileStateLabel(it)}" },
                            onClick = { onLetter(letter) },
                        )
                    }
                    if (index == KotodamaKeyboardRows.lastIndex) {
                        KotodamaKey(
                            label = null,
                            background = colors.bgTertiary,
                            foreground = colors.textPrimary,
                            width = keyWidth * 1.5f,
                            enabled = enabled,
                            contentDescription = stringResource(R.string.kotodama_delete_letter),
                            onClick = onDelete,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KotodamaKey(
    label: String?,
    background: Color,
    foreground: Color,
    width: androidx.compose.ui.unit.Dp,
    enabled: Boolean,
    onClick: () -> Unit,
    contentDescription: String? = null,
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(50.dp)
            .clip(KurozoraDimens.ShapeMd)
            .background(background)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        if (label == null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Backspace,
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Text(
                text = label,
                color = foreground,
                fontSize = if (label.length > 1) 12.sp else 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

/** Card-style surface used across the Kotodama screens. */
@Composable
fun KotodamaCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp)
    ) {
        content()
    }
}

/** Live `HH:MM:SS` countdown to [nextPuzzleAtEpochSeconds]. */
@Composable
fun rememberKotodamaCountdown(nextPuzzleAtEpochSeconds: Long?): String? {
    val target = nextPuzzleAtEpochSeconds ?: return null
    val remaining by produceState(initialValue = target - System.currentTimeMillis() / 1000, target) {
        while (true) {
            value = target - System.currentTimeMillis() / 1000
            if (value <= 0) break
            delay(1_000)
        }
    }
    return formatKotodamaCountdown(remaining)
}

/** Current/best streak summary row. */
@Composable
fun KotodamaStreakRow(stats: KotodamaUserStats?, modifier: Modifier = Modifier) {
    val colors = LocalKurozoraColors.current
    val attrs = stats?.attributes
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.LocalFireDepartment,
            contentDescription = null,
            tint = colors.tint,
            modifier = Modifier.size(28.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.kotodama_current_streak),
                color = colors.textSecondary,
                fontSize = 12.sp,
            )
            Text(
                text = (attrs?.currentStreak ?: 0).toString(),
                color = colors.textPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = stringResource(R.string.kotodama_best_streak),
                color = colors.textSecondary,
                fontSize = 12.sp,
            )
            Text(
                text = (attrs?.maxStreak ?: 0).toString(),
                color = colors.textPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

/** "Today's Fastest" leaderboard peek with a See All action. */
@Composable
fun KotodamaLeaderboardPeek(
    entries: List<KotodamaLeaderboardEntry>,
    onSeeAll: () -> Unit,
    onUserClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.kotodama_todays_fastest),
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeFull)
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.kotodama_see_all),
                    color = colors.tint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (entries.isEmpty()) {
            Text(
                text = stringResource(R.string.kotodama_no_solves),
                color = colors.textSecondary,
                fontSize = 13.sp,
            )
        } else {
            entries.forEachIndexed { index, entry ->
                KotodamaLeaderboardRow(
                    rank = entry.attributes.rank.takeIf { it > 0 } ?: (index + 1),
                    entry = entry,
                    onClick = { entry.user?.id?.let(onUserClick) },
                )
            }
        }
    }
}

/** One ranked row on the daily leaderboard. */
@Composable
fun KotodamaLeaderboardRow(
    rank: Int,
    entry: KotodamaLeaderboardEntry,
    onClick: () -> Unit,
) {
    val time = formatKotodamaDuration(entry.attributes.durationMs)
    val detail = if (time != null) {
        stringResource(R.string.kotodama_guesses_and_time, entry.attributes.guessCount, KOTODAMA_MAX_GUESSES, time)
    } else {
        stringResource(R.string.kotodama_guesses_spent, entry.attributes.guessCount, KOTODAMA_MAX_GUESSES)
    }
    KotodamaUserRow(
        rank = rank,
        user = entry.user,
        detail = detail,
        onClick = onClick,
    )
}

/** Shared ranked user row (avatar, name, detail line). */
@Composable
fun KotodamaUserRow(
    rank: Int,
    user: kurozorakit.data.models.user.User?,
    detail: String,
    onClick: () -> Unit,
    trailing: String? = null,
) {
    val colors = LocalKurozoraColors.current
    val attrs = user?.attributes
    val rankColor = when (rank) {
        1 -> KotodamaPalette.hit
        2 -> KotodamaPalette.present
        else -> colors.textSecondary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeLg)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
            .clickable(enabled = user != null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "#$rank",
            color = rankColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(34.dp),
        )
        KurozoraCircularPortrait(
            name = attrs?.username.orEmpty(),
            imageUrl = attrs?.profile.usableImageUrl(),
            primaryColor = parseHexColor(attrs?.profile?.backgroundColor, colors.tint),
            size = 40.dp,
            fallbackRes = R.drawable.placeholder_user_profile,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = attrs?.username.orEmpty(),
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = detail,
                color = colors.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            Text(
                text = trailing,
                color = colors.tint,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Monospace share-grid preview (spoiler free). */
@Composable
fun KotodamaShareGridPreview(text: String, modifier: Modifier = Modifier) {
    val colors = LocalKurozoraColors.current
    Text(
        text = text,
        color = colors.textPrimary,
        fontFamily = FontFamily.Monospace,
        fontSize = 14.sp,
        lineHeight = 16.sp,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(colors.bgPrimary)
            .padding(8.dp),
    )
}
