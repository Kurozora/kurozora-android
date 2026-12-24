package app.kurozora.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.currentAppLocale
import app.kurozora.ui.R
import app.kurozora.ui.components.SectionHeaderRow
import app.kurozora.ui.theme.LocalKurozoraColors
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kurozorakit.data.enums.ParentalGuideRating

/**
 * Model for an item in [DetailStatsStrip], matching `kurozora-android`'s `StatItem`.
 */
data class DetailStatModel(
    val label: String,
    val value: String,
    val iconKey: String = label,
    val onClick: (() -> Unit)? = null,
)

/**
 * Model for a card in [ResponsiveInfoGrid], matching `kurozora-android`'s `InfoCardItem`.
 */
data class DetailInfoCardModel(
    val title: String,
    val value: String,
    val subtitle: String = "",
    val onClick: (() -> Unit)? = null,
)

/**
 * Information card titles are stable English keys (they also pick the icon and click action),
 * so every key used by an [InfoCard] or [DetailInfoCardModel] must map to a string resource here.
 */
val detailInfoLabelRes: Map<String, Int> = mapOf(
    "Age" to R.string.detail_info_age,
    "Aired" to R.string.detail_info_aired,
    "Artist" to R.string.detail_info_artist,
    "Birth Date" to R.string.detail_info_birth_date,
    "Blood Type" to R.string.detail_info_blood_type,
    "Broadcast" to R.string.detail_info_broadcast,
    "Chapters" to R.string.detail_info_chapters,
    "Chart Rank" to R.string.detail_info_chart_rank,
    "Copyright" to R.string.detail_info_copyright,
    "Country of Origin" to R.string.detail_info_country_of_origin,
    "Debut" to R.string.detail_info_debut,
    "Deceased" to R.string.detail_info_deceased,
    "Defunct" to R.string.detail_info_defunct,
    "Duration" to R.string.detail_info_duration,
    "Editions" to R.string.detail_info_editions,
    "Episodes" to R.string.detail_info_episodes,
    "Favorite Food" to R.string.detail_info_favorite_food,
    "Founded" to R.string.detail_info_founded,
    "Genres" to R.string.detail_info_genres,
    "Headquarters" to R.string.detail_info_headquarters,
    "Height" to R.string.detail_info_height,
    "Languages" to R.string.detail_info_languages,
    "Number" to R.string.detail_info_number,
    "Original Title" to R.string.detail_info_original_title,
    "Published" to R.string.detail_info_published,
    "Rating" to R.string.detail_info_rating,
    "Released" to R.string.detail_info_released,
    "Source" to R.string.detail_info_source,
    "Status" to R.string.detail_info_status,
    "Streaming" to R.string.detail_info_streaming,
    "Studio Type" to R.string.detail_info_studio_type,
    "Synced Lyrics" to R.string.detail_info_synced_lyrics,
    "TV Rating" to R.string.detail_info_tv_rating,
    "Themes" to R.string.detail_info_themes,
    "Type" to R.string.detail_info_type,
    "Views" to R.string.detail_info_views,
    "Volumes" to R.string.detail_info_volumes,
    "Weight" to R.string.detail_info_weight,
    "Zodiac" to R.string.detail_info_zodiac,
    "Seasons" to R.string.detail_info_seasons,
    "Pages" to R.string.detail_info_pages,
    "Read Time" to R.string.detail_info_read_time,
    "Playtime" to R.string.detail_info_playtime,
    "Release" to R.string.detail_info_release,
    "Season" to R.string.detail_info_season,
    "Parents Guide" to R.string.detail_info_parents_guide,
    "Country" to R.string.detail_info_country,
    "Studio" to R.string.detail_info_studio,
    "Measurements" to R.string.detail_info_measurements,
    "Born" to R.string.detail_info_born,
    "Episode Chart" to R.string.detail_info_episode_chart,
    "Song Chart" to R.string.detail_info_song_chart,
)

/** Localized label for an information card key, falling back to the key itself. */
@Composable
fun localizedDetailInfoTitle(title: String): String =
    detailInfoLabelRes.entries.firstOrNull { it.key.equals(title, ignoreCase = true) }
        ?.let { stringResource(it.value) }
        ?: title

/**
 * Maps a stat label / key to its crisp Material icon.
 */
