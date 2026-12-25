package app.kurozora.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import app.kurozora.core.local.sync.LibraryRealtimeBridge
import app.kurozora.core.local.sync.ModerationRealtimeEvent
import app.kurozora.ui.screens.moderation.IssueTimeoutSheet
import app.kurozora.ui.screens.moderation.TimeoutDetailsModal
import org.koin.core.context.GlobalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.kurozora.core.media.MusicStreamingService
import app.kurozora.core.media.SongLinkResolver
import app.kurozora.core.media.SyncedLyricsHelper
import app.kurozora.core.media.WordHighlightState
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.R
import app.kurozora.ui.components.media.KurozoraMediaLightbox
import app.kurozora.ui.screens.feed.compose.FeedComposerHost
import app.kurozora.ui.model.UiCatalogData
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kurozorakit.data.models.song.Song

data class NavMenuItem(
    val label: String,
    val route: String,
    val symbolId: String,
    @param:StringRes val labelRes: Int = 0,
)

val PrimaryNavItems = listOf(
    NavMenuItem("Explore", "/", "house", R.string.nav_explore),
    NavMenuItem("Feed", "/feed", "feed", R.string.nav_feed),
    NavMenuItem("Schedule", "/schedule", "calendar", R.string.nav_schedule),
    NavMenuItem("Charts", "/charts", "chart_bar", R.string.nav_charts),
    NavMenuItem("Kotodama", "/kotodama", "kotodama", R.string.nav_kotodama),
)

val CatalogNavItems = listOf(
    NavMenuItem("Anime", "/anime", "tv", R.string.nav_anime),
    NavMenuItem("Manga", "/manga", "book", R.string.nav_manga),
    NavMenuItem("Game", "/games", "gamecontroller", R.string.nav_game),
    NavMenuItem("Songs", "/songs", "music_note", R.string.nav_songs),
    NavMenuItem("Characters", "/characters", "totoro", R.string.nav_characters),
    NavMenuItem("People", "/people", "person", R.string.nav_people),
    NavMenuItem("Studios", "/studios", "building_2", R.string.nav_studios)
)

val PersonalNavItems = listOf(
    NavMenuItem("Library", "/library", "library", R.string.nav_library),
    NavMenuItem("Up Next", "/up-next", "play_fill", R.string.nav_up_next),
    NavMenuItem("Favorites", "/favorites", "heart", R.string.nav_favorites),
    NavMenuItem("Reminders", "/reminders", "bell", R.string.nav_reminders),
    NavMenuItem("Re:CAP", "/recap", "recap", R.string.nav_recap),
)

/**
 * 5 top-level destinations rendered in Material 3 `NavigationBar` (`< 840dp`) and
 * `NavigationRail` (`840dp..1199dp`) — usable by both Guests & Authenticated users.
 */
val BottomBarNavItems = listOf(
    NavMenuItem("Explore", "/", "house", R.string.nav_explore),
    NavMenuItem("Library", "/library", "library", R.string.nav_library),
    NavMenuItem("Search", "/search", "magnifyingglass", R.string.action_search),
    NavMenuItem("Feed", "/feed", "feed", R.string.nav_feed),
    NavMenuItem("Schedule", "/schedule", "calendar", R.string.nav_schedule),
)

/**
 * Pure helper determining whether primary navigation chrome (`NavigationBar` on compact/medium,
 * `NavigationRail` on expanded tablet) should be visible for [route].
 *
 * Returns `true` only on top-level root tabs and own library routes, and `false` on detail screens,
 * sub-routes, auth flows, settings (preserving `TwoPanelBox`'s full `>= 840dp` width), theme store,
 * and editorial/legal routes.
 */
fun shouldShowPrimaryNav(
    route: String,
    currentUserId: String? = null,
): Boolean {
    val cleanPath = route.substringBefore("?").trim().trimEnd('/').ifEmpty { "/" }
    if (cleanPath == "/") return true
    val segments = cleanPath.trim('/').split('/').filter { it.isNotEmpty() }
    if (segments.isEmpty()) return true

    val first = segments[0].lowercase()
    return when {
        segments.size == 1 && first in setOf(
            "explore",
            "schedule",
            "feed",
            "search",
            "library",
            "animelist",
            "mangalist",
            "gamelist",
        ) -> true
        segments.size == 3 && first == "profile" -> {
            val userSegment = segments[1]
            val third = segments[2].lowercase()
            val isOwnUser = userSegment.equals("me", ignoreCase = true) ||
                (!currentUserId.isNullOrBlank() && userSegment == currentUserId)
            isOwnUser && third in setOf("anime", "manga", "games")
        }
        else -> false
    }
}

val TabletTopbarNavItems = listOf(
    NavMenuItem("Explore", "/", "house", R.string.nav_explore),
    NavMenuItem("Feed", "/feed", "feed", R.string.nav_feed),
    NavMenuItem("Anime", "/anime", "tv", R.string.nav_anime),
    NavMenuItem("Manga", "/manga", "book", R.string.nav_manga),
    NavMenuItem("Game", "/games", "gamecontroller", R.string.nav_game),
    NavMenuItem("Songs", "/songs", "music_note", R.string.nav_songs),
    NavMenuItem("Schedule", "/schedule", "calendar", R.string.nav_schedule),
    NavMenuItem("Charts", "/charts", "chart_bar", R.string.nav_charts),
    NavMenuItem("Characters", "/characters", "totoro", R.string.nav_characters),
    NavMenuItem("People", "/people", "person", R.string.nav_people),
    NavMenuItem("Studios", "/studios", "building_2", R.string.nav_studios)
)

/**
 * Three-Tier Native Adaptive Shell:
 * - Wide Desktop (`>= 1200dp`): Fixed left glassmorphic `DesktopFloatingSidebar` (`288dp`)
 * - Expanded Tablet (`840dp..1199dp`): Left Material 3 `NavigationRail` (`80dp`, hides on detail/settings so `TwoPanelBox` keeps full width)
 * - Compact / Medium (`< 840dp`): Slim 48dp TopBar + Content (with docked `FloatingMusicPlayerBar`) + Material 3 `NavigationBar`
 * Plus global overlays: Search overlay, Fullscreen `[data-lyrics]` overlay,
 * `#music-connect-prompt`, `#alert`, `#subscription-sheet`, `#search-hint`, `#episode-share`.
 */
