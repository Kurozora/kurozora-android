package app.kurozora.ui.screens.detail.parentalguide

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocalBar
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SpeakerNotesOff
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.routePrefix
import app.kurozora.core.util.toKitParentalGuideReportReason
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InlineTranslateActionRow
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.ShimmerDetailBanner
import app.kurozora.ui.components.rememberInlineTranslation
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.screens.detail.AddParentalGuideEntryModal
import app.kurozora.ui.screens.detail.ParentalGuideReportReasons
import app.kurozora.ui.screens.detail.ReportReviewModal
import app.kurozora.ui.screens.detail.parentalGuideRatingColor
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.launch
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.ParentalGuideCategory
import kurozorakit.data.enums.ParentalGuideRating
import kurozorakit.data.models.parentalguide.ParentalGuideEntry
import kurozorakit.data.models.parentalguide.ParentalGuideStats
import kotlin.time.Duration.Companion.seconds

internal fun parentalGuideCategoryIcon(category: ParentalGuideCategory): ImageVector = when (category) {
    ParentalGuideCategory.sexAndNudity -> Icons.Outlined.FavoriteBorder
    ParentalGuideCategory.violenceAndGore -> Icons.Outlined.LocalFireDepartment
    ParentalGuideCategory.profanity -> Icons.Outlined.SpeakerNotesOff
    ParentalGuideCategory.alcoholDrugsAndSmoking -> Icons.Outlined.LocalBar
    ParentalGuideCategory.frighteningAndIntenseScenes -> Icons.Outlined.Psychology
}

internal fun parentalGuideSeverityIcon(rating: ParentalGuideRating): ImageVector = when (rating) {
    ParentalGuideRating.none -> Icons.Outlined.CheckCircle
    ParentalGuideRating.mild -> Icons.Outlined.Info
    ParentalGuideRating.moderate -> Icons.Outlined.WarningAmber
    ParentalGuideRating.severe -> Icons.Outlined.GppMaybe
}

