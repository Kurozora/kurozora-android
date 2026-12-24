package app.kurozora.ui.screens.detail

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import android.net.Uri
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.displayName
import app.kurozora.core.util.formatNumber
import app.kurozora.core.util.isolateLtr
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.routePrefix
import app.kurozora.ui.components.RemoveRatingConfirmDialog
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPosterArtwork
import app.kurozora.ui.components.LibraryStatusPillButton
import app.kurozora.ui.components.SectionHeaderRow
import app.kurozora.ui.components.media.MediaLightboxItem
import app.kurozora.ui.components.performAppHaptic
import app.kurozora.ui.components.cards.AnimeCard
import app.kurozora.ui.components.cards.CastCard
import app.kurozora.ui.components.cards.CharacterCard
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.components.cards.LiteratureCard
import app.kurozora.ui.components.cards.PersonCard
import app.kurozora.ui.components.cards.RatingsAndReviewsCard
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.cards.ReviewCard
import app.kurozora.ui.components.cards.ReviewExpandMode
import app.kurozora.ui.components.cards.SeasonCard
import app.kurozora.ui.components.cards.SongCard
import app.kurozora.ui.components.cards.StudioCard
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kurozorakit.data.enums.EmojiScore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.review.Review

/**
 * Shared `DetailContent` rendering live `kurozorakit-android` SDK models for Show, Literature, and Game.
 *
 * Section Order:
 * 1. Hero Banner + Floating Card
 * 2. `DetailStatsStrip` (reference `kurozora-android` layout)
 * 3. Live 1-second Countdown Banner (if airing/publishing)
 * 4. Synopsis
 * 5. Ratings & Reviews (`RatingsAndReviewsCard` + horizontal `ReviewCard` carousel)
 * 6. Information (`ResponsiveInfoGrid`)
 * 7. Seasons (`SHOWS` only)
 * 8. Cast (`SHOWS`/`GAMES`) OR Characters (`LITERATURES` only)
 * 9. Songs (`SHOWS`/`GAMES`)
 * 10. Staff
 * 11. Studios
 * 12. More by {Studio}
 * 13. Related Anime
 * 14. Related Manga
 * 15. Related Games
 * 16. `KurozoraGlobalFooter`
 */
/**
 * Computes the responsive `16:9` hero banner height (in dp) matching Explore's Featured Anime Card proportions.
 */
fun detailHeroBannerHeightDp(maxWidthDp: Float): Float =
    (maxWidthDp * (9f / 16f)).coerceIn(260f, 460f)

/**
 * Computes the vertical overlap offset (in dp) for the floating Glassmorphic Hero Card over the hero banner.
 */
fun detailHeroCardTopPaddingDp(bannerHeightDp: Float): Float =
    (bannerHeightDp - 64f).coerceAtLeast(180f)

/**
 * Actions on detail pages that require the title to be in the user's library before enabling.
 */
enum class LibraryRequiredAction {
    FAVORITE,
    REMINDER,
}

/**
 * Returns `true` when the user is trying to enable Favorite or Reminder on a title that is not yet in their library.
 * Toggling an already-active Favorite/Reminder OFF remains allowed.
 */
fun requiresLibraryBeforeAction(
    libraryStatus: KKLibrary.Status,
    isCurrentlyActive: Boolean,
): Boolean = libraryStatus == KKLibrary.Status.NONE && !isCurrentlyActive