@Composable
fun KurozoraAdaptiveShell(
    appState: KurozoraAppState,
    content: @Composable () -> Unit
) {
    val colors = LocalKurozoraColors.current

    val showPrimaryNav = shouldShowPrimaryNav(appState.currentRoute, appState.currentUserId) &&
        !appState.isLyricsOverlayOpen &&
        !appState.isSearchOverlayOpen

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary)
    ) {
        val screenWidth = maxWidth
        val isWideDesktop = screenWidth >= 1200.dp
        val isExpandedTablet = screenWidth >= 840.dp && !isWideDesktop

        when {
            isWideDesktop -> {
                // Tier 3: Wide Desktop (>= 1200dp) Fixed Floating Left Sidebar
                Row(modifier = Modifier.fillMaxSize()) {
                    DesktopFloatingSidebar(
                        appState = appState,
                        modifier = Modifier
                            .width(KurozoraDimens.SidebarWidth)
                            .fillMaxHeight()
                            .padding(8.dp)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        content()
                        DockedMusicPlayerHost(
                            appState = appState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 16.dp, vertical = 16.dp)
                        )
                    }
                }
            }

            isExpandedTablet -> {
                // Tier 2: Expanded Tablet (840dp..1199dp) Left Material 3 NavigationRail
                Row(modifier = Modifier.fillMaxSize()) {
                    AnimatedVisibility(
                        visible = showPrimaryNav,
                        enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                        exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
                    ) {
                        KurozoraNavigationRail(appState = appState)
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        if (!showPrimaryNav) {
                            MobileAndTabletTopBar(
                                appState = appState,
                                isTabletMd = false
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            content()
                            DockedMusicPlayerHost(
                                appState = appState,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            )

                            if (appState.isMobileNavDrawerOpen) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(colors.modalScrim)
                                        .clickable { appState.isMobileNavDrawerOpen = false }
                                )
                            }
                            androidx.compose.animation.AnimatedVisibility(
                                visible = appState.isMobileNavDrawerOpen,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                MobileHamburgerDrawer(appState = appState)
                            }
                        }
                    }
                }
            }

            else -> {
                // Tier 1: Compact / Medium (< 840dp) Slim TopBar + Content (with docked player) + Material 3 NavigationBar
                Column(modifier = Modifier.fillMaxSize()) {
                    MobileAndTabletTopBar(
                        appState = appState,
                        isTabletMd = false
                    )

                    Box(modifier = Modifier.weight(1f)) {
                        content()

                        // Docked cleanly inside content Box so it always sits ABOVE NavigationBar with zero overlap
                        DockedMusicPlayerHost(
                            appState = appState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                        )

                        // Mobile Collapsible Hamburger Navigation Drawer (secondary menu)
                        if (appState.isMobileNavDrawerOpen) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(colors.modalScrim)
                                    .clickable { appState.isMobileNavDrawerOpen = false }
                            )
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = appState.isMobileNavDrawerOpen,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            MobileHamburgerDrawer(appState = appState)
                        }
                    }

                    AnimatedVisibility(
                        visible = showPrimaryNav,
                        enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                        exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
                    ) {
                        KurozoraBottomNavigationBar(appState = appState)
                    }
                }
            }
        }

        // Global Top/Popover Search Overlay (`[data-search-scope]`)
        if (appState.isSearchOverlayOpen) {
            GlobalSearchOverlay(appState = appState, isDesktopXl = isWideDesktop)
        }

        // Fullscreen Synchronized Lyrics Overlay (`[data-lyrics]`)
        androidx.compose.animation.AnimatedVisibility(
            visible = appState.isLyricsOverlayOpen && appState.nowPlayingSong != null,
            enter = slideInVertically(initialOffsetY = { it / 8 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 8 }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            appState.nowPlayingSong?.let { song ->
                FullscreenLyricsOverlay(
                    song = song,
                    appState = appState
                )
            }
        }

        // Global Alert Modal (`#alert`)
        appState.activeAlert?.let { alert ->
            GlobalAlertModal(
                title = alert.title,
                message = alert.message,
                onDismiss = { appState.activeAlert = null }
            )
        }

        // Observe HTTP 423 Locked events and Reverb moderation notifications globally
        val shellBannerState = LocalTopBannerState.current
        val shellResources = androidx.compose.ui.platform.LocalResources.current
        LaunchedEffect(appState.timeoutBannerEventToken) {
            if (appState.timeoutBannerEventToken != 0L) {
                appState.consumeTimeoutBannerEvent()
                shellBannerState?.show(
                    AppStatusBarItem(
                        message = shellResources.getString(R.string.error_account_timed_out),
                        kind = AppStatusBarKind.ERROR,
                        actionLabel = shellResources.getString(R.string.timeout_banner_action_details),
                        onAction = {
                            shellBannerState.dismiss()
                            appState.openSelfTimeoutDetails()
                        },
                    )
                )
            }
        }
        LaunchedEffect(appState.isAuthenticated, appState.currentUserId) {
            val bridge = runCatching { GlobalContext.getOrNull()?.getOrNull<LibraryRealtimeBridge>() }.getOrNull()
                ?: return@LaunchedEffect
            bridge.moderationEvents.collect { event ->
                when (event) {
                    ModerationRealtimeEvent.TIMED_OUT -> {
                        appState.refreshCurrentUserTimeout()
                        shellBannerState?.show(
                            AppStatusBarItem(
                                message = shellResources.getString(R.string.error_account_timed_out),
                                kind = AppStatusBarKind.ERROR,
                                actionLabel = shellResources.getString(R.string.timeout_banner_action_details),
                                onAction = {
                                    shellBannerState.dismiss()
                                    appState.openSelfTimeoutDetails()
                                },
                            )
                        )
                    }
                    ModerationRealtimeEvent.TIMEOUT_EXPIRED -> {
                        appState.refreshCurrentUserTimeout()
                        shellBannerState?.showSuccess(
                            shellResources.getString(R.string.timeout_ended_banner)
                        )
                    }
                }
            }
        }

        // Badge + list stay in step with every notification type, including reads and deletes
        // made on another device (the moderation collector above only drives the banners).
        LaunchedEffect(appState.isAuthenticated, appState.currentUserId) {
            if (!appState.isAuthenticated) return@LaunchedEffect
            val bridge = runCatching { GlobalContext.getOrNull()?.getOrNull<LibraryRealtimeBridge>() }.getOrNull()
                ?: return@LaunchedEffect
            bridge.notificationChanges.collect { change ->
                appState.onNotificationRealtimeChange(change)
            }
        }

        // Global Timeout Details Modal (self & staff views)
        appState.activeTimeoutDetailsTarget?.let { timeoutTarget ->
            TimeoutDetailsModal(
                target = timeoutTarget,
                appState = appState,
                onDismiss = { appState.activeTimeoutDetailsTarget = null },
            )
        }

        // Global Moderator Issue Timeout Sheet
        val issueTarget = appState.activeIssueTimeoutTarget
        val issueKit = remember { runCatching { GlobalContext.getOrNull()?.getOrNull<kurozorakit.core.KurozoraKit>() }.getOrNull() }
        if (issueTarget != null && issueKit != null) {
            IssueTimeoutSheet(
                targetUser = issueTarget,
                kurozoraKit = issueKit,
                onDismiss = { appState.activeIssueTimeoutTarget = null },
                onIssued = {
                    appState.activeIssueTimeoutTarget = null
                    appState.notifyTimeoutMutated()
                    shellBannerState?.showSuccess(
                        shellResources.getString(R.string.timeout_issue_success)
                    )
                },
            )
        }

        // Global Sign Out Confirmation Dialog
        if (appState.isSignOutConfirmOpen) {
            val signOutContext = LocalContext.current
            AlertDialog(
                onDismissRequest = { appState.dismissSignOutConfirm() },
                containerColor = colors.bgSecondary,
                titleContentColor = colors.textPrimary,
                textContentColor = colors.textSecondary,
                title = {
                    Text(
                        text = stringResource(R.string.sign_out_confirm_title),
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.sign_out_confirm_message),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                },
                dismissButton = {
                    TextButton(onClick = { appState.dismissSignOutConfirm() }) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            color = colors.textSecondary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { appState.signOut(context = signOutContext) }) {
                        Text(
                            text = stringResource(R.string.nav_sign_out),
                            color = colors.dangerRed,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
            )
        }

        // Global Subscription Sheet Modal (`#subscription-sheet`)
        appState.activeSubscriptionSheet?.let { sheet ->
            GlobalSubscriptionSheetModal(
                payload = sheet,
                onDismiss = { appState.activeSubscriptionSheet = null },
                onNavigate = { route ->
                    appState.activeSubscriptionSheet = null
                    appState.navigate(route)
                }
            )
        }

        // Search Tips Modal (`#search-hint`)
        if (appState.isSearchTipsModalOpen) {
            SearchTipsModal(onDismiss = { appState.isSearchTipsModalOpen = false })
        }

        // Share Modal (`#episode-share` / `#share`)
        appState.activeShareUrl?.let { (title, url) ->
            SocialShareModal(
                title = title,
                url = url,
                onDismiss = { appState.activeShareUrl = null },
                onCopied = { copied ->
                    appState.activeShareUrl = null
                    if (copied) {
                        appState.presentAlert("Copied to Clipboard", "Copied link:\n$url")
                    } else {
                        appState.presentAlert("Copy Failed", "Could not copy link to clipboard.")
                    }
                },
                onShared = {
                    appState.activeShareUrl = null
                }
            )
        }

        // Full-screen feed composer (its own window, so it also covers dialogs such as the replies thread)
        appState.feedComposerRequest?.let { request ->
            FeedComposerHost(appState = appState, request = request)
        }

        // Fullscreen Tachiyomi-style Image Lightbox
        appState.activeMediaLightbox?.let { lightboxState ->
            KurozoraMediaLightbox(
                state = lightboxState,
                onDismiss = { appState.dismissMediaLightbox() },
            )
        }
    }
}

@Composable
private fun DockedMusicPlayerHost(
    appState: KurozoraAppState,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = appState.nowPlayingSong != null,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = modifier,
    ) {
        appState.nowPlayingSong?.let { song ->
            FloatingMusicPlayerBar(
                song = song,
                appState = appState
            )
        }
    }
}

/**
 * Compact / Medium (`< 840dp`) Material 3 Bottom NavigationBar with 5 top-level destinations.
 */
