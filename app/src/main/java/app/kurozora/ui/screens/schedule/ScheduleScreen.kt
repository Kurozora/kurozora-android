package app.kurozora.ui.screens.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.formatDisplayDate
import app.kurozora.di.kurozoraViewModel
import java.time.DayOfWeek as JavaDayOfWeek
import java.time.LocalDate as JavaLocalDate
import java.time.format.TextStyle
import java.util.Locale
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.cards.AnimeCard
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.components.cards.LiteratureCard
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.KKScheduleType

/**
 * Real `ScheduleScreen` (`/schedule`) displaying daily broadcast and release schedules
 * across Anime, Manga, and Games with real weekday-to-date querying (`YYYY-MM-DD`).
 */
@Composable
fun ScheduleScreen(
    appState: KurozoraAppState,
    viewModel: ScheduleViewModel = kurozoraViewModel(key = "schedule")
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val state by viewModel.state.collectAsState()

    val mediaTypeLabel = when (state.selectedType) {
        KKScheduleType.shows -> stringResource(R.string.nav_anime)
        KKScheduleType.literatures -> stringResource(R.string.nav_manga)
        KKScheduleType.games -> stringResource(R.string.nav_games)
    }
    val scheduleTitle = stringResource(R.string.schedule_title)
    val todayLabel = stringResource(R.string.schedule_today)
    val seasonalLabel = stringResource(R.string.air_season_title)

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        item(key = "schedule-header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "$mediaTypeLabel · $scheduleTitle",
                            color = colors.textPrimary,
                            fontSize = 25.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        val daySummary = state.selectedDayOption?.let { option ->
                            val fullDay = localizedFullWeekday(option, locale)
                            val monthDay = localizedMonthDay(option, locale)
                            "$fullDay, $monthDay" + if (option.isToday) " · $todayLabel" else ""
                        } ?: state.selectedDate
                        Text(
                            text = daySummary,
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                            .clickable {
                                val seasonRoute = when (state.selectedType) {
                                    KKScheduleType.literatures -> "/manga/seasons"
                                    KKScheduleType.games -> "/games/seasons"
                                    KKScheduleType.shows -> "/anime/seasons"
                                }
                                appState.navigate(seasonRoute)
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = seasonalLabel,
                            tint = colors.tint,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = seasonalLabel,
                            color = colors.tint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 1. Anime / Manga / Games Tabs (KKScheduleType)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        KKScheduleType.shows to stringResource(R.string.nav_anime),
                        KKScheduleType.literatures to stringResource(R.string.nav_manga),
                        KKScheduleType.games to stringResource(R.string.nav_games),
                    ).forEach { (type, label) ->
                        val active = state.selectedType == type
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(KurozoraDimens.ShapeLg)
                                .background(if (active) colors.tint else colors.bgSecondary)
                                .border(1.dp, if (active) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeLg)
                                .clickable { viewModel.selectType(type) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) colors.btnTintedText else colors.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 2. Weekday Selector Pills with Real Calendar Dates
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.dayOptions.forEach { option ->
                        val selected = state.selectedDay == option.dayOfWeek
                        Column(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeLg)
                                .background(if (selected) colors.tint else colors.bgSecondary)
                                .border(1.dp, if (selected) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeLg)
                                .clickable { viewModel.selectDay(option.dayOfWeek) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = localizedShortWeekday(option, locale),
                                color = if (selected) colors.btnTintedText else colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = if (option.isToday) todayLabel else localizedMonthDay(option, locale),
                                color = if (selected) colors.btnTintedText.copy(alpha = 0.9f) else colors.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        when {
            state.isLoading -> {
                item(key = "schedule-loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 56.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = colors.tint)
                    }
                }
            }
            state.errorMessage != null -> {
                item(key = "schedule-error") {
                    ErrorState(
                        message = state.errorMessage.orEmpty(),
                        onRetry = { viewModel.refresh() }
                    )
                }
            }
            state.activeCount == 0 -> {
                item(key = "schedule-empty") {
                    val dayText = state.selectedDayOption?.let {
                        "${localizedFullWeekday(it, locale)}, ${localizedMonthDay(it, locale)}"
                    } ?: state.selectedDate
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.schedule_empty_fmt, mediaTypeLabel.lowercase(locale), dayText),
                            color = colors.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
            }
            else -> {
                when (state.selectedType) {
                    KKScheduleType.shows -> {
                        itemsIndexed(
                            items = state.shows,
                            key = { idx, show -> "sched-show-${show.id}-$idx" }
                        ) { _, show ->
                            val airTimeLabel = formatBroadcastTime(show.attributes.nextBroadcastAt ?: show.attributes.airTime)
                                ?: show.attributes.airDay
                                ?: state.selectedDate
                            val countBadge = show.attributes.episodeCount.takeIf { it > 0 }?.let {
                                stringResource(R.string.schedule_eps_short, it)
                            } ?: show.attributes.type.name
                            val topLabel = listOfNotNull(airTimeLabel, countBadge)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                            AnimeCard(
                                show = show,
                                libraryStatus = appState.getLibraryStatus(
                                    KKLibrary.Kind.SHOWS,
                                    show.id,
                                    show.attributes.library?.status
                                ),
                                onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, show.id, it) },
                                onClick = { appState.navigateToEntity(show) },
                                viewMode = MediaCardViewMode.List,
                                topTitle = topLabel,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            )
                        }
                    }
                    KKScheduleType.literatures -> {
                        itemsIndexed(
                            items = state.literatures,
                            key = { idx, lit -> "sched-lit-${lit.id}-$idx" }
                        ) { _, lit ->
                            val timeLabel = lit.attributes.publicationTime?.takeIf { it.isNotBlank() }
                                ?: lit.attributes.publicationDay?.takeIf { it.isNotBlank() }
                                ?: state.selectedDate
                            val chapterBadge = when {
                                lit.attributes.chapterCount > 0 -> stringResource(R.string.schedule_ch_short, lit.attributes.chapterCount)
                                lit.attributes.volumeCount > 0 -> stringResource(R.string.schedule_vol_short, lit.attributes.volumeCount)
                                else -> lit.attributes.type.name
                            }
                            val topLabel = listOfNotNull(timeLabel, chapterBadge)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                            LiteratureCard(
                                literature = lit,
                                libraryStatus = appState.getLibraryStatus(
                                    KKLibrary.Kind.LITERATURES,
                                    lit.id,
                                    lit.attributes.library?.status
                                ),
                                onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, it) },
                                onClick = { appState.navigateToEntity(lit) },
                                viewMode = MediaCardViewMode.List,
                                topTitle = topLabel,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            )
                        }
                    }
                    KKScheduleType.games -> {
                        itemsIndexed(
                            items = state.games,
                            key = { idx, game -> "sched-game-${game.id}-$idx" }
                        ) { _, game ->
                            val timeLabel = game.attributes.publicationTime?.takeIf { it.isNotBlank() }
                                ?: game.attributes.publishedAt?.let { formatDisplayDate(it, locale) }
                                ?: game.attributes.publicationDay?.takeIf { it.isNotBlank() }
                                ?: state.selectedDate
                            val editionBadge = game.attributes.editionCount.takeIf { it > 0 }?.let {
                                stringResource(R.string.schedule_ed_short, it)
                            } ?: game.attributes.type.name
                            val topLabel = listOfNotNull(timeLabel, editionBadge)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                            GameCard(
                                game = game,
                                libraryStatus = appState.getLibraryStatus(
                                    KKLibrary.Kind.GAMES,
                                    game.id,
                                    game.attributes.library?.status
                                ),
                                onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.GAMES, game.id, it) },
                                onClick = { appState.navigateToEntity(game) },
                                viewMode = MediaCardViewMode.List,
                                topTitle = topLabel,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            }
        }

        item(key = "schedule-footer") {
            KurozoraGlobalFooter(
                onNavigate = { appState.navigate(it) },
                onExternalLink = { t, u -> appState.presentAlert(t, "External destination: $u") }
            )
        }
        }
    }
}