@Composable
fun DetailContent(
    detail: DetailData,
    appState: KurozoraAppState,
    onFavoriteClick: () -> Unit,
    onRemindClick: () -> Unit,
    onRefreshReviews: () -> Unit = {},
    onReviewSubmitted: ((score: Double, reviewText: String) -> Unit)? = null,
    onOwnReviewDeleted: (() -> Unit)? = null,
    onVoteReview: (suspend (reviewId: String, isHelpful: Boolean) -> String?)? = null,
    onDeleteReview: (suspend (reviewId: String) -> String?)? = null,
    onLanguagesClick: (() -> Unit)? = null,
) {
    val colors = LocalKurozoraColors.current
    val resources = LocalResources.current
    val topBannerState = LocalTopBannerState.current
    val locale = currentAppLocale()
    val scope = rememberCoroutineScope()

    LaunchedEffect(detail.id, detail.libraryStatus) {
        appState.seedLibraryStatus(detail.kind, detail.id, detail.libraryStatus)
    }

    val libraryStatus = appState.getLibraryStatus(detail.kind, detail.id, detail.libraryStatus)
    val isReminded = detail.isReminded
    val isFavorited = detail.isFavorited
    var isSynopsisExpanded by remember(detail.id) { mutableStateOf(false) }
    var isWriteReviewModalOpen by remember(detail.id) { mutableStateOf(false) }
    var editingReview by remember(detail.id) { mutableStateOf<Review?>(null) }
    var reportingReview by remember(detail.id) { mutableStateOf<Review?>(null) }
    var pendingBlockTarget by remember(detail.id) { mutableStateOf<Pair<String, String>?>(null) }
    var isBlockingUser by remember(detail.id) { mutableStateOf(false) }
    var libraryRequiredAction by remember(detail.id) { mutableStateOf<LibraryRequiredAction?>(null) }
    var isLanguagesSheetOpen by remember(detail.id) { mutableStateOf(false) }

    // Live 1-second ticking clock for Next Episode / Next Chapter countdown
    var nowEpochSeconds by remember(detail.id, detail.nextReleaseEpochSeconds) {
        mutableLongStateOf(System.currentTimeMillis() / 1000L)
    }
    LaunchedEffect(detail.id, detail.nextReleaseEpochSeconds) {
        val target = detail.nextReleaseEpochSeconds ?: return@LaunchedEffect
        while (true) {
            val current = System.currentTimeMillis() / 1000L
            nowEpochSeconds = current
            if (current >= target) break
            delay(1000L)
        }
    }

    val baseRoute = "${detail.kind.routePrefix}/${detail.id}"
    val parentsGuideRoute = "$baseRoute/parents-guide?title=${Uri.encode(detail.title)}&rating=${Uri.encode(detail.tvRating)}"
    val primaryColor = parseHexColor(detail.primaryColorHex, Color(0xFF1D4ED8))
    val secondaryColor = Color(0xFF0F172A)
    val accentColor = parseHexColor(detail.accentColorHex, colors.tint)
    val ratingsLabel = stringResource(R.string.ratings_count_fmt, formatNumber(detail.ratingsCount, locale))
    val signInRequiredTitle = stringResource(R.string.auth_sign_in_required)
    val trailerUnavailableTitle = stringResource(R.string.trailer_unavailable)
    val memberFallbackName = stringResource(R.string.member_fallback_name)
    val targetSubmittedReviews = appState.getSubmittedReviewsFor(detail.kind, detail.id)
    val mergedReviews = (targetSubmittedReviews + detail.reviews)
        .distinctBy { it.id }
        .filterNot { rev ->
            val authorId = rev.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
            authorId.isNotBlank() && appState.blockedUserIds[authorId] == true
        }

    fun isOwn(rev: Review): Boolean {
        val authorId = rev.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
        return rev.id.startsWith("rev-local-") ||
            (appState.isAuthenticated && appState.currentUserId.isNotBlank() && authorId == appState.currentUserId)
    }

    val ownReview = mergedReviews.firstOrNull { isOwn(it) }
    val effectiveUserRating = ownReview?.attributes?.score?.takeIf { it > 0.0 }
        ?: detail.givenRating?.takeIf { it > 0.0 }
    val effectiveHasUserReview = !ownReview?.attributes?.description.isNullOrBlank() ||
        !detail.givenReview.isNullOrBlank()

    val signInRequiredMessage = stringResource(R.string.auth_sign_in_cta)
    fun requireAuthOrNavigate(@Suppress("UNUSED_PARAMETER") actionLabel: String): Boolean {
        if (appState.isAuthenticated || appState.isMockKitMode) return true
        appState.presentAlert(
            title = signInRequiredTitle,
            message = signInRequiredMessage,
        )
        appState.navigate("/sign-in")
        return false
    }

    // 3-tier rating style (Quick Reaction / Standard / Detailed Review)
    val ratingTargetKind = detail.kind.displayName
    val ratingStyle = appState.ratingStyleFor(ratingTargetKind)
    val ratingFailedTitle = stringResource(R.string.rating_failed_title)
    var isQuickRating by remember(detail.id) { mutableStateOf(false) }
    var isConfirmingRatingRemoval by remember(detail.id) { mutableStateOf(false) }

    fun removeOwnRating() {
        scope.launch {
            isQuickRating = true
            val err = appState.deleteOwnRatingAsync(ratingTargetKind, detail.id)
            isQuickRating = false
            if (err != null) {
                appState.presentAlert(ratingFailedTitle, err)
            } else {
                onOwnReviewDeleted?.invoke()
                onRefreshReviews()
            }
        }
    }

    fun onQuickReaction(reaction: EmojiScore) {
        if (!requireAuthOrNavigate("rate this title") || isQuickRating) return
        if (EmojiScore.fromRating(effectiveUserRating) == reaction) {
            // Tapping the selected reaction again removes the rating, and with it any review.
            if (effectiveHasUserReview) isConfirmingRatingRemoval = true else removeOwnRating()
            return
        }
        scope.launch {
            isQuickRating = true
            val err = appState.quickRateAsync(ratingTargetKind, detail.id, reaction)
            isQuickRating = false
            if (err != null) {
                appState.presentAlert(ratingFailedTitle, err)
            } else {
                onReviewSubmitted?.invoke(reaction.score, detail.givenReview.orEmpty())
            }
        }
    }

    fun buildSubRoute(sub: String, sectionTitle: String): String {
        val encodedTitle = Uri.encode("${detail.title} — $sectionTitle")
        return "$baseRoute/$sub?title=$encodedTitle"
    }

    fun launchTrailer(videoUrl: String?) {
        val url = videoUrl?.trim().orEmpty()
        if (url.isBlank()) {
            appState.presentAlert(trailerUnavailableTitle, "No official trailer link is available for ${detail.title}.")
            return
        }
        val route = "/anime/trailers?showId=${Uri.encode(detail.id)}&videoUrl=${Uri.encode(url)}&title=${Uri.encode(detail.title)}"
        appState.navigate(route)
    }

    val reviewsStatLabel = stringResource(R.string.detail_stat_reviews_fmt, formatNumber(detail.ratingsCount, locale))
    val seasonStatLabel = stringResource(R.string.detail_stat_season)
    val chartStatLabel = stringResource(R.string.detail_stat_chart)
    val ratedStatLabel = stringResource(R.string.detail_stat_rated)
    val studioStatLabel = stringResource(R.string.detail_stat_studio)
    val countryStatLabel = stringResource(R.string.detail_stat_country)
    val languagesStatLabel = stringResource(R.string.detail_stat_languages)

    val detailStats = remember(
        detail.ratingsCount,
        detail.score,
        detail.seasonAndYear,
        detail.rank,
        detail.tvRating,
        detail.primaryStudioName,
        detail.primaryStudioId,
        detail.country,
        detail.languages,
        parentsGuideRoute,
        locale,
        reviewsStatLabel,
        seasonStatLabel,
        chartStatLabel,
        ratedStatLabel,
        studioStatLabel,
        countryStatLabel,
        languagesStatLabel,
        onLanguagesClick,
    ) {
        buildList {
            add(
                DetailStatModel(
                    label = reviewsStatLabel,
                    value = if (detail.score > 0.0) isolateLtr(String.format(locale, "%.1f", detail.score)) else "NR",
                    iconKey = "review",
                    onClick = { appState.navigate(buildSubRoute("reviews", "Reviews")) }
                )
            )
            if (detail.seasonAndYear.isNotBlank()) {
                add(
                    DetailStatModel(
                        label = seasonStatLabel,
                        value = detail.seasonAndYear,
                        iconKey = "season",
                        onClick = { appState.navigate("/schedule") }
                    )
                )
            }
            if (detail.rank != null && detail.rank > 0) {
                add(
                    DetailStatModel(
                        label = chartStatLabel,
                        value = isolateLtr("#${detail.rank}"),
                        iconKey = "chart",
                        onClick = { appState.navigate("/charts") }
                    )
                )
            }
            if (detail.tvRating.isNotBlank()) {
                add(
                    DetailStatModel(
                        label = ratedStatLabel,
                        value = detail.tvRating,
                        iconKey = "rated",
                        onClick = { appState.navigate(parentsGuideRoute) }
                    )
                )
            }
            if (detail.primaryStudioName.isNotBlank()) {
                add(
                    DetailStatModel(
                        label = studioStatLabel,
                        value = detail.primaryStudioName,
                        iconKey = "studio",
                        onClick = {
                            val targetStudioId = detail.primaryStudioId ?: detail.studios.firstOrNull()?.id
                            if (targetStudioId != null) appState.navigate("/studios/$targetStudioId")
                            else appState.navigate(buildSubRoute("studios", "Studios"))
                        }
                    )
                )
            }
            if (detail.country.isNotBlank()) {
                add(
                    DetailStatModel(
                        label = countryStatLabel,
                        value = detail.country,
                        iconKey = "country"
                    )
                )
            }
            if (detail.languages.isNotBlank()) {
                add(
                    DetailStatModel(
                        label = languagesStatLabel,
                        value = detail.languages,
                        iconKey = "language",
                        onClick = {
                            onLanguagesClick?.invoke()
                            isLanguagesSheetOpen = true
                        }
                    )
                )
            }
        }
    }

    val infoCardModels = remember(detail.infos, parentsGuideRoute, onLanguagesClick) {
        detail.infos.map { info ->
            val isRatingCard = info.title.equals("TV Rating", ignoreCase = true) ||
                info.title.equals("Rating", ignoreCase = true)
            val isLanguagesCard = info.title.equals("Languages", ignoreCase = true)
            DetailInfoCardModel(
                title = info.title,
                value = info.value,
                subtitle = info.subtitle,
                onClick = when {
                    isRatingCard -> ({ appState.navigate(parentsGuideRoute) })
                    isLanguagesCard -> ({
                        onLanguagesClick?.invoke()
                        isLanguagesSheetOpen = true
                    })
                    else -> null
                }
            )
        }
    }

    val posterSubtitle = stringResource(R.string.lightbox_poster)
    val bannerSubtitle = stringResource(R.string.lightbox_banner)
    val heroLightboxItems = remember(detail.posterUrl, detail.bannerUrl, detail.title, posterSubtitle, bannerSubtitle) {
        buildList {
            detail.posterUrl?.takeIf { it.isNotBlank() }?.let { url ->
                add(MediaLightboxItem(url = url, title = detail.title, subtitle = posterSubtitle))
            }
            detail.bannerUrl?.takeIf { it.isNotBlank() }?.let { url ->
                add(MediaLightboxItem(url = url, title = detail.title, subtitle = bannerSubtitle))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        // 1. Widescreen 16:9 Banner + Real Play Trailer Button + Floating Glassmorphic Hero Card
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val bannerHeight = detailHeroBannerHeightDp(maxWidth.value).dp
            val cardTopPadding = detailHeroCardTopPaddingDp(bannerHeight.value).dp
            val bannerModel = detail.bannerUrl ?: detail.posterUrl

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bannerHeight)
                    .background(Brush.linearGradient(listOf(primaryColor, secondaryColor)))
                    .then(
                        if (!bannerModel.isNullOrBlank() && heroLightboxItems.isNotEmpty()) {
                            Modifier.clickable {
                                appState.openMediaLightbox(
                                    items = heroLightboxItems,
                                    preferredUrl = bannerModel,
                                )
                            }
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (bannerModel != null) {
                    AsyncImage(
                        model = bannerModel,
                        contentDescription = detail.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.2f),
                                    0.6f to Color.Black.copy(alpha = 0.35f),
                                    1.0f to colors.bgPrimary.copy(alpha = 0.85f)
                                )
                            )
                    )
                }

                if (detail.kind == KKLibrary.Kind.SHOWS && !detail.videoUrl.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeFull)
                            .background(Color.Black.copy(alpha = 0.65f))
                            .border(1.dp, Color.White.copy(alpha = 0.3f), KurozoraDimens.ShapeFull)
                            .clickable { launchTrailer(detail.videoUrl) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.detail_play_trailer),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(stringResource(R.string.detail_play_trailer), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Floating Glassmorphic Hero Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = cardTopPadding)
                    .shadow(12.dp, KurozoraDimens.ShapeXl)
                    .clip(KurozoraDimens.ShapeXl)
                    .background(colors.bgBlur)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    val posterSizeModifier = if (detail.kind == KKLibrary.Kind.GAMES) {
                        Modifier.size(104.dp)
                    } else {
                        Modifier.width(104.dp).aspectRatio(2f / 3f)
                    }
                    KurozoraPosterArtwork(
                        title = detail.title,
                        posterUrl = detail.posterUrl,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                        accentColor = accentColor,
                        isBookCover = detail.kind == KKLibrary.Kind.LITERATURES,
                        cornerRadius = if (detail.kind == KKLibrary.Kind.GAMES) 16.dp else 8.dp,
                        modifier = posterSizeModifier.then(
                            if (!detail.posterUrl.isNullOrBlank() && heroLightboxItems.isNotEmpty()) {
                                Modifier.clickable {
                                    appState.openMediaLightbox(
                                        items = heroLightboxItems,
                                        preferredUrl = detail.posterUrl,
                                    )
                                }
                            } else {
                                Modifier
                            }
                        )
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeMd)
                                    .background(colors.successGreen)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(detail.airingStatus, color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            if (detail.rank != null && detail.rank > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(KurozoraDimens.ShapeMd)
                                        .background(Color.White)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = isolateLtr(stringResource(R.string.detail_rank_fmt, detail.rank)),
                                        color = Color.Black,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Text(
                            text = detail.title,
                            color = colors.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 24.sp
                        )

                        Text(
                            text = listOf(
                                detail.mediaType,
                                detail.tvRating,
                                detail.episodesOrChapters,
                                detail.duration,
                                detail.seasonAndYear
                            ).filter { it.isNotBlank() }.joinToString(" · "),
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )

                        // Single-source-of-truth Library, Favorite, Remind & Edit Actions
                        val haptic = LocalHapticFeedback.current
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LibraryStatusPillButton(
                                kind = detail.kind,
                                currentStatus = libraryStatus,
                                onStatusSelected = { status ->
                                    if (requireAuthOrNavigate("update your library")) {
                                        appState.setLibraryStatus(detail.kind, detail.id, status)
                                    }
                                }
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(colors.bgSecondary)
                                        .border(1.dp, colors.borderPrimary, CircleShape)
                                        .clickable {
                                            if (requireAuthOrNavigate("favorite ${detail.title}")) {
                                                if (requiresLibraryBeforeAction(libraryStatus, isFavorited)) {
                                                    libraryRequiredAction = LibraryRequiredAction.FAVORITE
                                                } else {
                                                    performAppHaptic(haptic, appState.hapticsEnabled, HapticFeedbackType.LongPress)
                                                    onFavoriteClick()
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isFavorited) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = stringResource(R.string.detail_favorite),
                                        tint = if (isFavorited) colors.tint else colors.textSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }

                                if (detail.kind == KKLibrary.Kind.SHOWS) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(colors.bgSecondary)
                                            .border(1.dp, colors.borderPrimary, CircleShape)
                                            .clickable {
                                                if (requireAuthOrNavigate("set reminders for ${detail.title}")) {
                                                    if (requiresLibraryBeforeAction(libraryStatus, isReminded)) {
                                                        libraryRequiredAction = LibraryRequiredAction.REMINDER
                                                    } else {
                                                        performAppHaptic(haptic, appState.hapticsEnabled, HapticFeedbackType.LongPress)
                                                        onRemindClick()
                                                    }
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isReminded) Icons.Default.Notifications else Icons.Default.NotificationsNone,
                                            contentDescription = stringResource(R.string.detail_remind_me),
                                            tint = if (isReminded) colors.tint else colors.textSecondary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }

                                if (appState.canContribute) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(colors.bgSecondary)
                                            .border(1.dp, colors.borderPrimary, CircleShape)
                                            .clickable { appState.navigate("$baseRoute/edit") },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.contrib_suggest_edit), tint = colors.textSecondary, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // 2. Reference-App Horizontal Stats Strip (no vertical dividers)
        DetailStatsStrip(stats = detailStats)

        // 3. Live 1-Second Ticking Next Broadcast Countdown Banner + 7-Day ScheduleWeekStrip
        val remainingSeconds = detail.nextReleaseEpochSeconds?.let { target ->
            target - nowEpochSeconds
        }?.takeIf { it > 0 }
        if (remainingSeconds != null) {
            val days = remainingSeconds / 86400
            val hours = (remainingSeconds % 86400) / 3600
            val mins = (remainingSeconds % 3600) / 60
            val secs = remainingSeconds % 60
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1.3f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (detail.kind == KKLibrary.Kind.LITERATURES) {
                                stringResource(R.string.countdown_next_chapter)
                            } else {
                                stringResource(R.string.countdown_next_episode)
                            },
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = detail.nextReleaseLabel ?: stringResource(R.string.countdown_scheduled_broadcast),
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    listOf(
                        String.format(locale, "%d", days) to stringResource(R.string.countdown_unit_days),
                        String.format(locale, "%02d", hours) to stringResource(R.string.countdown_unit_hrs),
                        String.format(locale, "%02d", mins) to stringResource(R.string.countdown_unit_min),
                        String.format(locale, "%02d", secs) to stringResource(R.string.countdown_unit_sec)
                    ).forEachIndexed { idx, (num, unit) ->
                        if (idx > 0) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(34.dp)
                                    .background(colors.borderPrimary)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(num, color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                            Text(unit, color = colors.textSecondary, fontSize = 10.sp)
                        }
                    }
                }
                HorizontalDivider(color = colors.borderPrimary)
                ScheduleWeekStrip(
                    nextReleaseEpochSeconds = detail.nextReleaseEpochSeconds,
                    nowEpochSeconds = nowEpochSeconds,
                )
            }
        }

        // 4. Synopsis Section
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val localizedSynopsisTitle = when (detail.synopsisTitle.lowercase()) {
                "synopsis" -> stringResource(R.string.detail_synopsis)
                "about" -> stringResource(R.string.detail_about)
                "biography" -> stringResource(R.string.detail_biography)
                else -> detail.synopsisTitle
            }
            Text(localizedSynopsisTitle, color = colors.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                text = detail.synopsis,
                color = colors.textSecondary,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                maxLines = if (isSynopsisExpanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis
            )
            if (detail.synopsis.length > 180) {
                Text(
                    text = if (isSynopsisExpanded) stringResource(R.string.action_less) else stringResource(R.string.action_more),
                    color = colors.tint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { isSynopsisExpanded = !isSynopsisExpanded }
                )
            }
        }

        // 5. Ratings & Reviews Section (Live Reviews + Interactive Vote / Edit / Delete / Report)
        SectionHeaderRow(
            title = stringResource(R.string.detail_ratings_reviews),
            subtitle = "${isolateLtr(String.format(locale, "%.1f", detail.score))} ${stringResource(R.string.ratings_out_of_5)} · ${stringResource(R.string.ratings_positive, detail.positivePercent)} · $ratingsLabel",
            onSeeAllClick = { appState.navigate(buildSubRoute("reviews", "Reviews")) }
        )
        RatingsAndReviewsCard(
            score = detail.score,
            ratingsCount = ratingsLabel,
            positivePercent = detail.positivePercent,
            userRating = effectiveUserRating,
            hasUserReview = effectiveHasUserReview,
            ratingStyle = ratingStyle,
            onQuickReaction = ::onQuickReaction,
            isQuickReactionEnabled = !isQuickRating,
            onWriteReviewClick = {
                if (requireAuthOrNavigate("write a review")) {
                    editingReview = ownReview
                    isWriteReviewModalOpen = true
                }
            },
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        if (detail.reviewsError != null && mergedReviews.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.dangerRed.copy(alpha = 0.45f), KurozoraDimens.ShapeLg)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.detail_couldnt_load_reviews, detail.reviewsError),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(R.string.action_retry),
                    color = colors.tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable(onClick = onRefreshReviews)
                        .padding(start = 10.dp)
                )
            }
        } else if (mergedReviews.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = mergedReviews,
                    key = { idx, rev -> "rev-${rev.id}_$idx" },
                    contentType = { _, _ -> "review_card" },
                ) { _, rev ->
                    val authorId = rev.relationships?.users?.data?.firstOrNull()?.id.orEmpty()
                    val isOwn = rev.id.startsWith("rev-local-") ||
                        (appState.isAuthenticated && appState.currentUserId.isNotBlank() && authorId == appState.currentUserId)
                    Box(modifier = Modifier.width(304.dp)) {
                        ReviewCard(
                            review = rev,
                            isSpoilerDismissed = appState.showSpoilersByDefault || appState.dismissedSpoilers[rev.id] == true,
                            onDismissSpoiler = { appState.dismissedSpoilers[rev.id] = true },
                            onAuthorClick = { id -> appState.navigate("/profile/$id") },
                            isOwnReview = isOwn,
                            canModerateDelete = !isOwn && appState.isModerator,
                            expandMode = ReviewExpandMode.BottomSheet,
                            onVoteHelpful = {
                                if (requireAuthOrNavigate("vote on reviews")) {
                                    scope.launch {
                                        val err = onVoteReview?.invoke(rev.id, true)
                                        if (err != null) appState.presentAlert("Vote Failed", err)
                                    }
                                }
                            },
                            onVoteUnhelpful = {
                                if (requireAuthOrNavigate("vote on reviews")) {
                                    scope.launch {
                                        val err = onVoteReview?.invoke(rev.id, false)
                                        if (err != null) appState.presentAlert("Vote Failed", err)
                                    }
                                }
                            },
                            onEditClick = {
                                editingReview = rev
                                isWriteReviewModalOpen = true
                            },
                            onDeleteClick = {
                                if (requireAuthOrNavigate("delete your review")) {
                                    scope.launch {
                                        if (rev.id.startsWith("rev-local-")) {
                                            appState.removeSubmittedReview(detail.kind, detail.id, rev.id)
                                            onOwnReviewDeleted?.invoke()
                                        } else {
                                            val err = onDeleteReview?.invoke(rev.id)
                                            if (err != null) {
                                                appState.presentAlert("Delete Failed", err)
                                            } else {
                                                appState.removeSubmittedReview(detail.kind, detail.id, rev.id)
                                                onOwnReviewDeleted?.invoke()
                                            }
                                        }
                                    }
                                }
                            },
                            onReportClick = {
                                if (requireAuthOrNavigate("report a review")) {
                                    reportingReview = rev
                                }
                            },
                            onBlockUser = if (!isOwn && appState.isAuthenticated) {
                                { userId, username -> pendingBlockTarget = userId to username }
                            } else null,
                            onElevateToggleClick = if (appState.isModerator) {
                                {
                                    scope.launch {
                                        val err = appState.toggleElevateReviewAsync(rev.id)
                                        if (err != null) {
                                            appState.presentAlert("Moderation", err)
                                        } else {
                                            onOwnReviewDeleted?.invoke()
                                        }
                                    }
                                }
                            } else null,
                            onIssueTimeoutClick = if (!isOwn && appState.isModerator && authorId.isNotBlank()) {
                                { uid -> appState.openIssueTimeoutForUserId(uid) }
                            } else null,
                            onModerateUserClick = if (!isOwn && (appState.isModerator || appState.canEditCatalog || appState.canAdminister) && authorId.isNotBlank()) {
                                { uid -> appState.navigate("/staff/users/$uid/moderation") }
                            } else null,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // 6. Responsive Information Grid
        if (infoCardModels.isNotEmpty()) {
            ResponsiveInfoGrid(
                title = stringResource(R.string.detail_information),
                items = infoCardModels
            )
        }

        // 7. Seasons Shelf (SHOWS only)
        if (detail.kind == KKLibrary.Kind.SHOWS && detail.seasons.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.detail_seasons),
                onSeeAllClick = { appState.navigate(buildSubRoute("seasons", "Seasons")) }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = detail.seasons,
                    key = { idx, season -> "season-${season.id}_$idx" },
                    contentType = { _, _ -> "season_card" },
                ) { _, season ->
                    SeasonCard(
                        season = season,
                        onClick = { appState.navigate("/seasons/${season.id}/episodes") }
                    )
                }
            }
        }

        // 8. Cast (SHOWS/GAMES) OR Characters (LITERATURES only — never Cast for Manga!)
        if (detail.kind == KKLibrary.Kind.LITERATURES) {
            if (detail.characters.isNotEmpty()) {
                SectionHeaderRow(
                    title = stringResource(R.string.detail_characters),
                    onSeeAllClick = { appState.navigate(buildSubRoute("characters", "Characters")) }
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(
                        items = detail.characters,
                        key = { idx, ch -> "char-${ch.id}_$idx" },
                        contentType = { _, _ -> "character_card" },
                    ) { _, ch ->
                        CharacterCard(
                            character = ch,
                            onClick = { appState.navigate("/characters/${ch.id}") }
                        )
                    }
                }
            }
        } else if (detail.cast.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.detail_cast),
                onSeeAllClick = { appState.navigate(buildSubRoute("cast", "Cast")) }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = detail.cast,
                    key = { idx, castEntry -> "cast-${castEntry.id}_$idx" },
                    contentType = { _, _ -> "cast_card" },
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
        } else if (detail.characters.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.detail_characters),
                onSeeAllClick = { appState.navigate(buildSubRoute("characters", "Characters")) }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(detail.characters, key = { idx, ch -> "char-${ch.id}_$idx" }) { _, ch ->
                    CharacterCard(
                        character = ch,
                        onClick = { appState.navigate("/characters/${ch.id}") }
                    )
                }
            }
        }

        // 9. Songs Shelf (SHOWS/GAMES)
        if (detail.kind != KKLibrary.Kind.LITERATURES && (detail.showSongs.isNotEmpty() || detail.songs.isNotEmpty())) {
            SectionHeaderRow(
                title = stringResource(R.string.detail_songs),
                onSeeAllClick = { appState.navigate(buildSubRoute("songs", "Songs")) }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (detail.showSongs.isNotEmpty()) {
                    itemsIndexed(
                        items = detail.showSongs,
                        key = { idx, showSong -> "showsong-${showSong.id}_$idx" },
                        contentType = { _, _ -> "song_card" },
                    ) { _, showSong ->
                        val song = showSong.song
                        SongCard(
                            song = song,
                            isPlaying = appState.nowPlayingSong?.id == song.id && appState.isSongPlaying,
                            onPlayPause = { appState.playOrPauseSong(song) },
                            onClick = { appState.navigate("/songs/${song.id}") },
                            subtitleOverride = "${showSong.attributes.type.stringValue} #${showSong.attributes.position}"
                        )
                    }
                } else {
                    itemsIndexed(
                        items = detail.songs,
                        key = { idx, song -> "song-${song.id}_$idx" },
                        contentType = { _, _ -> "song_card" },
                    ) { _, song ->
                        SongCard(
                            song = song,
                            isPlaying = appState.nowPlayingSong?.id == song.id && appState.isSongPlaying,
                            onPlayPause = { appState.playOrPauseSong(song) },
                            onClick = { appState.navigate("/songs/${song.id}") }
                        )
                    }
                }
            }
        }

        // 10. Staff Shelf
        if (detail.staff.isNotEmpty() || detail.people.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.detail_staff),
                onSeeAllClick = { appState.navigate(buildSubRoute("staff", "Staff")) }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (detail.staff.isNotEmpty()) {
                    itemsIndexed(
                        items = detail.staff,
                        key = { idx, st -> "staff-${st.id}_$idx" },
                        contentType = { _, _ -> "person_card" },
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
                } else {
                    itemsIndexed(
                        items = detail.people,
                        key = { idx, person -> "person-${person.id}_$idx" },
                        contentType = { _, _ -> "person_card" },
                    ) { _, person ->
                        PersonCard(
                            person = person,
                            onClick = { appState.navigate("/people/${person.id}") }
                        )
                    }
                }
            }
        }

        // 11. Studios Shelf
        if (detail.studios.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.detail_studios),
                onSeeAllClick = { appState.navigate(buildSubRoute("studios", "Studios")) }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = detail.studios,
                    key = { idx, st -> "studio-${st.id}_$idx" },
                    contentType = { _, _ -> "studio_card" },
                ) { _, st ->
                    StudioCard(
                        studio = st,
                        onClick = { appState.navigate("/studios/${st.id}") }
                    )
                }
            }
        }

        // 12. More by {Studio} Shelf
        if (detail.hasMoreByStudio) {
            val moreByStudioTitle = if (detail.primaryStudioName.isNotBlank()) {
                stringResource(R.string.detail_more_by_studio, detail.primaryStudioName)
            } else {
                stringResource(R.string.detail_more_by_studio, stringResource(R.string.detail_studios))
            }
            SectionHeaderRow(
                title = moreByStudioTitle,
                onSeeAllClick = {
                    val encoded = Uri.encode(moreByStudioTitle)
                    appState.navigate("$baseRoute/more-by-studio?title=$encoded")
                }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (detail.kind) {
                    KKLibrary.Kind.SHOWS -> {
                        itemsIndexed(
                            items = detail.moreByStudioShows,
                            key = { idx, show -> "mbs-show-${show.id}_$idx" },
                            contentType = { _, _ -> "show_card" },
                        ) { _, show ->
                            AnimeCard(
                                show = show,
                                libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.SHOWS, show.id, show.attributes.library?.status),
                                onStatusSelected = {
                                    if (requireAuthOrNavigate("update your library")) {
                                        appState.setLibraryStatus(KKLibrary.Kind.SHOWS, show.id, it)
                                    }
                                },
                                onClick = { appState.navigate("/anime/${show.id}") }
                            )
                        }
                    }
                    KKLibrary.Kind.LITERATURES -> {
                        itemsIndexed(
                            items = detail.moreByStudioLiteratures,
                            key = { idx, lit -> "mbs-lit-${lit.id}_$idx" },
                            contentType = { _, _ -> "lit_card" },
                        ) { _, lit ->
                            LiteratureCard(
                                literature = lit,
                                libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, lit.attributes.library?.status),
                                onStatusSelected = {
                                    if (requireAuthOrNavigate("update your library")) {
                                        appState.setLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, it)
                                    }
                                },
                                onClick = { appState.navigate("/manga/${lit.id}") }
                            )
                        }
                    }
                    KKLibrary.Kind.GAMES -> {
                        itemsIndexed(
                            items = detail.moreByStudioGames,
                            key = { idx, game -> "mbs-game-${game.id}_$idx" },
                            contentType = { _, _ -> "game_card" },
                        ) { _, game ->
                            GameCard(
                                game = game,
                                libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.GAMES, game.id, game.attributes.library?.status),
                                onStatusSelected = {
                                    if (requireAuthOrNavigate("update your library")) {
                                        appState.setLibraryStatus(KKLibrary.Kind.GAMES, game.id, it)
                                    }
                                },
                                onClick = { appState.navigate("/games/${game.id}") }
                            )
                        }
                    }
                }
            }
        }

        // 13. Related Anime Shelf
        if (detail.relatedShows.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.detail_related_anime),
                onSeeAllClick = { appState.navigate(buildSubRoute("related-shows", "Related Anime")) }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = detail.relatedShows,
                    key = { idx, rel -> "rel-show-${rel.show.id}_$idx" },
                    contentType = { _, _ -> "show_card" },
                ) { _, rel ->
                    AnimeCard(
                        show = rel.show,
                        libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.SHOWS, rel.show.id, rel.show.attributes.library?.status),
                        onStatusSelected = {
                            if (requireAuthOrNavigate("update your library")) {
                                appState.setLibraryStatus(KKLibrary.Kind.SHOWS, rel.show.id, it)
                            }
                        },
                        onClick = { appState.navigate("/anime/${rel.show.id}") },
                        relationLabel = rel.attributes.relation.name
                    )
                }
            }
        }

        // 14. Related Manga Shelf
        if (detail.relatedLiteratures.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.detail_related_manga),
                onSeeAllClick = { appState.navigate(buildSubRoute("related-literatures", "Related Manga")) }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = detail.relatedLiteratures,
                    key = { idx, rel -> "rel-lit-${rel.literature.id}_$idx" },
                    contentType = { _, _ -> "lit_card" },
                ) { _, rel ->
                    LiteratureCard(
                        literature = rel.literature,
                        libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.LITERATURES, rel.literature.id, rel.literature.attributes.library?.status),
                        onStatusSelected = {
                            if (requireAuthOrNavigate("update your library")) {
                                appState.setLibraryStatus(KKLibrary.Kind.LITERATURES, rel.literature.id, it)
                            }
                        },
                        onClick = { appState.navigate("/manga/${rel.literature.id}") },
                        relationLabel = rel.attributes.relation.name
                    )
                }
            }
        }

        // 15. Related Games Shelf
        if (detail.relatedGames.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.detail_related_games),
                onSeeAllClick = { appState.navigate(buildSubRoute("related-games", "Related Games")) }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = detail.relatedGames,
                    key = { idx, rel -> "rel-game-${rel.game.id}_$idx" },
                    contentType = { _, _ -> "game_card" },
                ) { _, rel ->
                    GameCard(
                        game = rel.game,
                        libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.GAMES, rel.game.id, rel.game.attributes.library?.status),
                        onStatusSelected = {
                            if (requireAuthOrNavigate("update your library")) {
                                appState.setLibraryStatus(KKLibrary.Kind.GAMES, rel.game.id, it)
                            }
                        },
                        onClick = { appState.navigate("/games/${rel.game.id}") },
                        relationLabel = rel.attributes.relation.name
                    )
                }
            }
        }

        // 16. KurozoraGlobalFooter
        KurozoraGlobalFooter(
            onNavigate = { appState.navigate(it) }
        )
        Spacer(modifier = Modifier.height(80.dp))
    }

    if (isWriteReviewModalOpen) {
        val editing = editingReview
        val hasExisting = editing != null || effectiveUserRating != null || effectiveHasUserReview
        WriteReviewModal(
            targetTitle = detail.title,
            initialScore = editing?.attributes?.score?.takeIf { it > 0.0 }
                ?: effectiveUserRating,
            initialReviewText = editing?.attributes?.description?.takeIf { it.isNotBlank() }
                ?: detail.givenReview.orEmpty(),
            initialRecommendation = editing?.attributes?.recommendation?.displayName ?: "Recommended",
            initialIsSpoiler = editing?.attributes?.isSpoiler ?: false,
            initialPrivateNotes = appState.getPrivateNoteFor(detail.kind, detail.id),
            isEditing = hasExisting,
            ratingStyle = ratingStyle,
            loadRatingCategories = { appState.loadRatingCategoriesAsync(ratingTargetKind, detail.id) },
            onDismiss = {
                isWriteReviewModalOpen = false
                editingReview = null
            },
            onSubmit = { submission ->
                val err = appState.submitReviewAsync(
                    targetId = detail.id,
                    targetKind = ratingTargetKind,
                    score = submission.score,
                    reviewText = submission.reviewText,
                    recommendation = submission.recommendation,
                    hasSpoiler = submission.isSpoiler,
                    privateNotes = submission.privateNotes,
                    categoryScores = submission.categoryScores,
                )
                if (err == null) {
                    onReviewSubmitted?.invoke(submission.score, submission.reviewText)
                    onRefreshReviews()
                }
                err
            }
        )
    }

    if (isConfirmingRatingRemoval) {
        RemoveRatingConfirmDialog(
            onConfirm = {
                isConfirmingRatingRemoval = false
                removeOwnRating()
            },
            onDismiss = { isConfirmingRatingRemoval = false },
        )
    }

    reportingReview?.let { rev ->
        val authorName = rev.relationships?.users?.data?.firstOrNull()?.attributes?.username ?: memberFallbackName
        ReportReviewModal(
            authorDisplayName = authorName,
            onDismiss = { reportingReview = null },
            onSubmit = { reason, details ->
                appState.reportReviewAsync(rev.id, reason, details)
            }
        )
    }

    libraryRequiredAction?.let { requiredAction ->
        AlertDialog(
            onDismissRequest = { libraryRequiredAction = null },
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
                    text = when (requiredAction) {
                        LibraryRequiredAction.FAVORITE -> stringResource(R.string.library_required_favorite_msg)
                        LibraryRequiredAction.REMINDER -> stringResource(R.string.library_required_reminder_msg)
                    },
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            dismissButton = {
                TextButton(onClick = { libraryRequiredAction = null }) {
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
                        appState.setLibraryStatus(detail.kind, detail.id, KKLibrary.Status.PLANNING)
                        libraryRequiredAction = null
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

    pendingBlockTarget?.let { (targetUserId, targetUsername) ->
        BlockUserConfirmationDialog(
            username = targetUsername,
            isBlocking = isBlockingUser,
            onDismiss = { pendingBlockTarget = null },
            onConfirm = {
                isBlockingUser = true
                scope.launch {
                    val err = appState.blockUser(targetUserId)
                    isBlockingUser = false
                    pendingBlockTarget = null
                    if (err == null) {
                        topBannerState?.showSuccess(
                            resources.getString(R.string.block_user_success, targetUsername)
                        )
                    } else {
                        topBannerState?.showError(err)
                    }
                }
            },
        )
    }

    if (isLanguagesSheetOpen) {
        SupportedLanguagesSheet(
            title = detail.title,
            languages = detail.supportedLanguages,
            fallbackLanguagesText = detail.languages,
            isLoading = detail.isLoadingLanguages,
            onDismiss = { isLanguagesSheetOpen = false },
        )
    }
}