@Composable
fun KurozoraBottomNavigationBar(
    appState: KurozoraAppState,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(color = colors.borderPrimary, thickness = 1.dp)
        NavigationBar(
            containerColor = colors.bgSecondary,
            contentColor = colors.textSecondary,
            tonalElevation = 0.dp,
            windowInsets = WindowInsets(0, 0, 0, 0),
        ) {
            BottomBarNavItems.forEach { item ->
                val isSelected = isRouteActive(appState.currentRoute, item.route, appState.currentUserId)
                val resolvedLabel = if (item.labelRes != 0) stringResource(item.labelRes) else item.label
                NavigationBarItem(
                    selected = isSelected,
                    onClick = {
                        haptics.tap()
                        appState.navigateTopLevel(item.route)
                    },
                    icon = {
                        Icon(
                            imageVector = kurozoraSymbolIcon(item.symbolId),
                            contentDescription = resolvedLabel,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    label = {
                        Text(
                            text = resolvedLabel,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.tint,
                        selectedTextColor = colors.tint,
                        indicatorColor = colors.tint.copy(alpha = 0.16f),
                        unselectedIconColor = colors.textSecondary,
                        unselectedTextColor = colors.textSecondary,
                    ),
                )
            }
        }
    }
}

/**
 * Expanded Tablet (`840dp..1199dp`) Left Material 3 NavigationRail (`80dp`).
 */
@Composable
fun KurozoraNavigationRail(
    appState: KurozoraAppState,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()

    Row(modifier = modifier.fillMaxHeight()) {
        NavigationRail(
            modifier = Modifier
                .width(80.dp)
                .fillMaxHeight(),
            containerColor = colors.bgSecondary,
            contentColor = colors.textSecondary,
            windowInsets = WindowInsets(0, 0, 0, 0),
            header = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                ) {
                    KurozoraAppIconSquircle(
                        icon = appState.selectedAppIcon,
                        size = 34.dp,
                        modifier = Modifier.clickable {
                            haptics.tap()
                            appState.navigateTopLevel("/")
                        },
                    )
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(KurozoraDimens.ShapeMd)
                            .clickable {
                                haptics.tap()
                                appState.isSearchOverlayOpen = false
                                appState.isMobileNavDrawerOpen = !appState.isMobileNavDrawerOpen
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (appState.isMobileNavDrawerOpen) Icons.Default.Close else Icons.Default.Menu,
                            contentDescription = stringResource(R.string.nav_toggle_navigation),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            },
        ) {
            Spacer(modifier = Modifier.weight(0.3f))
            BottomBarNavItems.forEach { item ->
                val isSelected = isRouteActive(appState.currentRoute, item.route, appState.currentUserId)
                val resolvedLabel = if (item.labelRes != 0) stringResource(item.labelRes) else item.label
                NavigationRailItem(
                    selected = isSelected,
                    onClick = {
                        haptics.tap()
                        appState.navigateTopLevel(item.route)
                    },
                    icon = {
                        Icon(
                            imageVector = kurozoraSymbolIcon(item.symbolId),
                            contentDescription = resolvedLabel,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    label = {
                        Text(
                            text = resolvedLabel,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = colors.tint,
                        selectedTextColor = colors.tint,
                        indicatorColor = colors.tint.copy(alpha = 0.16f),
                        unselectedIconColor = colors.textSecondary,
                        unselectedTextColor = colors.textSecondary,
                    ),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(KurozoraDimens.ShapeMd)
                        .clickable {
                            haptics.tap()
                            appState.navigate("/settings")
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.nav_settings),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    if (appState.needsEmailVerification) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(colors.dangerRed),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "1",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                Box {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clickable {
                                haptics.tap()
                                appState.isUserDropdownOpen = !appState.isUserDropdownOpen
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (appState.isAuthenticated) {
                            val profileMedia = appState.currentUser?.attributes?.profile
                            KurozoraCircularPortrait(
                                name = appState.currentUserDisplayName,
                                imageUrl = profileMedia?.url,
                                primaryColor = colors.tint,
                                size = 32.dp,
                                fallbackRes = R.drawable.placeholder_user_profile,
                                modifier = Modifier.border(1.dp, colors.borderPrimary, CircleShape),
                                focalX = profileMedia?.focalX,
                                focalY = profileMedia?.focalY,
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(colors.bgPrimary)
                                    .border(1.dp, colors.borderPrimary, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = stringResource(R.string.nav_guest_profile),
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        if (appState.isAuthenticated && appState.showUnreadNotificationBadge && appState.unreadNotificationsCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(colors.tint)
                                    .border(2.dp, colors.bgSecondary, CircleShape),
                            )
                        }
                    }
                    UserMoreSettingsDropdown(
                        expanded = appState.isUserDropdownOpen,
                        appState = appState,
                        isTabletMenu = true,
                        onDismiss = { appState.isUserDropdownOpen = false },
                        onNavigate = { route -> appState.navigate(route) },
                    )
                }
            }
        }
        VerticalDivider(color = colors.borderPrimary, thickness = 1.dp)
    }
}

/**
 * Desktop (`>= 1280px` / `xl`) Fixed Floating Glassmorphic Sidebar (`aside[data-navigation-sidebar]`).
 */
@Composable
fun DesktopFloatingSidebar(
    appState: KurozoraAppState,
    modifier: Modifier = Modifier
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = modifier
            .shadow(10.dp, KurozoraDimens.ShapeXl)
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgBlur)
            .background(colors.navTint)
            .border(0.5.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Header: Squircle App Icon + "Kurozora" wordmark + Search box ("⌘+K, ctrl+K or /")
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeLg)
                    .clickable { appState.navigate("/") }
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KurozoraAppIconSquircle(icon = appState.selectedAppIcon, size = 32.dp)
                Text(
                    text = "Kurozora",
                    color = colors.textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Sidebar Search Input Trigger
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                    .clickable { appState.isSearchOverlayOpen = true }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = stringResource(R.string.action_search),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = appState.globalSearchQuery.ifEmpty { "⌘+K, ctrl+K or /" },
                    color = if (appState.globalSearchQuery.isEmpty()) colors.textSecondary else colors.textPrimary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Scrollable Middle Navigation List
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PrimaryNavItems.forEach { item ->
                SidebarNavRow(
                    item = item,
                    isActive = isRouteActive(appState.currentRoute, item.route),
                    onClick = { appState.navigate(item.route) }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.nav_section_catalog),
                color = colors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )

            CatalogNavItems.forEach { item ->
                SidebarNavRow(
                    item = item,
                    isActive = isRouteActive(appState.currentRoute, item.route),
                    onClick = { appState.navigate(item.route) }
                )
            }

            // Authenticated Personal Navigation (Library, Favorites, Reminders, Re:CAP)
            if (appState.isAuthenticated) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.nav_section_personal),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
                PersonalNavItems.forEach { item ->
                    SidebarNavRow(
                        item = item,
                        isActive = isRouteActive(appState.currentRoute, item.route, appState.currentUserId),
                        onClick = { appState.navigate(item.route) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            SidebarNavRow(
                item = NavMenuItem("Settings", "/settings", "settings", R.string.nav_settings),
                isActive = isRouteActive(appState.currentRoute, "/settings", appState.currentUserId),
                badgeCount = if (appState.needsEmailVerification) 1 else 0,
                onClick = { appState.navigate("/settings") }
            )
        }

        // Bottom User / Guest Profile Trigger + Upward Dropdown
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeXl)
                    .clickable { appState.isUserDropdownOpen = !appState.isUserDropdownOpen }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(modifier = Modifier.size(40.dp)) {
                    if (appState.isAuthenticated) {
                        val profileMedia = appState.currentUser?.attributes?.profile
                        KurozoraCircularPortrait(
                            name = appState.currentUserDisplayName,
                            imageUrl = profileMedia?.url,
                            primaryColor = colors.tint,
                            size = 40.dp,
                            fallbackRes = R.drawable.placeholder_user_profile,
                            modifier = Modifier.border(1.dp, colors.borderPrimary, CircleShape),
                            focalX = profileMedia?.focalX,
                            focalY = profileMedia?.focalY,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = stringResource(R.string.nav_guest_profile),
                                tint = colors.textSecondary
                            )
                        }
                    }
                    if (appState.isAuthenticated && appState.showUnreadNotificationBadge && appState.unreadNotificationsCount > 0) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .align(Alignment.TopEnd)
                                .clip(CircleShape)
                                .background(colors.tint)
                                .border(2.dp, colors.bgPrimary, CircleShape)
                        )
                    }
                }
                Text(
                    text = if (appState.isAuthenticated) appState.currentUserDisplayName else stringResource(R.string.nav_sign_in),
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            UserMoreSettingsDropdown(
                expanded = appState.isUserDropdownOpen,
                appState = appState,
                isTabletMenu = false,
                onDismiss = { appState.isUserDropdownOpen = false },
                onNavigate = { route -> appState.navigate(route) }
            )
        }
    }
}

@Composable
private fun SidebarNavRow(
    item: NavMenuItem,
    isActive: Boolean,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    val colors = LocalKurozoraColors.current
    val resolvedLabel = if (item.labelRes != 0) stringResource(item.labelRes) else item.label
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeXl)
            .background(if (isActive) colors.tint else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = kurozoraSymbolIcon(item.symbolId),
            contentDescription = resolvedLabel,
            tint = if (isActive) colors.btnTintedText else colors.textSecondary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = resolvedLabel,
            color = if (isActive) colors.btnTintedText else colors.textSecondary,
            fontSize = 15.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(colors.dangerRed),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badgeCount.toString(),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * Top Bar for Mobile (`< 768dp`) and Tablet (`768dp..1279dp`).
 * Exact height `48dp` (`h-12`), `bg-primary text-primary border-b border-black/20`.
 */
@Composable
fun MobileAndTabletTopBar(
    appState: KurozoraAppState,
    isTabletMd: Boolean
) {
    val colors = LocalKurozoraColors.current
    Column {
        if (!isTabletMd) {
            // Mobile (< 768dp): Left Hamburger ONLY, Dead-Center 32dp Squircle App Icon, Right Search + Bell + 28dp Profile Avatar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(KurozoraDimens.TopBarHeight)
                    .background(colors.bgPrimary)
                    .padding(horizontal = 12.dp)
            ) {
                // Left: Hamburger drawer toggle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(36.dp)
                        .clip(KurozoraDimens.ShapeMd)
                        .clickable {
                            appState.isSearchOverlayOpen = false
                            appState.isMobileNavDrawerOpen = !appState.isMobileNavDrawerOpen
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (appState.isMobileNavDrawerOpen) Icons.Default.Close else Icons.Default.Menu,
                        contentDescription = stringResource(R.string.nav_toggle_navigation),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Dead-Center 32x32 squircle App Icon
                KurozoraAppIconSquircle(
                    icon = appState.selectedAppIcon,
                    size = 32.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clickable { appState.navigate("/") }
                )

                // Right: Search + Notifications + 28dp circular Profile avatar
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(KurozoraDimens.ShapeMd)
                            .clickable {
                                appState.isMobileNavDrawerOpen = false
                                appState.isSearchOverlayOpen = !appState.isSearchOverlayOpen
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = stringResource(R.string.action_search),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(KurozoraDimens.ShapeMd)
                            .clickable { appState.navigate("/notifications") },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = stringResource(R.string.nav_notifications),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        if (appState.isAuthenticated && appState.showUnreadNotificationBadge && appState.unreadNotificationsCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 3.dp, end = 3.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(colors.tint)
                            )
                        }
                    }
                    if (appState.isAuthenticated) {
                        val profileMedia = appState.currentUser?.attributes?.profile
                        KurozoraCircularPortrait(
                            name = appState.currentUserDisplayName,
                            imageUrl = profileMedia?.url,
                            primaryColor = colors.tint,
                            size = 28.dp,
                            fallbackRes = R.drawable.placeholder_user_profile,
                            modifier = Modifier
                                .border(1.dp, colors.borderPrimary, CircleShape)
                                .clickable {
                                    appState.isMobileNavDrawerOpen = false
                                    appState.isSearchOverlayOpen = false
                                    appState.navigate("/me")
                                },
                            focalX = profileMedia?.focalX,
                            focalY = profileMedia?.focalY,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, CircleShape)
                                .clickable {
                                    appState.isMobileNavDrawerOpen = false
                                    appState.isSearchOverlayOpen = false
                                    appState.navigate("/me")
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = stringResource(R.string.nav_guest_profile),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        } else {
            // Tablet (768..1279dp): Left App Icon + Inline route links + Search + Bell + #more-settings Avatar dropdown
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(KurozoraDimens.TopBarHeight)
                    .background(colors.bgPrimary)
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                KurozoraAppIconSquircle(
                    icon = appState.selectedAppIcon,
                    size = 32.dp,
                    modifier = Modifier.clickable { appState.navigate("/") }
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TabletTopbarNavItems.forEach { item ->
                        val active = isRouteActive(appState.currentRoute, item.route)
                        val resolvedLabel = if (item.labelRes != 0) stringResource(item.labelRes) else item.label
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clickable { appState.navigate(item.route) }
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = resolvedLabel,
                                color = if (active) colors.textPrimary else colors.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (active) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(2.dp)
                                        .background(colors.tint)
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clickable { appState.isSearchOverlayOpen = !appState.isSearchOverlayOpen },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.action_search), tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clickable { appState.navigate("/notifications") },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = stringResource(R.string.nav_notifications), tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                        if (appState.isAuthenticated && appState.showUnreadNotificationBadge && appState.unreadNotificationsCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(colors.tint)
                            )
                        }
                    }
                    Box {
                        if (appState.isAuthenticated) {
                            val profileMedia = appState.currentUser?.attributes?.profile
                            KurozoraCircularPortrait(
                                name = appState.currentUserDisplayName,
                                imageUrl = profileMedia?.url,
                                primaryColor = colors.tint,
                                size = 28.dp,
                                fallbackRes = R.drawable.placeholder_user_profile,
                                modifier = Modifier
                                    .border(1.dp, colors.borderPrimary, CircleShape)
                                    .clickable { appState.isUserDropdownOpen = !appState.isUserDropdownOpen },
                                focalX = profileMedia?.focalX,
                                focalY = profileMedia?.focalY,
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, CircleShape)
                                    .clickable { appState.isUserDropdownOpen = !appState.isUserDropdownOpen },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Person, contentDescription = stringResource(R.string.nav_guest_profile), tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                        UserMoreSettingsDropdown(
                            expanded = appState.isUserDropdownOpen,
                            appState = appState,
                            isTabletMenu = true,
                            onDismiss = { appState.isUserDropdownOpen = false },
                            onNavigate = { route -> appState.navigate(route) }
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = colors.iconFrameBorder, thickness = 1.dp)
    }
}

/**
 * Mobile Collapsible Navigation Drawer (`rounded-b-2xl bg-primary z-[300]`)
 * Exact structure from `global-shell-clean.html` lines 589–724.
 */
@Composable
fun MobileHamburgerDrawer(
    appState: KurozoraAppState
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 580.dp)
            .clip(KurozoraDimens.ShapeBottomSheet)
            .background(colors.bgPrimary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeBottomSheet)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        PrimaryNavItems.forEach { item ->
            SidebarNavRow(
                item = item,
                isActive = isRouteActive(appState.currentRoute, item.route),
                onClick = { appState.navigate(item.route) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.nav_section_catalog),
            color = colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
        CatalogNavItems.forEach { item ->
            SidebarNavRow(
                item = item,
                isActive = isRouteActive(appState.currentRoute, item.route),
                onClick = { appState.navigate(item.route) }
            )
        }

        if (appState.isAuthenticated) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.nav_section_personal),
                color = colors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
            PersonalNavItems.forEach { item ->
                SidebarNavRow(
                    item = item,
                    isActive = isRouteActive(appState.currentRoute, item.route, appState.currentUserId),
                    onClick = { appState.navigate(item.route) }
                )
            }

            HorizontalDivider(
                color = colors.borderPrimary,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            // Bottom Authenticated Account Block (matching home__mobile-390x844__auth-drawer-account.png)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeXl)
                    .clickable { appState.navigate("/me") }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val drawerProfileMedia = appState.currentUser?.attributes?.profile
                if (!drawerProfileMedia?.url.isNullOrBlank()) {
                    KurozoraCircularPortrait(
                        name = appState.currentUserDisplayName,
                        imageUrl = drawerProfileMedia?.url,
                        primaryColor = colors.tint,
                        size = 38.dp,
                        fallbackRes = R.drawable.placeholder_user_profile,
                        modifier = Modifier.border(1.dp, colors.borderPrimary, CircleShape),
                        focalX = drawerProfileMedia?.focalX,
                        focalY = drawerProfileMedia?.focalY,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(colors.tint),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = appState.currentUserDisplayName.take(1).uppercase(),
                            color = colors.btnTintedText,
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp
                        )
                    }
                }
                Column {
                    Text(appState.currentUserDisplayName, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(appState.currentUserEmail, color = colors.textSecondary, fontSize = 12.sp)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeXl)
                    .background(if (appState.currentRoute == "/notifications") colors.tint else Color.Transparent)
                    .clickable { appState.navigate("/notifications") }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = if (appState.currentRoute == "/notifications") colors.btnTintedText else colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    if (appState.showUnreadNotificationBadge && appState.unreadNotificationsCount > 0) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .align(Alignment.TopEnd)
                                .clip(CircleShape)
                                .background(colors.tint)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.nav_notifications),
                    color = if (appState.currentRoute == "/notifications") colors.btnTintedText else colors.textSecondary,
                    fontSize = 15.sp
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            MobileDrawerTextRow(
                label = stringResource(R.string.nav_settings),
                isActive = isRouteActive(appState.currentRoute, "/settings", appState.currentUserId),
                badgeCount = if (appState.needsEmailVerification) 1 else 0,
            ) {
                appState.navigate("/settings")
            }

            HorizontalDivider(
                color = colors.borderPrimary,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            MobileDrawerTextRow(stringResource(R.string.nav_sign_out), isActive = false) {
                appState.isMobileNavDrawerOpen = false
                appState.requestSignOut()
            }
        } else {
            Spacer(modifier = Modifier.height(8.dp))
            MobileDrawerTextRow(stringResource(R.string.nav_profile), isActive = appState.currentRoute == "/me") {
                appState.navigate("/me")
            }
            MobileDrawerTextRow(stringResource(R.string.nav_library), isActive = isRouteActive(appState.currentRoute, "/library", appState.currentUserId)) {
                appState.navigate("/library")
            }
            MobileDrawerTextRow(
                label = stringResource(R.string.nav_settings),
                isActive = isRouteActive(appState.currentRoute, "/settings", appState.currentUserId),
            ) {
                appState.navigate("/settings")
            }

            HorizontalDivider(
                color = colors.borderPrimary,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            MobileDrawerTextRow(stringResource(R.string.nav_sign_in), isActive = appState.currentRoute == "/sign-in") {
                appState.navigate("/sign-in")
            }
            MobileDrawerTextRow(stringResource(R.string.nav_create_account), isActive = appState.currentRoute == "/sign-up") {
                appState.navigate("/sign-up")
            }
        }
    }
}

@Composable
private fun MobileDrawerTextRow(
    label: String,
    isActive: Boolean,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeXl)
            .background(if (isActive) colors.tint else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            color = if (isActive) colors.btnTintedText else colors.textSecondary,
            fontSize = 15.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(colors.dangerRed),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badgeCount.toString(),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * Replicates User / Guest Profile Dropdown (`#more-settings` on tablet and bottom trigger on desktop sidebar),
 * matching `home__desktop-1440x900__auth-user-dropdown.png` & `home__tablet-834x1112__auth-user-dropdown.png`.
 */
@Composable
fun UserMoreSettingsDropdown(
    expanded: Boolean,
    appState: KurozoraAppState,
    isTabletMenu: Boolean,
    onDismiss: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val colors = LocalKurozoraColors.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier
            .width(216.dp)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
    ) {
        if (appState.isAuthenticated) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.nav_profile), color = colors.textPrimary, fontSize = 14.sp) },
                onClick = { onDismiss(); onNavigate("/me") }
            )
            if (!isTabletMenu) {
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.nav_notifications), color = colors.textPrimary, fontSize = 14.sp)
                            if (appState.showUnreadNotificationBadge && appState.unreadNotificationsCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(colors.tint)
                                )
                            }
                        }
                    },
                    onClick = { onDismiss(); onNavigate("/notifications") }
                )
            }
            if (isTabletMenu) {
                DropdownSectionHeading(stringResource(R.string.nav_section_personal))
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.nav_library), color = colors.textPrimary, fontSize = 14.sp) },
                    onClick = { onDismiss(); onNavigate("/library") }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.nav_favorites), color = colors.textPrimary, fontSize = 14.sp) },
                    onClick = { onDismiss(); onNavigate("/favorites") }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.nav_reminders), color = colors.textPrimary, fontSize = 14.sp) },
                    onClick = { onDismiss(); onNavigate("/reminders") }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.nav_recap), color = colors.textPrimary, fontSize = 14.sp) },
                    onClick = { onDismiss(); onNavigate("/recap") }
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.nav_settings), color = colors.textPrimary, fontSize = 14.sp) },
                onClick = { onDismiss(); onNavigate("/settings") }
            )
            HorizontalDivider(color = colors.borderPrimary)
            DropdownMenuItem(
                text = { Text(stringResource(R.string.nav_sign_out), color = colors.textPrimary, fontSize = 14.sp) },
                onClick = { onDismiss(); appState.requestSignOut() }
            )
        } else {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.nav_profile), color = colors.textPrimary, fontSize = 14.sp) },
                onClick = { onDismiss(); onNavigate("/me") }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.nav_library), color = colors.textPrimary, fontSize = 14.sp) },
                onClick = { onDismiss(); onNavigate("/library") }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.nav_settings), color = colors.textPrimary, fontSize = 14.sp) },
                onClick = { onDismiss(); onNavigate("/settings") }
            )
            HorizontalDivider(color = colors.borderPrimary)
            DropdownMenuItem(
                text = { Text(stringResource(R.string.nav_sign_in), color = colors.tint, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
                onClick = { onDismiss(); onNavigate("/sign-in") }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.nav_create_account), color = colors.textPrimary, fontSize = 14.sp) },
                onClick = { onDismiss(); onNavigate("/sign-up") }
            )
        }
    }
}

