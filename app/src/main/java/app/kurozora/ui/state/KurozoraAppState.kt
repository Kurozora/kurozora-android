package app.kurozora.ui.state

import app.kurozora.ui.R
import app.kurozora.core.i18n.AppStrings
import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.kurozora.core.util.RatingStyleSupport
import kurozorakit.data.enums.EmojiScore
import kurozorakit.data.enums.RatingStyle
import kurozorakit.data.enums.ReviewKind
import kurozorakit.data.enums.ReviewRecommendation
import kurozorakit.data.models.review.RatingCategory
import kurozorakit.data.models.review.RatingCategoryScoreInput
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.config.AppConfig
import app.kurozora.core.i18n.AppLocaleManager
import app.kurozora.core.local.store.LibraryEntryOverlay
import app.kurozora.core.media.AudioPlaybackState
import app.kurozora.core.media.MusicPlaybackMode
import app.kurozora.core.media.MusicPreviewSource
import app.kurozora.core.media.MusicStreamingService
import app.kurozora.core.media.SongAudioPlayerManager
import app.kurozora.core.media.SyncedLyricsHelper
import app.kurozora.core.notifications.EpisodeReminderScheduler
import app.kurozora.core.offline.LocalSnapshotCache
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.offline.isQueuedOffline
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.settings.SessionCleanupUtils
import app.kurozora.core.settings.SettingsManager
import app.kurozora.ui.screens.moderation.TimeoutDetailsTarget
import app.kurozora.ui.screens.moderation.activeTimeout as activeUserTimeout
import app.kurozora.ui.screens.moderation.isAdmin as isUserAdmin
import app.kurozora.ui.screens.moderation.isModerator as isUserModerator
import app.kurozora.ui.screens.profile.settings.decodeSavedAccountUser
import kurozorakit.data.models.user.timeout.Timeout
import kurozorakit.data.models.user.timeout.TimeoutResponse
import kurozorakit.shared.isAccountTimedOut
import app.kurozora.ui.screens.search.SearchViewModel
import app.kurozora.widget.WidgetSyncBridge
import java.util.Locale
import app.kurozora.core.util.toKitRecommendation
import app.kurozora.core.util.toKitReportReason
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.components.isRouteActive
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.components.media.MediaLightboxHelpers
import app.kurozora.ui.components.media.MediaLightboxItem
import app.kurozora.ui.components.media.MediaLightboxState
import app.kurozora.ui.screens.feed.ComposerMode
import app.kurozora.ui.screens.feed.compose.FeedComposerRequest
import kurozorakit.data.models.feed.message.FeedMessage
import app.kurozora.ui.model.AppIconOption
import app.kurozora.ui.model.UiCatalogData
import app.kurozora.ui.navigation.canonicalTransitionKey
import app.kurozora.ui.theme.KurozoraColorTokens
import app.kurozora.ui.theme.KurozoraThemes
import app.kurozora.ui.theme.ThemeController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.kurozora.core.local.sync.NotificationRealtimeChange
import kurozorakit.api.AccountUser
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.BlockStatus
import kurozorakit.data.enums.ContributionEntryKind
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.enums.KKSearchType
import kurozorakit.data.enums.ReadStatus
import kurozorakit.data.enums.UserRole
import java.net.URLEncoder
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.genre.Genre
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.recap.Recap
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.season.Season
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.show.related.RelatedGame
import kurozorakit.data.models.show.related.RelatedLiterature
import kurozorakit.data.models.show.related.RelatedShow
import kurozorakit.data.models.show.song.ShowSong
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.song.lyric.SongLyric
import kurozorakit.data.models.studio.Studio
import kurozorakit.data.models.theme.Theme
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.UserResponse
import kurozorakit.data.models.user.update.UserUpdate
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

enum class NavigationDirection {
    FORWARD,
    BACK,
    TAB_SWITCH,
}

data class NavBackStackEntry(
    val id: String,
    val route: String,
)

data class AlertDialogPayload(
    val title: String,
    val message: String
)

data class SubscriptionSheetPayload(
    val title: String,
    val message: String,
    val tipJarEnabled: Boolean = true
)

/** Wait after the last realtime notification event before re-reading the unread count. */
internal const val UNREAD_REFRESH_DEBOUNCE_MS = 750L

/**
 * Central reactive UI state holder working directly with `kurozorakit.data.models.*` SDK types.
 *
 * Authentication is strictly backed by [AccountManager]:
 * - On Live API v1, guests start with `isAuthenticated = false` and NEVER trigger `/v1/me/...` calls.
 * - Signing in via [AuthScreen] stores the real bearer token in [AccountManager] and hydrates user state.
 */
