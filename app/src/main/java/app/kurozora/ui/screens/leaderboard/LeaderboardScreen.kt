package app.kurozora.ui.screens.leaderboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.formatNumber
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteListScrollHandler
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.ShimmerCard
import app.kurozora.ui.components.UserBadgeShelf
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.models.user.User

/**
 * `LeaderboardScreen` (`/leaderboard` & `/leaderboards`) rendering real live `User` models
 * with top-3 podium (`#1`, `#2`, `#3`), ranked list (`#4+`), real reputation/follower/achievement
 * stats, cursor pagination, and `/profile/${user.id}` navigation (0 HTTP 404s!).
 */
@Composable
fun LeaderboardScreen(
    appState: KurozoraAppState,
    viewModel: LeaderboardViewModel = kurozoraViewModel()
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()
    val paged = state.paged
    val ranked = state.entries
    val top3 = ranked.take(3)
    val rest = if (top3.size == 3) ranked.drop(3) else ranked
    val startRank = if (top3.size == 3) 4 else 1

    LaunchedEffect(Unit) {
        if (paged.items.isEmpty()) {
            viewModel.fetchLeaderboard()
        }
    }

    InfiniteListScrollHandler(
        listState = listState,
        hasMore = paged.hasMore,
        isLoadingMore = paged.isLoadingMore,
        isInitialLoading = paged.isLoading,
        onLoadMore = { viewModel.loadMore() }
    )

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize()
        ) {
        item(key = "leaderboard_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = colors.tint,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = stringResource(R.string.leaderboard_title),
                        color = colors.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                // Metric Selector Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LeaderboardSort.entries.forEach { sort ->
                        val isSelected = state.sortBy == sort
                        val sortLabel = when (sort) {
                            LeaderboardSort.REPUTATION -> stringResource(R.string.leaderboard_sort_reputation)
                            LeaderboardSort.FOLLOWERS -> stringResource(R.string.leaderboard_sort_followers)
                            LeaderboardSort.RATINGS -> stringResource(R.string.leaderboard_sort_ratings)
                        }
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .background(if (isSelected) colors.tint else colors.bgSecondary)
                                .border(1.dp, if (isSelected) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeMd)
                                .clickable { viewModel.selectSort(sort) }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = sortLabel,
                                color = if (isSelected) colors.btnTintedText else colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        when {
            paged.isLoading && ranked.isEmpty() -> {
                item(key = "leaderboard_loading") {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        repeat(3) { ShimmerCard() }
                    }
                }
            }
            paged.error != null && ranked.isEmpty() -> {
                item(key = "leaderboard_error") {
                    ErrorState(
                        message = paged.error.orEmpty(),
                        onRetry = { viewModel.fetchLeaderboard() }
                    )
                }
            }
            ranked.isEmpty() -> {
                item(key = "leaderboard_empty") {
                    Text(
                        text = "No leaderboard entries available right now.",
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
            else -> {
                if (top3.size == 3) {
                    item(key = "leaderboard_podium") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            PodiumItem(
                                rank = 2,
                                user = top3[1],
                                sortBy = state.sortBy,
                                avatarSize = 76.dp,
                                badgeColor = Color(0xFFC0C0C0),
                                onClick = { appState.navigate("/profile/${top3[1].id}") },
                                modifier = Modifier.weight(1f)
                            )
                            PodiumItem(
                                rank = 1,
                                user = top3[0],
                                sortBy = state.sortBy,
                                avatarSize = 104.dp,
                                badgeColor = Color(0xFFFFD700),
                                onClick = { appState.navigate("/profile/${top3[0].id}") },
                                modifier = Modifier.weight(1.15f)
                            )
                            PodiumItem(
                                rank = 3,
                                user = top3[2],
                                sortBy = state.sortBy,
                                avatarSize = 72.dp,
                                badgeColor = Color(0xFFCD7F32),
                                onClick = { appState.navigate("/profile/${top3[2].id}") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        HorizontalDivider(color = colors.borderPrimary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                    }
                }

                itemsIndexed(
                    items = rest,
                    key = { index, user -> "lb_${user.id}_$index" }
                ) { index, user ->
                    LeaderboardRowFlat(
                        rank = startRank + index,
                        user = user,
                        sortBy = state.sortBy,
                        onClick = { appState.navigate("/profile/${user.id}") },
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                }

                item(key = "leaderboard_pagination_footer") {
                    PaginationFooter(
                        isLoadingMore = paged.isLoadingMore,
                        loadMoreError = paged.loadMoreError,
                        hasMore = paged.hasMore,
                        onRetry = { viewModel.loadMore() },
                        showEndReached = ranked.isNotEmpty()
                    )
                }
            }
        }

        item(key = "leaderboard_footer") {
            Spacer(modifier = Modifier.height(16.dp))
            KurozoraGlobalFooter(
                onNavigate = { appState.navigate(it) },
                onExternalLink = { t, u -> appState.presentAlert(t, "External destination: $u") }
            )
            Spacer(modifier = Modifier.height(80.dp))
        }
        }
    }
}

@Composable
private fun PodiumItem(
    rank: Int,
    user: User,
    sortBy: LeaderboardSort,
    avatarSize: Dp,
    badgeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val avatarColor = parseHexColor(user.attributes.profile?.backgroundColor, colors.tint)
    val avatarUrl = user.attributes.profile.usableImageUrl()
    val primaryStat = when (sortBy) {
        LeaderboardSort.REPUTATION -> "${formatNumber(user.attributes.reputationCount)} rep"
        LeaderboardSort.FOLLOWERS -> "${formatNumber(user.attributes.followerCount)} followers"
        LeaderboardSort.RATINGS -> "${formatNumber(user.attributes.ratingsCount)} ratings"
    }

    Column(
        modifier = modifier
            .clip(KurozoraDimens.ShapeXl)
            .clickable(onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(contentAlignment = Alignment.BottomCenter) {
            KurozoraCircularPortrait(
                name = user.attributes.username,
                imageUrl = avatarUrl,
                primaryColor = avatarColor,
                size = avatarSize,
                fallbackRes = R.drawable.placeholder_user_profile,
                modifier = Modifier.border(3.dp, badgeColor, CircleShape)
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeColor)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "#$rank",
                    color = Color.Black,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = user.attributes.username,
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        UserBadgeShelf(
            user = user.attributes,
            iconSize = 14.dp,
            interactive = false
        )
        Text(
            text = primaryStat,
            color = colors.tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun LeaderboardRowFlat(
    rank: Int,
    user: User,
    sortBy: LeaderboardSort,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKurozoraColors.current
    val avatarColor = parseHexColor(user.attributes.profile?.backgroundColor, colors.tint)
    val avatarUrl = user.attributes.profile.usableImageUrl()
    val attrs = user.attributes
    val primaryMetric = when (sortBy) {
        LeaderboardSort.REPUTATION -> "${formatNumber(attrs.reputationCount)} rep"
        LeaderboardSort.FOLLOWERS -> "${formatNumber(attrs.followerCount)} followers"
        LeaderboardSort.RATINGS -> "${formatNumber(attrs.ratingsCount)} ratings"
    }
    val secondaryParts = buildList {
        if (sortBy != LeaderboardSort.REPUTATION) add("${formatNumber(attrs.reputationCount)} rep")
        if (sortBy != LeaderboardSort.FOLLOWERS) add("${formatNumber(attrs.followerCount)} followers")
        attrs.achievementsCount?.takeIf { it > 0 }?.let { add("$it achievements") }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeLg)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "#$rank",
            color = colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(34.dp)
        )
        KurozoraCircularPortrait(
            name = attrs.username,
            imageUrl = avatarUrl,
            primaryColor = avatarColor,
            size = 44.dp,
            fallbackRes = R.drawable.placeholder_user_profile
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = attrs.username,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                UserBadgeShelf(
                    user = attrs,
                    iconSize = 16.dp,
                    interactive = true
                )
            }
            Text(
                text = secondaryParts.joinToString(" · ").ifBlank { "@${attrs.slug}" },
                color = colors.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = primaryMetric,
            color = colors.tint,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