private fun formatBroadcastTime(instant: Instant?): String? {
    if (instant == null) return null
    return runCatching {
        val local = instant.toLocalDateTime(TimeZone.currentSystemDefault())
        val hh = local.hour.toString().padStart(2, '0')
        val mm = local.minute.toString().padStart(2, '0')
        "$hh:$mm"
    }.getOrNull()
}

private fun localizedFullWeekday(option: ScheduleDayOption, locale: Locale): String =
    runCatching {
        JavaDayOfWeek.valueOf(option.dayOfWeek.name)
            .getDisplayName(TextStyle.FULL, locale)
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }.getOrDefault(option.fullLabel)

private fun localizedShortWeekday(option: ScheduleDayOption, locale: Locale): String =
    runCatching {
        JavaDayOfWeek.valueOf(option.dayOfWeek.name)
            .getDisplayName(TextStyle.SHORT, locale)
            .uppercase(locale)
    }.getOrDefault(option.shortLabel)

private fun localizedMonthDay(option: ScheduleDayOption, locale: Locale): String =
    runCatching {
        val date = JavaLocalDate.parse(option.dateString)
        val monthShort = date.month.getDisplayName(TextStyle.SHORT, locale)
        "$monthShort ${date.dayOfMonth}"
    }.getOrDefault(option.displayDate)
