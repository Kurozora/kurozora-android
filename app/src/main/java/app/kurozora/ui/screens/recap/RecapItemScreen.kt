package app.kurozora.ui.screens.recap

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.formatNumber
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPosterArtwork
import app.kurozora.ui.components.cards.RecapCard
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kurozorakit.data.enums.RecapItemType
import kurozorakit.data.enums.RecapStatType
import kurozorakit.data.models.recap.Recap
import kurozorakit.data.models.recap.item.RecapItem
import kurozorakit.data.models.recap.stat.RecapStat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/**
 * Official Kurozora Re:CAP spectrum color algorithm matching `kurozora-web` (`recap-backdrop.blade.php`):
 * - `2026` -> hue `150` (emerald teal)
 * - `2025` -> hue `188` (cyan)
 * - `2024` -> hue `226` (cobalt)
 * - `2023` -> hue `264` (purple)
 */
fun generateRecapSpectrumColor(year: Int): Color {
    val hue = (((150 + (2026 - year) * 38) % 360) + 360) % 360
    return Color.hsv(hue.toFloat(), 0.68f, 0.82f)
}

/**
 * `RecapItemScreen` (`/recap` & `/explore/recap`) faithfully recreating the official Kurozora
 * Re:CAP experience with spectrum aurora backdrop, Year dropdown, Period Picker strip,
 * visual ranked shelves, gradient Genre/Theme lockups, Habits & Activity carousels,
 * circular Milestone progress rings, Top Percentile highlight, Share summary, and Explore Archive grid.
 */
@Composable
fun RecapItemScreen(
    appState: KurozoraAppState,
    isExploreArchive: Boolean = false,
    initialYear: Int? = null,
    initialMonth: Int? = null,
    viewModel: RecapItemViewModel = kurozoraViewModel(key = "recap:$isExploreArchive:${initialYear ?: ""}:${initialMonth ?: ""}"),
) {
    LaunchedEffect(isExploreArchive, initialYear, initialMonth, appState.isAuthenticated) {
        if (appState.isAuthenticated) {
            viewModel.loadRecaps(
                isArchiveMode = isExploreArchive,
                initialYear = initialYear,
                initialMonth = initialMonth,
            )
        } else {
            viewModel.setArchiveMode(isExploreArchive)
        }
    }

    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val state by viewModel.state.collectAsState()
    val today = LocalDate.now()
    val localizedCurrentMonth = today.month.getDisplayName(TextStyle.FULL, locale)
    val localizedNextMonth = today.plusMonths(1).month.getDisplayName(TextStyle.FULL, locale)

    val selected = state.selectedRecap
    val activeYear = selected?.attributes?.year
        ?: state.selectedYear
        ?: initialYear
        ?: today.year
    val bgColor1 = parseHexColor(
        selected?.attributes?.backgroundColor1,
        generateRecapSpectrumColor(activeYear),
    )
    val bgColor2 = parseHexColor(
        selected?.attributes?.backgroundColor2,
        generateRecapSpectrumColor(activeYear - 1),
    )

    val shareTitle = stringResource(R.string.recap_share_summary_title)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary)
    ) {
        // Dual-blob spectrum aurora backdrop drawn behind the entire scroll container
        RecapSpectrumBackdrop(
            bgColor1 = bgColor1,
            bgColor2 = bgColor2,
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            // Top Header Row: Back + Re:CAP + Share + Year Dropdown
            RecapTopHeaderRow(
                activeYear = activeYear,
                availableYears = if (appState.isAuthenticated && !state.showingArchiveGrid) state.availableYears else emptyList(),
                showShareButton = appState.isAuthenticated && selected != null && !state.showingArchiveGrid && !state.isLoading,
                onBack = {
                    if (isExploreArchive && !state.showingArchiveGrid && state.recaps.isNotEmpty()) {
                        viewModel.showArchiveGrid()
                    } else if (!appState.navigateBack()) {
                        appState.navigate("/")
                    }
                },
                onShare = {
                    if (selected != null) {
                        val summary = buildRecapShareSummary(
                            recap = selected,
                            state = state,
                            shareTitle = shareTitle,
                            locale = locale,
                        )
                        ExternalLinkUtils.shareText(context, shareTitle, summary)
                    }
                },
                onSelectYear = { yr -> viewModel.selectYear(yr) },
            )

            // Period Picker Strip (pinned Year pill + scrollable Month chips)
            if (appState.isAuthenticated && state.recaps.isNotEmpty() && !state.showingArchiveGrid && !state.isLoading) {
                RecapPeriodPickerStrip(
                    activeYear = activeYear,
                    selectedRecap = selected,
                    yearlyRecap = state.yearlyRecapFor(activeYear),
                    monthlyRecaps = state.monthlyRecapsFor(activeYear),
                    locale = locale,
                    onSelectRecap = { viewModel.selectRecap(it) },
                )
            }

            when {
                !appState.isAuthenticated -> {
                    RecapGuestPreviewCard(
                        locale = locale,
                        onSignIn = { appState.navigate("/sign-in") },
                    )
                }
                state.isLoading -> {
                    RecapPulsingLoadingHero(
                        tagline = stringResource(R.string.recap_loading_tagline),
                    )
                }
                state.errorMessage != null -> {
                    Box(modifier = Modifier.padding(20.dp)) {
                        ErrorState(
                            message = state.errorMessage.orEmpty(),
                            onRetry = { viewModel.fetchRecaps() },
                        )
                    }
                }
                state.recaps.isEmpty() -> {
                    RecapAuroraEmptyState(
                        currentMonthName = localizedCurrentMonth,
                        currentYear = state.currentYear,
                        nextMonthName = localizedNextMonth,
                        onKeepTracking = { appState.navigate("/") },
                    )
                }
                state.showingArchiveGrid -> {
                    RecapArchiveGridSection(
                        recaps = state.recaps,
                        onOpenRecap = { viewModel.openRecapFromArchive(it) },
                    )
                }
                else -> {
                    val activeRecap = selected ?: state.recaps.first()
                    val periodName = if (activeRecap.attributes.month in 1..12) {
                        "${RecapItemState.monthDisplayName(activeRecap.attributes.month, locale)} ${activeRecap.attributes.year}"
                    } else {
                        activeRecap.attributes.year.toString()
                    }
                    val isYearly = activeRecap.attributes.month == 0

                    when {
                        state.isLoadingDetails -> {
                            RecapPulsingLoadingHero(
                                tagline = stringResource(R.string.recap_loading_tagline),
                            )
                        }
                        state.detailsErrorMessage != null -> {
                            Box(modifier = Modifier.padding(20.dp)) {
                                ErrorState(
                                    message = state.detailsErrorMessage.orEmpty(),
                                    onRetry = { viewModel.selectRecap(activeRecap) },
                                )
                            }
                        }
                        state.recapItems.isEmpty() && state.recapStats.isEmpty() -> {
                            RecapNoPeriodActivityCard(
                                periodName = periodName,
                                description = activeRecap.attributes.description,
                            )
                        }
                        else -> {
                            RecapDetailContent(
                                recap = activeRecap,
                                periodName = periodName,
                                isYearly = isYearly,
                                bgColor1 = bgColor1,
                                bgColor2 = bgColor2,
                                state = state,
                                locale = locale,
                                onNavigate = { appState.navigate(it) },
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            KurozoraGlobalFooter(
                onNavigate = { appState.navigate(it) },
                onExternalLink = { _, u -> ExternalLinkUtils.openExternalUrl(context, u) },
            )
            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}

// =============================================================================
// A. Spectrum Dual-Blob Aurora Backdrop
// =============================================================================

@Composable
private fun RecapSpectrumBackdrop(
    bgColor1: Color,
    bgColor2: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Top-right aurora blob
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    bgColor1.copy(alpha = 0.42f),
                    bgColor1.copy(alpha = 0.14f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.88f, h * 0.08f),
                radius = w * 0.72f,
            ),
            radius = w * 0.72f,
            center = Offset(w * 0.88f, h * 0.08f),
        )
        // Bottom-left aurora blob
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    bgColor2.copy(alpha = 0.38f),
                    bgColor2.copy(alpha = 0.12f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.10f, h * 0.84f),
                radius = w * 0.78f,
            ),
            radius = w * 0.78f,
            center = Offset(w * 0.10f, h * 0.84f),
        )
        // Soft mid-right atmospheric accent
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    bgColor1.copy(alpha = 0.20f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.92f, h * 0.52f),
                radius = w * 0.56f,
            ),
            radius = w * 0.56f,
            center = Offset(w * 0.92f, h * 0.52f),
        )
    }
}

