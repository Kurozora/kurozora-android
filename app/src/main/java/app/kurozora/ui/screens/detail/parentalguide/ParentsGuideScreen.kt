package app.kurozora.ui.screens.detail.parentalguide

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.ShimmerDetailBanner
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.screens.detail.AddParentalGuideEntryModal
import app.kurozora.ui.screens.detail.ParentalGuideReportReasons
import app.kurozora.ui.screens.detail.ReportReviewModal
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

/**
 * Dedicated standalone `ParentsGuideScreen` for Anime, Manga, and Games:
 * `/anime/{id}/parents-guide`, `/manga/{id}/parents-guide`, `/games/{id}/parents-guide`.
 */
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
    val topBannerState = LocalTopBannerState.current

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
    var editingGuideEntry by remember(kind, entityId) { mutableStateOf<ParentalGuideEntry?>(null) }
    var deletingGuideEntry by remember(kind, entityId) { mutableStateOf<ParentalGuideEntry?>(null) }
    var reportingGuideEntry by remember(kind, entityId) { mutableStateOf<ParentalGuideEntry?>(null) }
    var selectedCategory by remember(kind, entityId) { mutableStateOf<ParentalGuideCategory?>(null) }
    var sortOrder by remember(kind, entityId) { mutableStateOf(ParentsGuideSortOrder.MOST_HELPFUL) }
    var isSortMenuOpen by remember(kind, entityId) { mutableStateOf(false) }
    var revealAllSpoilers by remember(kind, entityId) { mutableStateOf(appState.showSpoilersByDefault) }
    val spoilerOverrides = remember(kind, entityId) { mutableStateMapOf<String, Boolean>() }

    val entryDeletedMessage = stringResource(R.string.pg_entry_deleted)
    val entryUpdatedMessage = stringResource(R.string.pg_entry_updated)

    val signInRequiredTitle = stringResource(R.string.auth_sign_in_required)
    val signInRequiredMessage = stringResource(R.string.auth_sign_in_cta)
    val reportSubmittedTitle = stringResource(R.string.report_submitted_title)
    val reportSubmittedMessage = stringResource(R.string.pg_report_submitted_message)
    val entrySubmittedTitle = stringResource(R.string.pg_entry_submitted_title)
    val entrySubmittedMessageTemplate = stringResource(R.string.pg_entry_submitted_message)

    fun requireAuthOrNavigate(@Suppress("UNUSED_PARAMETER") actionLabel: String): Boolean {
        if (appState.isAuthenticated || appState.isMockKitMode) return true
        appState.presentAlert(
            title = signInRequiredTitle,
            message = signInRequiredMessage,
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

    fun isOwnEntry(entry: ParentalGuideEntry): Boolean {
        val ownerId = entry.attributes.userID
        return appState.isAuthenticated &&
            appState.currentUserId.isNotBlank() &&
            ownerId.isNotBlank() &&
            ownerId == appState.currentUserId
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
            val totalVotes = remember(pg.stats.categories, current.revision) {
                pg.stats.categories.sumOf { it.totalCount }
            }
            val hasAnySpoilers = remember(pg.entries, current.revision) {
                pg.entries.any { it.attributes.isSpoiler }
            }
            val groupedEntries = remember(pg.entries, sortOrder, current.revision) {
                val raw = pg.entries.groupBy { it.attributes.category }
                allCategories.mapNotNull { cat ->
                    raw[cat]?.takeIf { it.isNotEmpty() }?.let { list ->
                        cat to sortParentalGuideEntries(list, sortOrder)
                    }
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
                // Top Navigation & CTA Bar
                item(key = "pg-header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, CircleShape)
                                    .clickable {
                                        haptics.tap()
                                        handleBack()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.action_back),
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.parents_guide_title),
                                color = colors.textPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier
                                .padding(start = 10.dp)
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

                // Hero Advisory Context Card
                item(key = "pg-hero") {
                    ParentsGuideHeroCard(
                        kind = current.kind,
                        entityTitle = current.entityTitle,
                        posterUrl = current.posterUrl,
                        tvRating = current.tvRating,
                        tvRatingDescription = current.tvRatingDescription,
                        totalVotes = totalVotes,
                        totalEntries = pg.entries.size,
                        statsByCategory = statsByCategory,
                        selectedCategory = selectedCategory,
                        onSelectCategory = { selectedCategory = it },
                    )
                }

                // Interactive Summary Matrix with Expandable Breakdown
                item(key = "pg-summary") {
                    ParentsGuideSummaryCard(
                        categoriesStats = pg.stats.categories,
                        selectedCategory = selectedCategory,
                        onSelectCategory = { selectedCategory = it },
                    )
                }

                // Category Filter Chips + Sort & Spoiler Controls
                if (groupedEntries.isNotEmpty()) {
                    item(key = "pg-filter-and-controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Horizontal Category Filter Pills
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
                                    val catStats = statsByCategory[category]
                                    val hasVotes = (catStats?.totalCount ?: 0) > 0
                                    val catColor = parentalGuideSeverityColor(
                                        rating = catStats?.averageRating ?: ParentalGuideRating.none,
                                        colors = colors,
                                        hasVotes = hasVotes
                                    )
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
                                            tint = if (isChipSelected) colors.btnTintedText else catColor,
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

                            // Utility Row: Sort Selector + Global Spoiler Toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box {
                                    Row(
                                        modifier = Modifier
                                            .clip(KurozoraDimens.ShapeFull)
                                            .background(colors.bgSecondary)
                                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
                                            .clickable {
                                                haptics.tap()
                                                isSortMenuOpen = true
                                            }
                                            .padding(horizontal = 11.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapVert,
                                            contentDescription = null,
                                            tint = colors.tint,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = sortOrderLabel(sortOrder),
                                            color = colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = isSortMenuOpen,
                                        onDismissRequest = { isSortMenuOpen = false },
                                        containerColor = colors.bgSecondary
                                    ) {
                                        ParentsGuideSortOrder.entries.forEach { option ->
                                            val isSelected = option == sortOrder
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = sortOrderLabel(option),
                                                        color = if (isSelected) colors.tint else colors.textPrimary,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                },
                                                trailingIcon = if (isSelected) {
                                                    {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = colors.tint,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                } else null,
                                                onClick = {
                                                    isSortMenuOpen = false
                                                    haptics.tap()
                                                    sortOrder = option
                                                }
                                            )
                                        }
                                    }
                                }

                                if (hasAnySpoilers) {
                                    Row(
                                        modifier = Modifier
                                            .clip(KurozoraDimens.ShapeFull)
                                            .background(
                                                if (revealAllSpoilers) colors.tint.copy(alpha = 0.16f)
                                                else colors.bgSecondary
                                            )
                                            .border(
                                                1.dp,
                                                if (revealAllSpoilers) colors.tint.copy(alpha = 0.5f)
                                                else colors.borderPrimary,
                                                KurozoraDimens.ShapeFull
                                            )
                                            .clickable {
                                                haptics.tap()
                                                revealAllSpoilers = !revealAllSpoilers
                                                spoilerOverrides.clear()
                                            }
                                            .padding(horizontal = 11.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (revealAllSpoilers) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                            contentDescription = null,
                                            tint = if (revealAllSpoilers) colors.tint else colors.textSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = stringResource(
                                                if (revealAllSpoilers) R.string.pg_hide_spoilers else R.string.pg_show_spoilers
                                            ),
                                            color = if (revealAllSpoilers) colors.tint else colors.textSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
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
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(colors.tint.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = selectedCategory?.let { parentalGuideCategoryIcon(it) }
                                        ?: Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = colors.tint,
                                    modifier = Modifier.size(26.dp)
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
                        val hasVotes = (catStats?.totalCount ?: 0) > 0
                        val catColor = parentalGuideSeverityColor(
                            rating = catStats?.averageRating ?: ParentalGuideRating.none,
                            colors = colors,
                            hasVotes = hasVotes
                        )

                        item(key = "pg-cat-header-${category.name}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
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
                                            .size(30.dp)
                                            .clip(KurozoraDimens.ShapeMd)
                                            .background(catColor.copy(alpha = 0.16f))
                                            .border(1.dp, catColor.copy(alpha = 0.35f), KurozoraDimens.ShapeMd),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = parentalGuideCategoryIcon(category),
                                            contentDescription = null,
                                            tint = catColor,
                                            modifier = Modifier.size(17.dp)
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
                            val isRevealed = spoilerOverrides[entry.id] ?: revealAllSpoilers
                            ParentalGuideEntryRow(
                                entry = entry,
                                isOwnEntry = isOwnEntry(entry),
                                isSpoilerRevealed = isRevealed,
                                onToggleSpoiler = { spoilerOverrides[entry.id] = !isRevealed },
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
                                onEditClick = {
                                    if (requireAuthOrNavigate("edit a Parents Guide entry")) {
                                        editingGuideEntry = entry
                                    }
                                },
                                onDeleteClick = {
                                    if (requireAuthOrNavigate("delete a Parents Guide entry")) {
                                        deletingGuideEntry = entry
                                    }
                                },
                                onReportClick = {
                                    if (requireAuthOrNavigate("report a Parents Guide entry")) {
                                        reportingGuideEntry = entry
                                    }
                                },
                                canModerateDelete = !isOwnEntry(entry) && appState.isModerator,
                                onIssueTimeoutClick = if (!isOwnEntry(entry) && appState.isModerator && entry.attributes.userID.isNotBlank()) {
                                    { uid -> appState.openIssueTimeoutForUserId(uid) }
                                } else null,
                                onModerateUserClick = if (!isOwnEntry(entry) && (appState.isModerator || appState.canEditCatalog || appState.canAdminister) && entry.attributes.userID.isNotBlank()) {
                                    { uid -> appState.navigate("/staff/users/$uid/moderation") }
                                } else null,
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

            // Delete Confirmation Dialog
            deletingGuideEntry?.let { entryToDelete ->
                AlertDialog(
                    onDismissRequest = { deletingGuideEntry = null },
                    containerColor = colors.bgSecondary,
                    title = {
                        Text(
                            text = stringResource(R.string.pg_delete_confirm_title),
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.pg_delete_confirm_message),
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val id = entryToDelete.id
                                deletingGuideEntry = null
                                scope.launch {
                                    val err = viewModel.deleteEntry(id)
                                    if (err == null) {
                                        topBannerState?.showSuccess(entryDeletedMessage, duration = 2.seconds)
                                    } else {
                                        appState.presentAlert("Delete Failed", err)
                                    }
                                }
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.action_delete),
                                color = colors.dangerRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { deletingGuideEntry = null }) {
                            Text(
                                text = stringResource(R.string.action_cancel),
                                color = colors.textSecondary
                            )
                        }
                    }
                )
            }

            // Report Modal
            reportingGuideEntry?.let { entry ->
                ReportReviewModal(
                    authorDisplayName = entry.attributes.category.displayName,
                    title = stringResource(R.string.pg_report_entry_title),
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
                                title = reportSubmittedTitle,
                                message = reportSubmittedMessage,
                            )
                        }
                        err
                    }
                )
            }

            // Add Entry Modal (pre-selects currently filtered category if any)
            if (isAddGuideModalOpen) {
                AddParentalGuideEntryModal(
                    targetTitle = current.entityTitle,
                    initialCategory = selectedCategory,
                    onDismiss = { isAddGuideModalOpen = false },
                    onSubmit = { request ->
                        val err = viewModel.submitEntry(request)
                        if (err == null) {
                            appState.presentAlert(
                                title = entrySubmittedTitle,
                                message = entrySubmittedMessageTemplate.format(current.entityTitle),
                            )
                        }
                        err
                    }
                )
            }

            // Edit Own Entry Modal
            editingGuideEntry?.let { entryToEdit ->
                AddParentalGuideEntryModal(
                    targetTitle = current.entityTitle,
                    editingEntry = entryToEdit,
                    onDismiss = { editingGuideEntry = null },
                    onSubmit = { request ->
                        val err = viewModel.updateEntry(entryToEdit.id, request)
                        if (err == null) {
                            topBannerState?.showSuccess(entryUpdatedMessage, duration = 2.seconds)
                        }
                        err
                    }
                )
            }
        }
    }
}

@Composable
private fun sortOrderLabel(sortOrder: ParentsGuideSortOrder): String = when (sortOrder) {
    ParentsGuideSortOrder.MOST_HELPFUL -> stringResource(R.string.pg_sort_helpful)
    ParentsGuideSortOrder.NEWEST -> stringResource(R.string.pg_sort_newest)
    ParentsGuideSortOrder.HIGHEST_SEVERITY -> stringResource(R.string.pg_sort_severity)
}