@Composable
private fun DropdownSectionHeading(title: String) {
    val colors = LocalKurozoraColors.current
    Text(
        text = title,
        color = colors.textSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 2.dp)
    )
}

/**
 * Replicates `[data-search-scope]` Quick Links & Live Search Suggestions overlay (`window.searchManager`).
 *
 * Uses a cancellable 200ms debounce wired to `kurozoraKit.search().getSearchSuggestions(...)`.
 */
@Composable
fun GlobalSearchOverlay(
    appState: KurozoraAppState,
    isDesktopXl: Boolean
) {
    val colors = LocalKurozoraColors.current
    val query = appState.globalSearchQuery.trim()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var isLoadingSuggestions by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    // Cancellable 200ms debounced live suggestions via KurozoraKit
    LaunchedEffect(query) {
        if (query.isEmpty()) {
            suggestions = emptyList()
            isLoadingSuggestions = false
            return@LaunchedEffect
        }
        isLoadingSuggestions = true
        delay(200L)
        val fetched = appState.fetchSearchSuggestions(query)
        suggestions = fetched
        isLoadingSuggestions = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.modalScrim)
            .clickable {
                keyboardController?.hide()
                appState.isSearchOverlayOpen = false
            }
    ) {
        Column(
            modifier = Modifier
                .align(if (isDesktopXl) Alignment.TopStart else Alignment.TopCenter)
                .padding(start = if (isDesktopXl) 16.dp else 0.dp, top = if (isDesktopXl) 56.dp else 0.dp)
                .widthIn(max = if (isDesktopXl) 380.dp else 672.dp)
                .fillMaxWidth()
                .clip(if (isDesktopXl) KurozoraDimens.ShapeXl else KurozoraDimens.ShapeBottomSheet)
                .background(colors.bgPrimary)
                .border(
                    1.dp,
                    colors.borderPrimary,
                    if (isDesktopXl) KurozoraDimens.ShapeXl else KurozoraDimens.ShapeBottomSheet
                )
                .pointerInput(Unit) {}
        ) {
            // Search Input Bar (h-12)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .background(colors.bgSecondary)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = stringResource(R.string.action_search),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (appState.globalSearchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.nav_search_placeholder),
                            color = colors.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                    BasicTextField(
                        value = appState.globalSearchQuery,
                        onValueChange = { appState.globalSearchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = colors.textPrimary,
                            fontSize = 14.sp
                        ),
                        cursorBrush = SolidColor(colors.tint),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                if (query.isNotEmpty()) {
                                    keyboardController?.hide()
                                    appState.navigateToSearch(query)
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                }
                if (appState.globalSearchQuery.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.action_search),
                        color = colors.tint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .clickable {
                                keyboardController?.hide()
                                appState.navigateToSearch(query)
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cd_reset_and_close),
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable {
                            keyboardController?.hide()
                            appState.globalSearchQuery = ""
                            appState.isSearchOverlayOpen = false
                        }
                )
            }

            // Live Suggestions or Quick Links
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.nav_quick_links),
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    UiCatalogData.quickLinks.forEach { (label, route) ->
                        Text(
                            text = label,
                            color = colors.textSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeMd)
                                .clickable {
                                    keyboardController?.hide()
                                    appState.navigate(route)
                                }
                                .padding(vertical = 6.dp)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.nav_live_suggestions),
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (isLoadingSuggestions) {
                            CircularProgressIndicator(
                                color = colors.tint,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    if (suggestions.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeLg)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                        ) {
                            suggestions.forEachIndexed { index, suggestion ->
                                if (index > 0) {
                                    HorizontalDivider(color = colors.borderPrimary.copy(alpha = 0.5f))
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            keyboardController?.hide()
                                            appState.navigateToSearch(suggestion)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = colors.tint,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = suggestion,
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    } else if (!isLoadingSuggestions) {
                        Text(
                            text = stringResource(R.string.nav_no_instant_suggestions, query),
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.tint)
                            .clickable {
                                keyboardController?.hide()
                                appState.navigateToSearch(query)
                            }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(R.string.nav_search_kurozora_for, query.uppercase()),
                            color = colors.btnTintedText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Native docked floating music player pill (`rounded-3xl border border-primary bg-blur shadow-lg`)
 * with real audio preview progress bar, buffering spinner, preview source / honest error fallback,
 * play/pause toggle, synced lyrics launcher, context menu (`View on >`, `Copy >`), and stop (`X`) button.
 */
@Composable
fun FloatingMusicPlayerBar(
    song: Song,
    appState: KurozoraAppState
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val attrs = song.attributes
    val artworkBg = parseHexColor(attrs.artwork?.backgroundColor, Color(0xFF1D4ED8))
    val artworkUrl = attrs.artwork.usableImageUrl()
    val effectiveDurationMs = SyncedLyricsHelper.resolveEffectiveDurationMs(
        playbackDurationMs = appState.playbackDurationMs,
        activeLyric = appState.nowPlayingLyrics ?: appState.nowPlayingLyricsList.firstOrNull(),
    )
    val playbackProgress = if (effectiveDurationMs > 0L) {
        (appState.playbackPositionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val preferredServiceEnum = remember(
        song.id,
        attrs.amID,
        attrs.spotifyID,
        attrs.youtubeID,
        attrs.deezerID,
        attrs.amazonID,
        appState.preferredMusicService,
    ) {
        ExternalLinkUtils.resolvePreferredStreamingService(song, appState.preferredMusicService)
    }
    val preferredService = preferredServiceEnum.displayName

    Box {
        Column(
            modifier = Modifier
                .widthIn(max = 468.dp)
                .fillMaxWidth()
                .shadow(12.dp, KurozoraDimens.Shape3Xl)
                .clip(KurozoraDimens.Shape3Xl)
                .background(colors.bgBlur)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.Shape3Xl)
                .pointerInput(Unit) {}
        ) {
            // Thin top audio progress / buffering indicator (LTR-locked so media timelines always advance left-to-right)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                if (appState.isSongBuffering) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                        color = colors.tint,
                        trackColor = colors.borderPrimary.copy(alpha = 0.3f),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(colors.borderPrimary.copy(alpha = 0.3f))
                    ) {
                        if (playbackProgress > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(playbackProgress)
                                    .background(colors.tint)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Left clickable area -> Opens Fullscreen Synced Lyrics (`[data-music-player-lyrics]`)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(KurozoraDimens.ShapeLg)
                        .clickable { appState.openSyncedLyricsOverlay(song, appState.nowPlayingLyricsList) }
                        .padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val albumFallbackPainter = painterResource(R.drawable.placeholder_music_album)
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(KurozoraDimens.ShapeLg)
                            .background(artworkBg)
                            .border(1.dp, colors.iconFrameBorder, KurozoraDimens.ShapeLg),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!artworkUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = artworkUrl,
                                contentDescription = attrs.title,
                                error = albumFallbackPainter,
                                fallback = albumFallbackPainter,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Image(
                                painter = albumFallbackPainter,
                                contentDescription = attrs.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = attrs.title,
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitleText = when {
                            appState.songPlaybackError != null -> appState.songPlaybackError.orEmpty()
                            appState.isSongBuffering -> stringResource(R.string.player_loading_preview)
                            !appState.previewSourceLabel.isNullOrBlank() -> "${attrs.artist} · ${appState.previewSourceLabel}"
                            else -> "${attrs.artist} · ${stringResource(R.string.player_tap_for_lyrics)}"
                        }
                        Text(
                            text = subtitleText,
                            color = if (appState.songPlaybackError != null) colors.dangerRed else colors.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Play/Pause or Buffering Spinner
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !appState.isSongBuffering) { appState.toggleCurrentSongPlayPause() },
                    contentAlignment = Alignment.Center
                ) {
                    if (appState.isSongBuffering) {
                        CircularProgressIndicator(
                            color = colors.tint,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (appState.isSongPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (appState.isSongPlaying) stringResource(R.string.player_pause) else stringResource(R.string.player_play),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                // Synced Lyrics button
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable { appState.openSyncedLyricsOverlay(song, appState.nowPlayingLyricsList) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Translate,
                        contentDescription = stringResource(R.string.player_synced_lyrics),
                        tint = colors.tint,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // More Settings (...) button
                Box {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable {
                                appState.activePlayerSubmenu = null
                                appState.isPlayerContextMenuOpen = !appState.isPlayerContextMenuOpen
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreHoriz,
                            contentDescription = stringResource(R.string.player_more_settings),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // `#music-player-menu` upward popover with nested submenus
                    DropdownMenu(
                        expanded = appState.isPlayerContextMenuOpen,
                        onDismissRequest = {
                            appState.isPlayerContextMenuOpen = false
                            appState.activePlayerSubmenu = null
                        },
                        modifier = Modifier
                            .width(248.dp)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                    ) {
                        when (appState.activePlayerSubmenu) {
                            null -> {
                                DropdownMenuItem(
                                    text = {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                if (appState.isSongPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                tint = colors.textPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(if (appState.isSongPlaying) stringResource(R.string.player_pause) else stringResource(R.string.player_play), color = colors.textPrimary, fontSize = 13.sp)
                                        }
                                    },
                                    onClick = {
                                        appState.toggleCurrentSongPlayPause()
                                        appState.isPlayerContextMenuOpen = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Translate, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                                            Text(stringResource(R.string.player_open_synced_lyrics), color = colors.textPrimary, fontSize = 13.sp)
                                        }
                                    },
                                    onClick = {
                                        appState.isPlayerContextMenuOpen = false
                                        appState.openSyncedLyricsOverlay(song, appState.nowPlayingLyricsList)
                                    }
                                )
                                HorizontalDivider(color = colors.borderPrimary)
                                DropdownMenuItem(
                                    text = {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                                            Text(stringResource(R.string.player_go_to_song), color = colors.textPrimary, fontSize = 13.sp)
                                        }
                                    },
                                    onClick = {
                                        appState.isPlayerContextMenuOpen = false
                                        appState.navigate("/songs/${song.id}")
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                                                Text(stringResource(R.string.player_view_on), color = colors.textPrimary, fontSize = 13.sp)
                                            }
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                        }
                                    },
                                    onClick = { appState.activePlayerSubmenu = "view_on" }
                                )
                                HorizontalDivider(color = colors.borderPrimary)
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                                                Text(stringResource(R.string.action_copy), color = colors.textPrimary, fontSize = 13.sp)
                                            }
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                        }
                                    },
                                    onClick = { appState.activePlayerSubmenu = "copy" }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Share, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                                            Text(stringResource(R.string.action_share), color = colors.textPrimary, fontSize = 13.sp)
                                        }
                                    },
                                    onClick = {
                                        appState.isPlayerContextMenuOpen = false
                                        if (!ExternalLinkUtils.shareTextLink(context, attrs.title, "https://kurozora.app/songs/${song.id}")) {
                                            appState.activeShareUrl = attrs.title to "https://kurozora.app/songs/${song.id}"
                                        }
                                    }
                                )
                                HorizontalDivider(color = colors.borderPrimary)
                                DropdownMenuItem(
                                    text = {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Close, contentDescription = null, tint = colors.dangerRed, modifier = Modifier.size(16.dp))
                                            Text(stringResource(R.string.player_stop_close), color = colors.dangerRed, fontSize = 13.sp)
                                        }
                                    },
                                    onClick = { appState.stopSongPlayback() }
                                )
                            }

                            "view_on" -> {
                                DropdownMenuItem(
                                    text = {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = colors.tint, modifier = Modifier.size(16.dp))
                                            Text(stringResource(R.string.player_view_on), color = colors.tint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                    },
                                    onClick = { appState.activePlayerSubmenu = null }
                                )
                                HorizontalDivider(color = colors.borderPrimary)
                                MusicStreamingService.ConcreteServices.forEach { service ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.player_view_on_service, service.displayName), color = colors.textPrimary, fontSize = 13.sp) },
                                        onClick = {
                                            appState.isPlayerContextMenuOpen = false
                                            appState.activePlayerSubmenu = null
                                            coroutineScope.launch {
                                                val url = SongLinkResolver.shared.resolveServiceUrl(song, service)
                                                if (!ExternalLinkUtils.openExternalUrl(context, url)) {
                                                    appState.presentAlert(service.displayName, url)
                                                }
                                            }
                                        }
                                    )
                                }
                            }

                            "copy" -> {
                                DropdownMenuItem(
                                    text = {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = colors.tint, modifier = Modifier.size(16.dp))
                                            Text(stringResource(R.string.action_copy), color = colors.tint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                    },
                                    onClick = { appState.activePlayerSubmenu = null }
                                )
                                HorizontalDivider(color = colors.borderPrimary)
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.player_copy_title), color = colors.textPrimary, fontSize = 13.sp) },
                                    onClick = {
                                        appState.isPlayerContextMenuOpen = false
                                        appState.activePlayerSubmenu = null
                                        clipboardManager.setText(AnnotatedString(attrs.title))
                                        appState.presentAlert(resources.getString(R.string.player_copy_title), resources.getString(R.string.song_copied_banner, attrs.title))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.player_copy_link), color = colors.textPrimary, fontSize = 13.sp) },
                                    onClick = {
                                        appState.isPlayerContextMenuOpen = false
                                        appState.activePlayerSubmenu = null
                                        val url = "https://kurozora.app/songs/${song.id}"
                                        clipboardManager.setText(AnnotatedString(url))
                                        appState.presentAlert(resources.getString(R.string.player_copy_link), resources.getString(R.string.song_copied_banner, url))
                                    }
                                )
                            }
                        }
                    }
                }

                // Close (X) Stop Button
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable { appState.stopSongPlayback() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.player_stop_playback),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Honest fallback action row when preview resolution or playback fails
            if (appState.songPlaybackError != null) {
                HorizontalDivider(color = colors.borderPrimary.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.dangerRed.copy(alpha = 0.12f))
                        .clickable {
                            coroutineScope.launch {
                                val url = SongLinkResolver.shared.resolveServiceUrl(song, preferredServiceEnum)
                                if (!ExternalLinkUtils.openExternalUrl(context, url)) {
                                    appState.presentAlert(preferredService, url)
                                }
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.player_listen_externally, preferredService),
                        color = colors.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_open),
                            color = colors.tint,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = stringResource(R.string.song_open_service_plain, preferredService),
                            tint = colors.tint,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Fullscreen expanded music player & synchronized karaoke lyrics overlay:
 * - Ambient `artwork.backgroundColor` vertical gradient + prominent rounded album artwork
 * - 30s Preview / Full Video (visible 16:9 Play-Store-compliant YouTube IFrame Player) mode toggle
 * - Auto-scrolling [LazyColumn] tracking active line with `lyricOffsetMs` compensation & word-by-word karaoke
 * - Persistent "Listen Full Song" streaming service bar (Preferred service + all 6 official services)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FullscreenLyricsOverlay(
    song: Song,
    appState: KurozoraAppState
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val attrs = song.attributes
    val youtubeId = attrs.youtubeID?.trim()?.takeIf { it.isNotBlank() }
    val isVideoMode = appState.isFullscreenVideoMode && youtubeId != null
    val activeLyric = appState.nowPlayingLyrics ?: appState.nowPlayingLyricsList.firstOrNull()
    val lyricLines = activeLyric?.attributes?.lines.orEmpty()
    val lyricOffsetMs = activeLyric?.attributes?.lyricOffsetMs
    val artworkBg = parseHexColor(attrs.artwork?.backgroundColor, colors.tint)
    val artworkUrl = attrs.artwork.usableImageUrl()
    val albumFallbackPainter = painterResource(R.drawable.placeholder_music_album)
    val ambientBackground = remember(artworkBg, colors.bgPrimary) {
        Brush.verticalGradient(
            0.0f to artworkBg.copy(alpha = 0.34f),
            0.42f to colors.bgPrimary,
            1.0f to colors.bgPrimary,
        )
    }
    val agentTypes = remember(activeLyric) {
        activeLyric?.attributes?.agents.orEmpty().associate { it.key to (it.type ?: "vocal") }
    }
    val availableTranslationLangs = remember(lyricLines) {
        lyricLines
            .flatMap { it.translations }
            .map { it.language.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }
    val hasTransliterations = remember(lyricLines) {
        lyricLines.any { it.transliterations.any { t -> t.text.isNotBlank() } }
    }

    val effectiveDurationMs = SyncedLyricsHelper.resolveEffectiveDurationMs(
        playbackDurationMs = if (isVideoMode) appState.youtubePlaybackDurationMs else appState.playbackDurationMs,
        activeLyric = activeLyric,
    )

    var isScrubbing by remember(song.id) { mutableStateOf(false) }
    var scrubPositionMs by remember(song.id) { mutableLongStateOf(0L) }
    var youtubeSeekRequest by remember(song.id) { mutableStateOf<Pair<Long, Long>?>(null) }
    var youtubeEmbedErrorCode by remember(song.id, youtubeId) { mutableStateOf<Int?>(null) }

    val displayPositionMs = when {
        isVideoMode -> appState.youtubePlaybackPositionMs.coerceAtLeast(0L)
        isScrubbing -> scrubPositionMs
        else -> appState.playbackPositionMs.coerceIn(0L, effectiveDurationMs)
    }

    val effectiveLyricPositionMs = SyncedLyricsHelper.computeEffectiveLyricPositionMs(
        playbackPositionMs = displayPositionMs,
        lyricOffsetMs = lyricOffsetMs,
    )
    val activeLineIndex = SyncedLyricsHelper.findActiveLineIndex(
        lines = lyricLines,
        effectivePositionMs = effectiveLyricPositionMs,
    )
    val fallbackLyrics = attrs.lyrics?.takeIf { it.isNotBlank() } ?: attrs.originalLyrics?.takeIf { it.isNotBlank() }
    val listState = rememberLazyListState()
    val preferredServiceEnum = remember(
        song.id,
        attrs.amID,
        attrs.spotifyID,
        attrs.youtubeID,
        attrs.deezerID,
        attrs.amazonID,
        appState.preferredMusicService,
    ) {
        ExternalLinkUtils.resolvePreferredStreamingService(song, appState.preferredMusicService)
    }
    val preferredService = preferredServiceEnum.displayName

    val launchStreamingService: (MusicStreamingService) -> Unit = { service ->
        coroutineScope.launch {
            val resolved = ExternalLinkUtils.resolvePreferredStreamingService(song, service)
            val url = SongLinkResolver.shared.resolveServiceUrl(song, resolved)
            if (!ExternalLinkUtils.openExternalUrl(context, url)) {
                appState.presentAlert(resolved.displayName, url)
            }
        }
    }

    val seekToLyricLine: (Long) -> Unit = { targetMs ->
        if (isVideoMode) {
            youtubeSeekRequest = targetMs to System.nanoTime()
        } else {
            appState.seekSongTo(targetMs)
            if (!appState.isSongPlaying && !appState.isSongBuffering) {
                appState.toggleCurrentSongPlayPause()
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {},
        color = colors.bgPrimary,
    ) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideDesktop = maxWidth >= 1200.dp
        val isExpandedTablet = maxWidth >= 840.dp && !isWideDesktop
        val isWideLayout = isWideDesktop || isExpandedTablet
        val heroArtworkSize = if (isWideDesktop) 300.dp else 224.dp

        LaunchedEffect(activeLineIndex, isScrubbing, isWideLayout) {
            if (!isScrubbing && activeLineIndex >= 0 && lyricLines.isNotEmpty()) {
                val heroListItemOffset = if (isWideLayout) 0 else 1
                listState.animateScrollToItem((activeLineIndex - 1 + heroListItemOffset).coerceAtLeast(0))
            }
        }

        Column(
            modifier = Modifier
                .widthIn(max = if (isWideDesktop) 1440.dp else maxWidth)
                .fillMaxSize()
                .align(Alignment.TopCenter)
                .background(ambientBackground)
                .pointerInput(Unit) {}
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
        // Header with prominent album artwork thumbnail, title/artist, close & stop controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.bgSecondary.copy(alpha = 0.88f))
                    .border(1.dp, colors.borderPrimary, CircleShape)
                    .clickable {
                        appState.setFullscreenVideoMode(false)
                        appState.isLyricsOverlayOpen = false
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_done), tint = colors.textPrimary, modifier = Modifier.size(20.dp))
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Crisp persistent album artwork in top header (always visible while scrolling lyrics)
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .shadow(8.dp, RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                        .background(artworkBg)
                        .border(1.dp, colors.iconFrameBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!artworkUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = artworkUrl,
                            contentDescription = attrs.title,
                            error = albumFallbackPainter,
                            fallback = albumFallbackPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = albumFallbackPainter,
                            contentDescription = attrs.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = attrs.title,
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = attrs.artist,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.bgSecondary.copy(alpha = 0.88f))
                    .border(1.dp, colors.borderPrimary, CircleShape)
                    .clickable { appState.stopSongPlayback() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = stringResource(R.string.player_stop_playback),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        // 30s Preview / Full Video Switcher when YouTube ID is available
        if (youtubeId != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeFull)
                    .background(colors.bgSecondary.copy(alpha = 0.88f))
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val previewSelected = !isVideoMode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(KurozoraDimens.ShapeFull)
                        .background(if (previewSelected) colors.tint else Color.Transparent)
                        .clickable {
                            if (isVideoMode) {
                                youtubeEmbedErrorCode = null
                                appState.setFullscreenVideoMode(false)
                                appState.playAudioPreviewDirect(song, activeLyric, appState.nowPlayingLyricsList)
                            }
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.music_mode_preview_short),
                        color = if (previewSelected) colors.btnTintedText else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(KurozoraDimens.ShapeFull)
                        .background(if (isVideoMode) colors.tint else Color.Transparent)
                        .clickable {
                            if (!isVideoMode) {
                                youtubeEmbedErrorCode = null
                                appState.setFullscreenVideoMode(true)
                            }
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.music_mode_full_video_short),
                        color = if (isVideoMode) colors.btnTintedText else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Compliant Visible 16:9 YouTube IFrame Player in Full Video mode (drives live synced lyrics!)
        if (isVideoMode && youtubeId != null) {
            Spacer(modifier = Modifier.height(10.dp))
            InAppYouTubeMusicPlayer(
                videoId = youtubeId,
                autoPlay = true,
                seekRequest = youtubeSeekRequest,
                onPlaybackUpdate = { posMs, durMs, playing ->
                    appState.updateYoutubePlaybackState(posMs, durMs, playing)
                },
                onPlayerError = { code ->
                    youtubeEmbedErrorCode = code
                },
            )
            if (youtubeEmbedErrorCode != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.dangerRed.copy(alpha = 0.14f))
                        .clickable { launchStreamingService(MusicStreamingService.YOUTUBE) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.player_listen_externally, MusicStreamingService.YOUTUBE.displayName),
                        color = colors.textPrimary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.action_open),
                        color = colors.tint,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }

        // Track / Language Switcher when multiple SongLyric tracks are returned
        if (appState.nowPlayingLyricsList.size > 1) {
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                appState.nowPlayingLyricsList.forEachIndexed { idx, track ->
                    val selected = idx == appState.selectedLyricsTrackIndex
                    val langLabel = track.attributes.language?.let { ExternalLinkUtils.languageDisplayName(it) }
                        ?: track.attributes.source
                        ?: stringResource(R.string.player_lyrics_track_fmt, idx + 1)
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeFull)
                            .background(if (selected) colors.tint else colors.bgSecondary)
                            .border(1.dp, if (selected) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeFull)
                            .clickable { appState.selectLyricsTrack(idx) }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = langLabel,
                            color = if (selected) colors.btnTintedText else colors.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Quick metadata strip (language, timing mode, line count)
        if (activeLyric != null && lyricLines.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                activeLyric.attributes.language?.takeIf { it.isNotBlank() }?.let { lang ->
                    Text(
                        text = ExternalLinkUtils.languageDisplayName(lang),
                        color = colors.tint,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                activeLyric.attributes.timing?.takeIf { it.isNotBlank() }?.let { timing ->
                    Text(
                        text = "· ${timing.replaceFirstChar { it.uppercase() }} Sync",
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = stringResource(R.string.player_lyrics_lines_count, lyricLines.size),
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Auto-Scrolling Synchronized Lyrics LazyColumn with persistent artwork on wide layouts
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (isWideLayout) {
                FullscreenLyricsArtwork(
                    artworkUrl = artworkUrl,
                    title = attrs.title,
                    artworkBg = artworkBg,
                    frameBorder = colors.iconFrameBorder,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(heroArtworkSize)
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = if (isWideLayout) heroArtworkSize + 24.dp else 0.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!isWideLayout) {
                    item(key = "hero_album_artwork") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            FullscreenLyricsArtwork(
                                artworkUrl = artworkUrl,
                                title = attrs.title,
                                artworkBg = artworkBg,
                                frameBorder = colors.iconFrameBorder,
                                modifier = Modifier.size(196.dp)
                            )
                        }
                    }
                }

            when {
                appState.isLyricsLoading && lyricLines.isEmpty() -> {
                    item(key = "lyrics_loading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = colors.tint, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(stringResource(R.string.player_loading_lyrics), color = colors.textSecondary, fontSize = 14.sp)
                        }
                    }
                }
                lyricLines.isEmpty() && fallbackLyrics != null -> {
                    item(key = "lyrics_static") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.player_static_lyrics),
                                color = colors.tint,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = fallbackLyrics,
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                lineHeight = 25.sp
                            )
                        }
                    }
                }
                lyricLines.isEmpty() -> {
                    item(key = "lyrics_empty") {
                        Text(
                            text = stringResource(R.string.player_no_synced_lyrics, attrs.title),
                            color = colors.textSecondary,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        )
                    }
                }
                else -> {
                    itemsIndexed(
                        items = lyricLines,
                        key = { idx, line -> "${line.key ?: line.position}_${line.beginMs ?: idx}_$idx" }
                    ) { idx, line ->
                        val isActive = idx == activeLineIndex
                        val isPastLine = activeLineIndex >= 0 && idx < activeLineIndex
                        val textAlpha = if (isActive) 1.0f else if (isPastLine) 0.52f else 0.42f
                        val timestampMs = (line.beginMs ?: (idx * 4000)).toLong()
                        val seekTargetMs = SyncedLyricsHelper.lyricTimestampToPlaybackMs(timestampMs, lyricOffsetMs)
                        val isInterlude = line.text.isBlank() && line.words.isEmpty()

                        if (isInterlude) {
                            Row(
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeLg)
                                    .clickable { seekToLyricLine(seekTargetMs) }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                repeat(3) { dotIdx ->
                                    Box(
                                        modifier = Modifier
                                            .size(13.dp)
                                            .clip(CircleShape)
                                            .background(
                                                (if (isActive) colors.tint else colors.textPrimary).copy(
                                                    alpha = if (isActive) 0.95f - (dotIdx * 0.2f) else 0.25f
                                                )
                                            )
                                    )
                                }
                            }
                        } else {
                            val lineText = line.text.ifBlank {
                                line.words.joinToString("") { w -> if (w.trailingSpace) "${w.text} " else w.text }.trim()
                            }
                            val romaji = line.transliterations.firstOrNull()?.text.orEmpty()
                            val agentTag = line.agent?.takeIf { it.isNotBlank() }?.let { key ->
                                val type = agentTypes[key]
                                if (!type.isNullOrBlank()) "$key · $type" else key
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KurozoraDimens.ShapeXl)
                                    .background(if (isActive) colors.bgSecondary.copy(alpha = 0.65f) else Color.Transparent)
                                    .clickable { seekToLyricLine(seekTargetMs) }
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                // Timestamp + Agent / Song Part metadata row
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (line.beginMs != null) {
                                        Text(
                                            text = ExternalLinkUtils.formatLyricTimestamp(line.beginMs),
                                            color = if (isActive) colors.tint else colors.textSecondary.copy(alpha = 0.7f),
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (agentTag != null) {
                                        Box(
                                            modifier = Modifier
                                                .clip(KurozoraDimens.ShapeMd)
                                                .background(colors.bgSecondary)
                                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = agentTag.uppercase(),
                                                color = colors.textSecondary,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    line.songPart?.takeIf { it.isNotBlank() }?.let { part ->
                                        Text(
                                            text = part,
                                            color = colors.textSecondary.copy(alpha = 0.75f),
                                            fontSize = 10.sp
                                        )
                                    }
                                }

                                if (appState.showLyricsRomaji && romaji.isNotBlank()) {
                                    Text(
                                        text = romaji,
                                        color = (if (isActive) colors.tint else colors.textPrimary).copy(alpha = textAlpha),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                if (SyncedLyricsHelper.hasTimedWords(line)) {
                                    val annotatedLine = buildAnnotatedString {
                                        line.words.forEach { word ->
                                            val wordState = SyncedLyricsHelper.resolveWordHighlightState(
                                                word = word,
                                                effectivePositionMs = effectiveLyricPositionMs,
                                                lineIsActive = isActive,
                                                lineIsPast = isPastLine,
                                            )
                                            val wordColor = when {
                                                !isActive -> colors.textPrimary.copy(alpha = textAlpha)
                                                wordState == WordHighlightState.ACTIVE -> colors.tint
                                                wordState == WordHighlightState.SUNG -> colors.textPrimary
                                                else -> colors.textPrimary.copy(alpha = 0.45f)
                                            }
                                            withStyle(
                                                SpanStyle(
                                                    color = wordColor,
                                                    fontWeight = if (wordState == WordHighlightState.ACTIVE && isActive) {
                                                        FontWeight.Black
                                                    } else {
                                                        FontWeight.ExtraBold
                                                    }
                                                )
                                            ) {
                                                append(word.text)
                                                if (word.trailingSpace) append(" ")
                                            }
                                        }
                                    }
                                    Text(
                                        text = annotatedLine,
                                        fontSize = 20.sp,
                                        lineHeight = 27.sp
                                    )
                                } else {
                                    Text(
                                        text = lineText,
                                        color = colors.textPrimary.copy(alpha = textAlpha),
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeight = 27.sp
                                    )
                                }

                                val translationText = if (appState.lyricsTranslationLanguage.isNotBlank()) {
                                    line.translations.firstOrNull {
                                        it.language.startsWith(appState.lyricsTranslationLanguage, ignoreCase = true)
                                    }?.text.orEmpty()
                                } else ""
                                if (translationText.isNotBlank()) {
                                    Text(
                                        text = translationText,
                                        color = colors.textSecondary.copy(alpha = if (isActive) 0.95f else 0.6f),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // Bottom Controls Card (Audio Scrubber in Preview mode + Lyrics Options + Persistent Streaming Service Bar)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.Shape2Xl)
                .background(colors.bgSecondary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.Shape2Xl)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isVideoMode) {
                if (appState.songPlaybackError != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.dangerRed.copy(alpha = 0.14f))
                            .clickable { launchStreamingService(preferredServiceEnum) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = appState.songPlaybackError.orEmpty(),
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.player_open_service, preferredService),
                            color = colors.tint,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }

                // Lock audio timeline & timestamps LTR even under RTL locales (Arabic)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Slider(
                        value = displayPositionMs.toFloat().coerceIn(0f, effectiveDurationMs.toFloat().coerceAtLeast(1f)),
                        onValueChange = { value ->
                            isScrubbing = true
                            scrubPositionMs = value.toLong().coerceIn(0L, effectiveDurationMs)
                        },
                        onValueChangeFinished = {
                            val target = scrubPositionMs
                            isScrubbing = false
                            appState.seekSongTo(target)
                        },
                        valueRange = 0f..effectiveDurationMs.toFloat().coerceAtLeast(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = colors.tint,
                            activeTrackColor = colors.tint,
                            inactiveTrackColor = colors.borderPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = SyncedLyricsHelper.formatPlaybackTime(displayPositionMs),
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = when {
                                appState.isSongBuffering -> stringResource(R.string.player_loading_preview)
                                !appState.previewSourceLabel.isNullOrBlank() -> appState.previewSourceLabel.orEmpty()
                                else -> stringResource(R.string.player_30s_preview)
                            },
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = SyncedLyricsHelper.formatPlaybackTime(effectiveDurationMs),
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isVideoMode) {
                    // Stop & Close button
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(colors.bgPrimary)
                            .border(1.dp, colors.borderPrimary, CircleShape)
                            .clickable { appState.stopSongPlayback() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = stringResource(R.string.player_stop_playback),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Play / Pause / Buffering primary transport button
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(colors.tint)
                            .clickable(enabled = !appState.isSongBuffering) { appState.toggleCurrentSongPlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (appState.isSongBuffering) {
                            CircularProgressIndicator(
                                color = colors.btnTintedText,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (appState.isSongPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (appState.isSongPlaying) stringResource(R.string.player_pause) else stringResource(R.string.player_play),
                                tint = colors.btnTintedText,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                } else {
                    // Full Video sync status pill (native YouTube controls sit unobstructed inside the 16:9 player)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = colors.tint,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${SyncedLyricsHelper.formatPlaybackTime(displayPositionMs)} / ${SyncedLyricsHelper.formatPlaybackTime(effectiveDurationMs)}",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Lyrics Options Button & Popover (`[data-lyrics-options]` & `[data-lyrics-options-menu]`)
                Box {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(colors.bgPrimary)
                            .border(1.dp, colors.borderPrimary, CircleShape)
                            .clickable { appState.isLyricsOptionsMenuOpen = !appState.isLyricsOptionsMenuOpen },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Translate,
                            contentDescription = stringResource(R.string.player_lyrics_options),
                            tint = colors.tint,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = appState.isLyricsOptionsMenuOpen,
                        onDismissRequest = { appState.isLyricsOptionsMenuOpen = false },
                        modifier = Modifier
                            .width(220.dp)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                    ) {
                        Text(
                            text = stringResource(R.string.player_lyrics_translation),
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                        val offLabel = stringResource(R.string.settings_off)
                        val translationOptions = buildList {
                            add("" to offLabel)
                            val langs = availableTranslationLangs.ifEmpty { listOf("en", "tr") }
                            langs.forEach { code ->
                                add(code to ExternalLinkUtils.languageDisplayName(code))
                            }
                        }.distinctBy { it.first.lowercase() }

                        translationOptions.forEach { (code, label) ->
                            val selected = appState.lyricsTranslationLanguage.equals(code, ignoreCase = true)
                            DropdownMenuItem(
                                text = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (selected) "✓" else " ", color = colors.tint, fontWeight = FontWeight.Bold)
                                        Text(label, color = colors.textPrimary, fontSize = 13.sp)
                                    }
                                },
                                onClick = { appState.lyricsTranslationLanguage = code }
                            )
                        }
                        if (hasTransliterations || lyricLines.isEmpty()) {
                            HorizontalDivider(color = colors.borderPrimary)
                            DropdownMenuItem(
                                text = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (appState.showLyricsRomaji) "✓" else " ", color = colors.tint, fontWeight = FontWeight.Bold)
                                        Text(stringResource(R.string.player_lyrics_romaji), color = colors.textPrimary, fontSize = 13.sp)
                                    }
                                },
                                onClick = { appState.showLyricsRomaji = !appState.showLyricsRomaji }
                            )
                        }
                    }
                }
            }

            // Authentic Monochrome Brand Streaming Service Icon Bar (All 6 Services)
            HorizontalDivider(color = colors.borderPrimary.copy(alpha = 0.65f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MusicStreamingService.ConcreteServices.forEach { service ->
                    val isPreferred = service == preferredServiceEnum
                    val hasDirectId = ExternalLinkUtils.hasDirectServiceId(song, service)
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                if (isPreferred) colors.tint.copy(alpha = 0.18f)
                                else colors.bgSecondary.copy(alpha = 0.78f)
                            )
                            .border(
                                width = if (isPreferred) 1.2.dp else 1.dp,
                                color = if (isPreferred) colors.tint else if (hasDirectId) colors.borderPrimary else colors.borderPrimary.copy(alpha = 0.65f),
                                shape = CircleShape
                            )
                            .clickable { launchStreamingService(service) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(service.brandIconRes()),
                            contentDescription = service.displayName,
                            tint = if (isPreferred) colors.tint else if (hasDirectId) colors.textPrimary else colors.textSecondary,
                            modifier = Modifier.size(22.dp)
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
private fun FullscreenLyricsArtwork(
    artworkUrl: String?,
    title: String,
    artworkBg: Color,
    frameBorder: Color,
    modifier: Modifier,
) {
    val albumFallbackPainter = painterResource(R.drawable.placeholder_music_album)
    Box(
        modifier = modifier
            .shadow(18.dp, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(artworkBg, Color(0xFF0F172A))))
            .border(1.dp, frameBorder, RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (!artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = title,
                error = albumFallbackPainter,
                fallback = albumFallbackPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Image(
                painter = albumFallbackPainter,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@DrawableRes
internal fun MusicStreamingService.brandIconRes(): Int = when (this) {
    MusicStreamingService.AUTO,
    MusicStreamingService.APPLE_MUSIC -> R.drawable.ic_brand_apple_music
    MusicStreamingService.SPOTIFY -> R.drawable.ic_brand_spotify
    MusicStreamingService.YOUTUBE_MUSIC -> R.drawable.ic_brand_youtube_music
    MusicStreamingService.YOUTUBE -> R.drawable.ic_brand_youtube
    MusicStreamingService.DEEZER -> R.drawable.ic_brand_deezer
    MusicStreamingService.AMAZON_MUSIC -> R.drawable.ic_brand_amazon_music
}

/**
 * Replicates Global `#alert` Modal (`window.alertManager` in `global-shell-clean.html` lines 1173–1227).
 */
@Composable
fun GlobalAlertModal(
    title: String,
    message: String,
    onDismiss: () -> Unit
) {
    val colors = LocalKurozoraColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeLg)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
        ) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(16.dp)
            )
            HorizontalDivider(color = colors.borderPrimary)
            Text(
                text = message,
                color = colors.textPrimary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(16.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgSecondary)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.tint)
                        .clickable { onDismiss() }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_ok),
                        color = colors.btnTintedText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * Replicates Global `#subscription-sheet` Modal (`window.subscriptionSheetManager` in `global-shell-clean.html` lines 1228–1295).
 */
@Composable
fun GlobalSubscriptionSheetModal(
    payload: app.kurozora.ui.state.SubscriptionSheetPayload,
    onDismiss: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val colors = LocalKurozoraColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeLg)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
        ) {
            Text(
                text = payload.title,
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(16.dp)
            )
            HorizontalDivider(color = colors.borderPrimary)
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = payload.message,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
                Text(
                    text = if (payload.tipJarEnabled) {
                        stringResource(R.string.sub_sheet_available_plus_pro)
                    } else {
                        stringResource(R.string.sub_sheet_available_plus)
                    },
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgSecondary)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.bgTertiary)
                            .clickable { onDismiss() }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(stringResource(R.string.sub_sheet_not_now), color = colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (payload.tipJarEnabled) {
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .background(colors.tint)
                                .clickable { onNavigate("/tip-jar") }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(stringResource(R.string.sub_sheet_tip_jar), color = colors.btnTintedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.tint)
                            .clickable { onNavigate("/kurozora-plus") }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(stringResource(R.string.sub_sheet_see_plus), color = colors.btnTintedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/**
 * Replicates `#search-hint` ("Search Tips — Unleash your inner ninja and master the art of finding your favorites, no Sharingan required!")
 * observed on `/anime`, `/manga`, `/games`, `/search`.
 */
@Composable
fun SearchTipsModal(onDismiss: () -> Unit) {
    val colors = LocalKurozoraColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeLg)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.search_tips_title), color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.search_tips_subtitle),
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
            }
            HorizontalDivider(color = colors.borderPrimary)
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SearchTipItem(stringResource(R.string.search_tips_shortcuts_title), stringResource(R.string.search_tips_shortcuts_desc))
                SearchTipItem(stringResource(R.string.search_tips_exact_title), stringResource(R.string.search_tips_exact_desc))
                SearchTipItem(stringResource(R.string.search_tips_exclude_title), stringResource(R.string.search_tips_exclude_desc))
                SearchTipItem(stringResource(R.string.search_tips_include_title), stringResource(R.string.search_tips_include_desc))
                SearchTipItem(stringResource(R.string.search_tips_filter_title), stringResource(R.string.search_tips_filter_desc))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgSecondary)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.tint)
                        .clickable { onDismiss() }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(R.string.search_tips_got_it), color = colors.btnTintedText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SearchTipItem(title: String, codeDesc: String) {
    val colors = LocalKurozoraColors.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(codeDesc, color = colors.textSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    }
}

/**
 * Replicates `#episode-share` / `#share` modal observed on `/episodes/{slug}` and `/songs/{slug}`,
 * wired to real Android `ClipboardManager`, `Intent.ACTION_SEND` share sheet, and platform share intents.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SocialShareModal(
    title: String,
    url: String,
    onDismiss: () -> Unit,
    onCopied: (Boolean) -> Unit,
    onShared: () -> Unit = onDismiss,
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeLg)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.share_title_fmt, title),
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { onDismiss() }
                )
            }
            HorizontalDivider(color = colors.borderPrimary)
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Primary Native Android Share Sheet CTA (`Intent.ACTION_SEND`)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.tint)
                        .clickable {
                            ExternalLinkUtils.shareTextLink(context, title, url)
                            onShared()
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        tint = colors.btnTintedText,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_share).uppercase(),
                        color = colors.btnTintedText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Telegram", "Reddit", "Twitter / X", "WhatsApp", "Discord", "KakaoTalk", "Pinterest", "Tumblr", "LinkedIn").forEach { platform ->
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                .clickable {
                                    val platformUrl = ExternalLinkUtils.buildPlatformShareUrl(platform, title, url)
                                    val opened = if (platformUrl != null) {
                                        ExternalLinkUtils.openExternalUrl(context, platformUrl)
                                    } else {
                                        ExternalLinkUtils.shareTextLink(context, title, url)
                                    }
                                    if (opened) {
                                        onShared()
                                    } else {
                                        ExternalLinkUtils.shareTextLink(context, title, url)
                                        onShared()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(platform, color = colors.textPrimary, fontSize = 12.sp)
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.bgSecondary)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = url,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.share_copy_link),
                        color = colors.tint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable {
                                val copied = ExternalLinkUtils.copyToClipboard(context, title, url)
                                onCopied(copied)
                            }
                            .padding(start = 8.dp)
                    )
                }
            }
        }
    }
}

/**
 * Minimal native Android centered copyright footer (`© 2018–{year} Kurozora`).
 * Preserves legacy callback parameters so all existing call sites transition cleanly.
 */
@Composable
fun KurozoraGlobalFooter(
    onNavigate: (String) -> Unit = {},
    onExternalLink: ((String, String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resolvedExternalLink = remember(onExternalLink, context) {
        onExternalLink ?: { _, url -> ExternalLinkUtils.openExternalUrl(context, url) }
    }
    val colors = LocalKurozoraColors.current
    val currentYear = remember { runCatching { java.time.LocalDate.now().year }.getOrDefault(2026) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "© 2018–$currentYear Kurozora",
            color = colors.textSecondary.copy(alpha = 0.55f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            textAlign = TextAlign.Center
        )
    }
    // Keep reference for callers / future clickable footer links without dead stub lambdas.
    @Suppress("UNUSED_EXPRESSION")
    resolvedExternalLink
}

internal fun isRouteActive(
    currentRoute: String,
    navRoute: String,
    currentUserId: String = "",
): Boolean {
    val cleanCurrent = currentRoute.substringBefore("?").trimEnd('/').ifEmpty { "/" }
    val ownIds = buildSet {
        add("me")
        if (currentUserId.isNotBlank()) add(currentUserId)
    }
    return when (navRoute) {
        "/" -> cleanCurrent == "/" || (cleanCurrent.startsWith("/explore") && cleanCurrent != "/explore/recap")
        "/recap" -> cleanCurrent == "/recap" || cleanCurrent == "/explore/recap"
        "/kotodama" -> cleanCurrent == "/kotodama" || cleanCurrent.startsWith("/kotodama/")
        "/settings" -> cleanCurrent == "/settings" || cleanCurrent.startsWith("/settings/") ||
            cleanCurrent == "/profile/settings" || cleanCurrent.startsWith("/profile/settings/")
        "/leaderboard" -> cleanCurrent == "/leaderboard" || cleanCurrent.startsWith("/leaderboard/") ||
            cleanCurrent == "/leaderboards" || cleanCurrent.startsWith("/leaderboards/")
        "/library" -> {
            cleanCurrent == "/library" || cleanCurrent.startsWith("/library/") ||
                cleanCurrent == "/animelist" || cleanCurrent == "/mangalist" || cleanCurrent == "/gamelist" ||
                ownIds.any { id ->
                    cleanCurrent == "/profile/$id/anime" ||
                        cleanCurrent == "/profile/$id/manga" ||
                        cleanCurrent == "/profile/$id/games"
                }
        }
        "/favorites" -> {
            cleanCurrent == "/favorites" || cleanCurrent.startsWith("/favorites/") ||
                ownIds.any { id ->
                    cleanCurrent == "/profile/$id/anime/favorites" ||
                        cleanCurrent == "/profile/$id/manga/favorites" ||
                        cleanCurrent == "/profile/$id/games/favorites"
                }
        }
        "/reminders" -> {
            cleanCurrent == "/reminders" || cleanCurrent.startsWith("/reminders/") ||
                ownIds.any { id ->
                    cleanCurrent == "/profile/$id/anime/reminders" ||
                        cleanCurrent == "/profile/$id/manga/reminders" ||
                        cleanCurrent == "/profile/$id/games/reminders"
                }
        }
        else -> cleanCurrent == navRoute || cleanCurrent.startsWith("$navRoute/")
    }
}