// =============================================================================
// B. Top Header Row + Share + Year Dropdown + Period Picker Strip
// =============================================================================

@Composable
private fun RecapTopHeaderRow(
    activeYear: Int,
    availableYears: List<Int>,
    showShareButton: Boolean,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onSelectYear: (Int) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    var yearMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Back Button
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.bgSecondary.copy(alpha = 0.76f))
                .border(1.dp, colors.borderPrimary, CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = colors.textPrimary,
                modifier = Modifier.size(20.dp),
            )
        }

        // Re:CAP Title
        Text(
            text = "Re:CAP",
            color = colors.textPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.5).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.weight(1f))

        // Share Re:CAP circular icon button
        if (showShareButton) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.bgSecondary.copy(alpha = 0.76f))
                    .border(1.dp, colors.borderPrimary, CircleShape)
                    .clickable(onClick = onShare),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = stringResource(R.string.recap_share_action),
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Rounded Pill Year Dropdown ("$year ⌄")
        if (availableYears.isNotEmpty()) {
            Box {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.bgSecondary.copy(alpha = 0.82f))
                        .border(1.dp, colors.borderPrimary, CircleShape)
                        .clickable { yearMenuExpanded = true }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = activeYear.toString(),
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                DropdownMenu(
                    expanded = yearMenuExpanded,
                    onDismissRequest = { yearMenuExpanded = false },
                    modifier = Modifier.background(colors.bgSecondary),
                ) {
                    availableYears.forEach { yr ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = yr.toString(),
                                    color = if (yr == activeYear) colors.tint else colors.textPrimary,
                                    fontWeight = if (yr == activeYear) FontWeight.ExtraBold else FontWeight.Medium,
                                )
                            },
                            onClick = {
                                yearMenuExpanded = false
                                onSelectYear(yr)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecapPeriodPickerStrip(
    activeYear: Int,
    selectedRecap: Recap?,
    yearlyRecap: Recap?,
    monthlyRecaps: List<Recap>,
    locale: Locale,
    onSelectRecap: (Recap) -> Unit,
) {
    if (yearlyRecap == null && monthlyRecaps.isEmpty()) return

    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Pinned left full-Year pill when yearly recap exists for selected year
        if (yearlyRecap != null) {
            val isYearSelected = selectedRecap?.id == yearlyRecap.id ||
                (selectedRecap?.attributes?.year == activeYear && selectedRecap.attributes.month == 0)
            RecapPeriodPill(
                label = stringResource(R.string.recap_year_pill),
                isSelected = isYearSelected,
                onClick = { onSelectRecap(yearlyRecap) },
            )
            if (monthlyRecaps.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(colors.borderPrimary)
                )
            }
        }

        // Horizontally scrollable Month chips (Jan..Dec localized short names)
        if (monthlyRecaps.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                monthlyRecaps.forEach { recap ->
                    val monthShort = runCatching {
                        Month.of(recap.attributes.month).getDisplayName(TextStyle.SHORT, locale)
                    }.getOrDefault(recap.attributes.month.toString())
                    val isSelected = selectedRecap?.id == recap.id
                    RecapPeriodPill(
                        label = monthShort,
                        isSelected = isSelected,
                        onClick = { onSelectRecap(recap) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RecapPeriodPill(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                if (isSelected) colors.tint else colors.bgSecondary.copy(alpha = 0.65f)
            )
            .border(
                width = 1.dp,
                color = if (isSelected) colors.tint else colors.borderPrimary.copy(alpha = 0.7f),
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (isSelected) colors.btnTintedText else colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

// =============================================================================
// C. Faithful Loading, Guest, Archive & In-Progress Empty States
// =============================================================================

@Composable
private fun RecapPulsingLoadingHero(
    tagline: String,
) {
    val colors = LocalKurozoraColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "recapLoadingPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "recapPulseAlpha",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 460.dp)
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = tagline,
            color = colors.textPrimary,
            fontSize = 32.sp,
            fontWeight = FontWeight.Black,
            lineHeight = 40.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.alpha(pulseAlpha),
        )
    }
}

@Composable
private fun RecapGuestPreviewCard(
    locale: Locale,
    onSignIn: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(24.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .clip(shape)
            .background(colors.bgSecondary.copy(alpha = 0.92f))
            .border(1.dp, colors.borderPrimary, shape),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.kurozora_recap_banner),
                contentDescription = stringResource(R.string.recap_brand),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.12f),
                            0.65f to Color.Black.copy(alpha = 0.35f),
                            1.0f to colors.bgSecondary,
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "KUROZORA Re:CAP",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = colors.tint,
                modifier = Modifier.size(30.dp),
            )
            Text(
                text = stringResource(R.string.recap_guest_title),
                color = colors.textPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.recap_guest_highlights_bullet),
                color = colors.tint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.recap_guest_desc),
                color = colors.textSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.tint)
                    .clickable(onClick = onSignIn)
                    .padding(horizontal = 28.dp, vertical = 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.nav_sign_in).uppercase(locale),
                    color = colors.btnTintedText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                )
            }
        }
    }
}

@Composable
private fun RecapArchiveGridSection(
    recaps: List<Recap>,
    onOpenRecap: (Recap) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val groupedByYear = remember(recaps) {
        recaps.groupBy { it.attributes.year }
            .toSortedMap(compareByDescending { it })
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Text(
            text = stringResource(R.string.recap_archive_subtitle),
            color = colors.textSecondary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = when {
                maxWidth >= 900.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                groupedByYear.forEach { (year, yearRecaps) ->
                    val ordered = remember(yearRecaps) {
                        yearRecaps.sortedWith(
                            compareBy<Recap> { if (it.attributes.month == 0) 0 else 1 }
                                .thenByDescending { it.attributes.month }
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = year.toString(),
                            color = colors.textPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        ordered.chunked(columns).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                rowItems.forEach { recap ->
                                    RecapCard(
                                        recap = recap,
                                        onClick = { onOpenRecap(recap) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(columns - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecapAuroraEmptyState(
    currentMonthName: String,
    currentYear: String,
    nextMonthName: String,
    onKeepTracking: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 480.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF47C9A2).copy(alpha = 0.65f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.12f),
                    radius = size.width * 0.45f,
                ),
                radius = size.width * 0.45f,
                center = Offset(size.width * 0.85f, size.height * 0.12f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF4BE0AF).copy(alpha = 0.72f), Color.Transparent),
                    center = Offset(size.width * 0.72f, size.height * 0.92f),
                    radius = size.width * 0.55f,
                ),
                radius = size.width * 0.55f,
                center = Offset(size.width * 0.72f, size.height * 0.92f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF39C99D).copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(size.width * 0.14f, size.height * 0.88f),
                    radius = size.width * 0.38f,
                ),
                radius = size.width * 0.38f,
                center = Offset(size.width * 0.14f, size.height * 0.88f),
            )
        }

        Column(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .padding(horizontal = 24.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text = stringResource(R.string.recap_in_progress_title, currentMonthName, currentYear, nextMonthName),
                color = colors.textPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 34.sp,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.recap_in_progress_desc),
                color = colors.textSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.tint)
                    .clickable(onClick = onKeepTracking)
                    .padding(horizontal = 22.dp, vertical = 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.recap_keep_tracking),
                    color = colors.btnTintedText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                )
            }
        }
    }
}