/**
 * Dedicated standalone `ParentsGuideScreen` for Anime, Manga, and Games:
 * `/anime/{id}/parents-guide`, `/manga/{id}/parents-guide`, `/games/{id}/parents-guide`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ParentsGuideScreen(
    kind: KKLibrary.Kind,
    entityId: String,
    initialTitle: String? = null,
    initialTvRating: String? = null,
    appState: KurozoraAppState,
    viewModel: ParentsGuideViewModel = kurozoraViewModel(key = "parents-guide:${kind.name}:$entityId"),
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKurozoraHaptics()

    LaunchedEffect(kind, entityId) {
        viewModel.load(
            kind = kind,
            entityId = entityId,
            initialTitle = initialTitle,
            initialTvRating = initialTvRating,
        )
    }

    val state by viewModel.state.collectAsState()
    var isAddGuideModalOpen by remember(kind, entityId) { mutableStateOf(false) }
    var reportingGuideEntry by remember(kind, entityId) { mutableStateOf<ParentalGuideEntry?>(null) }
    var selectedCategory by remember(kind, entityId) { mutableStateOf<ParentalGuideCategory?>(null) }
    val revealedSpoilers = remember(kind, entityId) { mutableStateMapOf<String, Boolean>() }

    fun requireAuthOrNavigate(actionLabel: String): Boolean {
        if (appState.isAuthenticated || appState.isMockKitMode) return true
        appState.presentAlert(
            title = "Sign In Required",
            message = "Sign in with your Kurozora Account to $actionLabel."
        )
        appState.navigate("/sign-in")
        return false
    }

    fun handleBack() {
        if (appState.canNavigateBack()) {
            appState.navigateBack()
        } else {
            appState.navigate("${kind.routePrefix}/$entityId")
        }
    }

    fun openAddModal() {
        if (requireAuthOrNavigate("submit a Parents Guide entry")) {
            isAddGuideModalOpen = true
        }
    }

    when (val current = state) {
        is ParentsGuideUiState.Loading -> ShimmerDetailBanner()
        is ParentsGuideUiState.Error -> ErrorState(
            message = current.message,
            onRetry = {
                viewModel.load(
                    kind = kind,
                    entityId = entityId,
                    initialTitle = initialTitle,
                    initialTvRating = initialTvRating,
                    forceRefresh = true,
                )
            }
        )
        is ParentsGuideUiState.Success -> {
            val pg = current.parentalGuide
            val allCategories = ParentalGuideCategory.entries
            val statsByCategory = remember(pg.stats.categories, current.revision) {
                buildMap<ParentalGuideCategory, ParentalGuideStats.CategoryStats> {
                    pg.stats.categories.forEachIndexed { idx, catStats ->
                        allCategories.getOrNull(idx)?.let { cat -> put(cat, catStats) }
                    }
                }
            }
            val groupedEntries = remember(pg.entries, current.revision) {
                val raw = pg.entries.groupBy { it.attributes.category }
                allCategories.mapNotNull { cat ->
                    raw[cat]?.takeIf { it.isNotEmpty() }?.let { cat to it }
                }.toMap()
            }
            val visibleGroups = remember(groupedEntries, selectedCategory) {
                val filter = selectedCategory
                if (filter == null) groupedEntries
                else groupedEntries.filterKeys { it == filter }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top Bar: Back + Title/Subtitle + ADD button with + icon
                item(key = "pg-header") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .clickable { handleBack() }
                                .padding(vertical = 4.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = colors.tint,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.action_back),
                                color = colors.tint,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.parents_guide_title),
                                    color = colors.textPrimary,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = current.entityTitle,
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .padding(start = 12.dp)
                                    .clip(KurozoraDimens.ShapeFull)
                                    .background(colors.tint)
                                    .clickable {
                                        haptics.tap()
                                        openAddModal()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = colors.btnTintedText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_add).uppercase(),
                                    color = colors.btnTintedText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Upgraded Summary Card: Category Icons, Severity Pills, Consensus & 4-Part Distribution Bar
                item(key = "pg-summary") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeXl)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = colors.tint,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.pg_summary),
                                    color = colors.textPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (current.tvRating.isNotBlank()) {
                                Row(
                                    modifier = Modifier
                                        .clip(KurozoraDimens.ShapeMd)
                                        .background(colors.bgTertiary)
                                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tv,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.pg_rated_fmt, current.tvRating),
                                        color = colors.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        if (pg.stats.categories.isEmpty()) {
                            Text(
                                text = stringResource(R.string.pg_no_votes_yet),
                                color = colors.textSecondary,
                                fontSize = 13.sp
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                pg.stats.categories.forEachIndexed { idx, catStats ->
                                    val category = allCategories.getOrNull(idx) ?: return@forEachIndexed
                                    val isSelected = selectedCategory == category
                                    val severityColor = parentalGuideRatingColor(
                                        rating = catStats.averageRating,
                                        green = colors.successGreen,
                                        orange = colors.tint,
                                        red = colors.dangerRed
                                    )
                                    val metaParts = listOfNotNull(
                                        catStats.averageFrequency?.displayName,
                                        catStats.averageDepiction?.displayName
                                    )
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(KurozoraDimens.ShapeLg)
                                            .background(
                                                if (isSelected) colors.tint.copy(alpha = 0.12f)
                                                else colors.bgTertiary.copy(alpha = 0.7f)
                                            )
                                            .border(
                                                width = if (isSelected) 1.2.dp else 1.dp,
                                                color = if (isSelected) colors.tint else colors.borderPrimary.copy(alpha = 0.6f),
                                                shape = KurozoraDimens.ShapeLg
                                            )
                                            .clickable {
                                                haptics.tap()
                                                selectedCategory = if (selectedCategory == category) null else category
                                            }
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(KurozoraDimens.ShapeMd)
                                                    .background(severityColor.copy(alpha = 0.16f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = parentalGuideCategoryIcon(category),
                                                    contentDescription = null,
                                                    tint = severityColor,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }

                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = category.displayName,
                                                    color = colors.textPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (catStats.totalCount > 0) {
                                                    Text(
                                                        text = stringResource(
                                                            R.string.pg_consensus_fmt,
                                                            catStats.matchingCount,
                                                            catStats.totalCount,
                                                            catStats.averageRating.displayName
                                                        ),
                                                        color = colors.textSecondary,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (metaParts.isNotEmpty()) {
                                                    Text(
                                                        text = metaParts.joinToString(" · "),
                                                        color = colors.textSecondary.copy(alpha = 0.85f),
                                                        fontSize = 10.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }

                                            Row(
                                                modifier = Modifier
                                                    .clip(KurozoraDimens.ShapeFull)
                                                    .background(severityColor.copy(alpha = 0.18f))
                                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = parentalGuideSeverityIcon(catStats.averageRating),
                                                    contentDescription = null,
                                                    tint = severityColor,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = catStats.averageRating.displayName,
                                                    color = severityColor,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        if (catStats.totalCount > 0) {
                                            ParentalGuideDistributionBar(
                                                distribution = catStats.ratingDistribution,
                                                green = colors.successGreen,
                                                orange = colors.tint,
                                                red = colors.dangerRed
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Interactive Category Filter Chip Row (when entries exist)
                if (groupedEntries.isNotEmpty()) {
                    item(key = "pg-filter-chips") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val allSelected = selectedCategory == null
                            Row(
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeFull)
                                    .background(if (allSelected) colors.tint else colors.bgSecondary)
                                    .border(
                                        1.dp,
                                        if (allSelected) colors.tint else colors.borderPrimary,
                                        KurozoraDimens.ShapeFull
                                    )
                                    .clickable {
                                        haptics.tap()
                                        selectedCategory = null
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.pg_all_categories),
                                    color = if (allSelected) colors.btnTintedText else colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(KurozoraDimens.ShapeFull)
                                        .background(
                                            if (allSelected) colors.btnTintedText.copy(alpha = 0.22f)
                                            else colors.bgTertiary
                                        )
                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = "${pg.entries.size}",
                                        color = if (allSelected) colors.btnTintedText else colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            groupedEntries.forEach { (category, entries) ->
                                val isChipSelected = selectedCategory == category
                                Row(
                                    modifier = Modifier
                                        .clip(KurozoraDimens.ShapeFull)
                                        .background(if (isChipSelected) colors.tint else colors.bgSecondary)
                                        .border(
                                            1.dp,
                                            if (isChipSelected) colors.tint else colors.borderPrimary,
                                            KurozoraDimens.ShapeFull
                                        )
                                        .clickable {
                                            haptics.tap()
                                            selectedCategory = if (isChipSelected) null else category
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = parentalGuideCategoryIcon(category),
                                        contentDescription = null,
                                        tint = if (isChipSelected) colors.btnTintedText else colors.tint,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = category.displayName,
                                        color = if (isChipSelected) colors.btnTintedText else colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(KurozoraDimens.ShapeFull)
                                            .background(
                                                if (isChipSelected) colors.btnTintedText.copy(alpha = 0.22f)
                                                else colors.bgTertiary
                                            )
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "${entries.size}",
                                            color = if (isChipSelected) colors.btnTintedText else colors.textSecondary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Entries or Upgraded Empty State
                if (visibleGroups.isEmpty()) {
                    item(key = "pg-empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeXl)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(colors.tint.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = selectedCategory?.let { parentalGuideCategoryIcon(it) }
                                        ?: Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = colors.tint,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.pg_no_entries_title),
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = stringResource(R.string.pg_no_entries_desc, current.entityTitle),
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            Row(
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clip(KurozoraDimens.ShapeFull)
                                    .background(colors.tint)
                                    .clickable {
                                        haptics.tap()
                                        openAddModal()
                                    }
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = colors.btnTintedText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.pg_add_entry_cta),
                                    color = colors.btnTintedText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else {
                    visibleGroups.forEach { (category, entries) ->
                        val catStats = statsByCategory[category]
                        item(key = "pg-cat-header-${category.name}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(KurozoraDimens.ShapeMd)
                                            .background(colors.tint.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = parentalGuideCategoryIcon(category),
                                            contentDescription = null,
                                            tint = colors.tint,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(
                                            text = category.displayName,
                                            color = colors.textPrimary,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (catStats != null && catStats.totalCount > 0) {
                                            Text(
                                                text = stringResource(
                                                    R.string.pg_consensus_fmt,
                                                    catStats.matchingCount,
                                                    catStats.totalCount,
                                                    catStats.averageRating.displayName
                                                ),
                                                color = colors.textSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .padding(start = 8.dp)
                                        .clip(KurozoraDimens.ShapeFull)
                                        .background(colors.bgSecondary)
                                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
                                        .padding(horizontal = 9.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "${entries.size}",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        itemsIndexed(
                            items = entries,
                            key = { idx, entry -> "pg-entry-${category.name}-${entry.id}_$idx" }
                        ) { _, entry ->
                            ParentalGuideEntryRow(
                                entry = entry,
                                isSpoilerRevealed = appState.showSpoilersByDefault || revealedSpoilers[entry.id] == true,
                                onRevealSpoiler = { revealedSpoilers[entry.id] = true },
                                onVoteHelpful = {
                                    if (requireAuthOrNavigate("vote on Parents Guide entries")) {
                                        scope.launch {
                                            val err = viewModel.voteEntry(entry.id, true)
                                            if (err != null) appState.presentAlert("Vote Failed", err)
                                        }
                                    }
                                },
                                onVoteUnhelpful = {
                                    if (requireAuthOrNavigate("vote on Parents Guide entries")) {
                                        scope.launch {
                                            val err = viewModel.voteEntry(entry.id, false)
                                            if (err != null) appState.presentAlert("Vote Failed", err)
                                        }
                                    }
                                },
                                onReportClick = {
                                    if (requireAuthOrNavigate("report a Parents Guide entry")) {
                                        reportingGuideEntry = entry
                                    }
                                }
                            )
                        }
                    }
                }

                item(key = "pg-footer") {
                    Column {
                        KurozoraGlobalFooter(
                            onNavigate = { appState.navigate(it) },
                            onExternalLink = { _, u -> ExternalLinkUtils.openExternalUrl(context, u) }
                        )
                        Spacer(modifier = Modifier.height(80.dp))
                    }
                }
            }

            reportingGuideEntry?.let { entry ->
                ReportReviewModal(
                    authorDisplayName = entry.attributes.category.displayName,
                    title = "Report Parents Guide Entry",
                    reasons = ParentalGuideReportReasons,
                    onDismiss = { reportingGuideEntry = null },
                    onSubmit = { reason, details ->
                        val err = viewModel.reportEntry(
                            entryId = entry.id,
                            reason = reason.toKitParentalGuideReportReason(),
                            details = details,
                        )
                        if (err == null) {
                            appState.presentAlert(
                                title = "Report Submitted",
                                message = "Thank you. This Parents Guide entry has been reported ($reason)."
                            )
                        }
                        err
                    }
                )
            }

            if (isAddGuideModalOpen) {
                AddParentalGuideEntryModal(
                    targetTitle = current.entityTitle,
                    onDismiss = { isAddGuideModalOpen = false },
                    onSubmit = { request ->
                        val err = viewModel.submitEntry(request)
                        if (err == null) {
                            appState.presentAlert(
                                title = "Entry Submitted",
                                message = "Thank you for contributing to ${current.entityTitle}’s Parents Guide."
                            )
                        }
                        err
                    }
                )
            }
        }
    }
}

@Composable
private fun ParentalGuideDistributionBar(
    distribution: ParentalGuideStats.RatingDistribution,
    green: Color,
    orange: Color,
    red: Color,
    modifier: Modifier = Modifier,
) {
    val total = distribution.none + distribution.mild + distribution.moderate + distribution.severe
    if (total <= 0) return

    val segments = buildList {
        if (distribution.none > 0) add(distribution.none.toFloat() to green)
        if (distribution.mild > 0) add(distribution.mild.toFloat() to Color(0xFFFACC15))
        if (distribution.moderate > 0) add(distribution.moderate.toFloat() to orange)
        if (distribution.severe > 0) add(distribution.severe.toFloat() to red)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(KurozoraDimens.ShapeFull),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        segments.forEach { (weight, segColor) ->
            Box(
                modifier = Modifier
                    .weight(weight)
                    .fillMaxHeight()
                    .background(segColor)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParentalGuideEntryRow(
    entry: ParentalGuideEntry,
    isSpoilerRevealed: Boolean,
    onRevealSpoiler: () -> Unit,
    onVoteHelpful: () -> Unit,
    onVoteUnhelpful: () -> Unit,
    onReportClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()
    val clipboardManager = LocalClipboardManager.current
    val topBannerState = LocalTopBannerState.current
    val attrs = entry.attributes
    val severityColor = parentalGuideRatingColor(attrs.rating, colors.successGreen, colors.tint, colors.dangerRed)
    val votedHelpful = attrs.isHelpful == true
    val votedUnhelpful = attrs.isHelpful == false
    var isMenuOpen by remember(entry.id) { mutableStateOf(false) }

    val rawReason = attrs.reason?.takeIf { it.isNotBlank() }
    val fallbackRatedText = stringResource(R.string.pg_rated_fmt, attrs.rating.displayName)
    val copiedMessage = stringResource(R.string.pg_entry_copied)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeLg)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeMd)
                    .background(severityColor.copy(alpha = 0.2f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = parentalGuideSeverityIcon(attrs.rating),
                    contentDescription = null,
                    tint = severityColor,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = attrs.rating.displayName,
                    color = severityColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            attrs.frequency?.let { freq ->
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.bgPrimary)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(freq.displayName, color = colors.textSecondary, fontSize = 11.sp)
                }
            }
            attrs.depiction?.let { dep ->
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.bgPrimary)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(dep.displayName, color = colors.textSecondary, fontSize = 11.sp)
                }
            }
            if (attrs.isSpoiler && isSpoilerRevealed) {
                Row(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.tint.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Visibility,
                        contentDescription = null,
                        tint = colors.tint,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = stringResource(R.string.pg_spoiler_badge),
                        color = colors.tint,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (attrs.isSpoiler && !isSpoilerRevealed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeMd)
                    .background(colors.bgPrimary)
                    .border(1.dp, colors.tint.copy(alpha = 0.5f), KurozoraDimens.ShapeMd)
                    .clickable {
                        haptics.tap()
                        onRevealSpoiler()
                    }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.VisibilityOff,
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.pg_spoiler_tap_reveal),
                    color = colors.tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            if (rawReason != null) {
                val entryTranslation = rememberInlineTranslation(originalText = rawReason)
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = entryTranslation.displayedText,
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    InlineTranslateActionRow(
                        controller = entryTranslation,
                        translateLabelRes = R.string.translate_entry,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            } else {
                Text(
                    text = fallbackRatedText,
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }
        }

        HorizontalDivider(color = colors.borderPrimary.copy(alpha = 0.5f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50.dp))
                        .background(if (votedHelpful) colors.tint.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable {
                            haptics.confirm()
                            onVoteHelpful()
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (votedHelpful) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                        contentDescription = stringResource(R.string.review_helpful),
                        tint = colors.tint,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${attrs.helpfulCount}",
                        color = if (votedHelpful) colors.tint else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (votedHelpful) FontWeight.Bold else FontWeight.Medium
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50.dp))
                        .background(if (votedUnhelpful) colors.tint.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable {
                            haptics.tap()
                            onVoteUnhelpful()
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (votedUnhelpful) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                        contentDescription = stringResource(R.string.review_unhelpful),
                        tint = colors.tint,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${attrs.unhelpfulCount}",
                        color = if (votedUnhelpful) colors.tint else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (votedUnhelpful) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }

            Box {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            haptics.tap()
                            isMenuOpen = true
                        }
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = isMenuOpen,
                    onDismissRequest = { isMenuOpen = false },
                    containerColor = colors.bgSecondary
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_copy),
                                color = colors.textPrimary,
                                fontSize = 13.sp
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            isMenuOpen = false
                            haptics.tap()
                            clipboardManager.setText(AnnotatedString(rawReason ?: fallbackRatedText))
                            topBannerState?.showSuccess(copiedMessage, duration = 2.seconds)
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_report),
                                color = colors.dangerRed,
                                fontSize = 13.sp
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Flag,
                                contentDescription = null,
                                tint = colors.dangerRed,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            isMenuOpen = false
                            haptics.tap()
                            onReportClick()
                        }
                    )
                }
            }
        }
    }
}