fun detailStatIcon(iconKey: String): ImageVector = when {
    iconKey.contains("season", ignoreCase = true) -> Icons.Default.Event
    iconKey.contains("chart", ignoreCase = true) || iconKey.contains("rank", ignoreCase = true) -> Icons.Default.BarChart
    iconKey.contains("parent", ignoreCase = true) -> Icons.Default.Shield
    iconKey.contains("rated", ignoreCase = true) || iconKey.contains("rating", ignoreCase = true) || iconKey.contains("score", ignoreCase = true) -> Icons.Default.Star
    iconKey.contains("studio", ignoreCase = true) -> Icons.Default.Home
    iconKey.contains("country", ignoreCase = true) -> Icons.Default.Public
    iconKey.contains("review", ignoreCase = true) -> Icons.AutoMirrored.Filled.Comment
    iconKey.contains("language", ignoreCase = true) -> Icons.Default.Translate
    iconKey.contains("previous", ignoreCase = true) -> Icons.AutoMirrored.Filled.ArrowBack
    iconKey.contains("next", ignoreCase = true) -> Icons.AutoMirrored.Filled.ArrowForward
    iconKey.contains("anime", ignoreCase = true) || iconKey.contains("show", ignoreCase = true) -> Icons.Default.Movie
    iconKey.contains("manga", ignoreCase = true) || iconKey.contains("literature", ignoreCase = true) -> Icons.AutoMirrored.Filled.MenuBook
    iconKey.contains("game", ignoreCase = true) -> Icons.Default.SportsEsports
    iconKey.contains("episode", ignoreCase = true) -> Icons.Default.PlayCircleOutline
    iconKey.contains("song", ignoreCase = true) || iconKey.contains("music", ignoreCase = true) || iconKey.contains("artist", ignoreCase = true) -> Icons.Default.MusicNote
    iconKey.contains("debut", ignoreCase = true) || iconKey.contains("zodiac", ignoreCase = true) -> Icons.Default.AutoAwesome
    iconKey.contains("age", ignoreCase = true) -> Icons.Default.Cake
    iconKey.contains("born", ignoreCase = true) || iconKey.contains("birth", ignoreCase = true) -> Icons.Default.CalendarToday
    iconKey.contains("founded", ignoreCase = true) -> Icons.Default.Apartment
    iconKey.contains("status", ignoreCase = true) -> Icons.Default.Verified
    iconKey.contains("type", ignoreCase = true) -> Icons.Default.Category
    iconKey.contains("duration", ignoreCase = true) || iconKey.contains("length", ignoreCase = true) -> Icons.Default.AccessTime
    iconKey.contains("character", ignoreCase = true) -> Icons.Default.Person
    else -> Icons.Default.Info
}

/**
 * Maps an Information card title to its crisp Material icon.
 */
fun detailInfoIcon(title: String): ImageVector = when {
    title.equals("Type", ignoreCase = true) || title.equals("Studio Type", ignoreCase = true) -> Icons.Default.Category
    title.equals("Source", ignoreCase = true) -> Icons.AutoMirrored.Filled.MenuBook
    title.equals("Genres", ignoreCase = true) -> Icons.Default.Style
    title.equals("Themes", ignoreCase = true) -> Icons.Default.Palette
    title.equals("Episodes", ignoreCase = true) || title.equals("Seasons", ignoreCase = true) || title.equals("Number", ignoreCase = true) -> Icons.AutoMirrored.Filled.List
    title.equals("Volumes", ignoreCase = true) || title.equals("Chapters", ignoreCase = true) || title.equals("Pages", ignoreCase = true) || title.equals("Editions", ignoreCase = true) -> Icons.AutoMirrored.Filled.MenuBook
    title.equals("Duration", ignoreCase = true) || title.equals("Read Time", ignoreCase = true) || title.equals("Playtime", ignoreCase = true) -> Icons.Default.AccessTime
    title.equals("Broadcast", ignoreCase = true) -> Icons.Default.Tv
    title.equals("Views", ignoreCase = true) -> Icons.Default.PlayCircleOutline
    title.equals("Aired", ignoreCase = true) || title.equals("Published", ignoreCase = true) || title.equals("Released", ignoreCase = true) || title.equals("Release", ignoreCase = true) || title.equals("Season", ignoreCase = true) || title.equals("Birth Date", ignoreCase = true) || title.equals("Deceased", ignoreCase = true) || title.equals("Founded", ignoreCase = true) || title.equals("Defunct", ignoreCase = true) -> Icons.Default.CalendarToday
    title.equals("TV Rating", ignoreCase = true) || title.equals("Rating", ignoreCase = true) -> Icons.Default.Star
    title.equals("Parents Guide", ignoreCase = true) -> Icons.Default.Shield
    title.equals("Country of Origin", ignoreCase = true) || title.equals("Country", ignoreCase = true) -> Icons.Default.Flag
    title.equals("Languages", ignoreCase = true) -> Icons.Default.Language
    title.equals("Studio", ignoreCase = true) -> Icons.Default.Home
    title.equals("Artist", ignoreCase = true) || title.equals("Original Title", ignoreCase = true) || title.equals("Streaming", ignoreCase = true) || title.equals("Synced Lyrics", ignoreCase = true) -> Icons.Default.MusicNote
    title.equals("Debut", ignoreCase = true) || title.equals("Zodiac", ignoreCase = true) || title.equals("Favorite Food", ignoreCase = true) -> Icons.Default.AutoAwesome
    title.equals("Age", ignoreCase = true) -> Icons.Default.Cake
    title.equals("Height", ignoreCase = true) || title.equals("Weight", ignoreCase = true) || title.equals("Measurements", ignoreCase = true) -> Icons.Default.Straighten
    title.equals("Blood Type", ignoreCase = true) -> Icons.Default.Bloodtype
    title.equals("Status", ignoreCase = true) -> Icons.Default.Verified
    title.equals("Chart Rank", ignoreCase = true) -> Icons.Default.BarChart
    title.equals("Headquarters", ignoreCase = true) -> Icons.Default.LocationOn
    else -> Icons.Default.Info
}