@Stable
class KurozoraAppState(
    initialAuthenticated: Boolean = false,
    private val kurozoraKit: KurozoraKit? = null,
    private val userActionHandler: UserActionHandler? = null,
    private val accountManager: AccountManager? = null,
    val appConfig: AppConfig? = null,
    private val scope: CoroutineScope? = null,
    private val settingsManager: SettingsManager? = null,
    private val songAudioPlayerManager: SongAudioPlayerManager? = null,
    private val localSnapshotCache: LocalSnapshotCache? = null,
    private val offlineActionQueue: OfflineActionQueue? = null,
    private val strings: AppStrings = AppStrings.ResourceIds,
) {

    val isMockKitMode: Boolean
        get() = appConfig?.useMockKit ?: (kurozoraKit?.mockState != null)

    // Session state driven by AccountManager (never hardcoded fake user on live API!)
    var isAuthenticated by mutableStateOf(initialAuthenticated)
    var currentUser by mutableStateOf<User?>(accountManager?.currentUser?.value)
    var currentUserId by mutableStateOf(accountManager?.activeAccount?.value?.id.orEmpty())
    var currentUserHandle by mutableStateOf(
        accountManager?.currentUser?.value?.attributes?.slug
            ?: accountManager?.activeAccount?.value?.username.orEmpty()
    )
    var currentUserDisplayName by mutableStateOf(
        accountManager?.currentUser?.value?.attributes?.username
            ?: accountManager?.activeAccount?.value?.username
            ?: "Guest"
    )
    var currentUserEmail by mutableStateOf(
        accountManager?.currentUser?.value?.attributes?.email.orEmpty()
    )
    var currentUserBio by mutableStateOf(
        accountManager?.currentUser?.value?.attributes?.biography.orEmpty()
    )
    var unreadNotificationsCount by mutableIntStateOf(0)

    /**
     * Bumped on every realtime notification change so an open notifications list can reload.
     * Starts at 0, which means "no change seen yet".
     */
    var notificationsRevision by mutableIntStateOf(0)
        private set

    private var unreadCountRefreshJob: Job? = null

    val isCurrentUserSubscribed: Boolean
        get() = currentUser?.attributes?.isSubscribed == true

    val isCurrentUserPro: Boolean
        get() = currentUser?.attributes?.isPro == true

    val hasPremiumEntitlement: Boolean
        get() = isCurrentUserSubscribed || isCurrentUserPro

    // --- Account Security, Email Verification & Family State ---
    val needsEmailVerification: Boolean
        get() = isAuthenticated && (currentUser?.attributes?.emailIsVerified == false)

    val pendingEmail: String?
        get() = currentUser?.attributes?.pendingEmail?.takeIf { it.isNotBlank() }

    val isTwoFactorEnabled: Boolean
        get() = currentUser?.attributes?.twoFactorIsEnabled == true

    val isPasskeyEnabled: Boolean
        get() = currentUser?.attributes?.passkeyIsEnabled == true

    val familyParent: User?
        get() = currentUser?.relationships?.parent?.data?.firstOrNull()

    val isChildAccount: Boolean
        get() = isAuthenticated && familyParent != null

    val isStaffAccount: Boolean
        get() = isAuthenticated && currentUser?.attributes?.role != null

    val isModerator: Boolean
        get() = isAuthenticated && (currentUser?.isUserModerator == true)

    val isAdmin: Boolean
        get() = isAuthenticated && (currentUser?.isUserAdmin == true)

    val canModerateUsers: Boolean
        get() = isModerator

    val activeTimeout: Timeout?
        get() = if (isAuthenticated) currentUser?.activeUserTimeout else null

    val isTimedOut: Boolean
        get() = activeTimeout != null

    var timeoutRevision by mutableIntStateOf(0)
        private set

    fun notifyTimeoutMutated() {
        timeoutRevision += 1
    }

    // --- User Contribution & Catalog Editing Permissions ---
    val canContribute: Boolean
        get() = isAuthenticated && (currentUser?.attributes?.canContribute == true)

    val canEditCatalog: Boolean
        get() = isAuthenticated && (currentUser?.attributes?.canEditCatalog == true)

    val canReviewContributions: Boolean
        get() = isAuthenticated &&
            (currentUser?.attributes?.canReviewContributions == true) &&
            !canEditCatalog

    val canAdminister: Boolean
        get() = isAuthenticated && (currentUser?.attributes?.canAdminister == true)

    val isSuperAdmin: Boolean
        get() = isAuthenticated && (currentUser?.attributes?.role == UserRole.superAdmin)

    /** True when the Contributions Hub contains items beyond "Your Contributions". */
    val hasContributionHubExtraItems: Boolean
        get() = canReviewContributions || canEditCatalog || canAdminister || isModerator

    /** Canonical Contributions landing route for Settings / Drawer smart routing. */
    val contributionsLandingRoute: String
        get() = if (hasContributionHubExtraItems) "/contributions" else "/profile/contributions"

    fun canEditEntryKind(kind: ContributionEntryKind): Boolean = when {
        !isAuthenticated -> false
        kind.isOwnerOnly -> isSuperAdmin
        kind.isEditorOnly -> canEditCatalog
        else -> canContribute
    }

    /**
     * Per-entry revision counters bumped after catalog edits, reverts, source refreshes, or episode tools.
     * Detail screens observe [catalogRevisionFor] so navigating back after a mutation automatically refreshes.
     */
    private val catalogRevisionByKey = mutableStateMapOf<String, Int>()

    fun notifyCatalogMutated(kind: ContributionEntryKind?, entryId: String?) {
        if (kind == null) return
        val kindKey = "${kind.rawValue}:*"
        catalogRevisionByKey[kindKey] = (catalogRevisionByKey[kindKey] ?: 0) + 1
        if (!entryId.isNullOrBlank()) {
            val exactKey = "${kind.rawValue}:$entryId"
            catalogRevisionByKey[exactKey] = (catalogRevisionByKey[exactKey] ?: 0) + 1
        }
    }

    fun catalogRevisionFor(
        kind: ContributionEntryKind,
        entryId: String,
        resolvedId: String? = null,
    ): Int {
        val exact = catalogRevisionByKey["${kind.rawValue}:$entryId"] ?: 0
        val resolved = if (!resolvedId.isNullOrBlank() && resolvedId != entryId) {
            catalogRevisionByKey["${kind.rawValue}:$resolvedId"] ?: 0
        } else 0
        return maxOf(exact, resolved)
    }

    // Navigation & History Stack (ID-based routes for all SDK entities)
    private var sessionEpoch by mutableIntStateOf(0)
    private var nextEntrySeq: Long = 1L

    private fun tabId(tabName: String, epoch: Int = sessionEpoch): String = "tab:$epoch:$tabName"

    private fun allTopLevelTabIds(epoch: Int = sessionEpoch): Set<String> = setOf(
        tabId("explore", epoch),
        tabId("library", epoch),
        tabId("search", epoch),
        tabId("feed", epoch),
        tabId("schedule", epoch),
    )

    private fun resolveTopLevelTabName(normalizedRoute: String, resolvedRoute: String): String? {
        val cleanNorm = normalizedRoute.substringBefore("?").trimEnd('/').ifEmpty { "/" }
        val cleanRes = resolvedRoute.substringBefore("?").trimEnd('/').ifEmpty { "/" }
        return when {
            cleanNorm == "/" || cleanRes == "/" -> "explore"
            cleanNorm == "/library" || cleanNorm == "/animelist" || cleanNorm == "/mangalist" || cleanNorm == "/gamelist" -> "library"
            cleanRes == "/library" || cleanRes == "/animelist" || cleanRes == "/mangalist" || cleanRes == "/gamelist" -> "library"
            cleanRes.matches(Regex("^/profile/[^/]+/(anime|manga|games)$")) -> "library"
            cleanNorm == "/search" || cleanRes == "/search" -> "search"
            cleanNorm == "/feed" || cleanRes == "/feed" -> "feed"
            cleanNorm == "/schedule" || cleanRes == "/schedule" -> "schedule"
            else -> null
        }
    }

    private val entryStack = mutableStateListOf(
        NavBackStackEntry(id = "tab:0:explore", route = "/")
    )

    var currentEntry by mutableStateOf(entryStack.first())
        private set

    var currentRoute by mutableStateOf("/")
        private set

    val preservedEntryIds: Set<String>
        get() = buildSet {
            addAll(allTopLevelTabIds(sessionEpoch))
            entryStack.forEach { add(it.id) }
        }

    var lastNavigationDirection by mutableStateOf(NavigationDirection.FORWARD)
        private set

    private fun syncCurrentEntry() {
        if (entryStack.isEmpty()) {
            entryStack.add(NavBackStackEntry(id = tabId("explore"), route = "/"))
        }
        val top = entryStack.last()
        currentEntry = top
        currentRoute = top.route
    }

    fun resetNavigationForSessionChange() {
        sessionEpoch += 1
        feedComposerRequest = null
        entryStack.clear()
        entryStack.add(NavBackStackEntry(id = tabId("explore"), route = "/"))
        lastNavigationDirection = NavigationDirection.TAB_SWITCH
        syncCurrentEntry()
    }

    // Responsive Shell State
    var isMobileNavDrawerOpen by mutableStateOf(false)
    var isSearchOverlayOpen by mutableStateOf(false)
    var globalSearchQuery by mutableStateOf("")
    var isUserDropdownOpen by mutableStateOf(false)
    var isSignOutConfirmOpen by mutableStateOf(false)

    // Desktop Sidebar Collapsible Accordions
    var isSidebarLibraryExpanded by mutableStateOf(true)
    var isSidebarFavoriteExpanded by mutableStateOf(true)
    var isSidebarReminderExpanded by mutableStateOf(true)

    // Dynamic Theme & App Icon State (restored synchronously from SettingsManager across cold restarts)
    var activeSettingsScope by mutableStateOf(
        settingsManager?.activeScope?.value ?: SettingsManager.GUEST_SCOPE
    )
    var currentTheme by mutableStateOf(
        (settingsManager?.restoreSelectedTheme() ?: KurozoraThemes.KurozoraDefault).also {
            ThemeController.setThemeByTokens(it)
        }
    )
    var customThemeTokens by mutableStateOf(
        settingsManager?.getCustomThemeTokens()
            ?: KurozoraThemes.KurozoraDefault.copy(
                id = "custom",
                name = "Custom Theme",
                description = "Live custom theme created in /theme-store/create"
            )
    )
    var selectedAppIcon by mutableStateOf(
        settingsManager?.getSelectedAppIconName()?.let { savedKey ->
            UiCatalogData.appIcons.firstOrNull {
                it.id.equals(savedKey, ignoreCase = true) || it.name.equals(savedKey, ignoreCase = true)
            }
        } ?: UiCatalogData.appIcons.first()
    )
    var pendingLauncherIconId by mutableStateOf(
        AndroidAppIconManager.getPendingLauncherIconId(settingsManager)
    )

    // Optimistic SDK library/favorite/reminder/watch caches keyed by real SDK IDs
    // Key format: "${kind.value}:$entityId"
    val localLibrary = mutableStateMapOf<String, KKLibrary.Status>()
    val remindedIds = mutableStateMapOf<String, Boolean>()
    val favoritedIds = mutableStateMapOf<String, Boolean>()
    val watchedEpisodes = mutableStateMapOf<String, Boolean>()

    // Tracks keys last synchronized from Room SSOT overlays so removals apply clean tombstones.
    private var lastSyncedOverlayAccountId: String? = null
    private var lastSyncedOverlayLibraryKeys: Set<String> = emptySet()
    private var lastSyncedOverlayTrackableIds: Set<String> = emptySet()
    private var lastSyncedWatchedAccountId: String? = null
    private var lastSyncedWatchedEpisodeIds: Set<String> = emptySet()

    // Target-scoped user-submitted Reviews, Private Notes & Reported Reviews
    // Key format: "${normalizedKind}:$targetId" (prevents Anime A's review leaking onto Anime B!)
    val submittedReviewsByTarget = mutableStateMapOf<String, List<Review>>()
    val privateNotesByTarget = mutableStateMapOf<String, String>()
    val submittedReviews: List<Review>
        get() = submittedReviewsByTarget.values.flatten()
    val reportedReviewIds = mutableStateMapOf<String, String>()
    val dismissedSpoilers = mutableStateMapOf<String, Boolean>()
    val blockedUserIds = mutableStateMapOf<String, Boolean>()

    // Local UI & Playback Preferences (reactive Compose state backed by SettingsManager)
    var showSpoilersByDefault by mutableStateOf(
        settingsManager?.getBooleanPref(SettingsManager.PREF_SHOW_SPOILERS, false) ?: false
    )
    var hapticsEnabled by mutableStateOf(
        settingsManager?.getBooleanPref(SettingsManager.PREF_HAPTICS, true) ?: true
    )
    var imageCrossfadeEnabled by mutableStateOf(
        settingsManager?.isImageCrossfadeEnabled() ?: true
    )
    var showUnreadNotificationBadge by mutableStateOf(
        settingsManager?.isShowUnreadNotificationBadge() ?: true
    )
    var trailerAutoPlay by mutableStateOf(
        settingsManager?.getBooleanPref(SettingsManager.PREF_TRAILER_AUTO_PLAY, true) ?: true
    )
    var warnTrailersOnCellular by mutableStateOf(
        settingsManager?.getBooleanPref(SettingsManager.PREF_WARN_TRAILERS_ON_CELLULAR, true) ?: true
    )
    var translationWifiOnly by mutableStateOf(
        settingsManager?.isTranslationWifiOnly() ?: false
    )
    var episodeReminderNotificationsEnabled by mutableStateOf(
        settingsManager?.isEpisodeReminderNotificationsEnabled() ?: false
    )
    var episodeReminderLeadMinutes by mutableIntStateOf(
        settingsManager?.getEpisodeReminderLeadMinutes() ?: SettingsManager.DEFAULT_EPISODE_REMINDER_LEAD_MINUTES
    )
    var appLanguageCode by mutableStateOf(
        settingsManager?.getAppLanguageCode() ?: AppLocaleManager.SYSTEM_CODE
    )
    var defaultLibraryViewMode by mutableStateOf(
        settingsManager?.getDefaultLibraryViewMode() ?: MediaCardViewMode.Compact
    )
    var defaultLibraryGridColumns by mutableIntStateOf(
        settingsManager?.getDefaultLibraryGridColumns() ?: 3
    )
    var defaultBrowseViewMode by mutableStateOf(
        settingsManager?.getDefaultBrowseViewMode()
    )
    var defaultBrowseGridColumns by mutableIntStateOf(
        settingsManager?.getDefaultBrowseGridColumns() ?: 0
    )
    var preferredTvRating by mutableStateOf(
        settingsManager?.getPreferredTvRating() ?: SettingsManager.DEFAULT_TV_RATING
    )

    /** The signed-in account's preferred rating style (Quick Reaction, Standard or Detailed Review). */
    var ratingStyle by mutableStateOf(resolveRatingStyle())
        private set

    private fun resolveRatingStyle(): RatingStyle =
        RatingStyleSupport.fromStorage(settingsManager?.getRatingStyle())
            ?: currentUser?.attributes?.ratingStyle
            ?: RatingStyle.standard

    fun updateRatingStyle(style: RatingStyle) {
        ratingStyle = style
        settingsManager?.setRatingStyle(RatingStyleSupport.storageKey(style))
    }

    /** The rating style used for a target, falling back to Standard where detailed categories don't exist. */
    fun ratingStyleFor(targetKind: String): RatingStyle =
        RatingStyleSupport.effectiveStyle(ratingStyle, targetKind)

    fun updatePreferredTvRating(tvRating: String) {
        val clean = tvRating.trim().ifEmpty { SettingsManager.DEFAULT_TV_RATING }
        preferredTvRating = clean
        settingsManager?.setPreferredTvRating(clean)
    }

    suspend fun blockUser(userId: String): String? {
        val cleanId = userId.trim()
        if (cleanId.isBlank()) return "Invalid user ID."
        if (!isAuthenticated) return "Please sign in to block users."
        val res = userActionHandler?.toggleBlock(cleanId)
            ?: kurozoraKit?.auth()?.updateBlockStatus(cleanId)
            ?: return "Unable to block user right now."
        return when (res) {
            is Result.Success -> {
                val nowBlocked = res.data.data.blockStatus == BlockStatus.BLOCKED
                if (nowBlocked) {
                    blockedUserIds[cleanId] = true
                } else {
                    blockedUserIds.remove(cleanId)
                }
                null
            }
            is Result.Error -> {
                if (userActionHandler != null && res.isQueuedOffline()) {
                    blockedUserIds[cleanId] = true
                    null
                } else {
                    ErrorMessageProvider.getMessage(res.error)
                }
            }
        }
    }

    fun effectiveLanguageCode(systemLocale: Locale = AppLocaleManager.getSystemLocale()): String =
        AppLocaleManager.resolveEffectiveLanguageCode(appLanguageCode, systemLocale)

    fun updateAppLanguage(code: String, context: Context? = null) {
        val normalized = AppLocaleManager.normalizeLanguageSetting(code)
        appLanguageCode = normalized
        settingsManager?.setAppLanguageCode(normalized)
        if (context != null) {
            AppLocaleManager.syncSystemAppLocales(context, normalized)
        }
    }

    // Music Player & Synced Lyrics State (using SDK Song & SongLyric directly!)
    var nowPlayingSong by mutableStateOf<Song?>(null)
    var nowPlayingLyricsList by mutableStateOf<List<SongLyric>>(emptyList())
    var selectedLyricsTrackIndex by mutableIntStateOf(0)
    var nowPlayingLyrics by mutableStateOf<SongLyric?>(null)
    var isLyricsLoading by mutableStateOf(false)
    var isSongPlaying by mutableStateOf(false)
    var isSongBuffering by mutableStateOf(false)
    var playbackPositionMs by mutableLongStateOf(0L)
    var playbackDurationMs by mutableLongStateOf(0L)
    var previewSourceLabel by mutableStateOf<String?>(null)
    var songPlaybackError by mutableStateOf<String?>(null)
    private var hasManagedAudioSession: Boolean = false
    var isPlayerContextMenuOpen by mutableStateOf(false)
    var activePlayerSubmenu by mutableStateOf<String?>(null)
    var isLyricsOverlayOpen by mutableStateOf(false)
    var showLyricsRomaji by mutableStateOf(
        settingsManager?.isLyricsShowRomajiByDefault() ?: true
    )
    var lyricsTranslationLanguage by mutableStateOf(
        settingsManager?.getLyricsDefaultTranslation().orEmpty()
    )
    var isLyricsOptionsMenuOpen by mutableStateOf(false)

    // Music Playback Services & Full-Song Video Mode State
    var musicPlaybackMode by mutableStateOf(
        settingsManager?.getMusicPlaybackMode() ?: MusicPlaybackMode.IN_APP_PREVIEW
    )
    var preferredMusicService by mutableStateOf(
        settingsManager?.getPreferredMusicService() ?: MusicStreamingService.AUTO
    )
    var musicPreviewSource by mutableStateOf(
        settingsManager?.getMusicPreviewSource() ?: MusicPreviewSource.AUTO
    )
    private var _isFullscreenVideoMode by mutableStateOf(false)
    val isFullscreenVideoMode: Boolean
        get() = _isFullscreenVideoMode
    var youtubePlaybackPositionMs by mutableLongStateOf(0L)
    var youtubePlaybackDurationMs by mutableLongStateOf(0L)
    var isYoutubeVideoPlaying by mutableStateOf(false)
    var externalSongLauncher: ((Song, MusicStreamingService) -> Unit)? = null

    // Global Modals
    var activeAlert by mutableStateOf<AlertDialogPayload?>(null)
    var activeSubscriptionSheet by mutableStateOf<SubscriptionSheetPayload?>(null)
    var isSearchTipsModalOpen by mutableStateOf(false)
    var activeShareUrl by mutableStateOf<Pair<String, String>?>(null)
    var activeMediaLightbox by mutableStateOf<MediaLightboxState?>(null)

    /** The full-screen feed composer, when open. */
    var feedComposerRequest by mutableStateOf<FeedComposerRequest?>(null)
        private set
    private var nextFeedComposerRequestId = 0L

    /** Opens the full-screen composer; guests are sent to sign in instead. */
    fun openFeedComposer(
        mode: ComposerMode,
        target: FeedMessage? = null,
        prefillText: String? = null,
        prefillSelectionStart: Int? = null,
        prefillSelectionEnd: Int? = null,
        prefillIsNSFW: Boolean = false,
        prefillIsSpoiler: Boolean = false,
        prefillExpressionTab: app.kurozora.ui.screens.feed.compose.ExpressionTab? = null,
        openPollEditor: Boolean = false,
    ) {
        if (!requireAuth("post")) return
        feedComposerRequest = FeedComposerRequest(
            mode = mode,
            target = target,
            id = ++nextFeedComposerRequestId,
            prefillText = prefillText,
            prefillSelectionStart = prefillSelectionStart,
            prefillSelectionEnd = prefillSelectionEnd,
            prefillIsNSFW = prefillIsNSFW,
            prefillIsSpoiler = prefillIsSpoiler,
            prefillExpressionTab = prefillExpressionTab,
            openPollEditor = openPollEditor,
        )
    }

    fun closeFeedComposer() {
        feedComposerRequest = null
    }
    var activeTimeoutDetailsTarget by mutableStateOf<TimeoutDetailsTarget?>(null)
    var activeIssueTimeoutTarget by mutableStateOf<User?>(null)
    var timeoutBannerEventToken by mutableLongStateOf(0L)
        private set

    fun consumeTimeoutBannerEvent() {
        timeoutBannerEventToken = 0L
    }

    fun openSelfTimeoutDetails() {
        val current = activeTimeout
        if (current != null) {
            activeTimeoutDetailsTarget = TimeoutDetailsTarget.Self(current)
        } else {
            triggerTimeoutRefreshAsync(openDetailsIfActive = true)
        }
    }

    fun applyUpdatedSelfTimeout(updated: Timeout) {
        val existing = currentUser ?: return
        val nextUser = existing.copy(
            relationships = (existing.relationships ?: User.Relationships()).copy(
                timeout = TimeoutResponse(data = listOf(updated)),
            ),
        )
        currentUser = nextUser
        accountManager?.updateCurrentUser(nextUser, null)
        notifyTimeoutMutated()
    }

    suspend fun refreshCurrentUserTimeout(): Timeout? {
        val kit = kurozoraKit ?: return activeTimeout
        if (!isAuthenticated || !hasActiveSessionToken()) return null
        val expectedAccountId = accountManager?.activeAccount?.value?.id ?: currentUserId
        return when (val res = kit.user().getMyProfile()) {
            is Result.Success -> {
                val stillActiveId = accountManager?.activeAccount?.value?.id ?: currentUserId
                if (!isAuthenticated || (expectedAccountId.isNotBlank() && stillActiveId != expectedAccountId)) {
                    return null
                }
                val user = res.data.data.firstOrNull()
                if (user != null) {
                    applyAuthenticatedUser(user)
                    notifyTimeoutMutated()
                    user.activeUserTimeout
                } else {
                    activeTimeout
                }
            }
            is Result.Error -> activeTimeout
        }
    }

    fun triggerTimeoutRefreshAsync(openDetailsIfActive: Boolean = false) {
        val coroutineScope = scope ?: return
        coroutineScope.launch {
            val latest = refreshCurrentUserTimeout()
            if (openDetailsIfActive && latest != null) {
                activeTimeoutDetailsTarget = TimeoutDetailsTarget.Self(latest)
            }
        }
    }

    /**
     * Handles HTTP `423 Locked` (`40023`) from any write action: never signs the user out,
     * never relies on the backend's empty `detail` string, refreshes `GET /v1/me`, and
     * signals the shell to display an actionable banner linking to [TimeoutDetailsModal].
     */
    fun handleAccountTimedOutError(error: KurozoraError): Boolean {
        if (!error.isAccountTimedOut) return false
        timeoutBannerEventToken = System.nanoTime()
        triggerTimeoutRefreshAsync(openDetailsIfActive = false)
        return true
    }

    fun openMediaLightbox(
        items: List<MediaLightboxItem>,
        preferredUrl: String? = null,
        initialIndex: Int = 0,
    ) {
        val state = MediaLightboxHelpers.buildState(
            candidates = items,
            preferredUrl = preferredUrl,
            preferredIndex = initialIndex,
        ) ?: return
        activeMediaLightbox = state
    }

    fun dismissMediaLightbox() {
        activeMediaLightbox = null
    }

    fun hasActiveSessionToken(): Boolean =
        isMockKitMode || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    /**
     * Hydrates active user profile & unread notification count ONLY when authenticated with a valid token
     * (or in Mock Mode). Never spams `/v1/me/...` for unauthenticated guests on live API, and never
     * wipes a persisted session on transient network/offline errors (only clears on confirmed 401).
     */
    suspend fun syncAuthenticatedUserFromKit() {
        val kit = kurozoraKit ?: return
        if (!isAuthenticated || !hasActiveSessionToken()) return
        val expectedAccountId = accountManager?.activeAccount?.value?.id ?: currentUserId

        when (val profileResult = kit.user().getMyProfile()) {
            is Result.Success -> {
                val stillActiveId = accountManager?.activeAccount?.value?.id ?: currentUserId
                if (!isAuthenticated || (expectedAccountId.isNotBlank() && stillActiveId != expectedAccountId)) {
                    return
                }
                profileResult.data.data.firstOrNull()?.let { user ->
                    applyAuthenticatedUser(user)
                }
            }
            is Result.Error -> {
                val stillActiveId = accountManager?.activeAccount?.value?.id ?: currentUserId
                if (expectedAccountId.isNotBlank() && stillActiveId != expectedAccountId) {
                    return
                }
                if (profileResult.error is KurozoraError.AuthenticationError) {
                    clearLocalSessionState()
                    accountManager?.logout()
                    settingsManager?.setActiveScope(SettingsManager.GUEST_SCOPE)
                    reloadPreferencesFromSettings()
                    resetNavigationForSessionChange()
                }
                // Preserve persisted session on transient offline/timeout/5xx errors.
                return
            }
        }

        refreshUnreadNotificationsCount()
    }

    /**
     * Re-reads the unread count from `GET /v1/me/notifications`, which returns every notification
     * of the user (the route is not paginated), so the count is exact. Keeps the old value on errors.
     */
    suspend fun refreshUnreadNotificationsCount() {
        val kit = kurozoraKit ?: return
        if (!isAuthenticated || !hasActiveSessionToken()) return
        val expectedAccountId = accountManager?.activeAccount?.value?.id ?: currentUserId
        val notifResult = kit.user().getMyNotifications()
        val stillActiveId = accountManager?.activeAccount?.value?.id ?: currentUserId
        if (!isAuthenticated || stillActiveId != expectedAccountId) return
        if (notifResult is Result.Success) {
            unreadNotificationsCount = notifResult.data.data.count {
                it.attributes.readStatus != ReadStatus.read
            }
        }
    }

    /**
     * Applies a realtime notification change: a new notification shows on the badge at once,
     * then a debounced re-read settles the exact count (also for reads and deletes made elsewhere).
     */
    fun onNotificationRealtimeChange(change: NotificationRealtimeChange) {
        if (!isAuthenticated) return
        if (change == NotificationRealtimeChange.RECEIVED) {
            unreadNotificationsCount += 1
        }
        notificationsRevision += 1
        scheduleUnreadCountRefresh()
    }

    /** Debounced [refreshUnreadNotificationsCount], so a burst of events costs one request. */
    fun scheduleUnreadCountRefresh(delayMs: Long = UNREAD_REFRESH_DEBOUNCE_MS) {
        val coroutineScope = scope ?: return
        if (!isAuthenticated) return
        unreadCountRefreshJob?.cancel()
        unreadCountRefreshJob = coroutineScope.launch {
            delay(delayMs)
            refreshUnreadNotificationsCount()
        }
    }

    /**
     * Reloads all reactive Compose preference fields from the currently active [SettingsManager] scope,
     * keeping [ThemeController], [WidgetSyncBridge], and (when [context] is provided) Android system
     * locales and launcher icons in sync.
     */
    fun reloadPreferencesFromSettings(context: Context? = null) {
        val sm = settingsManager
        val restoredTheme = sm?.restoreSelectedTheme() ?: KurozoraThemes.KurozoraDefault
        currentTheme = restoredTheme
        ThemeController.setThemeByTokens(restoredTheme)
        customThemeTokens = sm?.getCustomThemeTokens()
            ?: KurozoraThemes.KurozoraDefault.copy(
                id = "custom",
                name = "Custom Theme",
                description = "Your custom color palette",
            )
        selectedAppIcon = sm?.getSelectedAppIconName()?.let { savedKey ->
            UiCatalogData.appIcons.firstOrNull {
                it.id.equals(savedKey, ignoreCase = true) || it.name.equals(savedKey, ignoreCase = true)
            }
        } ?: UiCatalogData.appIcons.first()
        showSpoilersByDefault = sm?.getBooleanPref(SettingsManager.PREF_SHOW_SPOILERS, false) ?: false
        hapticsEnabled = sm?.getBooleanPref(SettingsManager.PREF_HAPTICS, true) ?: true
        imageCrossfadeEnabled = sm?.isImageCrossfadeEnabled() ?: true
        showUnreadNotificationBadge = sm?.isShowUnreadNotificationBadge() ?: true
        trailerAutoPlay = sm?.getBooleanPref(SettingsManager.PREF_TRAILER_AUTO_PLAY, true) ?: true
        warnTrailersOnCellular = sm?.getBooleanPref(SettingsManager.PREF_WARN_TRAILERS_ON_CELLULAR, true) ?: true
        translationWifiOnly = sm?.isTranslationWifiOnly() ?: false
        episodeReminderNotificationsEnabled = sm?.isEpisodeReminderNotificationsEnabled() ?: false
        episodeReminderLeadMinutes = sm?.getEpisodeReminderLeadMinutes()
            ?: SettingsManager.DEFAULT_EPISODE_REMINDER_LEAD_MINUTES
        appLanguageCode = sm?.getAppLanguageCode() ?: AppLocaleManager.SYSTEM_CODE
        defaultLibraryViewMode = sm?.getDefaultLibraryViewMode() ?: MediaCardViewMode.Compact
        defaultLibraryGridColumns = sm?.getDefaultLibraryGridColumns() ?: 3
        defaultBrowseViewMode = sm?.getDefaultBrowseViewMode()
        defaultBrowseGridColumns = sm?.getDefaultBrowseGridColumns() ?: 0
        preferredTvRating = sm?.getPreferredTvRating() ?: SettingsManager.DEFAULT_TV_RATING
        ratingStyle = resolveRatingStyle()
        showLyricsRomaji = sm?.isLyricsShowRomajiByDefault() ?: true
        lyricsTranslationLanguage = sm?.getLyricsDefaultTranslation().orEmpty()
        musicPlaybackMode = sm?.getMusicPlaybackMode() ?: MusicPlaybackMode.IN_APP_PREVIEW
        preferredMusicService = sm?.getPreferredMusicService() ?: MusicStreamingService.AUTO
        musicPreviewSource = sm?.getMusicPreviewSource() ?: MusicPreviewSource.AUTO
        activeSettingsScope = sm?.activeScope?.value ?: SettingsManager.GUEST_SCOPE
        WidgetSyncBridge.onThemeChanged(currentTheme, contextOverride = context)
        if (context != null) {
            AppLocaleManager.syncSystemAppLocales(context, appLanguageCode)
            AndroidAppIconManager.scheduleLauncherIconChange(
                targetSafeId = selectedAppIcon.id,
                allSafeIds = UiCatalogData.appIcons.map { it.id },
                context = context,
            )
            syncPendingLauncherIconState()
        }
    }

    fun clearUserMutationCaches() {
        unreadCountRefreshJob?.cancel()
        unreadCountRefreshJob = null
        unreadNotificationsCount = 0
        localLibrary.clear()
        favoritedIds.clear()
        remindedIds.clear()
        watchedEpisodes.clear()
        lastSyncedOverlayAccountId = null
        lastSyncedOverlayLibraryKeys = emptySet()
        lastSyncedOverlayTrackableIds = emptySet()
        lastSyncedWatchedAccountId = null
        lastSyncedWatchedEpisodeIds = emptySet()
        submittedReviewsByTarget.clear()
        privateNotesByTarget.clear()
        reportedReviewIds.clear()
        blockedUserIds.clear()
        activeTimeoutDetailsTarget = null
        activeIssueTimeoutTarget = null
        timeoutBannerEventToken = 0L
        timeoutRevision = 0
    }

    /**
     * Synchronizes [localLibrary], [favoritedIds], and [remindedIds] from Room-backed
     * [app.kurozora.core.local.store.LibraryStore.overlayCache] for [accountId], applying only
     * entries prefixed with `"$accountId::"` and writing explicit [KKLibrary.Status.NONE]
     * tombstones for entries removed since the previous sync.
     */
    fun syncFromLocalLibraryOverlays(
        accountId: String,
        overlays: Map<String, LibraryEntryOverlay>,
    ) {
        val cleanAccountId = accountId.trim()
        if (cleanAccountId.isEmpty()) return
        if (currentUserId.isNotBlank() && currentUserId != cleanAccountId) return

        val accountPrefix = "$cleanAccountId::"
        val nextLibrary = LinkedHashMap<String, KKLibrary.Status>()
        val nextFavorited = LinkedHashMap<String, Boolean>()
        val nextReminded = LinkedHashMap<String, Boolean>()

        for ((key, overlay) in overlays) {
            if (!key.startsWith(accountPrefix)) continue
            val libKey = "${overlay.kindRaw}:${overlay.trackableId}"
            nextLibrary[libKey] = overlay.statusEnum
            nextFavorited[overlay.trackableId] = (nextFavorited[overlay.trackableId] == true) || overlay.isFavorited
            nextReminded[overlay.trackableId] = (nextReminded[overlay.trackableId] == true) || overlay.isReminded
        }

        val sameAccount = lastSyncedOverlayAccountId == cleanAccountId
        if (sameAccount) {
            for (removedLibKey in lastSyncedOverlayLibraryKeys) {
                if (removedLibKey !in nextLibrary) {
                    if (localLibrary[removedLibKey] != KKLibrary.Status.NONE) {
                        localLibrary[removedLibKey] = KKLibrary.Status.NONE
                    }
                }
            }
            for (removedTrackableId in lastSyncedOverlayTrackableIds) {
                if (removedTrackableId !in nextFavorited) {
                    if (favoritedIds[removedTrackableId] != false) {
                        favoritedIds[removedTrackableId] = false
                    }
                    if (remindedIds[removedTrackableId] != false) {
                        remindedIds[removedTrackableId] = false
                    }
                }
            }
        }

        for ((libKey, status) in nextLibrary) {
            if (localLibrary[libKey] != status) {
                localLibrary[libKey] = status
            }
        }
        for ((trackableId, isFav) in nextFavorited) {
            if (favoritedIds[trackableId] != isFav) {
                favoritedIds[trackableId] = isFav
            }
        }
        for ((trackableId, isRem) in nextReminded) {
            if (remindedIds[trackableId] != isRem) {
                remindedIds[trackableId] = isRem
            }
        }

        lastSyncedOverlayAccountId = cleanAccountId
        lastSyncedOverlayLibraryKeys = nextLibrary.keys.toSet()
        lastSyncedOverlayTrackableIds = nextFavorited.keys.toSet()
    }

    /**
     * Synchronizes [watchedEpisodes] from Room-backed
     * [app.kurozora.core.local.store.WatchedEpisodesStore.watchedMap] for [accountId], applying
     * only entries prefixed with `"$accountId::"`.
     */
    fun syncFromLocalWatchedEpisodes(
        accountId: String,
        watchedMap: Map<String, Boolean>,
    ) {
        val cleanAccountId = accountId.trim()
        if (cleanAccountId.isEmpty()) return
        if (currentUserId.isNotBlank() && currentUserId != cleanAccountId) return

        val accountPrefix = "$cleanAccountId::"
        val nextWatched = LinkedHashMap<String, Boolean>()
        for ((key, isWatched) in watchedMap) {
            if (!key.startsWith(accountPrefix)) continue
            val episodeId = key.removePrefix(accountPrefix)
            if (episodeId.isNotBlank()) {
                nextWatched[episodeId] = isWatched
            }
        }

        val sameAccount = lastSyncedWatchedAccountId == cleanAccountId
        if (sameAccount) {
            for (removedEpisodeId in lastSyncedWatchedEpisodeIds) {
                if (removedEpisodeId !in nextWatched) {
                    watchedEpisodes.remove(removedEpisodeId)
                }
            }
        }

        for ((episodeId, isWatched) in nextWatched) {
            if (watchedEpisodes[episodeId] != isWatched) {
                watchedEpisodes[episodeId] = isWatched
            }
        }

        lastSyncedWatchedAccountId = cleanAccountId
        lastSyncedWatchedEpisodeIds = nextWatched.keys.toSet()
    }

    fun applyAuthenticatedUser(user: User, token: String? = null) {
        val previousUserId = currentUserId.takeIf { it.isNotBlank() }
        val accountChanged = currentUserId != user.id
        if (accountChanged) {
            clearUserMutationCaches()
        }
        isAuthenticated = true
        currentUser = user
        currentUserId = user.id
        currentUserHandle = user.attributes.slug.ifBlank { user.attributes.username }
        currentUserDisplayName = user.attributes.username
        if (!user.attributes.email.isNullOrBlank()) {
            currentUserEmail = user.attributes.email.orEmpty()
        }
        currentUserBio = user.attributes.biography.orEmpty()
        accountManager?.updateCurrentUser(user, token)
        settingsManager?.setActiveScopeForAccount(user.id)
        reloadPreferencesFromSettings()
        offlineActionQueue?.refreshPendingCount()
        if (previousUserId != null && previousUserId != user.id) {
            resetNavigationForSessionChange()
        }
    }

    internal fun clearLocalSessionState() {
        isAuthenticated = false
        currentUser = null
        currentUserId = ""
        currentUserHandle = ""
        currentUserDisplayName = "Guest"
        currentUserEmail = ""
        currentUserBio = ""
        clearUserMutationCaches()
    }

    private var signingOutAccountId: String? = null

    private fun hydrateSessionFromAccount(
        account: AccountUser,
        context: Context? = null,
    ) {
        val restoredUser = accountManager?.currentUser?.value?.takeIf { it.id == account.id }
            ?: decodeSavedAccountUser(account.userJson)?.takeIf { it.id == account.id }
        clearUserMutationCaches()
        isAuthenticated = true
        currentUser = restoredUser
        currentUserId = account.id
        if (restoredUser != null) {
            currentUserHandle = restoredUser.attributes.slug.ifBlank { restoredUser.attributes.username }
            currentUserDisplayName = restoredUser.attributes.username.ifBlank { account.username.ifBlank { "Guest" } }
            currentUserEmail = restoredUser.attributes.email.orEmpty()
            currentUserBio = restoredUser.attributes.biography.orEmpty()
        } else {
            currentUserHandle = account.username
            currentUserDisplayName = account.username.ifBlank { "Guest" }
            currentUserEmail = ""
            currentUserBio = ""
        }
        settingsManager?.setActiveScopeForAccount(account.id)
        reloadPreferencesFromSettings(context = context)
        offlineActionQueue?.refreshPendingCount()
        resetNavigationForSessionChange()
    }

    fun requestSignOut() {
        isSignOutConfirmOpen = true
    }

    fun dismissSignOutConfirm() {
        isSignOutConfirmOpen = false
    }

    fun signOut(
        context: Context? = null,
        removeAccountFromDevice: Boolean = false,
    ) {
        val activeAccount = accountManager?.activeAccount?.value
        val activeToken = activeAccount?.token
        val activeAccountId = activeAccount?.id?.takeIf { it.isNotBlank() }
            ?: currentUserId.takeIf { it.isNotBlank() }

        // Guard against duplicate in-flight sign-out calls for the exact same account.
        if (scope != null && !activeAccountId.isNullOrBlank() && signingOutAccountId == activeAccountId) {
            return
        }

        // Immediately dismiss chrome & clear WebView session data on user confirmation.
        isUserDropdownOpen = false
        isMobileNavDrawerOpen = false
        isSignOutConfirmOpen = false
        if (context != null) {
            SessionCleanupUtils.clearWebViewSessionData()
        }

        fun finalizeSignOutTransition(clearSnapshotsSync: Boolean) {
            val currentActiveId = accountManager?.activeAccount?.value?.id
            val differentSignInOccurred = !activeAccountId.isNullOrBlank() &&
                !currentActiveId.isNullOrBlank() &&
                currentActiveId != activeAccountId

            if (differentSignInOccurred) {
                // Another sign-in or account switch occurred while token revocation was in flight.
                // Remove only the signed-out account's revoked entry without clobbering the new session.
                accountManager?.removeAccount(
                    id = activeAccountId,
                    clearSnapshots = clearSnapshotsSync,
                    clearScopedPreferences = removeAccountFromDevice,
                    switchToAccountId = null,
                )
                offlineActionQueue?.refreshPendingCount()
                return
            }

            // Re-evaluate remaining saved accounts right before switching so mid-flight changes are respected.
            val nextAccount = accountManager?.getAllAccounts()
                ?.firstOrNull { it.id != activeAccountId && it.token.isNotBlank() }

            clearUserMutationCaches()

            val switchedAccount = if (!activeAccountId.isNullOrBlank() && accountManager != null) {
                accountManager.removeAccount(
                    id = activeAccountId,
                    clearSnapshots = clearSnapshotsSync,
                    clearScopedPreferences = removeAccountFromDevice,
                    switchToAccountId = nextAccount?.id,
                ) ?: if (nextAccount != null) {
                    accountManager.switchAccount(nextAccount.id)
                    accountManager.activeAccount.value?.takeIf { it.id == nextAccount.id && it.token.isNotBlank() }
                } else {
                    null
                }
            } else if (nextAccount != null) {
                accountManager.switchAccount(nextAccount.id)
                accountManager.activeAccount.value?.takeIf { it.id == nextAccount.id && it.token.isNotBlank() }
            } else {
                accountManager?.logout(clearSnapshots = clearSnapshotsSync)
                null
            }

            if (switchedAccount != null) {
                hydrateSessionFromAccount(switchedAccount, context = context)
                if (context != null) {
                    EpisodeReminderScheduler.syncPeriodicSchedule(
                        context,
                        enabled = episodeReminderNotificationsEnabled,
                    )
                    if (episodeReminderNotificationsEnabled) {
                        EpisodeReminderScheduler.triggerImmediateSync(context)
                    }
                    WidgetSyncBridge.triggerImmediateWidgetRefresh(context)
                }
                navigate("/")
                if (scope != null) {
                    scope.launch {
                        syncAuthenticatedUserFromKit()
                    }
                }
            } else {
                clearLocalSessionState()
                settingsManager?.setActiveScope(SettingsManager.GUEST_SCOPE)
                reloadPreferencesFromSettings(context = context)
                WidgetSyncBridge.onRemindersLoaded(
                    shows = emptyList(),
                    isAuthenticated = false,
                    contextOverride = context,
                )
                if (removeAccountFromDevice) {
                    settingsManager?.removeRootKey(SearchViewModel.RECENT_SEARCHES_KEY)
                }
                if (context != null) {
                    EpisodeReminderScheduler.cancelAllEpisodeReminders(context)
                }
                offlineActionQueue?.refreshPendingCount()
                resetNavigationForSessionChange()
                navigate("/")
            }
        }

        val tokenIdToRevoke = activeToken?.let { SessionCleanupUtils.extractAccessTokenId(it) }
        if (scope != null) {
            signingOutAccountId = activeAccountId
            scope.launch {
                try {
                    if (!tokenIdToRevoke.isNullOrBlank()) {
                        kurozoraKit?.user()?.deleteAccessToken(tokenIdToRevoke)
                    }
                } catch (_: Throwable) {
                    // Best-effort server token revocation; always proceed with local cleanup.
                } finally {
                    if (signingOutAccountId == activeAccountId) {
                        signingOutAccountId = null
                    }
                    if (!activeAccountId.isNullOrBlank()) {
                        localSnapshotCache?.clearScope(activeAccountId)
                    }
                    // Snapshots were already cleared asynchronously on Dispatchers.IO above;
                    // avoid running a duplicate synchronous clearScopeSync on the Main thread.
                    finalizeSignOutTransition(clearSnapshotsSync = false)
                }
            }
        } else {
            if (!activeAccountId.isNullOrBlank()) {
                localSnapshotCache?.clearScopeSync(activeAccountId)
            }
            finalizeSignOutTransition(clearSnapshotsSync = false)
        }
    }

    fun completeAccountDeletion(
        deletedAccountId: String?,
        context: Context? = null,
    ) {
        val activeIdBeforeSignOut = accountManager?.activeAccount?.value?.id?.takeIf { it.isNotBlank() }
            ?: currentUserId.takeIf { it.isNotBlank() }
        val targetId = deletedAccountId?.trim()?.takeIf { it.isNotEmpty() }
            ?: activeIdBeforeSignOut

        if (activeIdBeforeSignOut != null && (targetId == null || targetId == activeIdBeforeSignOut)) {
            signOut(context = context, removeAccountFromDevice = true)
            return
        }

        // Active account was already cleared (or deleting a non-active account):
        // remove targetId cleanly without unexpectedly switching sessions.
        if (!targetId.isNullOrBlank()) {
            if (scope != null) {
                accountManager?.removeAccount(targetId, clearSnapshots = false, clearScopedPreferences = true)
                scope.launch { localSnapshotCache?.clearScope(targetId) }
            } else {
                accountManager?.removeAccount(targetId, clearSnapshots = true, clearScopedPreferences = true)
            }
            offlineActionQueue?.refreshPendingCount()
        }
        if (activeIdBeforeSignOut == null) {
            clearLocalSessionState()
            settingsManager?.setActiveScope(SettingsManager.GUEST_SCOPE)
            reloadPreferencesFromSettings(context = context)
            WidgetSyncBridge.onRemindersLoaded(
                shows = emptyList(),
                isAuthenticated = false,
                contextOverride = context,
            )
            if (accountManager?.getAllAccounts().orEmpty().isEmpty()) {
                settingsManager?.removeRootKey(SearchViewModel.RECENT_SEARCHES_KEY)
            }
            if (context != null) {
                EpisodeReminderScheduler.cancelAllEpisodeReminders(context)
                SessionCleanupUtils.clearWebViewSessionData()
            }
            resetNavigationForSessionChange()
            navigate("/")
        }
    }

    fun requireAuth(actionLabel: String): Boolean {
        if (isAuthenticated || isMockKitMode || kurozoraKit == null) return true
        presentAlert(
            title = strings.get(R.string.auth_sign_in_required),
            message = strings.get(R.string.auth_sign_in_cta),
        )
        navigate("/sign-in")
        return false
    }

    /**
     * Local-only profile sync used after a screen/ViewModel already executed the single
     * `updateMyProfile(...)` SDK request (prevents duplicate network calls).
     */
    fun syncLocalProfileInfo(displayName: String, bio: String) {
        val cleanName = displayName.trim()
        val cleanBio = bio.trim()
        if (cleanName.isNotBlank()) {
            currentUserDisplayName = cleanName
        }
        currentUserBio = cleanBio
    }

    /**
     * Synchronizes a freshly updated [User] (from Edit Profile or Settings media/profile updates)
     * across reactive [KurozoraAppState] properties and [AccountManager] persistence so Profile
     * and Settings screens immediately reflect changes without waiting for a network round-trip.
     */
    fun syncUpdatedUserProfile(updatedUser: User) {
        currentUser = updatedUser
        currentUserId = updatedUser.id
        currentUserHandle = updatedUser.attributes.slug.ifBlank { updatedUser.attributes.username }
        currentUserDisplayName = updatedUser.attributes.username.ifBlank { currentUserDisplayName }
        if (!updatedUser.attributes.email.isNullOrBlank()) {
            currentUserEmail = updatedUser.attributes.email.orEmpty()
        }
        currentUserBio = updatedUser.attributes.biography.orEmpty()
        val currentAuthToken = accountManager?.activeAccount?.value?.token
        if (accountManager != null &&
            (accountManager.activeAccount.value?.id == updatedUser.id || !currentAuthToken.isNullOrBlank())
        ) {
            accountManager.updateCurrentUser(updatedUser, currentAuthToken)
        }
    }

    /**
     * Fetches a fresh `GET /v1/me` payload and syncs reactive user state + [AccountManager].
     * Used after security/profile mutations and `ON_RESUME` after web email/family confirmations.
     */
    suspend fun refreshCurrentUserProfile(): User? {
        val kit = kurozoraKit ?: return null
        if (!isAuthenticated || !hasActiveSessionToken()) return null
        val expectedAccountId = accountManager?.activeAccount?.value?.id ?: currentUserId
        return when (val res = kit.user().getMyProfile()) {
            is Result.Success -> {
                val stillActiveId = accountManager?.activeAccount?.value?.id ?: currentUserId
                if (!isAuthenticated || (expectedAccountId.isNotBlank() && stillActiveId != expectedAccountId)) {
                    return null
                }
                res.data.data.firstOrNull()?.also { user ->
                    syncUpdatedUserProfile(user)
                }
            }
            is Result.Error -> null
        }
    }

    fun updateProfileInfo(displayName: String, bio: String) {
        syncLocalProfileInfo(displayName, bio)
        val cleanName = displayName.trim()
        val cleanBio = bio.trim()
        if (!hasActiveSessionToken()) return
        scope?.launch {
            kurozoraKit?.user()?.updateMyProfile(
                UserUpdate(
                    nickname = cleanName.ifBlank { null },
                    biography = cleanBio,
                )
            )
        }
    }

    fun getLibraryStatus(kind: KKLibrary.Kind, itemId: String, fallback: KKLibrary.Status? = null): KKLibrary.Status {
        if (!isAuthenticated && !isMockKitMode && kurozoraKit != null) return KKLibrary.Status.NONE
        return localLibrary["${kind.value}:$itemId"] ?: fallback ?: KKLibrary.Status.NONE
    }

    fun seedLibraryStatus(kind: KKLibrary.Kind, itemId: String, status: KKLibrary.Status?) {
        if (status != null && status != KKLibrary.Status.NONE) {
            localLibrary.putIfAbsent("${kind.value}:$itemId", status)
        }
    }

    /**
     * Local-only library cache sync used by screens whose ViewModel already performed the single SDK mutation
     * (prevents duplicate network requests).
     *
     * Always stores [status] explicitly (including [KKLibrary.Status.NONE] as a tombstone) so removed
     * entries never revert to stale `attributes.library?.status` payloads.
     */
    fun syncLocalLibraryStatus(kind: KKLibrary.Kind, itemId: String, status: KKLibrary.Status) {
        localLibrary["${kind.value}:$itemId"] = status
    }

    fun setLibraryStatus(kind: KKLibrary.Kind, itemId: String, status: KKLibrary.Status) {
        if (!requireAuth("update your library")) return
        syncLocalLibraryStatus(kind, itemId, status)
        if (!hasActiveSessionToken()) return
        scope?.launch {
            userActionHandler?.updateLibraryStatus(
                itemId = itemId,
                newStatus = status,
                kind = kind,
            )
        }
    }

    fun isReminded(itemId: String, fallback: Boolean = false): Boolean {
        if (!isAuthenticated && !isMockKitMode && kurozoraKit != null) return false
        return remindedIds[itemId] ?: fallback
    }

    fun syncLocalReminder(itemId: String, reminded: Boolean) {
        remindedIds[itemId] = reminded
    }

    fun toggleReminder(itemId: String, kind: KKLibrary.Kind = KKLibrary.Kind.SHOWS): Boolean {
        if (!requireAuth("manage reminders")) return false
        val next = !(remindedIds[itemId] == true)
        remindedIds[itemId] = next
        if (hasActiveSessionToken()) {
            scope?.launch {
                val res = userActionHandler?.updateReminder(itemId, kind, next)
                if (res !is Result.Error) {
                    EpisodeReminderScheduler.triggerImmediateSyncIfEnabledFromKoin()
                }
            }
        }
        return next
    }

    fun isFavorited(itemId: String, fallback: Boolean = false): Boolean {
        if (!isAuthenticated && !isMockKitMode && kurozoraKit != null) return false
        return favoritedIds[itemId] ?: fallback
    }

    fun syncLocalFavorite(itemId: String, favorited: Boolean) {
        favoritedIds[itemId] = favorited
    }

    fun toggleFavorite(itemId: String, kind: KKLibrary.Kind = KKLibrary.Kind.SHOWS): Boolean {
        if (!requireAuth("manage favorites")) return false
        val next = !(favoritedIds[itemId] == true)
        favoritedIds[itemId] = next
        if (hasActiveSessionToken()) {
            scope?.launch {
                userActionHandler?.updateFavorite(itemId, kind, next)
            }
        }
        return next
    }

    fun toggleEpisodeWatched(episodeId: String): Boolean {
        if (!requireAuth("mark episodes as watched")) return false
        val next = !(watchedEpisodes[episodeId] == true)
        watchedEpisodes[episodeId] = next
        if (hasActiveSessionToken()) {
            scope?.launch {
                userActionHandler?.toggleEpisodeWatched(episodeId, desiredWatched = next)
            }
        }
        return next
    }

    fun reviewTargetKey(kind: KKLibrary.Kind, targetId: String): String =
        "${kind.name.lowercase()}:$targetId"

    fun reviewTargetKey(targetKind: String, targetId: String): String {
        val normalized = when (targetKind.lowercase()) {
            "anime", "show", "shows" -> KKLibrary.Kind.SHOWS.name.lowercase()
            "manga", "literature", "literatures" -> KKLibrary.Kind.LITERATURES.name.lowercase()
            "game", "games" -> KKLibrary.Kind.GAMES.name.lowercase()
            else -> targetKind.lowercase()
        }
        return "$normalized:$targetId"
    }

    fun getSubmittedReviewsFor(kind: KKLibrary.Kind, targetId: String): List<Review> =
        submittedReviewsByTarget[reviewTargetKey(kind, targetId)].orEmpty()

    fun getSubmittedReviewsFor(targetKind: String, targetId: String): List<Review> =
        submittedReviewsByTarget[reviewTargetKey(targetKind, targetId)].orEmpty()

    fun getPrivateNoteFor(kind: KKLibrary.Kind, targetId: String): String =
        privateNotesByTarget[reviewTargetKey(kind, targetId)].orEmpty()

    fun getPrivateNoteFor(targetKind: String, targetId: String): String =
        privateNotesByTarget[reviewTargetKey(targetKind, targetId)].orEmpty()

    fun removeSubmittedReview(kind: KKLibrary.Kind, targetId: String, reviewId: String) {
        val key = reviewTargetKey(kind, targetId)
        val remaining = submittedReviewsByTarget[key].orEmpty().filterNot { it.id == reviewId }
        if (remaining.isEmpty()) submittedReviewsByTarget.remove(key)
        else submittedReviewsByTarget[key] = remaining
    }

    fun removeSubmittedReview(targetKind: String, targetId: String, reviewId: String) {
        val key = reviewTargetKey(targetKind, targetId)
        val remaining = submittedReviewsByTarget[key].orEmpty().filterNot { it.id == reviewId }
        if (remaining.isEmpty()) submittedReviewsByTarget.remove(key)
        else submittedReviewsByTarget[key] = remaining
    }

    suspend fun submitReviewAsync(
        targetId: String,
        targetKind: String,
        score: Double,
        reviewText: String,
        recommendation: String,
        hasSpoiler: Boolean,
        privateNotes: String = "",
        categoryScores: List<RatingCategoryScoreInput>? = null,
    ): String? {
        val recEnum = recommendation.toKitRecommendation()
        val desc = reviewText.trim().ifBlank { null }
        val key = reviewTargetKey(targetKind, targetId)
        val detailedScores = categoryScores?.takeIf { it.isNotEmpty() && RatingStyleSupport.supportsDetailedReview(targetKind) }

        val kit = kurozoraKit
        if (kit != null) {
            if (!hasActiveSessionToken()) {
                return "Please sign in to submit a review."
            }
            // A detailed review lets the API derive the overall rating from the weighted category scores.
            val apiResult = rateTarget(
                kit = kit,
                targetKind = targetKind,
                targetId = targetId,
                rating = if (detailedScores != null) 0.0 else score,
                review = desc,
                recommendation = recEnum,
                isSpoiler = hasSpoiler,
                categoryScores = detailedScores,
            )
            if (apiResult is Result.Error) {
                return ErrorMessageProvider.getMessage(apiResult.error)
            }
        }

        val cleanNotes = privateNotes.trim()
        if (cleanNotes.isNotBlank()) {
            privateNotesByTarget[key] = cleanNotes
        } else {
            privateNotesByTarget.remove(key)
        }

        val existing = submittedReviewsByTarget[key].orEmpty()
        val localReviewId = existing.firstOrNull()?.id ?: "rev-local-$key"
        val localReview = Review(
            id = localReviewId,
            type = "reviews",
            href = "",
            attributes = Review.Attributes(
                score = score,
                description = desc ?: "Rated $score out of 5 stars.",
                isSpoiler = hasSpoiler,
                recommendation = recEnum,
                helpfulCount = existing.firstOrNull()?.attributes?.helpfulCount ?: 0,
                unhelpfulCount = existing.firstOrNull()?.attributes?.unhelpfulCount ?: 0,
            ),
            relationships = currentUser?.let {
                Review.Relationships(users = UserResponse(listOf(it), next = null))
            }
        )
        submittedReviewsByTarget[key] = listOf(localReview) + existing.filterNot { it.id == localReviewId }
        return null
    }

    private suspend fun rateTarget(
        kit: KurozoraKit,
        targetKind: String,
        targetId: String,
        rating: Double,
        review: String? = null,
        recommendation: ReviewRecommendation? = null,
        isSpoiler: Boolean? = null,
        categoryScores: List<RatingCategoryScoreInput>? = null,
    ): Result<Unit> = when (RatingStyleSupport.reviewKindFor(targetKind)) {
        ReviewKind.manga -> kit.literature().rateLiterature(targetId, rating, review, recommendation, isSpoiler, categoryScores)
        ReviewKind.game -> kit.game().rateGame(targetId, rating, review, recommendation, isSpoiler, categoryScores)
        ReviewKind.episode -> kit.episode().rateEpisode(targetId, rating, review, recommendation, isSpoiler)
        ReviewKind.song -> kit.song().rateSong(targetId, rating, review, recommendation, isSpoiler)
        ReviewKind.character -> kit.character().rateCharacter(targetId, rating, review, recommendation, isSpoiler)
        ReviewKind.person -> kit.people().ratePerson(targetId, rating, review, recommendation, isSpoiler)
        ReviewKind.studio -> kit.studio().rateStudio(targetId, rating, review, recommendation, isSpoiler)
        else -> kit.show().rateShow(targetId, rating, review, recommendation, isSpoiler, categoryScores)
    }

    /**
     * Loads the rating categories of a detailed review, including the user's saved per-category scores.
     * Returns the categories, or an error message.
     */
    suspend fun loadRatingCategoriesAsync(targetKind: String, targetId: String): Pair<List<RatingCategory>, String?> {
        val kind = RatingStyleSupport.reviewKindFor(targetKind) ?: return emptyList<RatingCategory>() to null
        val kit = kurozoraKit ?: return emptyList<RatingCategory>() to null
        return when (val res = kit.review().getRatingCategories(kind, targetId)) {
            is Result.Success -> res.data.data.sortedBy { it.attributes.displayOrder } to null
            is Result.Error -> emptyList<RatingCategory>() to ErrorMessageProvider.getMessage(res.error)
        }
    }

    /**
     * Saves a Quick Reaction: a score-only rating that keeps any written review (`QuickReactionRating::rate`).
     * Returns an error message, or `null` on success.
     */
    suspend fun quickRateAsync(targetKind: String, targetId: String, reaction: EmojiScore): String? {
        val score = reaction.score
        val kit = kurozoraKit
        if (kit != null) {
            if (!hasActiveSessionToken()) return "Please sign in to rate."
            val res = rateTarget(kit, targetKind, targetId, rating = score)
            if (res is Result.Error) return ErrorMessageProvider.getMessage(res.error)
        }
        val key = reviewTargetKey(targetKind, targetId)
        val existing = submittedReviewsByTarget[key].orEmpty()
        existing.firstOrNull()?.let { own ->
            val updated = own.copy(attributes = own.attributes.copy(score = score))
            submittedReviewsByTarget[key] = listOf(updated) + existing.drop(1)
        }
        return null
    }

    /**
     * Removes the user's rating of a target, which also deletes its review (`DELETE /{kind}/{id}/rate`).
     * Returns an error message, or `null` on success.
     */
    suspend fun deleteOwnRatingAsync(targetKind: String, targetId: String): String? {
        val kit = kurozoraKit
        if (kit != null) {
            if (!hasActiveSessionToken()) return "Please sign in to rate."
            val res = when (RatingStyleSupport.reviewKindFor(targetKind)) {
                ReviewKind.manga -> kit.literature().deleteLiteratureRating(targetId)
                ReviewKind.game -> kit.game().deleteGameRating(targetId)
                ReviewKind.episode -> kit.episode().deleteEpisodeRating(targetId)
                ReviewKind.song -> kit.song().deleteSongRating(targetId)
                ReviewKind.character -> kit.character().deleteCharacterRating(targetId)
                ReviewKind.person -> kit.people().deletePersonRating(targetId)
                ReviewKind.studio -> kit.studio().deleteStudioRating(targetId)
                else -> kit.show().deleteShowRating(targetId)
            }
            if (res is Result.Error) return ErrorMessageProvider.getMessage(res.error)
        }
        submittedReviewsByTarget.remove(reviewTargetKey(targetKind, targetId))
        return null
    }

    fun submitReview(
        targetId: String,
        targetKind: String,
        score: Double,
        reviewText: String,
        recommendation: String,
        hasSpoiler: Boolean,
        privateNotes: String = "",
    ) {
        val kit = kurozoraKit
        if (kit != null && scope != null) {
            scope.launch {
                val err = submitReviewAsync(targetId, targetKind, score, reviewText, recommendation, hasSpoiler, privateNotes)
                if (err != null) {
                    presentAlert("Review Failed", err)
                }
            }
        } else {
            // Pure local unit test mode without KurozoraKit
            val recEnum = recommendation.toKitRecommendation()
            val desc = reviewText.trim().ifBlank { null }
            val key = reviewTargetKey(targetKind, targetId)
            val existing = submittedReviewsByTarget[key].orEmpty()
            val localReviewId = existing.firstOrNull()?.id ?: "rev-local-$key"
            val localReview = Review(
                id = localReviewId,
                type = "reviews",
                href = "",
                attributes = Review.Attributes(
                    score = score,
                    description = desc ?: "Rated $score out of 5 stars.",
                    isSpoiler = hasSpoiler,
                    recommendation = recEnum,
                    helpfulCount = 0,
                    unhelpfulCount = 0,
                ),
                relationships = currentUser?.let {
                    Review.Relationships(users = UserResponse(listOf(it), next = null))
                }
            )
            submittedReviewsByTarget[key] = listOf(localReview) + existing.filterNot { it.id == localReviewId }
            val cleanNotes = privateNotes.trim()
            if (cleanNotes.isNotBlank()) privateNotesByTarget[key] = cleanNotes
        }
    }

    suspend fun reportReviewAsync(
        reviewId: String,
        reason: String,
        details: String? = null,
    ): String? {
        val cleanDetails = details?.trim()?.ifBlank { null }
        val kit = kurozoraKit
        if (kit != null) {
            if (!hasActiveSessionToken()) {
                return "Please sign in to report a review."
            }
            val result = kit.review().reportReview(
                reviewId = reviewId,
                reason = reason.toKitReportReason(),
                details = cleanDetails,
            )
            if (result is Result.Error) {
                if (handleAccountTimedOutError(result.error)) {
                    return ErrorMessageProvider.getDetailedMessage(result.error)
                }
                return ErrorMessageProvider.getDetailedMessage(result.error)
            }
        }
        reportedReviewIds[reviewId] = reason
        presentAlert(
            title = strings.get(R.string.report_submitted_title),
            message = strings.get(R.string.review_report_submitted_message),
        )
        return null
    }

    /**
     * Toggles a review's Community Pick (`is_elevated`) flag for moderators (`can:moderate`).
     * Handles HTTP `423` timeouts cleanly via [handleAccountTimedOutError].
     */
    suspend fun toggleElevateReviewAsync(reviewId: String): String? {
        val kit = kurozoraKit ?: return "Not connected."
        if (!isModerator) return "You do not have permission to perform this action."
        return when (val result = kit.review().elevateReview(reviewId)) {
            is Result.Success -> null
            is Result.Error -> {
                handleAccountTimedOutError(result.error)
                ErrorMessageProvider.getDetailedMessage(result.error)
            }
        }
    }

    /**
     * Loads a user profile by ID and opens [IssueTimeoutSheet] if the target can be timed out.
     */
    fun openIssueTimeoutForUserId(userId: String) {
        val cleanId = userId.trim()
        val kit = kurozoraKit ?: return
        val coroutineScope = scope ?: return
        if (!isModerator || cleanId.isBlank() || cleanId == currentUserId) return
        coroutineScope.launch {
            when (val res = kit.auth().getUserProfile(cleanId)) {
                is Result.Success -> {
                    val user = res.data.data.firstOrNull()
                    if (user != null && app.kurozora.ui.screens.moderation.canIssueTimeoutAgainst(currentUser, user)) {
                        activeIssueTimeoutTarget = user
                    } else {
                        navigate("/staff/users/$cleanId/moderation")
                    }
                }
                is Result.Error -> {
                    presentAlert("Moderation", ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }

    fun reportReview(reviewId: String, reason: String, details: String? = null) {
        val cleanDetails = details?.trim()?.ifBlank { null }
        val kit = kurozoraKit
        if (kit != null && scope != null) {
            scope.launch {
                val err = reportReviewAsync(reviewId, reason, cleanDetails)
                if (err != null) {
                    presentAlert("Report Failed", err)
                }
            }
        } else {
            reportedReviewIds[reviewId] = reason
            presentAlert(
                title = strings.get(R.string.report_submitted_title),
                message = strings.get(R.string.review_report_submitted_message),
            )
        }
    }

    /**
     * Fetches live search suggestions from KurozoraKit's `getSearchSuggestions` endpoint.
     *
     * Note: Kurozora's `/v1/search/suggestions` endpoint expects a single valid type (defaulting to
     * [KKSearchType.shows]); passing all 9 types together yields an empty/validation response.
     */
    suspend fun fetchSearchSuggestions(
        query: String,
        scope: KKSearchScope = KKSearchScope.kurozora,
        types: List<KKSearchType> = listOf(KKSearchType.shows),
    ): List<String> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        if (scope == KKSearchScope.library && (!isAuthenticated || !hasActiveSessionToken())) return emptyList()
        val kit = kurozoraKit ?: return emptyList()
        val primaryTypes = types.ifEmpty { listOf(KKSearchType.shows) }
        val primary = when (val res = kit.search().getSearchSuggestions(scope, primaryTypes, clean)) {
            is Result.Success -> res.data.data.filter { it.isNotBlank() }.distinct().take(10)
            is Result.Error -> emptyList()
        }
        if (primary.isNotEmpty() || primaryTypes == listOf(KKSearchType.shows)) return primary
        return when (val fallback = kit.search().getSearchSuggestions(scope, listOf(KKSearchType.shows), clean)) {
            is Result.Success -> fallback.data.data.filter { it.isNotBlank() }.distinct().take(10)
            is Result.Error -> emptyList()
        }
    }

    /**
     * Navigates to `/search?q=<encoded>` cleanly, closing the search overlay.
     */
    fun navigateToSearch(rawQuery: String) {
        val clean = rawQuery.trim()
        globalSearchQuery = clean
        if (clean.isEmpty()) {
            navigate("/search")
        } else {
            val encoded = runCatching { URLEncoder.encode(clean, "UTF-8") }.getOrDefault(clean)
            navigate("/search?q=$encoded")
        }
    }

    /**
     * Polymorphic entity navigation directly from SDK models (matching `kurozora-android`'s `navigateToItemDetail`).
     */
    fun navigateToEntity(item: Any) {
        when (item) {
            is Show -> navigate("/anime/${item.id}")
            is RelatedShow -> navigate("/anime/${item.show.id}")
            is Literature -> navigate("/manga/${item.id}")
            is RelatedLiterature -> navigate("/manga/${item.literature.id}")
            is Game -> navigate("/games/${item.id}")
            is RelatedGame -> navigate("/games/${item.game.id}")
            is Character -> navigate("/characters/${item.id}")
            is Person -> navigate("/people/${item.id}")
            is Studio -> navigate("/studios/${item.id}")
            is Season -> navigate("/seasons/${item.id}/episodes")
            is Episode -> navigate("/episodes/${item.id}")
            is Song -> navigate("/songs/${item.id}")
            is ShowSong -> navigate("/songs/${item.song.id}")
            is Genre -> navigate("/genres/${item.id}")
            is Theme -> navigate("/themes/${item.id}")
            is User -> navigate("/profile/${item.id}")
            is Recap -> navigate("/recap")
        }
    }

    private fun resolveTargetRoute(normalized: String): String? = when (normalized) {
        "/me" -> {
            if (isAuthenticated && currentUserId.isNotBlank()) {
                "/profile/$currentUserId"
            } else {
                presentAuthGateAlert(normalized)
                "/sign-in"
            }
        }
        "/library" -> {
            val defaultKind = settingsManager?.getDefaultLibraryKind() ?: KKLibrary.Kind.SHOWS
            val kindSegment = when (defaultKind) {
                KKLibrary.Kind.SHOWS -> "anime"
                KKLibrary.Kind.LITERATURES -> "manga"
                KKLibrary.Kind.GAMES -> "games"
            }
            val guestRoute = when (defaultKind) {
                KKLibrary.Kind.SHOWS -> "/animelist"
                KKLibrary.Kind.LITERATURES -> "/mangalist"
                KKLibrary.Kind.GAMES -> "/gamelist"
            }
            if (isAuthenticated && currentUserId.isNotBlank()) "/profile/$currentUserId/$kindSegment" else guestRoute
        }
        "/animelist" -> {
            if (isAuthenticated && currentUserId.isNotBlank()) "/profile/$currentUserId/anime" else "/animelist"
        }
        "/mangalist" -> {
            if (isAuthenticated && currentUserId.isNotBlank()) "/profile/$currentUserId/manga" else "/mangalist"
        }
        "/gamelist" -> {
            if (isAuthenticated && currentUserId.isNotBlank()) "/profile/$currentUserId/games" else "/gamelist"
        }
        "/profile/edit", "/me/edit", "/settings/edit-profile" -> {
            if (isAuthenticated) {
                "/settings/account"
            } else {
                presentAuthGateAlert(normalized)
                "/sign-in"
            }
        }
        "/profile/settings/sessions", "/settings/sessions", "/profile/settings/blocked", "/settings/blocked", "/account/timeout", "/notifications", "/recap", "/explore/recap", "/sign-up/child", "/kotodama/daily", "/kotodama/archive", "/kotodama/me/stats", "/kotodama/stats" -> {
            if (isAuthenticated) {
                normalized
            } else {
                presentAuthGateAlert(normalized)
                "/sign-in"
            }
        }
        else -> if (isAuthProtectedContributionRoute(normalized) || isAuthProtectedAccountSettingsRoute(normalized)) {
            if (isAuthenticated) {
                normalized
            } else {
                presentAuthGateAlert(normalized)
                "/sign-in"
            }
        } else {
            normalized
        }
    }

    private fun isAuthProtectedAccountSettingsRoute(normalizedPath: String): Boolean {
        val clean = normalizedPath.substringBefore("?").trimEnd('/')
        return clean == "/settings/account" ||
            clean.startsWith("/settings/account/") ||
            clean == "/profile/settings/account" ||
            clean.startsWith("/profile/settings/account/")
    }

    private fun isAuthProtectedContributionRoute(normalizedPath: String): Boolean {
        val clean = normalizedPath.substringBefore("?").trimEnd('/')
        if (clean == "/contributions" || clean == "/profile/contributions" ||
            clean == "/contributions/review" || clean.startsWith("/contributions/new/") ||
            clean.startsWith("/staff/")
        ) {
            return true
        }
        return clean.endsWith("/edit") ||
            clean.endsWith("/history") ||
            clean.endsWith("/locks") ||
            clean.endsWith("/refresh") ||
            clean.endsWith("/merge") ||
            clean.endsWith("/seasons/new") ||
            clean.endsWith("/episodes/new") ||
            clean.endsWith("/episodes/tools") ||
            clean.endsWith("/episodes/renumber")
    }

    fun navigate(route: String) {
        val normalized = normalizeRoute(route)
        isMobileNavDrawerOpen = false
        isSearchOverlayOpen = false
        isUserDropdownOpen = false
        isPlayerContextMenuOpen = false
        activePlayerSubmenu = null

        val resolvedRoute = resolveTargetRoute(normalized) ?: return
        if (resolvedRoute == currentRoute) return

        lastNavigationDirection = NavigationDirection.FORWARD
        val top = entryStack.lastOrNull()
        val newCanonicalKey = canonicalTransitionKey(resolvedRoute)
        if (top != null && canonicalTransitionKey(top.route) == newCanonicalKey) {
            entryStack[entryStack.lastIndex] = top.copy(route = resolvedRoute)
        } else {
            entryStack.add(
                NavBackStackEntry(
                    id = "entry:$sessionEpoch:${nextEntrySeq++}:$newCanonicalKey",
                    route = resolvedRoute,
                )
            )
        }
        syncCurrentEntry()
    }

    /**
     * Switches between top-level navigation destinations (BottomBar / NavigationRail):
     * - No-op if [route] is already active for [currentRoute].
     * - Sets [lastNavigationDirection] to [NavigationDirection.TAB_SWITCH].
     * - Anchors the root back-stack to `"/"` using deterministic per-session tab IDs so switching
     *   tabs preserves each tab's `SaveableStateHolder` scroll state, while pressing Back from
     *   Schedule/Library/Feed/Search returns cleanly to Explore `"/"`.
     */
    fun navigateTopLevel(route: String) {
        val normalized = normalizeRoute(route)
        if (isRouteActive(currentRoute, normalized, currentUserId)) {
            isMobileNavDrawerOpen = false
            isSearchOverlayOpen = false
            isUserDropdownOpen = false
            return
        }
        isMobileNavDrawerOpen = false
        isSearchOverlayOpen = false
        isUserDropdownOpen = false
        isPlayerContextMenuOpen = false
        activePlayerSubmenu = null

        val resolvedRoute = resolveTargetRoute(normalized) ?: return

        lastNavigationDirection = NavigationDirection.TAB_SWITCH
        val targetTab = resolveTopLevelTabName(normalized, resolvedRoute)
        entryStack.clear()
        entryStack.add(NavBackStackEntry(id = tabId("explore"), route = "/"))
        if (resolvedRoute != "/") {
            val targetId = if (targetTab != null && targetTab != "explore") {
                tabId(targetTab)
            } else {
                "entry:$sessionEpoch:${nextEntrySeq++}:${canonicalTransitionKey(resolvedRoute)}"
            }
            entryStack.add(NavBackStackEntry(id = targetId, route = resolvedRoute))
        }
        syncCurrentEntry()
    }

    /**
     * Replaces the current top entry on the history stack (used by redirect routes like `/random/{type}`
     * so navigating Back skips the redirect screen).
     */
    fun navigateReplacingCurrent(route: String) {
        if (entryStack.size > 1) {
            entryStack.removeAt(entryStack.lastIndex)
            syncCurrentEntry()
        }
        navigate(route)
    }

    private fun presentAuthGateAlert(route: String) {
        presentAlert(
            title = strings.get(R.string.auth_sign_in_required),
            message = strings.get(R.string.auth_sign_in_cta),
        )
    }

    fun navigateBack(): Boolean {
        if (activeIssueTimeoutTarget != null) {
            activeIssueTimeoutTarget = null
            return true
        }
        if (activeTimeoutDetailsTarget != null) {
            activeTimeoutDetailsTarget = null
            return true
        }
        if (activeMediaLightbox != null) {
            activeMediaLightbox = null
            return true
        }
        if (isLyricsOverlayOpen) {
            isLyricsOverlayOpen = false
            _isFullscreenVideoMode = false
            isYoutubeVideoPlaying = false
            return true
        }
        if (isSearchOverlayOpen) {
            isSearchOverlayOpen = false
            return true
        }
        if (isMobileNavDrawerOpen) {
            isMobileNavDrawerOpen = false
            return true
        }
        if (entryStack.size > 1) {
            entryStack.removeAt(entryStack.lastIndex)
            lastNavigationDirection = NavigationDirection.BACK
            syncCurrentEntry()
            return true
        }
        return false
    }

    fun canNavigateBack(): Boolean = entryStack.size > 1

    fun navigationHistorySnapshot(): List<String> = entryStack.map { it.route }

    /**
     * Restores the active route and back-stack after Android Process Death while preserving
     * `"/"` as the root anchor and stripping consecutive duplicate entries.
     */
    fun restoreNavigationState(route: String, history: List<String>) {
        val normalizedRoute = normalizeRoute(route)
        val cleanedHistory = history
            .map { normalizeRoute(it) }
            .filter { it.isNotBlank() }
            .toMutableList()
        if (cleanedHistory.isEmpty() || cleanedHistory.first() != "/") {
            cleanedHistory.add(0, "/")
        }
        if (cleanedHistory.last() != normalizedRoute) {
            cleanedHistory.add(normalizedRoute)
        }
        val deduped = mutableListOf<String>()
        for (entry in cleanedHistory) {
            if (deduped.lastOrNull() != entry) {
                deduped.add(entry)
            }
        }
        entryStack.clear()
        deduped.forEachIndexed { index, r ->
            val id = when {
                index == 0 && r == "/" -> tabId("explore")
                index == 1 -> {
                    val tabName = resolveTopLevelTabName(r, r)
                    if (tabName != null && tabName != "explore") tabId(tabName)
                    else "entry:$sessionEpoch:${nextEntrySeq++}:${canonicalTransitionKey(r)}"
                }
                else -> "entry:$sessionEpoch:${nextEntrySeq++}:${canonicalTransitionKey(r)}"
            }
            entryStack.add(NavBackStackEntry(id = id, route = r))
        }
        lastNavigationDirection = NavigationDirection.FORWARD
        syncCurrentEntry()
    }

    private fun normalizeRoute(raw: String): String {
        val stripped = raw.removePrefix("https://kurozora.app").trim()
        return if (stripped.isEmpty()) "/" else if (!stripped.startsWith("/")) "/$stripped" else stripped
    }

    // Song playback helper using SDK Song & SongLyric directly
    fun syncAudioPlaybackState(audioState: AudioPlaybackState) {
        if (audioState.activeSong != null) {
            hasManagedAudioSession = true
            nowPlayingSong = audioState.activeSong
            isSongBuffering = audioState.isLoading
            isSongPlaying = audioState.isPlaying
            playbackPositionMs = audioState.positionMs
            playbackDurationMs = audioState.durationMs
            previewSourceLabel = audioState.previewSourceLabel
            songPlaybackError = audioState.errorMessage
        } else if (hasManagedAudioSession) {
            hasManagedAudioSession = false
            nowPlayingSong = null
            isSongBuffering = false
            isSongPlaying = false
            playbackPositionMs = 0L
            playbackDurationMs = 0L
            previewSourceLabel = null
            songPlaybackError = null
            isPlayerContextMenuOpen = false
            activePlayerSubmenu = null
            isLyricsOverlayOpen = false
            isLyricsOptionsMenuOpen = false
        }
    }

    fun selectLyricsTrack(index: Int) {
        if (index in nowPlayingLyricsList.indices) {
            selectedLyricsTrackIndex = index
            nowPlayingLyrics = nowPlayingLyricsList[index]
        }
    }

    fun openSyncedLyricsOverlay(song: Song, lyricsList: List<SongLyric> = emptyList()) {
        if (nowPlayingSong?.id != song.id) {
            if (songAudioPlayerManager != null && songAudioPlayerManager.state.value.activeSong != null) {
                hasManagedAudioSession = false
                songAudioPlayerManager.stop()
            }
            nowPlayingSong = song
            playbackPositionMs = 0L
            playbackDurationMs = lyricsList.firstOrNull()?.attributes?.durationMs?.toLong() ?: 0L
            isSongPlaying = false
            isSongBuffering = false
            previewSourceLabel = null
            songPlaybackError = null
            nowPlayingLyricsList = emptyList()
            selectedLyricsTrackIndex = 0
            nowPlayingLyrics = null
        }
        if (lyricsList.isNotEmpty()) {
            nowPlayingLyricsList = lyricsList
            selectedLyricsTrackIndex = 0
            nowPlayingLyrics = lyricsList.first()
            isLyricsLoading = false
        } else if (nowPlayingLyrics == null && kurozoraKit != null && scope != null) {
            isLyricsLoading = true
            scope.launch {
                val res = kurozoraKit.song().getSongLyrics(song.id)
                if (nowPlayingSong?.id == song.id) {
                    val tracks = (res as? Result.Success)?.data?.data.orEmpty()
                    nowPlayingLyricsList = tracks
                    selectedLyricsTrackIndex = 0
                    nowPlayingLyrics = tracks.firstOrNull()
                    isLyricsLoading = false
                }
            }
        }
        isLyricsOverlayOpen = true
    }

    fun handleSongPlayAction(
        song: Song,
        lyrics: SongLyric? = null,
        lyricsList: List<SongLyric> = emptyList(),
        onOpenExternalSong: ((Song, MusicStreamingService) -> Unit)? = null,
    ) {
        playOrPauseSong(
            song = song,
            lyrics = lyrics,
            lyricsList = lyricsList,
            onOpenExternalSong = onOpenExternalSong,
        )
    }

    fun playOrPauseSong(
        song: Song,
        lyrics: SongLyric? = null,
        lyricsList: List<SongLyric> = emptyList(),
        onOpenExternalSong: ((Song, MusicStreamingService) -> Unit)? = null,
    ) {
        when (musicPlaybackMode) {
            MusicPlaybackMode.OPEN_PREFERRED_SERVICE -> {
                val launcher = onOpenExternalSong ?: externalSongLauncher
                if (launcher != null) {
                    launcher(song, preferredMusicService)
                    return
                }
            }
            MusicPlaybackMode.IN_APP_YOUTUBE_VIDEO -> {
                if (!song.attributes.youtubeID.isNullOrBlank()) {
                    openSongInFullscreenVideoMode(song, lyrics, lyricsList)
                    return
                }
            }
            MusicPlaybackMode.IN_APP_PREVIEW -> Unit
        }
        playAudioPreviewDirect(song = song, lyrics = lyrics, lyricsList = lyricsList)
    }

    private fun openSongInFullscreenVideoMode(
        song: Song,
        lyrics: SongLyric? = null,
        lyricsList: List<SongLyric> = emptyList(),
    ) {
        val resolvedList = when {
            lyricsList.isNotEmpty() -> lyricsList
            lyrics != null -> listOf(lyrics)
            else -> emptyList()
        }
        if (songAudioPlayerManager != null && songAudioPlayerManager.state.value.activeSong != null) {
            hasManagedAudioSession = false
            songAudioPlayerManager.stop()
        }
        val isSameSong = nowPlayingSong?.id == song.id
        if (!isSameSong) {
            nowPlayingSong = song
            nowPlayingLyricsList = resolvedList
            selectedLyricsTrackIndex = 0
            nowPlayingLyrics = resolvedList.firstOrNull()
            isLyricsLoading = resolvedList.isEmpty() && kurozoraKit != null
            playbackPositionMs = 0L
            playbackDurationMs = resolvedList.firstOrNull()?.attributes?.durationMs?.toLong() ?: 0L
            youtubePlaybackPositionMs = 0L
            youtubePlaybackDurationMs = 0L
            isYoutubeVideoPlaying = false
            if (resolvedList.isEmpty() && kurozoraKit != null && scope != null) {
                scope.launch {
                    val res = kurozoraKit.song().getSongLyrics(song.id)
                    if (nowPlayingSong?.id == song.id) {
                        val tracks = (res as? Result.Success)?.data?.data.orEmpty()
                        nowPlayingLyricsList = tracks
                        selectedLyricsTrackIndex = 0
                        nowPlayingLyrics = tracks.firstOrNull()
                        isLyricsLoading = false
                    }
                }
            }
        } else if (resolvedList.isNotEmpty() && nowPlayingLyricsList.isEmpty()) {
            nowPlayingLyricsList = resolvedList
            selectedLyricsTrackIndex = 0
            nowPlayingLyrics = resolvedList.first()
            isLyricsLoading = false
        }
        isSongPlaying = false
        isSongBuffering = false
        previewSourceLabel = null
        songPlaybackError = null
        _isFullscreenVideoMode = true
        isLyricsOverlayOpen = true
    }

    fun playAudioPreviewDirect(
        song: Song,
        lyrics: SongLyric? = null,
        lyricsList: List<SongLyric> = emptyList(),
    ) {
        _isFullscreenVideoMode = false
        isYoutubeVideoPlaying = false
        val resolvedList = when {
            lyricsList.isNotEmpty() -> lyricsList
            lyrics != null -> listOf(lyrics)
            else -> emptyList()
        }
        val isSameSong = nowPlayingSong?.id == song.id
        if (isSameSong) {
            if (resolvedList.isNotEmpty() && nowPlayingLyricsList.isEmpty()) {
                nowPlayingLyricsList = resolvedList
                selectedLyricsTrackIndex = 0
                nowPlayingLyrics = resolvedList.first()
            }
        } else {
            nowPlayingSong = song
            nowPlayingLyricsList = resolvedList
            selectedLyricsTrackIndex = 0
            nowPlayingLyrics = resolvedList.firstOrNull()
            isLyricsLoading = resolvedList.isEmpty() && kurozoraKit != null
            playbackPositionMs = 0L
            songPlaybackError = null
            if (resolvedList.isEmpty() && kurozoraKit != null && scope != null) {
                scope.launch {
                    val res = kurozoraKit.song().getSongLyrics(song.id)
                    if (nowPlayingSong?.id == song.id) {
                        val tracks = (res as? Result.Success)?.data?.data.orEmpty()
                        nowPlayingLyricsList = tracks
                        selectedLyricsTrackIndex = 0
                        nowPlayingLyrics = tracks.firstOrNull()
                        isLyricsLoading = false
                    }
                }
            }
        }

        if (songAudioPlayerManager != null) {
            songAudioPlayerManager.playOrToggle(song, musicPreviewSource)
        } else {
            // Pure JVM unit-test fallback when no Android audio engine is attached
            if (isSameSong) {
                isSongPlaying = !isSongPlaying
            } else {
                isSongBuffering = false
                isSongPlaying = true
                playbackDurationMs = SyncedLyricsHelper.resolveEffectiveDurationMs(0L, nowPlayingLyrics)
                previewSourceLabel = null
                songPlaybackError = null
            }
        }
    }

    fun toggleCurrentSongPlayPause() {
        val song = nowPlayingSong ?: return
        if (songAudioPlayerManager != null) {
            if (songAudioPlayerManager.state.value.activeSong?.id == song.id) {
                songAudioPlayerManager.togglePlayPause()
            } else {
                songAudioPlayerManager.playOrToggle(song, musicPreviewSource)
            }
        } else {
            isSongPlaying = !isSongPlaying
        }
    }

    fun seekSongTo(positionMs: Long) {
        if (nowPlayingSong == null) return
        if (songAudioPlayerManager != null && songAudioPlayerManager.state.value.activeSong != null) {
            songAudioPlayerManager.seekTo(positionMs)
        } else {
            val maxDuration = SyncedLyricsHelper.resolveEffectiveDurationMs(playbackDurationMs, nowPlayingLyrics)
            playbackPositionMs = positionMs.coerceIn(0L, maxDuration)
        }
    }

    fun stopSongPlayback() {
        hasManagedAudioSession = false
        songAudioPlayerManager?.stop()
        nowPlayingSong = null
        nowPlayingLyricsList = emptyList()
        selectedLyricsTrackIndex = 0
        nowPlayingLyrics = null
        isLyricsLoading = false
        isSongPlaying = false
        isSongBuffering = false
        playbackPositionMs = 0L
        playbackDurationMs = 0L
        previewSourceLabel = null
        songPlaybackError = null
        isPlayerContextMenuOpen = false
        activePlayerSubmenu = null
        isLyricsOverlayOpen = false
        isLyricsOptionsMenuOpen = false
        _isFullscreenVideoMode = false
        youtubePlaybackPositionMs = 0L
        youtubePlaybackDurationMs = 0L
        isYoutubeVideoPlaying = false
    }

    // Theme & App Icon helpers (persisted via SettingsManager across cold restarts)
    fun selectTheme(theme: KurozoraColorTokens, showPremiumPrompt: Boolean = true) {
        if (theme.isPremium && showPremiumPrompt && !isCurrentUserSubscribed && !isCurrentUserPro) {
            presentSubscriptionSheet(
                title = strings.get(R.string.premium_theme_title, theme.name),
                message = strings.get(R.string.premium_theme_message, theme.name),
                tipJarEnabled = true
            )
        }
        currentTheme = theme
        ThemeController.setThemeByTokens(theme)
        settingsManager?.saveSelectedTheme(theme)
        WidgetSyncBridge.onThemeChanged(theme)
    }

    fun selectAppIcon(
        icon: AppIconOption,
        showPremiumPrompt: Boolean = true,
        context: Context? = null,
        applyImmediately: Boolean = false,
    ) {
        if (icon.isPremium && showPremiumPrompt && !isCurrentUserSubscribed && !isCurrentUserPro) {
            presentSubscriptionSheet(
                title = strings.get(R.string.premium_icon_title, icon.name),
                message = strings.get(R.string.premium_icon_message),
                tipJarEnabled = false
            )
        }
        selectedAppIcon = icon
        settingsManager?.setSelectedAppIconName(icon.id)
        val allSafeIds = UiCatalogData.appIcons.map { it.id }
        if (applyImmediately && context != null) {
            AndroidAppIconManager.applyLauncherIcon(
                context = context,
                targetSafeId = icon.id,
                allSafeIds = allSafeIds,
            )
            AndroidAppIconManager.clearPendingLauncherIcon(settingsManager)
            pendingLauncherIconId = null
        } else {
            AndroidAppIconManager.scheduleLauncherIconChange(
                targetSafeId = icon.id,
                allSafeIds = allSafeIds,
                context = context,
                settingsManager = settingsManager,
            )
            pendingLauncherIconId = AndroidAppIconManager.getPendingLauncherIconId(settingsManager)
        }
    }

    fun applyPendingLauncherIconNow(context: Context): Boolean {
        val applied = AndroidAppIconManager.applyPendingLauncherIcon(
            context = context,
            ignoreSuppression = true,
        )
        pendingLauncherIconId = AndroidAppIconManager.getPendingLauncherIconId(settingsManager)
        return applied
    }

    fun syncPendingLauncherIconState() {
        pendingLauncherIconId = AndroidAppIconManager.getPendingLauncherIconId(settingsManager)
    }

    fun presentAlert(title: String, message: String) {
        activeAlert = AlertDialogPayload(title, message)
    }

    fun presentSubscriptionSheet(title: String, message: String, tipJarEnabled: Boolean = true) {
        activeSubscriptionSheet = SubscriptionSheetPayload(title, message, tipJarEnabled)
    }

    fun deriveCustomThemeTokens(
        base: KurozoraColorTokens,
        name: String = base.name,
    ): KurozoraColorTokens {
        val isLightSurface = base.bgPrimary.luminance() > 0.5f
        val cleanName = name.trim().ifBlank { "Custom Theme" }
        val tintLum = base.tint.luminance()
        val whiteContrast = (1.05f) / (tintLum + 0.05f)
        val darkInk = Color(0xFF1F2430)
        val darkInkLum = darkInk.luminance()
        val darkContrast = (maxOf(tintLum, darkInkLum) + 0.05f) / (minOf(tintLum, darkInkLum) + 0.05f)
        val btnText = if (darkContrast > whiteContrast) darkInk else Color.White

        fun blend(a: Color, b: Color, ratio: Float): Color {
            val inv = 1f - ratio
            return Color(
                red = (a.red * inv + b.red * ratio).coerceIn(0f, 1f),
                green = (a.green * inv + b.green * ratio).coerceIn(0f, 1f),
                blue = (a.blue * inv + b.blue * ratio).coerceIn(0f, 1f),
                alpha = 1f,
            )
        }

        return base.copy(
            id = "custom",
            name = cleanName,
            isLight = isLightSurface,
            isPremium = false,
            tintHover800 = blend(base.tint, Color.Black, 0.15f),
            bgTinted = blend(base.bgPrimary, base.tint, if (isLightSurface) 0.10f else 0.12f),
            bgBlur = base.bgPrimary.copy(alpha = if (isLightSurface) 0.85f else 0.78f),
            navTint = if (isLightSurface) Color(0x0D000000) else Color(0x33000000),
            btnTintedText = btnText,
            borderPrimary = base.textSecondary.copy(alpha = if (isLightSurface) 0.22f else 0.16f),
            primarySeparator = blend(base.bgSecondary, base.textPrimary, 0.32f),
            secondarySeparator = blend(base.bgPrimary, base.textSecondary, 0.22f),
        )
    }

    private fun applyAndPersistCustomTheme(tokens: KurozoraColorTokens) {
        customThemeTokens = tokens
        currentTheme = tokens
        ThemeController.setThemeByTokens(tokens)
        settingsManager?.saveCustomThemeTokens(tokens)
        settingsManager?.saveSelectedTheme(tokens)
        WidgetSyncBridge.onThemeChanged(tokens)
    }

    fun updateCustomThemeColor(role: String, color: Color) {
        val updated = when (role) {
            "bgPrimary" -> customThemeTokens.copy(bgPrimary = color)
            "bgSecondary" -> customThemeTokens.copy(bgSecondary = color)
            "bgTertiary" -> customThemeTokens.copy(bgTertiary = color)
            "tint" -> customThemeTokens.copy(tint = color)
            "textPrimary" -> customThemeTokens.copy(textPrimary = color)
            "textSecondary" -> customThemeTokens.copy(textSecondary = color)
            else -> customThemeTokens
        }
        applyAndPersistCustomTheme(deriveCustomThemeTokens(updated, name = updated.name))
    }

    fun updateCustomThemeName(name: String) {
        val cleanName = name.trim().ifBlank { "Custom Theme" }
        val updated = customThemeTokens.copy(id = "custom", name = cleanName)
        customThemeTokens = updated
        settingsManager?.saveCustomThemeTokens(updated)
        if (currentTheme.id == "custom") {
            currentTheme = updated
            ThemeController.setThemeByTokens(updated)
            settingsManager?.saveSelectedTheme(updated)
            WidgetSyncBridge.onThemeChanged(updated)
        }
    }

    fun applyCustomThemeBase(template: KurozoraColorTokens) {
        val cloned = template.copy(
            id = "custom",
            name = customThemeTokens.name.ifBlank { template.name },
            description = "Live custom theme created in /theme-store/create",
            isPremium = false,
        )
        applyAndPersistCustomTheme(deriveCustomThemeTokens(cloned, name = cloned.name))
    }

    fun setCustomThemeLightMode(isLight: Boolean) {
        val basePalette = if (isLight) KurozoraThemes.DayLight else KurozoraThemes.KurozoraDefault
        val switched = customThemeTokens.copy(
            id = "custom",
            isLight = isLight,
            bgPrimary = basePalette.bgPrimary,
            bgSecondary = basePalette.bgSecondary,
            bgTertiary = basePalette.bgTertiary,
            textPrimary = basePalette.textPrimary,
            textSecondary = basePalette.textSecondary,
        )
        applyAndPersistCustomTheme(deriveCustomThemeTokens(switched, name = switched.name))
    }

    fun resetCustomTheme() {
        val defaultCustom = KurozoraThemes.KurozoraDefault.copy(
            id = "custom",
            name = "Custom Theme",
            description = "Live custom theme created in /theme-store/create",
        )
        customThemeTokens = defaultCustom
        settingsManager?.saveCustomThemeTokens(defaultCustom)
        selectTheme(KurozoraThemes.KurozoraDefault, showPremiumPrompt = false)
    }

    fun exportCustomThemeKzJson(): String {
        val tokens = customThemeTokens
        fun Color.toHexRgb(): String {
            val r = (red * 255f).toInt().coerceIn(0, 255)
            val g = (green * 255f).toInt().coerceIn(0, 255)
            val b = (blue * 255f).toInt().coerceIn(0, 255)
            return String.format(Locale.US, "#%02X%02X%02X", r, g, b)
        }
        val payload = buildJsonObject {
            put("name", tokens.name.ifBlank { "Custom Theme" })
            put("globalBackgroundColor", tokens.bgPrimary.toHexRgb())
            put("tableViewCellBackgroundColor", tokens.bgSecondary.toHexRgb())
            put("bgTertiary", tokens.bgTertiary.toHexRgb())
            put("uiTintColor", tokens.tint.toHexRgb())
            put("globalTextColor", tokens.textPrimary.toHexRgb())
            put("subTextColor", tokens.textSecondary.toHexRgb())
            put("isLight", tokens.isLight)
        }
        return Json { prettyPrint = true }.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), payload)
    }

    // Reactive Local Preference Setters (update live Compose state AND persist via SettingsManager)

    fun updateShowSpoilersByDefault(enabled: Boolean) {
        showSpoilersByDefault = enabled
        settingsManager?.setBooleanPref(SettingsManager.PREF_SHOW_SPOILERS, enabled)
    }

    fun updateHapticsEnabled(enabled: Boolean) {
        hapticsEnabled = enabled
        settingsManager?.setBooleanPref(SettingsManager.PREF_HAPTICS, enabled)
    }

    fun updateImageCrossfadeEnabled(enabled: Boolean) {
        imageCrossfadeEnabled = enabled
        settingsManager?.setImageCrossfadeEnabled(enabled)
    }

    fun updateShowUnreadNotificationBadge(enabled: Boolean) {
        showUnreadNotificationBadge = enabled
        settingsManager?.setShowUnreadNotificationBadge(enabled)
    }

    fun updateTrailerAutoPlay(enabled: Boolean) {
        trailerAutoPlay = enabled
        settingsManager?.setBooleanPref(SettingsManager.PREF_TRAILER_AUTO_PLAY, enabled)
    }

    fun updateWarnTrailersOnCellular(enabled: Boolean) {
        warnTrailersOnCellular = enabled
        settingsManager?.setBooleanPref(SettingsManager.PREF_WARN_TRAILERS_ON_CELLULAR, enabled)
    }

    fun updateTranslationWifiOnly(enabled: Boolean) {
        translationWifiOnly = enabled
        settingsManager?.setTranslationWifiOnly(enabled)
    }

    fun updateEpisodeReminderNotificationsEnabled(enabled: Boolean) {
        episodeReminderNotificationsEnabled = enabled
        settingsManager?.setEpisodeReminderNotificationsEnabled(enabled)
    }

    fun updateEpisodeReminderLeadMinutes(minutes: Int) {
        val normalized = if (minutes in SettingsManager.ALLOWED_EPISODE_REMINDER_LEAD_MINUTES) {
            minutes
        } else {
            SettingsManager.DEFAULT_EPISODE_REMINDER_LEAD_MINUTES
        }
        episodeReminderLeadMinutes = normalized
        settingsManager?.setEpisodeReminderLeadMinutes(normalized)
    }

    fun updateLyricsDefaults(showRomaji: Boolean, translationLanguage: String) {
        val cleanLang = translationLanguage.trim()
        showLyricsRomaji = showRomaji
        lyricsTranslationLanguage = cleanLang
        settingsManager?.setLyricsShowRomajiByDefault(showRomaji)
        settingsManager?.setLyricsDefaultTranslation(cleanLang)
    }

    fun updateMusicPlaybackMode(mode: MusicPlaybackMode) {
        musicPlaybackMode = mode
        settingsManager?.setMusicPlaybackMode(mode)
    }

    fun updatePreferredMusicService(service: MusicStreamingService) {
        preferredMusicService = service
        settingsManager?.setPreferredMusicService(service)
    }

    fun updateMusicPreviewSource(source: MusicPreviewSource) {
        musicPreviewSource = source
        settingsManager?.setMusicPreviewSource(source)
    }

    fun updateDefaultLibraryViewMode(mode: MediaCardViewMode) {
        defaultLibraryViewMode = mode
        settingsManager?.setDefaultLibraryViewMode(mode)
    }

    fun updateDefaultLibraryGridColumns(columns: Int) {
        val clamped = columns.coerceIn(2, 5)
        defaultLibraryGridColumns = clamped
        settingsManager?.setDefaultLibraryGridColumns(clamped)
    }

    fun updateDefaultBrowseViewMode(mode: MediaCardViewMode?) {
        defaultBrowseViewMode = mode
        settingsManager?.setDefaultBrowseViewMode(mode)
    }

    fun updateDefaultBrowseGridColumns(columns: Int) {
        val normalized = if (columns <= 0) 0 else columns.coerceIn(2, 5)
        defaultBrowseGridColumns = normalized
        settingsManager?.setDefaultBrowseGridColumns(normalized)
    }

    fun setFullscreenVideoMode(enabled: Boolean) {
        if (enabled) {
            if (songAudioPlayerManager != null && songAudioPlayerManager.state.value.activeSong != null) {
                hasManagedAudioSession = false
                songAudioPlayerManager.stop()
            }
            isSongPlaying = false
            isSongBuffering = false
            songPlaybackError = null
        } else {
            isYoutubeVideoPlaying = false
        }
        _isFullscreenVideoMode = enabled
    }

    fun updateYoutubePlaybackState(
        positionMs: Long,
        durationMs: Long,
        isPlaying: Boolean,
    ) {
        youtubePlaybackPositionMs = positionMs.coerceAtLeast(0L)
        if (durationMs > 0L) {
            youtubePlaybackDurationMs = durationMs
        }
        isYoutubeVideoPlaying = isPlaying
    }

    fun resetLocalPreferences(context: Context? = null) {
        settingsManager?.resetLocalPreferences()
        reloadPreferencesFromSettings(context = context)
        if (context != null) {
            EpisodeReminderScheduler.cancelAllEpisodeReminders(context)
        }
    }
}
