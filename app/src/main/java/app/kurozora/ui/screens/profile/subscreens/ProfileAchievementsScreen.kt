package app.kurozora.ui.screens.profile.subscreens

import app.kurozora.ui.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.PagedState
import app.kurozora.core.util.formatDisplayDate
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteGridScrollHandler
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.PosterShimmerCard
import app.kurozora.ui.components.cards.AchievementCard
import app.kurozora.ui.screens.profile.FannedPosterEmptyState
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.user.achievement.Achievement
import kurozorakit.shared.Result

data class ProfileAchievementsState(
    val userId: String = "",
    val isSelf: Boolean = false,
    val ownerDisplayName: String = "",
    val totalCount: Int? = null,
    val selectedAchievement: Achievement? = null,
    val achievementsPage: PagedState<Achievement> = PagedState(),
) {
    val achievements: List<Achievement> get() = achievementsPage.items
    val resolvedTotalCount: Int get() = totalCount ?: achievements.size
}

class ProfileAchievementsViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileAchievementsState())
    val state: StateFlow<ProfileAchievementsState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var lastRequestedUserId: String? = null
    private var lastLoadedScope: String? = null

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    private fun activeScope(): String =
        accountManager?.activeAccount?.value?.id?.takeIf { it.isNotBlank() }
            ?: if (kurozoraKit.mockState != null) "mock" else "guest"

    fun load(userId: String, forceRefresh: Boolean = false) {
        val current = _state.value
        val scope = activeScope()
        if (!forceRefresh &&
            lastLoadedScope == scope &&
            (current.userId == userId || lastRequestedUserId == userId) &&
            current.achievements.isNotEmpty()
        ) {
            return
        }
        loadJob?.cancel()

        val activeId = accountManager?.activeAccount?.value?.id
        val isSelf = hasSession() && (userId.isBlank() || userId == "me" || userId == activeId)

        if (!isSelf && (userId.isBlank() || userId == "me")) {
            _state.update {
                it.copy(
                    userId = userId,
                    isSelf = false,
                    achievementsPage = it.achievementsPage.withInitialError("Sign in to view your achievements."),
                )
            }
            return
        }

        loadJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    userId = userId,
                    isSelf = isSelf,
                    selectedAchievement = null,
                    achievementsPage = it.achievementsPage.startInitialLoad(clearExisting = true),
                )
            }

            coroutineScope {
                val userDeferred = async {
                    if (isSelf) kurozoraKit.user().getMyProfile()
                    else kurozoraKit.auth().getUserProfile(userId)
                }
                val achDeferred = async {
                    if (isSelf) kurozoraKit.user().getMyAchievements(next = null, limit = 25)
                    else kurozoraKit.user().getUserAchievements(userId, next = null, limit = 25)
                }

                val userRes = userDeferred.await()
                val achRes = achDeferred.await()
                val fetchedUser = (userRes as? Result.Success)?.data?.data?.firstOrNull()
                if (achRes is Result.Success) {
                    lastRequestedUserId = userId
                    lastLoadedScope = scope
                }

                _state.update { cur ->
                    val resolvedId = fetchedUser?.id ?: userId
                    cur.copy(
                        userId = resolvedId,
                        ownerDisplayName = fetchedUser?.attributes?.username.orEmpty(),
                        totalCount = fetchedUser?.attributes?.achievementsCount,
                        achievementsPage = when (achRes) {
                            is Result.Success -> cur.achievementsPage.replaceItems(achRes.data.data, achRes.data.next) { it.id }
                            is Result.Error -> cur.achievementsPage.withInitialError(ErrorMessageProvider.getMessage(achRes.error))
                        },
                    )
                }
            }
        }
    }

    fun loadMore() {
        val snapshot = _state.value
        if (!snapshot.achievementsPage.canLoadMore) return
        val nextUrl = snapshot.achievementsPage.nextUrl ?: return

        _state.update { it.copy(achievementsPage = it.achievementsPage.startLoadMore()) }
        viewModelScope.launch {
            val res = if (snapshot.isSelf) {
                kurozoraKit.user().getMyAchievements(next = nextUrl, limit = 25)
            } else {
                kurozoraKit.user().getUserAchievements(snapshot.userId, next = nextUrl, limit = 25)
            }
            _state.update { cur ->
                when (res) {
                    is Result.Success -> cur.copy(
                        achievementsPage = cur.achievementsPage.appendItems(res.data.data, res.data.next) { it.id }
                    )
                    is Result.Error -> cur.copy(
                        achievementsPage = cur.achievementsPage.withLoadMoreError(ErrorMessageProvider.getMessage(res.error))
                    )
                }
            }
        }
    }

    fun toggleSelectedAchievement(achievement: Achievement?) {
        _state.update { cur ->
            cur.copy(
                selectedAchievement = if (cur.selectedAchievement?.id == achievement?.id) null else achievement
            )
        }
    }
}

