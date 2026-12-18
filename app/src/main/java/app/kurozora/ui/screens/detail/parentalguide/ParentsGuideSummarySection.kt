package app.kurozora.ui.screens.detail.parentalguide

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.theme.KurozoraColorTokens
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kotlin.math.abs
import kotlinx.coroutines.launch
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.ParentalGuideCategory
import kurozorakit.data.enums.ParentalGuideRating
import kurozorakit.data.models.parentalguide.ParentalGuideStats

@Composable
internal fun ParentsGuideHeroCard(
    kind: KKLibrary.Kind,
    entityTitle: String,
    posterUrl: String?,
    tvRating: String,
    tvRatingDescription: String,
    totalVotes: Int,
    totalEntries: Int,
    statsByCategory: Map<ParentalGuideCategory, ParentalGuideStats.CategoryStats>,
    selectedCategory: ParentalGuideCategory?,
    onSelectCategory: (ParentalGuideCategory?) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()
    val kindLabel = when (kind) {
        KKLibrary.Kind.SHOWS -> stringResource(R.string.nav_anime)
        KKLibrary.Kind.LITERATURES -> stringResource(R.string.nav_manga)
        KKLibrary.Kind.GAMES -> stringResource(R.string.nav_games)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeXl)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        colors.bgSecondary,
                        colors.bgTertiary.copy(alpha = 0.85f),
                    )
                )
            )
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = entityTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(50.dp)
                        .height(70.dp)
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.bgPrimary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.tint.copy(alpha = 0.16f))
                        .border(1.dp, colors.tint.copy(alpha = 0.35f), KurozoraDimens.ShapeLg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = colors.tint,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeFull)
                            .background(colors.tint.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = kindLabel.uppercase(),
                            color = colors.tint,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        )
                    }
                    if (totalEntries > 0) {
                        Text(
                            text = stringResource(R.string.pg_entries_count_fmt, totalEntries),
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Text(
                    text = entityTitle,
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (totalVotes > 0) {
                    Text(
                        text = stringResource(R.string.pg_votes_count_fmt, totalVotes),
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        if (tvRating.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.bgPrimary.copy(alpha = 0.65f))
                    .border(1.dp, colors.borderPrimary.copy(alpha = 0.7f), KurozoraDimens.ShapeLg)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(colors.tint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = colors.tint,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = stringResource(R.string.pg_rated_fmt, tvRating),
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (tvRatingDescription.isNotBlank()) {
                        Text(
                            text = tvRatingDescription,
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Quick 5-category glance strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ParentalGuideCategory.entries.forEach { category ->
                val catStats = statsByCategory[category]
                val hasVotes = (catStats?.totalCount ?: 0) > 0
                val rating = catStats?.averageRating ?: ParentalGuideRating.none
                val sevColor = parentalGuideSeverityColor(rating, colors, hasVotes = hasVotes)
                val isSelected = selectedCategory == category

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(KurozoraDimens.ShapeMd)
                        .background(
                            if (isSelected) sevColor.copy(alpha = 0.22f)
                            else sevColor.copy(alpha = if (hasVotes) 0.11f else 0.06f)
                        )
                        .border(
                            width = if (isSelected) 1.4.dp else 1.dp,
                            color = if (isSelected) sevColor else sevColor.copy(alpha = if (hasVotes) 0.35f else 0.2f),
                            shape = KurozoraDimens.ShapeMd
                        )
                        .clickable {
                            haptics.tap()
                            onSelectCategory(if (isSelected) null else category)
                        }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = parentalGuideCategoryIcon(category),
                        contentDescription = category.displayName,
                        tint = sevColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(sevColor)
                    )
                }
            }
        }
    }
}

@Composable
internal fun ParentsGuideSummaryCard(
    categoriesStats: List<ParentalGuideStats.CategoryStats>,
    selectedCategory: ParentalGuideCategory?,
    onSelectCategory: (ParentalGuideCategory?) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()
    val scope = rememberCoroutineScope()
    val allCategories = ParentalGuideCategory.entries
    val listState = rememberLazyListState()
    val snapFling = rememberSnapFlingBehavior(lazyListState = listState)
    val activeIndex by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) {
                0
            } else if (!listState.canScrollBackward) {
                visibleItems.first().index
            } else if (!listState.canScrollForward) {
                visibleItems.last().index
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                visibleItems.minByOrNull { item ->
                    abs((item.offset + item.size / 2) - viewportCenter)
                }?.index ?: listState.firstVisibleItemIndex
            }
        }
    }

    // Smoothly scroll carousel to the selected category when chosen from Hero strip or filter chips
    LaunchedEffect(selectedCategory) {
        val idx = selectedCategory?.let { allCategories.indexOf(it) } ?: -1
        if (idx >= 0 && idx < categoriesStats.size) {
            listState.animateScrollToItem(idx)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section Header + Interactive Carousel Dots
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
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

            if (categoriesStats.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    categoriesStats.forEachIndexed { idx, catStats ->
                        val cat = allCategories.getOrNull(idx) ?: return@forEachIndexed
                        val isActive = idx == activeIndex
                        val hasVotes = catStats.totalCount > 0
                        val dotColor = if (isActive) {
                            parentalGuideSeverityColor(catStats.averageRating, colors, hasVotes = hasVotes)
                        } else {
                            colors.borderPrimary
                        }
                        val dotWidth by animateDpAsState(
                            targetValue = if (isActive) 18.dp else 6.dp,
                            label = "pg-dot-width-$idx"
                        )
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(dotWidth)
                                .clip(KurozoraDimens.ShapeFull)
                                .background(dotColor)
                                .clickable {
                                    haptics.tap()
                                    scope.launch { listState.animateScrollToItem(idx) }
                                }
                        )
                    }
                }
            }
        }

        if (categoriesStats.isEmpty()) {
            Text(
                text = stringResource(R.string.pg_no_votes_yet),
                color = colors.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 14.dp)
            )
        } else {
            // Horizontal Snap Carousel of Category Summary Cards
            LazyRow(
                state = listState,
                flingBehavior = snapFling,
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(
                    items = categoriesStats,
                    key = { idx, _ -> "pg-summary-card-${allCategories.getOrNull(idx)?.name ?: idx}" }
                ) { idx, catStats ->
                    val category = allCategories.getOrNull(idx) ?: return@itemsIndexed
                    val hasVotes = catStats.totalCount > 0
                    val isSelected = selectedCategory == category
                    val severityColor = parentalGuideSeverityColor(
                        rating = catStats.averageRating,
                        colors = colors,
                        hasVotes = hasVotes,
                    )

                    Column(
                        modifier = Modifier
                            .width(292.dp)
                            .clip(KurozoraDimens.ShapeLg)
                            .background(
                                if (isSelected) colors.bgPrimary.copy(alpha = 0.85f)
                                else colors.bgPrimary.copy(alpha = 0.65f)
                            )
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) colors.tint else colors.borderPrimary.copy(alpha = 0.7f),
                                shape = KurozoraDimens.ShapeLg
                            )
                            .clickable {
                                haptics.tap()
                                onSelectCategory(if (selectedCategory == category) null else category)
                            }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Top Row: Category Icon + Title + Severity Pill
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(KurozoraDimens.ShapeMd)
                                    .background(severityColor.copy(alpha = if (hasVotes) 0.16f else 0.10f))
                                    .border(
                                        1.dp,
                                        severityColor.copy(alpha = if (hasVotes) 0.35f else 0.2f),
                                        KurozoraDimens.ShapeMd
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = parentalGuideCategoryIcon(category),
                                    contentDescription = null,
                                    tint = severityColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = category.displayName,
                                    color = colors.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (hasVotes) {
                                        stringResource(
                                            R.string.pg_consensus_fmt,
                                            catStats.matchingCount,
                                            catStats.totalCount,
                                            catStats.averageRating.displayName
                                        )
                                    } else {
                                        stringResource(R.string.pg_no_votes_yet)
                                    },
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeFull)
                                    .background(severityColor.copy(alpha = if (hasVotes) 0.16f else 0.10f))
                                    .border(
                                        1.dp,
                                        severityColor.copy(alpha = if (hasVotes) 0.35f else 0.2f),
                                        KurozoraDimens.ShapeFull
                                    )
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (hasVotes) parentalGuideSeverityIcon(catStats.averageRating)
                                    else parentalGuideUnratedIcon(),
                                    contentDescription = null,
                                    tint = severityColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (hasVotes) catStats.averageRating.displayName
                                    else stringResource(R.string.pg_unrated),
                                    color = severityColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Optional Frequency & Depiction Meta Row
                        if (catStats.averageFrequency != null || catStats.averageDepiction != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                catStats.averageFrequency?.let { freq ->
                                    Row(
                                        modifier = Modifier
                                            .clip(KurozoraDimens.ShapeFull)
                                            .background(colors.bgSecondary.copy(alpha = 0.85f))
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = parentalGuideFrequencyIcon(freq),
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = freq.displayName,
                                            color = colors.textSecondary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                                catStats.averageDepiction?.let { dep ->
                                    Row(
                                        modifier = Modifier
                                            .clip(KurozoraDimens.ShapeFull)
                                            .background(colors.bgSecondary.copy(alpha = 0.85f))
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = parentalGuideDepictionIcon(dep),
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = dep.displayName,
                                            color = colors.textSecondary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // 4-Segment Distribution Bar (always rendered for uniform carousel height)
                        ParentalGuideDistributionBar(
                            distribution = catStats.ratingDistribution,
                            colors = colors,
                        )

                        HorizontalDivider(color = colors.borderPrimary.copy(alpha = 0.4f))

                        // Always-Visible 2-Column Vote Breakdown Grid (2 rows x 2 columns)
                        val dist = catStats.ratingDistribution
                        val distTotal = (dist.none + dist.mild + dist.moderate + dist.severe)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BreakdownBadgeCell(
                                    rating = ParentalGuideRating.none,
                                    count = dist.none,
                                    total = distTotal,
                                    colors = colors,
                                    modifier = Modifier.weight(1f)
                                )
                                BreakdownBadgeCell(
                                    rating = ParentalGuideRating.mild,
                                    count = dist.mild,
                                    total = distTotal,
                                    colors = colors,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BreakdownBadgeCell(
                                    rating = ParentalGuideRating.moderate,
                                    count = dist.moderate,
                                    total = distTotal,
                                    colors = colors,
                                    modifier = Modifier.weight(1f)
                                )
                                BreakdownBadgeCell(
                                    rating = ParentalGuideRating.severe,
                                    count = dist.severe,
                                    total = distTotal,
                                    colors = colors,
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

@Composable
private fun BreakdownBadgeCell(
    rating: ParentalGuideRating,
    count: Int,
    total: Int,
    colors: KurozoraColorTokens,
    modifier: Modifier = Modifier,
) {
    val pct = if (total > 0) (count * 100) / total else 0
    val segColor = parentalGuideSeverityColor(rating, colors)
    val hasCount = count > 0

    Row(
        modifier = modifier
            .clip(KurozoraDimens.ShapeMd)
            .background(
                if (hasCount) segColor.copy(alpha = 0.14f)
                else colors.bgSecondary.copy(alpha = 0.72f)
            )
            .border(
                1.dp,
                if (hasCount) segColor.copy(alpha = 0.38f) else colors.borderPrimary.copy(alpha = 0.55f),
                KurozoraDimens.ShapeMd
            )
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (hasCount) segColor else segColor.copy(alpha = 0.4f))
            )
            Text(
                text = rating.displayName,
                color = if (hasCount) colors.textPrimary else colors.textSecondary,
                fontSize = 10.5.sp,
                fontWeight = if (hasCount) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = "$count ($pct%)",
            color = if (hasCount) segColor else colors.textSecondary.copy(alpha = 0.75f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
internal fun ParentalGuideDistributionBar(
    distribution: ParentalGuideStats.RatingDistribution,
    colors: KurozoraColorTokens,
    modifier: Modifier = Modifier,
) {
    val total = distribution.none + distribution.mild + distribution.moderate + distribution.severe
    if (total <= 0) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(KurozoraDimens.ShapeFull)
                .background(colors.bgSecondary.copy(alpha = 0.8f))
        )
        return
    }

    val segments = buildList {
        if (distribution.none > 0) add(distribution.none.toFloat() to parentalGuideSeverityColor(ParentalGuideRating.none, colors))
        if (distribution.mild > 0) add(distribution.mild.toFloat() to parentalGuideSeverityColor(ParentalGuideRating.mild, colors))
        if (distribution.moderate > 0) add(distribution.moderate.toFloat() to parentalGuideSeverityColor(ParentalGuideRating.moderate, colors))
        if (distribution.severe > 0) add(distribution.severe.toFloat() to parentalGuideSeverityColor(ParentalGuideRating.severe, colors))
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(KurozoraDimens.ShapeFull)
            .background(colors.bgPrimary.copy(alpha = 0.5f)),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        segments.forEach { (weight, segColor) ->
            Box(
                modifier = Modifier
                    .weight(weight)
                    .fillMaxHeight()
                    .clip(KurozoraDimens.ShapeFull)
                    .background(segColor)
            )
        }
    }
}
