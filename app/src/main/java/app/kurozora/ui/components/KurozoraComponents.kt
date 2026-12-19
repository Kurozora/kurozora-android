package app.kurozora.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.SelectableLibraryStatuses
import app.kurozora.core.util.localizedLabelFor
import app.kurozora.ui.R
import app.kurozora.ui.model.AppIconOption
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.KKLibrary

/**
 * CompositionLocal reflecting the user's persisted Haptic Feedback preference (`appState.hapticsEnabled`).
 */
val LocalHapticsEnabled = compositionLocalOf { true }

/**
 * Triggers subtle platform haptic feedback when [enabled] is true.
 */
fun performAppHaptic(
    haptic: HapticFeedback,
    enabled: Boolean,
    type: HapticFeedbackType = HapticFeedbackType.LongPress,
) {
    if (enabled) {
        haptic.performHapticFeedback(type)
    }
}

/**
 * Vector icon mapping corresponding to `/images/sprite.svg` symbol IDs observed on `https://kurozora.app`.
 */
fun kurozoraSymbolIcon(symbolId: String): ImageVector = when (symbolId) {
    "house" -> Icons.Default.Home
    "feed", "bubble_left_and_bubble_right" -> Icons.Default.DynamicFeed
    "calendar" -> Icons.Default.CalendarMonth
    "chart_bar", "chart_bar_fill" -> Icons.Default.Leaderboard
    "trophy", "leaderboard" -> Icons.Default.EmojiEvents
    "tv", "tv_fill" -> Icons.Default.Tv
    "library", "collections_bookmark" -> Icons.Default.CollectionsBookmark
    "book" -> Icons.Default.Book
    "gamecontroller" -> Icons.Default.SportsEsports
    "music_note", "music_note_fill" -> Icons.Default.MusicNote
    "totoro" -> Icons.Default.Pets
    "person", "person_fill" -> Icons.Default.Person
    "building_2", "building_2_fill" -> Icons.Default.Apartment
    "magnifyingglass" -> Icons.Default.Search
    "app_badge", "bell", "bell_fill" -> Icons.Default.Notifications
    "xmark", "xmark_circle" -> Icons.Default.Close
    "line_3_horizontal" -> Icons.Default.Menu
    "line_3_horizontal_decrease_circle" -> Icons.Default.FilterList
    "arrow_up_arrow_down_circle" -> Icons.Default.SwapVert
    "questionmark" -> Icons.AutoMirrored.Filled.HelpOutline
    "chevron_forward" -> Icons.AutoMirrored.Filled.KeyboardArrowRight
    "chevron_backward" -> Icons.AutoMirrored.Filled.ArrowBack
    "chevron_down_stroke" -> Icons.Default.KeyboardArrowDown
    "play_fill", "play_circle_circle_fill" -> Icons.Default.PlayArrow
    "pause_fill" -> Icons.Default.Pause
    "ellipsis" -> Icons.Default.MoreHoriz
    "checkmark", "checkmark_circle" -> Icons.Default.Check
    "pencil" -> Icons.Default.Edit
    "square_and_arrow_up_fill" -> Icons.Default.Share
    "document_on_document_fill" -> Icons.Default.ContentCopy
    "heart", "heart_fill" -> Icons.Default.Favorite
    "star", "star_fill", "star_rating" -> Icons.Default.Star
    "lock_fill" -> Icons.Default.Lock
    "recap" -> Icons.Default.AutoAwesome
    "kotodama" -> Icons.Default.GridView
    "settings", "gear" -> Icons.Default.Settings
    "crown", "hammer", "rocket", "seal" -> Icons.Default.EmojiEvents
    else -> Icons.Default.Verified
}

/**
 * Replicates `<div id="app-icon" style="border-radius: 26%; height: 32px; width: 32px;">`
 * with inner `border-black/20` squircle frame.
 */