/**
 * Reference-app horizontal stats strip (`DetailStatsRow` + `StatItem` from `kurozora-android`):
 * - Expanded (`>= 840.dp`): even `Row` with `weight(1f)` and `24.dp` spacing.
 * - Compact / Medium: `LazyRow` with `16.dp` horizontal content padding, `24.dp` spacing, and `widthIn(min = 96.dp)` per item.
 * - Zero vertical dividers.
 */
@Composable
fun DetailStatsStrip(
    stats: List<DetailStatModel>,
    modifier: Modifier = Modifier,
) {
    if (stats.isEmpty()) return

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (maxWidth >= 840.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                stats.forEach { stat ->
                    DetailStatItem(
                        stat = stat,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                itemsIndexed(stats, key = { idx, item -> "stat-${item.label}_$idx" }) { _, stat ->
                    DetailStatItem(
                        stat = stat,
                        modifier = Modifier.widthIn(min = 96.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DetailStatItem(
    stat: DetailStatModel,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val interactionModifier = if (stat.onClick != null) {
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = stat.onClick)
    } else {
        Modifier
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .then(interactionModifier)
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        val localizedLabel = localizedDetailInfoTitle(stat.label)
        Text(
            text = localizedLabel.uppercase(currentAppLocale()),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Icon(
            imageVector = detailStatIcon(stat.iconKey),
            contentDescription = localizedLabel,
            tint = colors.textPrimary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stat.value.ifBlank { "—" },
            fontSize = 12.sp,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Reference-app responsive Information card grid (`InfoCardItem` from `kurozora-android`):
 * - Uses `BoxWithConstraints` with adaptive column count (`< 600.dp -> 2`, `600–839.dp -> 3`, `>= 840.dp -> 4`).
 * - Renders `chunked` rows inside a `Column` with `weight(1f)` (zero nested scrollables).
 */
@Composable
fun ResponsiveInfoGrid(
    title: String = "Information",
    items: List<DetailInfoCardModel>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeaderRow(title = title, seeAllText = null, onSeeAllClick = null)
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            val columnCount = when {
                maxWidth >= 840.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items.chunked(columnCount).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { item ->
                            DetailInfoCardItem(
                                item = item,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size < columnCount) {
                            repeat(columnCount - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DetailInfoCardItem(
    item: DetailInfoCardModel,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(12.dp)
    val clickModifier = if (item.onClick != null) {
        Modifier.clickable(onClick = item.onClick)
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, shape)
            .then(clickModifier)
            .padding(12.dp)
            .heightIn(min = 112.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val localizedTitle = localizedDetailInfoTitle(item.title)
            Icon(
                imageVector = detailInfoIcon(item.title),
                contentDescription = localizedTitle,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = localizedTitle,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (item.onClick != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.value.ifBlank { "—" },
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        if (item.subtitle.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = item.subtitle,
                fontSize = 11.sp,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun parentalGuideRatingColor(
    rating: ParentalGuideRating,
    green: Color,
    orange: Color,
    red: Color,
): Color = when (rating) {
    ParentalGuideRating.none -> green
    ParentalGuideRating.mild -> Color(0xFFFACC15)
    ParentalGuideRating.moderate -> orange
    ParentalGuideRating.severe -> red
}

/**
 * Shared collapsible Synopsis / Biography / About section matching `DetailContent`'s
 * typography and `more`/`less` expansion pattern.
 */
@Composable
fun DetailCollapsibleTextSection(
    title: String,
    text: String,
    key: String,
    modifier: Modifier = Modifier,
    maxCollapsedLines: Int = 4,
    collapseThreshold: Int = 180,
) {
    if (text.isBlank()) return
    val colors = LocalKurozoraColors.current
    var isExpanded by remember(key) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = text,
            color = colors.textSecondary,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            maxLines = if (isExpanded) Int.MAX_VALUE else maxCollapsedLines,
            overflow = TextOverflow.Ellipsis
        )
        if (text.length > collapseThreshold) {
            Text(
                text = if (isExpanded) {
                    stringResource(R.string.action_less)
                } else {
                    stringResource(R.string.action_more)
                },
                color = colors.tint,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { isExpanded = !isExpanded }
            )
        }
    }
}

/**
 * Single column model for [ScheduleWeekStrip].
 */
data class ScheduleWeekDay(
    val dayOfWeek: DayOfWeek,
    val shortLabel: String,
    val dayOfMonth: Int,
    val isToday: Boolean,
    val isReleaseDay: Boolean,
    val dayOffsetFromToday: Int,
)

/**
 * Returns the whole-day offset from `today` to the `nextReleaseEpochSeconds` local date in [zoneId],
 * or `null` when [nextReleaseEpochSeconds] is `null`.
 */
fun scheduleReleaseDayOffset(
    nextReleaseEpochSeconds: Long?,
    nowEpochSeconds: Long = System.currentTimeMillis() / 1000L,
    zoneId: ZoneId = ZoneId.systemDefault(),
): Int? {
    val targetEpoch = nextReleaseEpochSeconds ?: return null
    val today = Instant.ofEpochSecond(nowEpochSeconds).atZone(zoneId).toLocalDate()
    val releaseDate = Instant.ofEpochSecond(targetEpoch).atZone(zoneId).toLocalDate()
    return ChronoUnit.DAYS.between(today, releaseDate).toInt()
}

/**
 * Builds the 7-day rolling schedule strip starting from today (`offset = 0..6`), marking today
 * and highlighting the next release day (either the exact date if within 0..6 days, or the
 * matching weekday if 7+ days in the future).
 */
fun buildScheduleWeekDays(
    nextReleaseEpochSeconds: Long?,
    nowEpochSeconds: Long = System.currentTimeMillis() / 1000L,
    zoneId: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
): List<ScheduleWeekDay> {
    val today = Instant.ofEpochSecond(nowEpochSeconds).atZone(zoneId).toLocalDate()
    val releaseDate = nextReleaseEpochSeconds?.let {
        Instant.ofEpochSecond(it).atZone(zoneId).toLocalDate()
    }
    val dayOffset = releaseDate?.let { ChronoUnit.DAYS.between(today, it).toInt() }

    return (0..6).map { offset ->
        val date = today.plusDays(offset.toLong())
        val isRelease = when {
            releaseDate == null || dayOffset == null || dayOffset < 0 -> false
            dayOffset in 0..6 -> offset == dayOffset
            else -> date.dayOfWeek == releaseDate.dayOfWeek
        }
        ScheduleWeekDay(
            dayOfWeek = date.dayOfWeek,
            shortLabel = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
            dayOfMonth = date.dayOfMonth,
            isToday = offset == 0,
            isReleaseDay = isRelease,
            dayOffsetFromToday = offset,
        )
    }
}

/**
 * 7-column rolling weekday schedule strip displayed directly below the episode/chapter countdown:
 * - Today displays a subtle outline ring
 * - The next release day displays a filled `colors.tint` circle with bold contrast text
 */
@Composable
fun ScheduleWeekStrip(
    nextReleaseEpochSeconds: Long?,
    modifier: Modifier = Modifier,
    nowEpochSeconds: Long = System.currentTimeMillis() / 1000L,
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val dayBucket = nowEpochSeconds / 60L
    val days = remember(nextReleaseEpochSeconds, dayBucket, locale) {
        buildScheduleWeekDays(
            nextReleaseEpochSeconds = nextReleaseEpochSeconds,
            nowEpochSeconds = nowEpochSeconds,
            locale = locale,
        )
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        days.forEach { day ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = day.shortLabel.take(3).uppercase(locale),
                    color = if (day.isReleaseDay) colors.tint else colors.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = if (day.isReleaseDay || day.isToday) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .then(
                            when {
                                day.isReleaseDay -> Modifier
                                    .background(colors.tint)
                                    .then(
                                        if (day.isToday) {
                                            Modifier.border(1.5.dp, colors.textPrimary.copy(alpha = 0.7f), CircleShape)
                                        } else {
                                            Modifier
                                        }
                                    )
                                day.isToday -> Modifier
                                    .background(colors.bgTertiary)
                                    .border(1.5.dp, colors.tint.copy(alpha = 0.65f), CircleShape)
                                else -> Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = day.dayOfMonth.toString(),
                        color = when {
                            day.isReleaseDay -> colors.btnTintedText
                            day.isToday -> colors.textPrimary
                            else -> colors.textSecondary
                        },
                        fontSize = 12.sp,
                        fontWeight = if (day.isReleaseDay || day.isToday) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