/**
 * Dedicated paginated `ProfileAchievementsScreen` (`/profile/{id}/achievements` & `/me/achievements`).
 */
@Composable
fun ProfileAchievementsScreen(
    userId: String,
    appState: KurozoraAppState,
    viewModel: ProfileAchievementsViewModel = kurozoraViewModel(key = "profile-achievements:$userId"),
) {
    LaunchedEffect(userId, appState.isAuthenticated) {
        viewModel.load(userId)
    }

    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val gridState = rememberLazyGridState()
    val page = state.achievementsPage

    InfiniteGridScrollHandler(
        gridState = gridState,
        hasMore = page.hasMore,
        isLoadingMore = page.isLoadingMore,
        isInitialLoading = page.isLoading,
        onLoadMore = { viewModel.loadMore() }
    )

    fun handleBack() {
        if (appState.canNavigateBack()) {
            appState.navigateBack()
        } else {
            val targetId = state.userId.ifBlank { userId }
            appState.navigate(if (targetId == "me") "/me" else "/profile/$targetId")
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 136.dp),
        state = gridState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "ach_top_bar", span = { GridItemSpan(maxLineSpan) }) {
            ProfileSubScreenTopBar(
                title = stringResource(R.string.profile_achievements),
                countBadge = "${state.resolvedTotalCount} Achievements",
                subtitle = state.ownerDisplayName.takeIf { it.isNotBlank() },
                onBack = { handleBack() }
            )
        }

        state.selectedAchievement?.let { selected ->
            item(key = "ach_selected_banner", span = { GridItemSpan(maxLineSpan) }) {
                val achievedDate = formatDisplayDate(selected.attributes.achievedAt)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.tint.copy(alpha = 0.55f), KurozoraDimens.ShapeLg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selected.attributes.name.ifBlank { "Achievement" },
                            color = colors.tint,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_dismiss),
                            tint = colors.textSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { viewModel.toggleSelectedAchievement(null) }
                        )
                    }
                    if (selected.attributes.description.isNotBlank()) {
                        Text(
                            text = selected.attributes.description,
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                    Text(
                        text = if (!achievedDate.isNullOrBlank()) "Unlocked on $achievedDate" else "Locked achievement",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        when {
            page.isLoading && state.achievements.isEmpty() -> {
                items(6, key = { "ach_shimmer_$it" }) {
                    PosterShimmerCard(aspectRatio = 140f / 216f, cornerRadius = 12.dp)
                }
            }

            page.error != null && state.achievements.isEmpty() -> {
                item(key = "ach_error", span = { GridItemSpan(maxLineSpan) }) {
                    ErrorState(
                        message = page.error.orEmpty(),
                        onRetry = { viewModel.load(userId, forceRefresh = true) }
                    )
                }
            }

            state.achievements.isEmpty() -> {
                item(key = "ach_empty", span = { GridItemSpan(maxLineSpan) }) {
                    FannedPosterEmptyState(
                        title = stringResource(R.string.achievements_empty_title),
                        subtitle = stringResource(R.string.achievements_empty_message)
                    )
                }
            }

            else -> {
                itemsIndexed(state.achievements, key = { idx, ach -> "prof_ach_${ach.id}_$idx" }) { _, ach ->
                    AchievementCard(
                        achievement = ach,
                        isSelected = state.selectedAchievement?.id == ach.id,
                        onClick = { viewModel.toggleSelectedAchievement(ach) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item(key = "ach_pagination_footer", span = { GridItemSpan(maxLineSpan) }) {
            PaginationFooter(
                isLoadingMore = page.isLoadingMore,
                loadMoreError = page.loadMoreError,
                hasMore = page.hasMore,
                onRetry = { viewModel.loadMore() },
                showEndReached = state.achievements.isNotEmpty()
            )
        }

        item(key = "ach_global_footer", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                KurozoraGlobalFooter(
                    onNavigate = { appState.navigate(it) }
                )
                Spacer(modifier = Modifier.height(76.dp))
            }
        }
    }
}

/**
 * Shared standalone top bar for dedicated Profile sub-screens (`Achievements`, `Followers`,
 * `Following`, `Reviews`) with a crisp `"Back"` button, bold title, count pill, and optional username.
 */
@Composable
internal fun ProfileSubScreenTopBar(
    title: String,
    countBadge: String? = null,
    subtitle: String? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(KurozoraDimens.ShapeMd)
                .clickable(onClick = onBack)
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
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!countBadge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .padding(start = 10.dp)
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = countBadge,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