@Composable
private fun RecapNoPeriodActivityCard(
    periodName: String,
    description: String?,
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.bgSecondary.copy(alpha = 0.88f))
            .border(1.dp, colors.borderPrimary, RoundedCornerShape(20.dp))
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = periodName,
            color = colors.tint,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp,
        )
        Text(
            text = stringResource(R.string.recap_no_activity_title),
            color = colors.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = description?.takeIf { it.isNotBlank() } ?: stringResource(R.string.recap_no_activity_desc),
            color = colors.textSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
    }
}

// =============================================================================
// D, E, F. Main Re:CAP Detail Content (Visual Shelves, Genre Lockups, Habits/Activity, Milestones)
// =============================================================================

@Composable
private fun RecapDetailContent(
    recap: Recap,
    periodName: String,
    isYearly: Boolean,
    bgColor1: Color,
    bgColor2: Color,
    state: RecapItemState,
    locale: Locale,
    onNavigate: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current

    // Order categories to match official Re:CAP storytelling flow
    val categoryOrder = remember {
        mapOf(
            RecapItemType.SHOWS to 0,
            RecapItemType.LITERATURES to 1,
            RecapItemType.GAMES to 2,
            RecapItemType.GENRES to 3,
            RecapItemType.THEMES to 4,
            RecapItemType.STUDIOS to 5,
            RecapItemType.CHARACTERS to 6,
            RecapItemType.VOICES to 7,
            RecapItemType.CREATORS to 8,
        )
    }
    val orderedItems = remember(state.recapItems) {
        state.recapItems.sortedBy { categoryOrder[it.attributes.recapItemType] ?: 99 }
    }

    val habitsStats = remember(state.recapStats) {
        state.recapStats.filter { it.attributes.stat in HABIT_STAT_TYPES }
    }
    val averageRatingStat = remember(state.recapStats) {
        state.recapStats.firstOrNull { it.attributes.stat == RecapStatType.averageRating }
    }
    val hasRatingsGiven = remember(state.recapStats) {
        state.recapStats.any { it.attributes.stat == RecapStatType.ratingsGiven }
    }
    val activityStats = remember(state.recapStats, hasRatingsGiven) {
        state.recapStats.filter { stat ->
            val type = stat.attributes.stat
            type in ACTIVITY_STAT_TYPES && (type != RecapStatType.averageRating || !hasRatingsGiven)
        }
    }

    val milestones = remember(orderedItems, state.hydratedShows, state.hydratedLiteratures, state.hydratedGames) {
        buildRecapMilestones(orderedItems, state)
    }
    val bestPercentileItem = remember(orderedItems) {
        orderedItems
            .filter {
                it.attributes.recapItemType in setOf(
                    RecapItemType.SHOWS,
                    RecapItemType.LITERATURES,
                    RecapItemType.GAMES,
                ) && it.attributes.topPercentile > 0.0
            }
            .minByOrNull { it.attributes.topPercentile }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        // Intro Heading: "Series that defined your arc in {periodName}"
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val rawIntro = stringResource(R.string.recap_intro_arc_fmt, periodName)
            val styledIntro = remember(rawIntro, periodName, colors.textPrimary, colors.textSecondary) {
                buildAnnotatedString {
                    val idx = rawIntro.indexOf(periodName)
                    if (idx >= 0) {
                        withStyle(SpanStyle(color = colors.textSecondary, fontWeight = FontWeight.Bold)) {
                            append(rawIntro.substring(0, idx))
                        }
                        withStyle(SpanStyle(color = colors.textPrimary, fontWeight = FontWeight.ExtraBold)) {
                            append(periodName)
                        }
                        withStyle(SpanStyle(color = colors.textSecondary, fontWeight = FontWeight.Bold)) {
                            append(rawIntro.substring(idx + periodName.length))
                        }
                    } else {
                        withStyle(SpanStyle(color = colors.textPrimary, fontWeight = FontWeight.ExtraBold)) {
                            append(rawIntro)
                        }
                    }
                }
            }
            Text(
                text = styledIntro,
                fontSize = 20.sp,
                lineHeight = 27.sp,
            )
            recap.attributes.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Text(
                    text = desc,
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
        }

        // Visual Top Ranked Shelves & Genre/Theme Lockups
        orderedItems.forEach { item ->
            when (item.attributes.recapItemType) {
                RecapItemType.SHOWS,
                RecapItemType.LITERATURES,
                RecapItemType.GAMES -> {
                    RecapMediaShelfSection(
                        item = item,
                        year = recap.attributes.year,
                        isYearly = isYearly,
                        state = state,
                        locale = locale,
                        onNavigate = onNavigate,
                    )
                }
                RecapItemType.GENRES,
                RecapItemType.THEMES -> {
                    RecapGenreLockupSection(
                        item = item,
                        fallbackBg1 = bgColor1,
                        fallbackBg2 = bgColor2,
                        state = state,
                        onNavigate = onNavigate,
                    )
                }
                RecapItemType.STUDIOS,
                RecapItemType.CHARACTERS,
                RecapItemType.VOICES,
                RecapItemType.CREATORS -> {
                    RecapEntityShelfSection(
                        item = item,
                        state = state,
                        locale = locale,
                        onNavigate = onNavigate,
                    )
                }
            }
        }

        // E. Your Habits Stat Carousel
        if (habitsStats.isNotEmpty()) {
            RecapStatCarouselSection(
                sectionTitle = stringResource(R.string.recap_your_habits),
                stats = habitsStats,
                averageRatingStat = null,
                state = state,
                locale = locale,
                onNavigate = onNavigate,
            )
        }

        // E. Your Activity Stat Carousel
        if (activityStats.isNotEmpty()) {
            RecapStatCarouselSection(
                sectionTitle = stringResource(R.string.recap_your_activity),
                stats = activityStats,
                averageRatingStat = averageRatingStat,
                state = state,
                locale = locale,
                onNavigate = onNavigate,
            )
        }

        // F. Milestones Carousel + Top Percentile Highlight Card
        if (milestones.isNotEmpty() || bestPercentileItem != null) {
            RecapMilestonesSection(
                milestones = milestones,
                bestPercentileItem = bestPercentileItem,
                locale = locale,
            )
        }
    }
}

// =============================================================================
// D1. Top Anime / Top Manga / Top Games Visual Poster & Square Cover Shelves
// =============================================================================

private data class RankedMediaCardData(
    val rank: Int,
    val title: String,
    val posterUrl: String?,
    val primaryColor: Color,
    val partsCount: Int,
    val partsDuration: Int,
    val route: String,
)