@Composable
fun KurozoraAppIconSquircle(
    icon: AppIconOption,
    size: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    val colors = LocalKurozoraColors.current
    if (icon.drawableRes != null) {
        Box(
            modifier = modifier
                .size(size)
                .clip(KurozoraDimens.ShapeSquircle26),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(icon.drawableRes),
                contentDescription = icon.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(0.5.dp, colors.iconFrameBorder, KurozoraDimens.ShapeSquircle26)
            )
        }
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(KurozoraDimens.ShapeSquircle26)
                .background(
                    Brush.linearGradient(
                        colors = listOf(icon.primaryColor, icon.secondaryColor)
                    )
                )
                .border(1.dp, colors.iconFrameBorder, KurozoraDimens.ShapeSquircle26),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = icon.symbolLabel,
                color = Color.White,
                fontSize = (size.value * 0.44f).sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

/**
 * Sleek library status pill button matching `kurozora-android`'s `LibraryStatusButton`:
 * - `30.dp` height, `RoundedCornerShape(50.dp)` orange pill with flexible `widthIn(min = ...)` so status
 *   labels like `"Planning"`, `"Watching"`, `"Completed"`, `"Interested"` never truncate with `"..."`.
 * - Crisp Material 3 picker dialog with per-status icons, tinted active row, and red `"Remove"` option.
 */
@Composable
fun LibraryStatusPillButton(
    kind: KKLibrary.Kind,
    currentStatus: KKLibrary.Status,
    onStatusSelected: (KKLibrary.Status) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val colors = LocalKurozoraColors.current
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    var showDialog by remember { mutableStateOf(false) }

    val statusText = if (currentStatus == KKLibrary.Status.NONE) {
        stringResource(R.string.action_add)
    } else {
        currentStatus.localizedLabelFor(kind)
    }

    Row(
        modifier = modifier
            .height(30.dp)
            .widthIn(min = if (compact) 84.dp else 94.dp)
            .clip(RoundedCornerShape(50.dp))
            .background(colors.tint)
            .clickable { showDialog = true }
            .padding(
                start = if (compact) 12.dp else 14.dp,
                end = if (compact) 8.dp else 10.dp,
                top = 4.dp,
                bottom = 4.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally)
    ) {
        Text(
            text = statusText,
            color = colors.btnTintedText,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            imageVector = Icons.Filled.ArrowDropDown,
            contentDescription = stringResource(R.string.cd_select_library_status),
            tint = colors.btnTintedText,
            modifier = Modifier.size(16.dp)
        )
    }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false }) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.bgSecondary,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .width(236.dp)
                    .border(1.dp, colors.borderPrimary, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)) {
                    SelectableLibraryStatuses.forEach { status ->
                        val isSelected = currentStatus == status
                        TextButton(
                            onClick = {
                                showDialog = false
                                performAppHaptic(haptic, hapticsEnabled, HapticFeedbackType.TextHandleMove)
                                onStatusSelected(status)
                            },
                            colors = ButtonDefaults.textButtonColors(
                                containerColor = if (isSelected) colors.tint.copy(alpha = 0.16f) else Color.Transparent,
                                contentColor = if (isSelected) colors.tint else colors.textPrimary
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = when (status) {
                                        KKLibrary.Status.INPROGRESS -> Icons.Filled.PlayArrow
                                        KKLibrary.Status.PLANNING -> Icons.Filled.Schedule
                                        KKLibrary.Status.COMPLETED -> Icons.Filled.Done
                                        KKLibrary.Status.ONHOLD -> Icons.Filled.Pause
                                        KKLibrary.Status.DROPPED -> Icons.Filled.Clear
                                        KKLibrary.Status.INTERESTED -> Icons.Filled.Star
                                        KKLibrary.Status.IGNORED -> Icons.Filled.Block
                                        else -> Icons.AutoMirrored.Filled.HelpOutline
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = status.localizedLabelFor(kind),
                                    fontSize = 14.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (currentStatus != KKLibrary.Status.NONE) {
                        HorizontalDivider(
                            color = colors.borderPrimary,
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp)
                        )
                        TextButton(
                            onClick = {
                                showDialog = false
                                performAppHaptic(haptic, hapticsEnabled, HapticFeedbackType.LongPress)
                                onStatusSelected(KKLibrary.Status.NONE)
                            },
                            colors = ButtonDefaults.textButtonColors(
                                containerColor = colors.dangerRed.copy(alpha = 0.12f),
                                contentColor = colors.dangerRed
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = stringResource(R.string.action_remove),
                                    tint = colors.dangerRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_remove),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.dangerRed,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Unified horizontal underlined library status tab strip shared by Own Library (`LibraryScreen`)
 * and Other-User Library Detail (`ProfileScreen`).
 */
@Composable
fun LibraryStatusTabStrip(
    kind: KKLibrary.Kind,
    selectedStatus: KKLibrary.Status?,
    onStatusSelected: (KKLibrary.Status) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            SelectableLibraryStatuses.forEach { status ->
                val active = selectedStatus == status
                Column(
                    modifier = Modifier
                        .clickable { onStatusSelected(status) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = status.localizedLabelFor(kind),
                        color = if (active) colors.textPrimary else colors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                    Box(
                        modifier = Modifier
                            .width(58.dp)
                            .height(2.dp)
                            .background(if (active) colors.tint else Color.Transparent),
                    )
                }
            }
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = colors.borderPrimary.copy(alpha = 0.6f),
        )
    }
}

/**
 * 5-star rating row delegating to [KurozoraStarRating] (filled + half + outlined stars).
 */
@Composable
fun StarRatingRow(
    score: Double,
    modifier: Modifier = Modifier,
    showNumeric: Boolean = true,
    starSize: Dp = 14.dp
) {
    KurozoraStarRating(
        score = score,
        modifier = modifier,
        showNumeric = showNumeric,
        starSize = starSize
    )
}
