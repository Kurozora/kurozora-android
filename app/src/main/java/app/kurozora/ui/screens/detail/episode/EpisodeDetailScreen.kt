package app.kurozora.ui.screens.detail.episode

import kurozorakit.data.models.episode.viewing.EpisodeViewing
import app.kurozora.ui.components.cards.PersonCard
import app.kurozora.ui.components.cards.CastCard
import app.kurozora.ui.components.ChoiceChipRow
import app.kurozora.ui.components.ChoiceChip
import android.net.Uri
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.formatDisplayDate
import app.kurozora.core.util.formatNumber
import app.kurozora.core.util.isolateLtr
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPosterArtwork
import app.kurozora.ui.components.SectionHeaderRow
import app.kurozora.ui.components.ShimmerDetailBanner
import app.kurozora.ui.components.media.MediaLightboxItem
import app.kurozora.ui.components.performAppHaptic
import app.kurozora.ui.components.cards.EpisodeCard
import app.kurozora.ui.screens.contribution.components.CatalogDetailLoadEffect
import app.kurozora.ui.screens.detail.DetailCollapsibleTextSection
import app.kurozora.ui.screens.detail.DetailInfoCardModel
import app.kurozora.ui.screens.detail.DetailStatModel
import app.kurozora.ui.screens.detail.DetailStatsStrip
import app.kurozora.ui.screens.detail.ResponsiveInfoGrid
import app.kurozora.ui.screens.detail.SecondaryDetailReviewsSection
import app.kurozora.ui.screens.detail.requiresLibraryBeforeAction
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.WatchStatus
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.show.Show
import java.util.Locale

/**
 * `EpisodeDetailScreen` (`/episodes/{id}`) rendering live `Episode` metadata, real Watched toggle,
 * real Android `Intent.ACTION_SEND` sharing, shared `DetailStatsStrip`, `Synopsis`, live `Ratings & Reviews`,
 * responsive `Information` grid, `Up Next` & `Previous Episode`, and `More Episodes`.
 */