@Composable
private fun RecapMediaShelfSection(
    item: RecapItem,
    year: Int,
    isYearly: Boolean,
    state: RecapItemState,
    locale: Locale,
    onNavigate: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val type = item.attributes.recapItemType
    val entries = remember(item, state.hydratedShows, state.hydratedLiteratures, state.hydratedGames) {
        extractRankedMediaEntries(item, state)
    }
    if (entries.isEmpty()) return

    val headerTitle = when (type) {
        RecapItemType.SHOWS -> if (isYearly && year > 0) {
            stringResource(R.string.recap_cat_shows_of_year_fmt, year)
        } else {
            stringResource(R.string.recap_your_top_shows)
        }
        RecapItemType.LITERATURES -> if (isYearly && year > 0) {
            stringResource(R.string.recap_cat_literatures_of_year_fmt, year)
        } else {
            stringResource(R.string.recap_your_top_literatures)
        }
        else -> if (isYearly && year > 0) {
            stringResource(R.string.recap_cat_games_of_year_fmt, year)
        } else {
            stringResource(R.string.recap_your_top_games)
        }
    }

    val isGame = type == RecapItemType.GAMES
    val isBook = type == RecapItemType.LITERATURES
    val cardWidth = if (isGame) 136.dp else 128.dp
    val aspectRatio = if (isGame) 1f else 2f / 3f

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = headerTitle,
                color = colors.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            if (item.attributes.totalSeriesCount > 0) {
                Text(
                    text = stringResource(
                        R.string.recap_total_series_fmt,
                        formatNumber(item.attributes.totalSeriesCount, locale),
                    ),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(
                items = entries,
                key = { index, entry -> "${item.id}_${entry.route}_$index" },
            ) { _, entry ->
                val entrySubtitle = formatMediaEntrySubtitle(type, entry.partsCount, entry.partsDuration, locale)

                Column(
                    modifier = Modifier
                        .width(cardWidth)
                        .clickable { onNavigate(entry.route) },
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspectRatio)
                    ) {
                        KurozoraPosterArtwork(
                            title = entry.title,
                            posterUrl = entry.posterUrl,
                            primaryColor = entry.primaryColor,
                            isBookCover = isBook,
                            cornerRadius = 12.dp,
                            fallbackRes = R.drawable.placeholder_anime_poster,
                            modifier = Modifier.fillMaxSize(),
                        )
                        // Top-start #1 / #2 / #3 Rank Pill (#1 highlighted in colors.tint)
                        RecapRankBadge(
                            rank = entry.rank,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(7.dp),
                        )
                    }

                    Text(
                        text = entry.title,
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (entrySubtitle != null) {
                        Text(
                            text = entrySubtitle,
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecapRankBadge(
    rank: Int,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val isFirst = rank == 1
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (isFirst) colors.tint else Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = "#$rank",
            color = if (isFirst) colors.btnTintedText else Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
private fun formatMediaEntrySubtitle(
    type: RecapItemType,
    partsCount: Int,
    partsDuration: Int,
    locale: Locale,
): String? = when (type) {
    RecapItemType.SHOWS -> when {
        partsCount > 0 -> stringResource(R.string.recap_episodes_count_fmt, formatNumber(partsCount, locale))
        partsDuration > 0 -> stringResource(R.string.recap_minutes_count_fmt, formatNumber(partsDuration, locale))
        else -> null
    }
    RecapItemType.LITERATURES -> when {
        partsCount > 0 -> stringResource(R.string.recap_chapters_count_fmt, formatNumber(partsCount, locale))
        partsDuration > 0 -> stringResource(R.string.recap_minutes_count_fmt, formatNumber(partsDuration, locale))
        else -> null
    }
    RecapItemType.GAMES -> when {
        partsDuration > 0 -> stringResource(R.string.recap_minutes_count_fmt, formatNumber(partsDuration, locale))
        partsCount > 0 -> formatNumber(partsCount, locale)
        else -> null
    }
    else -> null
}

private fun extractRankedMediaEntries(
    item: RecapItem,
    state: RecapItemState,
): List<RankedMediaCardData> {
    val rel = item.relationships ?: return emptyList()
    val result = mutableListOf<RankedMediaCardData>()

    // Prefer ranked RecapEntry items when present
    val rankedEntries = rel.items?.data?.sortedBy { it.attributes.position }.orEmpty()
    if (rankedEntries.isNotEmpty()) {
        rankedEntries.forEachIndexed { idx, entry ->
            val rank = entry.attributes.position.takeIf { it > 0 } ?: (idx + 1)
            val eRel = entry.relationships ?: return@forEachIndexed
            eRel.shows?.data?.firstOrNull()?.let { id ->
                val show = state.hydratedShows[id.id]
                result += RankedMediaCardData(
                    rank = rank,
                    title = show?.attributes?.title ?: "Anime #${id.id}",
                    posterUrl = show?.attributes?.poster.usableImageUrl(),
                    primaryColor = parseHexColor(show?.attributes?.poster?.backgroundColor, Color(0xFF1E293B)),
                    partsCount = entry.attributes.partsCount,
                    partsDuration = entry.attributes.partsDuration,
                    route = "/anime/${id.id}",
                )
            }
            eRel.literatures?.data?.firstOrNull()?.let { id ->
                val lit = state.hydratedLiteratures[id.id]
                result += RankedMediaCardData(
                    rank = rank,
                    title = lit?.attributes?.title ?: "Manga #${id.id}",
                    posterUrl = lit?.attributes?.poster.usableImageUrl(),
                    primaryColor = parseHexColor(lit?.attributes?.poster?.backgroundColor, Color(0xFF1E293B)),
                    partsCount = entry.attributes.partsCount,
                    partsDuration = entry.attributes.partsDuration,
                    route = "/manga/${id.id}",
                )
            }
            eRel.games?.data?.firstOrNull()?.let { id ->
                val game = state.hydratedGames[id.id]
                result += RankedMediaCardData(
                    rank = rank,
                    title = game?.attributes?.title ?: "Game #${id.id}",
                    posterUrl = game?.attributes?.poster.usableImageUrl(),
                    primaryColor = parseHexColor(game?.attributes?.poster?.backgroundColor, Color(0xFF1E293B)),
                    partsCount = entry.attributes.partsCount,
                    partsDuration = entry.attributes.partsDuration,
                    route = "/games/${id.id}",
                )
            }
        }
    }

    // Fallback / supplement from direct identity lists
    if (result.isEmpty()) {
        rel.shows?.data?.forEachIndexed { idx, id ->
            val show = state.hydratedShows[id.id]
            result += RankedMediaCardData(
                rank = idx + 1,
                title = show?.attributes?.title ?: "Anime #${id.id}",
                posterUrl = show?.attributes?.poster.usableImageUrl(),
                primaryColor = parseHexColor(show?.attributes?.poster?.backgroundColor, Color(0xFF1E293B)),
                partsCount = 0,
                partsDuration = 0,
                route = "/anime/${id.id}",
            )
        }
        rel.literatures?.data?.forEachIndexed { idx, id ->
            val lit = state.hydratedLiteratures[id.id]
            result += RankedMediaCardData(
                rank = idx + 1,
                title = lit?.attributes?.title ?: "Manga #${id.id}",
                posterUrl = lit?.attributes?.poster.usableImageUrl(),
                primaryColor = parseHexColor(lit?.attributes?.poster?.backgroundColor, Color(0xFF1E293B)),
                partsCount = 0,
                partsDuration = 0,
                route = "/manga/${id.id}",
            )
        }
        rel.games?.data?.forEachIndexed { idx, id ->
            val game = state.hydratedGames[id.id]
            result += RankedMediaCardData(
                rank = idx + 1,
                title = game?.attributes?.title ?: "Game #${id.id}",
                posterUrl = game?.attributes?.poster.usableImageUrl(),
                primaryColor = parseHexColor(game?.attributes?.poster?.backgroundColor, Color(0xFF1E293B)),
                partsCount = 0,
                partsDuration = 0,
                route = "/games/${id.id}",
            )
        }
    }

    return result.distinctBy { it.route }
}

// =============================================================================
// D2. Top Genres & Top Themes (`RecapGenreLockup` — Faithful Official Gradient Card)
// =============================================================================

private data class RankedTaxonomyRow(
    val rank: Int,
    val name: String,
    val symbolUrl: String?,
    val bgColor1: Color?,
    val bgColor2: Color?,
    val route: String,
)

@Composable
private fun RecapGenreLockupSection(
    item: RecapItem,
    fallbackBg1: Color,
    fallbackBg2: Color,
    state: RecapItemState,
    onNavigate: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val rows = remember(item, state.hydratedGenres, state.hydratedThemes) {
        extractRankedTaxonomyRows(item, state).take(5)
    }
    if (rows.isEmpty()) return

    val cardBg1 = rows.firstOrNull()?.bgColor1 ?: fallbackBg1
    val cardBg2 = rows.firstOrNull()?.bgColor2 ?: fallbackBg2
    val sectionTitle = formatRecapCategoryTitle(item.attributes.recapItemType)
    val descendingAlphas = remember { listOf(1.0f, 0.88f, 0.76f, 0.64f, 0.52f) }
    val cardShape = RoundedCornerShape(18.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = sectionTitle,
            color = colors.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(cardBg1, cardBg2),
                        start = Offset.Zero,
                        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
                    )
                )
        ) {
            // Subtle translucent organic circles drawn on Canvas
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.11f),
                    radius = size.width * 0.34f,
                    center = Offset(size.width * 0.90f, size.height * 0.18f),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = size.width * 0.24f,
                    center = Offset(size.width * 0.76f, size.height * 0.86f),
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.10f),
                    radius = size.width * 0.28f,
                    center = Offset(size.width * 0.08f, size.height * 0.92f),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rows.forEachIndexed { idx, row ->
                    val rowAlpha = descendingAlphas.getOrElse(idx) { 0.52f }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onNavigate(row.route) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = "${row.rank}",
                            color = Color.White.copy(alpha = rowAlpha * 0.85f),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(24.dp),
                        )
                        Text(
                            text = row.name,
                            color = Color.White.copy(alpha = rowAlpha),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (!row.symbolUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = row.symbolUrl,
                                contentDescription = row.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(28.dp)
                                    .alpha(rowAlpha),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun extractRankedTaxonomyRows(
    item: RecapItem,
    state: RecapItemState,
): List<RankedTaxonomyRow> {
    val rel = item.relationships ?: return emptyList()
    val rows = mutableListOf<RankedTaxonomyRow>()

    val rankedEntries = rel.items?.data?.sortedBy { it.attributes.position }.orEmpty()
    if (rankedEntries.isNotEmpty()) {
        rankedEntries.forEachIndexed { idx, entry ->
            val rank = entry.attributes.position.takeIf { it > 0 } ?: (idx + 1)
            val eRel = entry.relationships ?: return@forEachIndexed
            eRel.genres?.data?.firstOrNull()?.let { id ->
                val genre = state.hydratedGenres[id.id]
                rows += RankedTaxonomyRow(
                    rank = rank,
                    name = genre?.attributes?.name ?: "Genre #${id.id}",
                    symbolUrl = genre?.attributes?.symbol.usableImageUrl(),
                    bgColor1 = genre?.attributes?.backgroundColor1?.takeIf { it.isNotBlank() }?.let { parseHexColor(it, Color(0xFFE11D48)) },
                    bgColor2 = genre?.attributes?.backgroundColor2?.takeIf { it.isNotBlank() }?.let { parseHexColor(it, Color(0xFF881337)) },
                    route = "/genres/${id.id}",
                )
            }
            eRel.themes?.data?.firstOrNull()?.let { id ->
                val theme = state.hydratedThemes[id.id]
                rows += RankedTaxonomyRow(
                    rank = rank,
                    name = theme?.attributes?.name ?: "Theme #${id.id}",
                    symbolUrl = theme?.attributes?.symbol.usableImageUrl(),
                    bgColor1 = theme?.attributes?.backgroundColor1?.takeIf { it.isNotBlank() }?.let { parseHexColor(it, Color(0xFF0A84FF)) },
                    bgColor2 = theme?.attributes?.backgroundColor2?.takeIf { it.isNotBlank() }?.let { parseHexColor(it, Color(0xFF0040DD)) },
                    route = "/themes/${id.id}",
                )
            }
        }
    }

    if (rows.isEmpty()) {
        rel.genres?.data?.forEachIndexed { idx, id ->
            val genre = state.hydratedGenres[id.id]
            rows += RankedTaxonomyRow(
                rank = idx + 1,
                name = genre?.attributes?.name ?: "Genre #${id.id}",
                symbolUrl = genre?.attributes?.symbol.usableImageUrl(),
                bgColor1 = genre?.attributes?.backgroundColor1?.takeIf { it.isNotBlank() }?.let { parseHexColor(it, Color(0xFFE11D48)) },
                bgColor2 = genre?.attributes?.backgroundColor2?.takeIf { it.isNotBlank() }?.let { parseHexColor(it, Color(0xFF881337)) },
                route = "/genres/${id.id}",
            )
        }
        rel.themes?.data?.forEachIndexed { idx, id ->
            val theme = state.hydratedThemes[id.id]
            rows += RankedTaxonomyRow(
                rank = idx + 1,
                name = theme?.attributes?.name ?: "Theme #${id.id}",
                symbolUrl = theme?.attributes?.symbol.usableImageUrl(),
                bgColor1 = theme?.attributes?.backgroundColor1?.takeIf { it.isNotBlank() }?.let { parseHexColor(it, Color(0xFF0A84FF)) },
                bgColor2 = theme?.attributes?.backgroundColor2?.takeIf { it.isNotBlank() }?.let { parseHexColor(it, Color(0xFF0040DD)) },
                route = "/themes/${id.id}",
            )
        }
    }

    return rows.distinctBy { it.route }
}

// =============================================================================
// D3. Top Studios / Characters / Voices / Creators Visual Portrait & Logo Shelves
// =============================================================================

private data class RankedEntityCardData(
    val rank: Int,
    val name: String,
    val imageUrl: String?,
    val accentColor: Color,
    val subtitle: String?,
    val isStudio: Boolean,
    val route: String,
)

@Composable
private fun RecapEntityShelfSection(
    item: RecapItem,
    state: RecapItemState,
    locale: Locale,
    onNavigate: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val entries = remember(item, state.hydratedStudios, state.hydratedCharacters, state.hydratedPeople) {
        extractRankedEntityCards(item, state, locale)
    }
    if (entries.isEmpty()) return

    val sectionTitle = formatRecapCategoryTitle(item.attributes.recapItemType)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = sectionTitle,
            color = colors.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(
                items = entries,
                key = { index, entry -> "${item.id}_${entry.route}_$index" },
            ) { _, entry ->
                val avatarShape = if (entry.isStudio) RoundedCornerShape(18.dp) else CircleShape
                val fallbackRes = if (entry.isStudio) R.drawable.placeholder_studio_profile else R.drawable.placeholder_person_poster

                Column(
                    modifier = Modifier
                        .width(112.dp)
                        .clickable { onNavigate(entry.route) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(modifier = Modifier.size(96.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(avatarShape)
                                .background(entry.accentColor.copy(alpha = 0.25f))
                                .border(1.dp, colors.borderPrimary, avatarShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            val fallbackPainter = painterResource(fallbackRes)
                            if (!entry.imageUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = entry.imageUrl,
                                    contentDescription = entry.name,
                                    error = fallbackPainter,
                                    fallback = fallbackPainter,
                                    contentScale = if (entry.isStudio) ContentScale.Fit else ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(if (entry.isStudio) Modifier.padding(10.dp) else Modifier),
                                )
                            } else {
                                Image(
                                    painter = fallbackPainter,
                                    contentDescription = entry.name,
                                    contentScale = if (entry.isStudio) ContentScale.Fit else ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(if (entry.isStudio) Modifier.padding(10.dp) else Modifier),
                                )
                            }
                        }

                        RecapRankBadge(
                            rank = entry.rank,
                            modifier = Modifier.align(Alignment.TopStart),
                        )
                    }

                    Text(
                        text = entry.name,
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (!entry.subtitle.isNullOrBlank()) {
                        Text(
                            text = entry.subtitle,
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun extractRankedEntityCards(
    item: RecapItem,
    state: RecapItemState,
    locale: Locale,
): List<RankedEntityCardData> {
    val rel = item.relationships ?: return emptyList()
    val result = mutableListOf<RankedEntityCardData>()

    val rankedEntries = rel.items?.data?.sortedBy { it.attributes.position }.orEmpty()
    if (rankedEntries.isNotEmpty()) {
        rankedEntries.forEachIndexed { idx, entry ->
            val rank = entry.attributes.position.takeIf { it > 0 } ?: (idx + 1)
            val eRel = entry.relationships ?: return@forEachIndexed
            val subtitleText = entry.attributes.role?.takeIf { it.isNotBlank() }
                ?: entry.attributes.partsCount.takeIf { it > 0 }?.let { formatNumber(it, locale) }

            eRel.studios?.data?.firstOrNull()?.let { id ->
                val studio = state.hydratedStudios[id.id]
                result += RankedEntityCardData(
                    rank = rank,
                    name = studio?.attributes?.name ?: "Studio #${id.id}",
                    imageUrl = studio?.attributes?.logo.usableImageUrl()
                        ?: studio?.attributes?.profile.usableImageUrl()
                        ?: studio?.attributes?.banner.usableImageUrl(),
                    accentColor = parseHexColor(studio?.attributes?.logo?.backgroundColor ?: studio?.attributes?.profile?.backgroundColor, Color(0xFF0EA5E9)),
                    subtitle = subtitleText,
                    isStudio = true,
                    route = "/studios/${id.id}",
                )
            }
            eRel.characters?.data?.firstOrNull()?.let { id ->
                val character = state.hydratedCharacters[id.id]
                result += RankedEntityCardData(
                    rank = rank,
                    name = character?.attributes?.name ?: "Character #${id.id}",
                    imageUrl = character?.attributes?.profile.usableImageUrl(),
                    accentColor = parseHexColor(character?.attributes?.profile?.backgroundColor, Color(0xFF2563EB)),
                    subtitle = subtitleText,
                    isStudio = false,
                    route = "/characters/${id.id}",
                )
            }
            eRel.people?.data?.firstOrNull()?.let { id ->
                val person = state.hydratedPeople[id.id]
                result += RankedEntityCardData(
                    rank = rank,
                    name = person?.attributes?.fullName ?: "Person #${id.id}",
                    imageUrl = person?.attributes?.profile.usableImageUrl(),
                    accentColor = parseHexColor(person?.attributes?.profile?.backgroundColor, Color(0xFF7C3AED)),
                    subtitle = subtitleText,
                    isStudio = false,
                    route = "/people/${id.id}",
                )
            }
        }
    }

    if (result.isEmpty()) {
        rel.studios?.data?.forEachIndexed { idx, id ->
            val studio = state.hydratedStudios[id.id]
            result += RankedEntityCardData(
                rank = idx + 1,
                name = studio?.attributes?.name ?: "Studio #${id.id}",
                imageUrl = studio?.attributes?.logo.usableImageUrl()
                    ?: studio?.attributes?.profile.usableImageUrl()
                    ?: studio?.attributes?.banner.usableImageUrl(),
                accentColor = parseHexColor(studio?.attributes?.logo?.backgroundColor ?: studio?.attributes?.profile?.backgroundColor, Color(0xFF0EA5E9)),
                subtitle = null,
                isStudio = true,
                route = "/studios/${id.id}",
            )
        }
        rel.characters?.data?.forEachIndexed { idx, id ->
            val character = state.hydratedCharacters[id.id]
            result += RankedEntityCardData(
                rank = idx + 1,
                name = character?.attributes?.name ?: "Character #${id.id}",
                imageUrl = character?.attributes?.profile.usableImageUrl(),
                accentColor = parseHexColor(character?.attributes?.profile?.backgroundColor, Color(0xFF2563EB)),
                subtitle = null,
                isStudio = false,
                route = "/characters/${id.id}",
            )
        }
        rel.people?.data?.forEachIndexed { idx, id ->
            val person = state.hydratedPeople[id.id]
            result += RankedEntityCardData(
                rank = idx + 1,
                name = person?.attributes?.fullName ?: "Person #${id.id}",
                imageUrl = person?.attributes?.profile.usableImageUrl(),
                accentColor = parseHexColor(person?.attributes?.profile?.backgroundColor, Color(0xFF7C3AED)),
                subtitle = null,
                isStudio = false,
                route = "/people/${id.id}",
            )
        }
    }

    return result.distinctBy { it.route }
}

// =============================================================================
// E. Your Habits & Your Activity Stat Carousels (`RecapStatLockup`)
// =============================================================================

private val HABIT_STAT_TYPES = setOf(
    RecapStatType.busiestWeekday,
    RecapStatType.busiestHour,
    RecapStatType.longestStreak,
    RecapStatType.biggestBinge,
    RecapStatType.firstTitle,
    RecapStatType.lastTitle,
    RecapStatType.topProvider,
)

private val ACTIVITY_STAT_TYPES = setOf(
    RecapStatType.ratingsGiven,
    RecapStatType.averageRating,
    RecapStatType.reviewsWritten,
    RecapStatType.titlesCompleted,
    RecapStatType.titlesAdded,
    RecapStatType.titlesDropped,
    RecapStatType.favoritesAdded,
    RecapStatType.achievementsEarned,
)

@Composable
private fun RecapStatCarouselSection(
    sectionTitle: String,
    stats: List<RecapStat>,
    averageRatingStat: RecapStat?,
    state: RecapItemState,
    locale: Locale,
    onNavigate: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = sectionTitle,
            color = colors.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(
                items = stats,
                key = { index, stat -> "${stat.id}_${stat.attributes.stat.name}_$index" },
            ) { _, stat ->
                RecapStatLockup(
                    stat = stat,
                    averageRatingStat = if (stat.attributes.stat == RecapStatType.ratingsGiven) averageRatingStat else null,
                    state = state,
                    locale = locale,
                    onNavigate = onNavigate,
                )
            }
        }
    }
}

@Composable
private fun RecapStatLockup(
    stat: RecapStat,
    averageRatingStat: RecapStat?,
    state: RecapItemState,
    locale: Locale,
    onNavigate: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(18.dp)
    val label = formatRecapStatLabel(stat.attributes.stat)
    val valueText = formatRecapStatValue(stat, state, locale)
    val linkedShowId = stat.relationships?.shows?.data?.firstOrNull()?.id
    val linkedShowTitle = linkedShowId?.let { state.hydratedShows[it]?.attributes?.title }
    val providerName = stat.relationships?.providers?.data?.firstOrNull()?.attributes?.name
    val formattedDate = remember(stat.attributes.occurredAtTimestamp, locale) {
        stat.attributes.occurredAtTimestamp?.takeIf { it > 0L }?.let { epochSec ->
            runCatching {
                val date = Instant.ofEpochSecond(epochSec).atZone(ZoneId.systemDefault()).toLocalDate()
                DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(date)
            }.getOrNull()
        }
    }

    val captionText: String? = when {
        averageRatingStat != null -> {
            val rawAvg = averageRatingStat.attributes.value
            val avgStr = if (rawAvg > 5) "%.1f".format(locale, rawAvg / 10.0) else rawAvg.toString()
            stringResource(R.string.recap_avg_rating_caption_fmt, avgStr)
        }
        formattedDate != null -> formattedDate
        stat.attributes.stat !in setOf(RecapStatType.firstTitle, RecapStatType.lastTitle) && !linkedShowTitle.isNullOrBlank() ->
            linkedShowTitle
        stat.attributes.stat != RecapStatType.topProvider && !providerName.isNullOrBlank() ->
            providerName
        else -> null
    }

    Column(
        modifier = Modifier
            .width(228.dp)
            .heightIn(min = 132.dp)
            .clip(shape)
            .background(colors.bgSecondary.copy(alpha = 0.90f))
            .border(1.dp, colors.borderPrimary, shape)
            .then(if (linkedShowId != null) Modifier.clickable { onNavigate("/anime/$linkedShowId") } else Modifier)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Top Row: Material icon in tinted badge + localized stat label
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = recapStatIcon(stat.attributes.stat),
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = label,
                color = colors.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Bottom: Large bold hero value + optional date / show / avg-rating caption
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = valueText,
                color = colors.textPrimary,
                fontSize = if (valueText.length > 14) 20.sp else 28.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = if (valueText.length > 14) 24.sp else 32.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!captionText.isNullOrBlank()) {
                Text(
                    text = captionText,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun recapStatIcon(stat: RecapStatType): ImageVector = when (stat) {
    RecapStatType.busiestWeekday -> Icons.Filled.CalendarToday
    RecapStatType.busiestHour -> Icons.Filled.Schedule
    RecapStatType.longestStreak -> Icons.Filled.LocalFireDepartment
    RecapStatType.biggestBinge -> Icons.Filled.Whatshot
    RecapStatType.firstTitle -> Icons.Filled.PlayArrow
    RecapStatType.lastTitle -> Icons.Filled.Flag
    RecapStatType.topProvider -> Icons.Filled.Tv
    RecapStatType.ratingsGiven, RecapStatType.averageRating -> Icons.Filled.Star
    RecapStatType.reviewsWritten -> Icons.Filled.RateReview
    RecapStatType.titlesCompleted -> Icons.Filled.CheckCircle
    RecapStatType.titlesAdded -> Icons.Filled.PlaylistAdd
    RecapStatType.titlesDropped -> Icons.Filled.Close
    RecapStatType.favoritesAdded -> Icons.Filled.Favorite
    RecapStatType.achievementsEarned -> Icons.Filled.EmojiEvents
}

// =============================================================================
// F. Milestones Carousel (`MilestoneLockup` with Canvas Ring + Poster Strip) & Top Percentile Card
// =============================================================================

private enum class MilestoneMetric {
    MINUTES_WATCHED,
    EPISODES_WATCHED,
    MINUTES_READ,
    CHAPTERS_READ,
    MINUTES_PLAYED,
    GAMES_PLAYED,
}

private data class RecapMilestoneCardData(
    val id: String,
    val metric: MilestoneMetric,
    val value: Int,
    val sweepFraction: Float,
    val posters: List<Pair<String?, Color>>,
    val isGame: Boolean,
)

private fun buildRecapMilestones(
    items: List<RecapItem>,
    state: RecapItemState,
): List<RecapMilestoneCardData> {
    val result = mutableListOf<RecapMilestoneCardData>()
    items.forEach { item ->
        val type = item.attributes.recapItemType
        if (type !in setOf(RecapItemType.SHOWS, RecapItemType.LITERATURES, RecapItemType.GAMES)) return@forEach

        val posters = extractRankedMediaEntries(item, state)
            .take(4)
            .map { it.posterUrl to it.primaryColor }
        val isGame = type == RecapItemType.GAMES

        when (type) {
            RecapItemType.SHOWS -> {
                if (item.attributes.totalPartsDuration > 0) {
                    result += RecapMilestoneCardData(
                        id = "${item.id}_min_watched",
                        metric = MilestoneMetric.MINUTES_WATCHED,
                        value = item.attributes.totalPartsDuration,
                        sweepFraction = milestoneRingProgress(item.attributes.totalPartsDuration, 10_000),
                        posters = posters,
                        isGame = false,
                    )
                }
                if (item.attributes.totalPartsCount > 0) {
                    result += RecapMilestoneCardData(
                        id = "${item.id}_ep_watched",
                        metric = MilestoneMetric.EPISODES_WATCHED,
                        value = item.attributes.totalPartsCount,
                        sweepFraction = milestoneRingProgress(item.attributes.totalPartsCount, 300),
                        posters = posters,
                        isGame = false,
                    )
                }
            }
            RecapItemType.LITERATURES -> {
                if (item.attributes.totalPartsDuration > 0) {
                    result += RecapMilestoneCardData(
                        id = "${item.id}_min_read",
                        metric = MilestoneMetric.MINUTES_READ,
                        value = item.attributes.totalPartsDuration,
                        sweepFraction = milestoneRingProgress(item.attributes.totalPartsDuration, 6_000),
                        posters = posters,
                        isGame = false,
                    )
                }
                if (item.attributes.totalPartsCount > 0) {
                    result += RecapMilestoneCardData(
                        id = "${item.id}_ch_read",
                        metric = MilestoneMetric.CHAPTERS_READ,
                        value = item.attributes.totalPartsCount,
                        sweepFraction = milestoneRingProgress(item.attributes.totalPartsCount, 400),
                        posters = posters,
                        isGame = false,
                    )
                }
            }
            RecapItemType.GAMES -> {
                if (item.attributes.totalPartsDuration > 0) {
                    result += RecapMilestoneCardData(
                        id = "${item.id}_min_played",
                        metric = MilestoneMetric.MINUTES_PLAYED,
                        value = item.attributes.totalPartsDuration,
                        sweepFraction = milestoneRingProgress(item.attributes.totalPartsDuration, 8_000),
                        posters = posters,
                        isGame = true,
                    )
                }
                val gamesCount = item.attributes.totalPartsCount.takeIf { it > 0 } ?: item.attributes.totalSeriesCount
                if (gamesCount > 0) {
                    result += RecapMilestoneCardData(
                        id = "${item.id}_games_played",
                        metric = MilestoneMetric.GAMES_PLAYED,
                        value = gamesCount,
                        sweepFraction = milestoneRingProgress(gamesCount, 40),
                        posters = posters,
                        isGame = true,
                    )
                }
            }
            else -> Unit
        }
    }
    return result
}

private fun milestoneRingProgress(value: Int, referenceTarget: Int): Float {
    val ratio = (value.toFloat() / referenceTarget.coerceAtLeast(1).toFloat())
    return ratio.coerceIn(0.22f, 0.92f)
}

@Composable
private fun RecapMilestonesSection(
    milestones: List<RecapMilestoneCardData>,
    bestPercentileItem: RecapItem?,
    locale: Locale,
) {
    val colors = LocalKurozoraColors.current

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = stringResource(R.string.recap_milestones_heading),
            color = colors.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 26.sp,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        if (milestones.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(
                    items = milestones,
                    key = { index, m -> "${m.id}_$index" },
                ) { _, milestone ->
                    MilestoneLockup(
                        milestone = milestone,
                        locale = locale,
                    )
                }
            }
        }

        if (bestPercentileItem != null) {
            RecapTopPercentileCard(
                item = bestPercentileItem,
                locale = locale,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

@Composable
private fun MilestoneLockup(
    milestone: RecapMilestoneCardData,
    locale: Locale,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(20.dp)
    val metricTitle = when (milestone.metric) {
        MilestoneMetric.MINUTES_WATCHED -> stringResource(R.string.recap_minutes_watched)
        MilestoneMetric.EPISODES_WATCHED -> stringResource(R.string.recap_episodes_watched)
        MilestoneMetric.MINUTES_READ -> stringResource(R.string.recap_minutes_read)
        MilestoneMetric.CHAPTERS_READ -> stringResource(R.string.recap_chapters_read)
        MilestoneMetric.MINUTES_PLAYED -> stringResource(R.string.recap_minutes_played)
        MilestoneMetric.GAMES_PLAYED -> stringResource(R.string.recap_games_played)
    }

    Column(
        modifier = Modifier
            .width(244.dp)
            .clip(shape)
            .background(colors.bgSecondary.copy(alpha = 0.88f))
            .border(1.dp, colors.borderPrimary, shape)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.recap_milestone_label).uppercase(locale),
                color = colors.tint,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.9.sp,
            )
            Text(
                text = metricTitle,
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 136.dp Canvas circular progress ring
        MilestoneCircularRing(
            ringSize = 136.dp,
            strokeWidth = 10.dp,
            progress = milestone.sweepFraction,
            primaryText = formatNumber(milestone.value, locale),
            secondaryText = metricTitle,
        )

        // Bottom horizontal strip of up to 4 top hydrated posters/covers
        if (milestone.posters.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            ) {
                milestone.posters.forEach { (posterUrl, bgColor) ->
                    val ratio = if (milestone.isGame) 1f else 2f / 3f
                    KurozoraPosterArtwork(
                        title = metricTitle,
                        posterUrl = posterUrl,
                        primaryColor = bgColor,
                        cornerRadius = 8.dp,
                        fallbackRes = R.drawable.placeholder_anime_poster,
                        modifier = Modifier
                            .height(68.dp)
                            .aspectRatio(ratio),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecapTopPercentileCard(
    item: RecapItem,
    locale: Locale,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(20.dp)
    val pct = item.attributes.topPercentile.coerceIn(0.1, 100.0)
    val formattedPct = if (pct % 1.0 == 0.0) pct.toInt().toString() else "%.1f".format(locale, pct)
    val audience = when (item.attributes.recapItemType) {
        RecapItemType.LITERATURES -> stringResource(R.string.recap_percentile_readers)
        RecapItemType.GAMES -> stringResource(R.string.recap_percentile_players)
        else -> stringResource(R.string.recap_percentile_watchers)
    }
    val progress = ((100.0 - pct) / 100.0).toFloat().coerceIn(0.12f, 0.97f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.bgSecondary.copy(alpha = 0.88f))
            .border(1.dp, colors.borderPrimary, shape)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.recap_milestone_label).uppercase(locale),
                color = colors.tint,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.9.sp,
            )
            Text(
                text = stringResource(R.string.recap_top_percentile_fmt, formattedPct, audience),
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 24.sp,
            )
        }

        MilestoneCircularRing(
            ringSize = 104.dp,
            strokeWidth = 9.dp,
            progress = progress,
            primaryText = "$formattedPct%",
            secondaryText = null,
        )
    }
}

@Composable
private fun MilestoneCircularRing(
    ringSize: Dp,
    strokeWidth: Dp,
    progress: Float,
    primaryText: String,
    secondaryText: String?,
) {
    val colors = LocalKurozoraColors.current
    val trackColor = colors.borderPrimary.copy(alpha = 0.4f)
    val activeColor = colors.tint

    Box(
        modifier = Modifier.size(ringSize),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)

            // Track ring
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            // Active swept arc in colors.tint
            drawArc(
                color = activeColor,
                startAngle = -90f,
                sweepAngle = (progress.coerceIn(0.05f, 1.0f) * 360f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = primaryText,
                color = colors.textPrimary,
                fontSize = if (ringSize >= 128.dp) 22.sp else 18.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!secondaryText.isNullOrBlank()) {
                Text(
                    text = secondaryText,
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// =============================================================================
// Share Summary Builder & Localized Formatters
// =============================================================================

private fun buildRecapShareSummary(
    recap: Recap,
    state: RecapItemState,
    shareTitle: String,
    locale: Locale,
): String {
    val period = if (recap.attributes.month in 1..12) {
        "${RecapItemState.monthDisplayName(recap.attributes.month, locale)} ${recap.attributes.year}"
    } else {
        recap.attributes.year.toString()
    }
    return buildString {
        appendLine("$shareTitle — $period")
        state.recapItems.forEach { item ->
            val type = item.attributes.recapItemType
            when (type) {
                RecapItemType.SHOWS, RecapItemType.LITERATURES, RecapItemType.GAMES -> {
                    val topTitles = extractRankedMediaEntries(item, state).take(3).map { "#${it.rank} ${it.title}" }
                    if (topTitles.isNotEmpty()) {
                        val cat = when (type) {
                            RecapItemType.SHOWS -> "Top Anime"
                            RecapItemType.LITERATURES -> "Top Manga"
                            else -> "Top Games"
                        }
                        appendLine("$cat: ${topTitles.joinToString(", ")}")
                    }
                    if (item.attributes.totalPartsCount > 0 || item.attributes.totalPartsDuration > 0) {
                        val dur = formatNumber(item.attributes.totalPartsDuration, locale)
                        val parts = formatNumber(item.attributes.totalPartsCount, locale)
                        appendLine("  • $parts parts · $dur min")
                    }
                }
                else -> Unit
            }
        }
        append("https://kurozora.app/recap")
    }.trim()
}

@Composable
private fun formatRecapCategoryTitle(type: RecapItemType): String = when (type) {
    RecapItemType.SHOWS -> stringResource(R.string.recap_cat_shows)
    RecapItemType.LITERATURES -> stringResource(R.string.recap_cat_literatures)
    RecapItemType.GAMES -> stringResource(R.string.recap_cat_games)
    RecapItemType.GENRES -> stringResource(R.string.recap_cat_genres)
    RecapItemType.THEMES -> stringResource(R.string.recap_cat_themes)
    RecapItemType.STUDIOS -> stringResource(R.string.recap_cat_studios)
    RecapItemType.CHARACTERS -> stringResource(R.string.recap_cat_characters)
    RecapItemType.VOICES -> stringResource(R.string.recap_cat_voices)
    RecapItemType.CREATORS -> stringResource(R.string.recap_cat_creators)
}

@Composable
private fun formatRecapStatLabel(stat: RecapStatType): String = when (stat) {
    RecapStatType.busiestWeekday -> stringResource(R.string.recap_stat_busiest_day)
    RecapStatType.busiestHour -> stringResource(R.string.recap_stat_peak_hour)
    RecapStatType.longestStreak -> stringResource(R.string.recap_stat_longest_streak)
    RecapStatType.biggestBinge -> stringResource(R.string.recap_stat_biggest_binge)
    RecapStatType.firstTitle -> stringResource(R.string.recap_stat_first_title)
    RecapStatType.lastTitle -> stringResource(R.string.recap_stat_last_title)
    RecapStatType.topProvider -> stringResource(R.string.recap_stat_top_provider)
    RecapStatType.ratingsGiven -> stringResource(R.string.recap_stat_ratings_given)
    RecapStatType.averageRating -> stringResource(R.string.recap_stat_avg_rating)
    RecapStatType.reviewsWritten -> stringResource(R.string.recap_stat_reviews_written)
    RecapStatType.titlesCompleted -> stringResource(R.string.recap_stat_completed)
    RecapStatType.titlesDropped -> stringResource(R.string.recap_stat_dropped)
    RecapStatType.titlesAdded -> stringResource(R.string.recap_stat_added)
    RecapStatType.favoritesAdded -> stringResource(R.string.recap_stat_favorites)
    RecapStatType.achievementsEarned -> stringResource(R.string.recap_stat_achievements)
}

@Composable
private fun formatRecapStatValue(
    stat: RecapStat,
    state: RecapItemState,
    locale: Locale,
): String {
    val v = stat.attributes.value
    return when (stat.attributes.stat) {
        RecapStatType.busiestWeekday -> {
            val idx = if (v in 1..7) v else ((v % 7) + 1)
            runCatching { DayOfWeek.of(idx).getDisplayName(TextStyle.FULL, locale) }.getOrDefault(v.toString())
        }
        RecapStatType.busiestHour -> "${v.coerceIn(0, 23)}:00"
        RecapStatType.longestStreak -> pluralStringResource(R.plurals.plural_days, v, v)
        RecapStatType.firstTitle, RecapStatType.lastTitle -> {
            val showId = stat.relationships?.shows?.data?.firstOrNull()?.id
            showId?.let { state.hydratedShows[it]?.attributes?.title } ?: formatNumber(v, locale)
        }
        RecapStatType.topProvider -> {
            stat.relationships?.providers?.data?.firstOrNull()?.attributes?.name ?: formatNumber(v, locale)
        }
        RecapStatType.averageRating -> if (v > 5) "${"%.1f".format(locale, v / 10.0)} ★" else "$v ★"
        else -> formatNumber(v, locale)
    }
}