@Composable
fun EpisodeDetailScreen(
    episodeId: String,
    appState: KurozoraAppState,
    viewModel: EpisodeDetailViewModel = kurozoraViewModel(key = "episode:$episodeId")
) {
    CatalogDetailLoadEffect(
        appState = appState,
        kind = kurozorakit.data.enums.ContributionEntryKind.EPISODE,
        entryId = episodeId,
        resolvedId = viewModel.state.collectAsState().value.episode?.id,
    ) { forceRefresh ->
        viewModel.fetchEpisodeDetails(episodeId, forceRefresh = forceRefresh)
    }

    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()

    if (state.isLoading && state.episode == null) {
        ShimmerDetailBanner()
        return
    }
    if (state.errorMessage != null && state.episode == null) {
        ErrorState(
            message = state.errorMessage.orEmpty(),
            onRetry = { viewModel.fetchEpisodeDetails(episodeId, forceRefresh = true) }
        )
        return
    }
    val episode = state.episode ?: return
    val attrs = episode.attributes
    val watched = appState.watchedEpisodes[episode.id] ?: (attrs.watchStatus == WatchStatus.watched)
    val upNext = state.upNext
    val previousEpisode = state.previousEpisode
    val previousRelId = episode.relationships?.previousEpisodes?.data?.firstOrNull()?.id?.takeIf { it.isNotBlank() }
    val nextRelId = episode.relationships?.nextEpisodes?.data?.firstOrNull()?.id?.takeIf { it.isNotBlank() }
    val moreSuggestions = state.suggestions.filter { it.id != upNext?.id && it.id != previousEpisode?.id }
    val score = attrs.stats?.ratingAverage ?: 0.0
    val ratingCount = attrs.stats?.ratingCount?.toInt() ?: 0
    val reviewsCount = state.reviews.size + appState.getSubmittedReviewsFor("episode", episode.id).size
    val showId = episode.relationships?.shows?.data?.firstOrNull()?.id
    val seasonId = episode.relationships?.seasons?.data?.firstOrNull()?.id
    val parentShow = state.parentShow
    var showLibraryRequiredForReminder by remember(episode.id) { mutableStateOf(false) }
    var viewingEditor by remember(episode.id) { mutableStateOf<ViewingEditorMode?>(null) }
    var pendingViewingDelete by remember(episode.id) { mutableStateOf<EpisodeViewing?>(null) }
    val canTrackViewings = appState.isAuthenticated || appState.isMockKitMode
    val updateFailedTitle = stringResource(R.string.viewings_update_failed)

    LaunchedEffect(episode.id, canTrackViewings) {
        if (canTrackViewings) viewModel.loadViewings()
    }
    val runViewingMutation: (suspend () -> Pair<Boolean?, String?>) -> Unit = { mutation ->
        scope.launch {
            val (isNowWatched, err) = mutation()
            if (err != null) {
                appState.presentAlert(updateFailedTitle, err)
            } else if (isNowWatched != null) {
                appState.watchedEpisodes[episode.id] = isNowWatched
            }
        }
    }

    LaunchedEffect(showId, parentShow?.attributes?.library?.status, parentShow?.attributes?.library?.isReminded) {
        if (showId != null) {
            appState.seedLibraryStatus(KKLibrary.Kind.SHOWS, showId, parentShow?.attributes?.library?.status)
            if (parentShow?.attributes?.library?.isReminded == true && !appState.remindedIds.containsKey(showId)) {
                appState.syncLocalReminder(showId, true)
            }
        }
    }
    val airDate = formatDisplayDate(attrs.startedAt ?: attrs.firstAired, locale) ?: "TBA"
    val reviewsStatLabel = stringResource(R.string.detail_stat_reviews_fmt, formatNumber(maxOf(ratingCount, reviewsCount), locale))
    val seasonStatLabel = stringResource(R.string.detail_stat_season)
    val previousStatLabel = stringResource(R.string.detail_stat_previous)
    val nextStatLabel = stringResource(R.string.detail_stat_next)
    val animeLabel = stringResource(R.string.nav_anime)
    val signInRequiredTitle = stringResource(R.string.auth_sign_in_required)

    val haptic = LocalHapticFeedback.current

    val handleToggleWatched: () -> Unit = {
        if (appState.isAuthenticated || appState.isMockKitMode) {
            performAppHaptic(haptic, appState.hapticsEnabled, HapticFeedbackType.LongPress)
            scope.launch {
                val (isNowWatched, err) = viewModel.toggleEpisodeWatched()
                if (err != null) {
                    appState.presentAlert("Update Failed", err)
                } else if (isNowWatched != null) {
                    appState.watchedEpisodes[episode.id] = isNowWatched
                }
            }
        } else {
            appState.presentAlert(
                signInRequiredTitle,
                "Sign in with your Kurozora Account to mark episodes as watched."
            )
            appState.navigate("/sign-in")
        }
    }

    val handleToggleSuggestionWatched: (String) -> Unit = { targetEpId ->
        if (appState.isAuthenticated || appState.isMockKitMode) {
            performAppHaptic(haptic, appState.hapticsEnabled, HapticFeedbackType.LongPress)
            scope.launch {
                val (isNowWatched, err) = viewModel.toggleSuggestionWatched(targetEpId)
                if (err != null) {
                    appState.presentAlert("Update Failed", err)
                } else if (isNowWatched != null) {
                    appState.watchedEpisodes[targetEpId] = isNowWatched
                }
            }
        } else {
            appState.presentAlert(
                signInRequiredTitle,
                "Sign in with your Kurozora Account to track watched episodes."
            )
            appState.navigate("/sign-in")
        }
    }

    val statsItems = remember(
        episode.id,
        score,
        ratingCount,
        reviewsCount,
        attrs.seasonNumber,
        seasonId,
        attrs.stats?.rankGlobal,
        previousRelId,
        previousEpisode?.id,
        previousEpisode?.attributes?.numberTotal,
        previousEpisode?.attributes?.number,
        attrs.previousEpisodeTitle,
        nextRelId,
        upNext?.id,
        upNext?.attributes?.numberTotal,
        upNext?.attributes?.number,
        attrs.nextEpisodeTitle,
        attrs.showTitle,
        showId,
        locale,
        reviewsStatLabel,
        seasonStatLabel,
        previousStatLabel,
        nextStatLabel,
        animeLabel
    ) {
        buildList {
            add(
                DetailStatModel(
                    label = reviewsStatLabel,
                    value = if (score > 0.0) isolateLtr(String.format(locale, "%.1f", score)) else "NR",
                    iconKey = "review",
                    onClick = { appState.navigate("/episodes/${episode.id}/reviews") }
                )
            )
            add(
                DetailStatModel(
                    label = seasonStatLabel,
                    value = isolateLtr("#${attrs.seasonNumber}"),
                    iconKey = "season",
                    onClick = if (seasonId != null) {
                        { appState.navigate("/seasons/$seasonId/episodes") }
                    } else null
                )
            )
            add(
                DetailStatModel(
                    label = "Episode Chart",
                    value = attrs.stats?.rankGlobal?.takeIf { it > 0 }?.let { isolateLtr("#$it") } ?: "Top",
                    iconKey = "chart",
                    onClick = { appState.navigate("/charts/episodes") }
                )
            )
            if (previousRelId != null) {
                val prevValue = previousEpisode?.let { ep ->
                    val epNum = ep.attributes.numberTotal.takeIf { it > 0 } ?: ep.attributes.number
                    isolateLtr("Episode $epNum")
                } ?: attrs.previousEpisodeTitle?.takeIf { it.isNotBlank() } ?: "—"
                add(
                    DetailStatModel(
                        label = previousStatLabel,
                        value = prevValue,
                        iconKey = "previous",
                        onClick = { appState.navigate("/episodes/$previousRelId") }
                    )
                )
            }
            if (nextRelId != null) {
                val nextValue = upNext?.let { ep ->
                    val epNum = ep.attributes.numberTotal.takeIf { it > 0 } ?: ep.attributes.number
                    isolateLtr("Episode $epNum")
                } ?: attrs.nextEpisodeTitle?.takeIf { it.isNotBlank() } ?: "—"
                add(
                    DetailStatModel(
                        label = nextStatLabel,
                        value = nextValue,
                        iconKey = "next",
                        onClick = { appState.navigate("/episodes/$nextRelId") }
                    )
                )
            }
            add(
                DetailStatModel(
                    label = animeLabel,
                    value = attrs.showTitle.ifBlank { animeLabel },
                    iconKey = "anime",
                    onClick = if (showId != null) {
                        { appState.navigate("/anime/$showId") }
                    } else null
                )
            )
        }
    }

    val infoCards = remember(episode.id, attrs, airDate, locale) {
        val episodeType = buildList {
            if (attrs.isFiller) {
                add(attrs.fillerKind?.name?.replaceFirstChar { it.uppercase() } ?: "Filler")
            }
            if (attrs.isSpecial) add("Special")
            if (attrs.isPremiere) add("Premiere")
            if (attrs.isFinale) add("Finale")
        }.joinToString(" · ").ifBlank { "Canon" }

        buildList {
            add(
                DetailInfoCardModel(
                    title = "Number",
                    value = "S${attrs.seasonNumber} · E${attrs.number}",
                    subtitle = if (attrs.numberTotal > 0) "Episode #${attrs.numberTotal} overall" else ""
                )
            )
            add(
                DetailInfoCardModel(
                    title = "Duration",
                    value = attrs.duration.ifBlank { "—" }
                )
            )
            add(
                DetailInfoCardModel(
                    title = "Aired",
                    value = airDate
                )
            )
            add(
                DetailInfoCardModel(
                    title = "Views",
                    value = formatNumber(attrs.viewCount, locale)
                )
            )
            add(
                DetailInfoCardModel(
                    title = "Type",
                    value = episodeType
                )
            )
            attrs.tvRating?.name?.takeIf { it.isNotBlank() }?.let { ratingName ->
                add(
                    DetailInfoCardModel(
                        title = "TV Rating",
                        value = ratingName,
                        subtitle = attrs.tvRating?.description.orEmpty()
                    )
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Back link
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .clickable { appState.navigateBack() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = colors.tint,
                modifier = Modifier.size(16.dp)
            )
            Text(stringResource(R.string.action_back), color = colors.tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }

        // 2. Episode Banner / Watch Trailer + Episode Header + Action Row
        EpisodeHeroHeader(
            episode = episode,
            parentShow = parentShow,
            airDate = airDate,
            watched = watched,
            isMutatingWatchStatus = state.isMutatingWatchStatus,
            appState = appState,
            onToggleWatched = handleToggleWatched,
            onRequireLibraryForReminder = { showLibraryRequiredForReminder = true },
            onShareClick = {
                val shareUrl = "https://kurozora.app/episodes/${episode.id}"
                if (!ExternalLinkUtils.shareTextLink(context, attrs.title, shareUrl)) {
                    appState.activeShareUrl = attrs.title to shareUrl
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        // 3. Shared Reference DetailStatsStrip
        DetailStatsStrip(stats = statsItems)

        // 3b. Watch History (viewings & rewatches)
        if (canTrackViewings) {
            EpisodeViewingsSection(
                viewings = state.viewings,
                isLoading = state.isLoadingViewings,
                isMutating = state.isMutatingViewings,
                onAdd = { viewingEditor = ViewingEditorMode.Add },
                onEdit = { viewingEditor = ViewingEditorMode.Edit(it) },
                onDelete = { pendingViewingDelete = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        // 4. Synopsis
        DetailCollapsibleTextSection(
            title = stringResource(R.string.detail_synopsis),
            text = attrs.synopsis?.takeIf { it.isNotBlank() } ?: stringResource(R.string.detail_no_synopsis),
            key = "episode-synopsis-${episode.id}",
            maxCollapsedLines = 5,
            collapseThreshold = 220
        )

        // 5. Ratings & Reviews (Prominent above Information & Up Next on all screen widths)
        SecondaryDetailReviewsSection(
            targetId = episode.id,
            targetKind = "episode",
            targetTitle = attrs.title.ifBlank { "Episode ${attrs.number}" },
            score = score,
            ratingCount = ratingCount,
            reviews = state.reviews,
            reviewsError = state.reviewsError,
            seeAllRoute = "/episodes/${episode.id}/reviews",
            appState = appState,
            onRefreshReviews = { viewModel.refreshReviews() },
            onVoteReview = { revId, helpful -> viewModel.voteReview(revId, helpful) },
            onDeleteReview = { revId -> viewModel.deleteReview(revId) },
            showHorizontalList = true,
            givenRating = attrs.givenRating,
            givenReview = attrs.givenReview,
        )

        // 6. Information (ResponsiveInfoGrid)
        ResponsiveInfoGrid(
            title = stringResource(R.string.detail_information),
            items = infoCards
        )

        // 6b. Cast (with voice language picker) & Staff
        if (state.cast.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.detail_cast),
                onSeeAllClick = { appState.navigate("/episodes/${episode.id}/cast") }
            )
            if (state.castLanguages.size > 1) {
                ChoiceChipRow(
                    choices = state.castLanguages.map { ChoiceChip(it.code, it.name) },
                    selected = state.selectedCastLanguage ?: state.castLanguages.first().code,
                    onSelected = { viewModel.selectCastLanguage(it) },
                    enabled = !state.isLoadingCast,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.cast,
                    key = { idx, castEntry -> "ep-cast-${castEntry.id}_$idx" },
                ) { _, castEntry ->
                    val character = castEntry.relationships.characters.data.firstOrNull()
                    val person = castEntry.relationships.people.data.firstOrNull()
                    CastCard(
                        cast = castEntry,
                        onCharacterClick = { character?.let { appState.navigate("/characters/${it.id}") } },
                        onPersonClick = { person?.let { appState.navigate("/people/${it.id}") } }
                    )
                }
            }
        }
        if (state.staff.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.detail_staff),
                onSeeAllClick = { appState.navigate("/episodes/${episode.id}/staff") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.staff,
                    key = { idx, st -> "ep-staff-${st.id}_$idx" },
                ) { _, st ->
                    val person = st.relationships.person.data.firstOrNull()
                    if (person != null) {
                        PersonCard(
                            person = person,
                            subtitle = st.attributes.role.name,
                            onClick = { appState.navigate("/people/${person.id}") }
                        )
                    }
                }
            }
        }

        // 7. Up Next & Previous Episode (cleanly below Ratings & Reviews and Information)
        EpisodeUpNextSection(
            upNext = upNext,
            previousEpisode = state.previousEpisode,
            appState = appState,
            onToggleEpisodeWatched = handleToggleSuggestionWatched,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        // 8. More Episodes horizontal shelf
        if (moreSuggestions.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.detail_more_episodes),
                subtitle = stringResource(R.string.episode_suggested_subtitle)
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = moreSuggestions,
                    key = { idx, ep -> "ep-sug_${episode.id}_${ep.id}_$idx" }
                ) { _, sug ->
                    val sugWatched = appState.watchedEpisodes[sug.id] ?: (sug.attributes.watchStatus == WatchStatus.watched)
                    EpisodeCard(
                        episode = sug,
                        isWatched = sugWatched,
                        onToggleWatched = { handleToggleSuggestionWatched(sug.id) },
                        onClick = { appState.navigate("/episodes/${sug.id}") }
                    )
                }
            }
        }

        // 9. Global Footer
        KurozoraGlobalFooter(
            onNavigate = { appState.navigate(it) }
        )
        Spacer(modifier = Modifier.height(80.dp))
    }

    viewingEditor?.let { mode ->
        ViewingEditorDialog(
            mode = mode,
            onDismiss = { viewingEditor = null },
            onConfirm = { precision, watchedAt, times ->
                viewingEditor = null
                runViewingMutation {
                    when (mode) {
                        ViewingEditorMode.Add -> viewModel.addViewings(precision, watchedAt, times)
                        is ViewingEditorMode.Edit -> viewModel.updateViewing(mode.viewing.id, precision, watchedAt)
                    }
                }
            },
        )
    }

    pendingViewingDelete?.let { viewing ->
        AlertDialog(
            onDismissRequest = { pendingViewingDelete = null },
            containerColor = colors.bgPrimary,
            title = { Text(stringResource(R.string.viewings_remove_title), color = colors.textPrimary) },
            text = { Text(stringResource(R.string.viewings_remove_message), color = colors.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    pendingViewingDelete = null
                    runViewingMutation { viewModel.deleteViewing(viewing.id) }
                }) { Text(stringResource(R.string.viewings_remove), color = colors.dangerRed) }
            },
            dismissButton = {
                TextButton(onClick = { pendingViewingDelete = null }) {
                    Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
                }
            },
        )
    }

    if (showLibraryRequiredForReminder && showId != null) {
        AlertDialog(
            onDismissRequest = { showLibraryRequiredForReminder = false },
            containerColor = colors.bgSecondary,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = {
                Text(
                    text = stringResource(R.string.library_required_title),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.library_required_reminder_msg),
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            dismissButton = {
                TextButton(onClick = { showLibraryRequiredForReminder = false }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = colors.textSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        appState.setLibraryStatus(KKLibrary.Kind.SHOWS, showId, KKLibrary.Status.PLANNING)
                        showLibraryRequiredForReminder = false
                    }
                ) {
                    Text(
                        text = stringResource(R.string.library_required_add_action),
                        color = colors.tint,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        )
    }
}

@Composable
private fun EpisodeHeroHeader(
    episode: Episode,
    parentShow: Show?,
    airDate: String,
    watched: Boolean,
    isMutatingWatchStatus: Boolean,
    appState: KurozoraAppState,
    onToggleWatched: () -> Unit,
    onRequireLibraryForReminder: () -> Unit,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val attrs = episode.attributes
    val bannerColor = parseHexColor(attrs.banner?.backgroundColor ?: attrs.poster?.backgroundColor, Color(0xFF1D4ED8))
    val bannerUrl = attrs.banner.usableImageUrl()
    val posterUrl = attrs.poster.usableImageUrl()
    val showId = episode.relationships?.shows?.data?.firstOrNull()?.id
    val trailerUrl = parentShow?.attributes?.videoUrl?.trim()
    val signInRequiredTitle = stringResource(R.string.auth_sign_in_required)
    val episodeTitle = attrs.title.ifBlank { "Episode ${attrs.number}" }
    val bannerSubtitle = stringResource(R.string.lightbox_banner)
    val posterSubtitle = stringResource(R.string.lightbox_poster)
    val episodeLightboxItems = remember(bannerUrl, posterUrl, episodeTitle, bannerSubtitle, posterSubtitle) {
        buildList {
            bannerUrl?.takeIf { it.isNotBlank() }?.let { url ->
                add(MediaLightboxItem(url = url, title = episodeTitle, subtitle = bannerSubtitle))
            }
            posterUrl?.takeIf { it.isNotBlank() }?.let { url ->
                add(MediaLightboxItem(url = url, title = episodeTitle, subtitle = posterSubtitle))
            }
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 16:9 Banner / Watch Trailer Header
        val episodeBannerFallback = painterResource(R.drawable.placeholder_episode_banner)
        Box(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(KurozoraDimens.ShapeXl)
                .background(Brush.linearGradient(listOf(bannerColor, Color(0xFF090D16))))
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                .then(
                    if (!bannerUrl.isNullOrBlank() && episodeLightboxItems.isNotEmpty()) {
                        Modifier.clickable {
                            appState.openMediaLightbox(
                                items = episodeLightboxItems,
                                preferredUrl = bannerUrl,
                            )
                        }
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (!bannerUrl.isNullOrBlank()) {
                AsyncImage(
                    model = bannerUrl,
                    contentDescription = attrs.title,
                    error = episodeBannerFallback,
                    fallback = episodeBannerFallback,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Image(
                    painter = episodeBannerFallback,
                    contentDescription = attrs.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (!trailerUrl.isNullOrBlank()) {
                val trailerShowId = parentShow?.id ?: showId.orEmpty()
                val trailerTitle = parentShow?.attributes?.title?.takeIf { it.isNotBlank() } ?: attrs.showTitle
                Row(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeFull)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .border(1.dp, Color.White.copy(alpha = 0.3f), KurozoraDimens.ShapeFull)
                        .clickable {
                            val route = "/anime/trailers?showId=${Uri.encode(trailerShowId)}&videoUrl=${Uri.encode(trailerUrl)}&title=${Uri.encode(trailerTitle)}"
                            appState.navigate(route)
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.trailers_watch),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.trailers_watch),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Poster + Title + Views/Date + Inline MARK AS WATCHED + Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            KurozoraPosterArtwork(
                title = episodeTitle,
                posterUrl = posterUrl,
                primaryColor = bannerColor,
                secondaryColor = Color(0xFF090D16),
                cornerRadius = 10.dp,
                fallbackRes = R.drawable.placeholder_anime_poster,
                modifier = Modifier
                    .size(width = 82.dp, height = 116.dp)
                    .then(
                        if (!posterUrl.isNullOrBlank() && episodeLightboxItems.isNotEmpty()) {
                            Modifier.clickable {
                                appState.openMediaLightbox(
                                    items = episodeLightboxItems,
                                    preferredUrl = posterUrl,
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = attrs.title.ifBlank { "Episode ${attrs.number}" },
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 23.sp
                )
                Text(
                    text = buildString {
                        append("S${attrs.seasonNumber} · E${attrs.number}")
                        if (attrs.isFiller) append(" · Filler")
                        append(" · ${formatNumber(attrs.viewCount, locale)} · $airDate")
                    },
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .height(30.dp)
                            .widthIn(min = 94.dp)
                            .clip(RoundedCornerShape(50.dp))
                            .background(if (watched) colors.successGreen else colors.tint)
                            .clickable(enabled = !isMutatingWatchStatus, onClick = onToggleWatched)
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when {
                                isMutatingWatchStatus -> stringResource(R.string.episode_saving)
                                watched -> stringResource(R.string.episode_watched)
                                else -> stringResource(R.string.episode_mark_as_watched)
                            },
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showId != null) {
                            val remindHaptic = LocalHapticFeedback.current
                            val isReminded = appState.isReminded(showId, parentShow?.attributes?.library?.isReminded == true)
                            CircularEpisodeBtn(
                                icon = if (isReminded) Icons.Default.Notifications else Icons.Default.NotificationsNone,
                                description = stringResource(R.string.detail_remind_me),
                                tint = if (isReminded) colors.tint else colors.textSecondary
                            ) {
                                if (appState.isAuthenticated || appState.isMockKitMode) {
                                    val knownShowLibraryStatus: KKLibrary.Status? = if (parentShow != null) {
                                        appState.getLibraryStatus(
                                            KKLibrary.Kind.SHOWS,
                                            showId,
                                            parentShow.attributes.library?.status
                                        )
                                    } else {
                                        appState.localLibrary["${KKLibrary.Kind.SHOWS.value}:$showId"]
                                    }
                                    if (knownShowLibraryStatus != null &&
                                        requiresLibraryBeforeAction(knownShowLibraryStatus, isReminded)
                                    ) {
                                        onRequireLibraryForReminder()
                                    } else {
                                        performAppHaptic(remindHaptic, appState.hapticsEnabled, HapticFeedbackType.LongPress)
                                        val next = appState.toggleReminder(showId, KKLibrary.Kind.SHOWS)
                                        appState.presentAlert("Reminder", if (next) "Enabled reminders for ${attrs.showTitle}." else "Disabled reminders.")
                                    }
                                } else {
                                    appState.presentAlert(signInRequiredTitle, "Sign in with your Kurozora Account to set reminders.")
                                    appState.navigate("/sign-in")
                                }
                            }
                        }
                        if (appState.canContribute) {
                            CircularEpisodeBtn(Icons.Default.Edit, stringResource(R.string.contrib_suggest_edit), colors.textPrimary) {
                                appState.navigate("/episodes/${episode.id}/edit")
                            }
                        }
                        CircularEpisodeBtn(Icons.Default.Share, stringResource(R.string.action_share), colors.tint) {
                            onShareClick()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeUpNextSection(
    upNext: Episode?,
    previousEpisode: Episode?,
    appState: KurozoraAppState,
    onToggleEpisodeWatched: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (upNext == null && previousEpisode == null) return

    BoxWithConstraints(modifier = modifier) {
        if (maxWidth >= 600.dp && previousEpisode != null && upNext != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                EpisodeAdjacentCardBlock(
                    sectionTitle = stringResource(R.string.detail_previous_episode),
                    episode = previousEpisode,
                    appState = appState,
                    onToggleEpisodeWatched = onToggleEpisodeWatched,
                    modifier = Modifier.weight(1f)
                )
                EpisodeAdjacentCardBlock(
                    sectionTitle = stringResource(R.string.detail_up_next),
                    episode = upNext,
                    appState = appState,
                    onToggleEpisodeWatched = onToggleEpisodeWatched,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                upNext?.let { nextEp ->
                    EpisodeAdjacentCardBlock(
                        sectionTitle = stringResource(R.string.detail_up_next),
                        episode = nextEp,
                        appState = appState,
                        onToggleEpisodeWatched = onToggleEpisodeWatched,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                previousEpisode?.let { prevEp ->
                    EpisodeAdjacentCardBlock(
                        sectionTitle = stringResource(R.string.detail_previous_episode),
                        episode = prevEp,
                        appState = appState,
                        onToggleEpisodeWatched = onToggleEpisodeWatched,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeAdjacentCardBlock(
    sectionTitle: String,
    episode: Episode,
    appState: KurozoraAppState,
    onToggleEpisodeWatched: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val isWatched = appState.watchedEpisodes[episode.id] ?: (episode.attributes.watchStatus == WatchStatus.watched)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = sectionTitle,
            color = colors.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        EpisodeCard(
            episode = episode,
            isWatched = isWatched,
            onToggleWatched = { onToggleEpisodeWatched(episode.id) },
            onClick = { appState.navigate("/episodes/${episode.id}") },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun CircularEpisodeBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit
) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(16.dp))
    }
}
