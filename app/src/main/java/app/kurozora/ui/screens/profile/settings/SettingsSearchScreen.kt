package app.kurozora.ui.screens.profile.settings

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * Searchable settings entry indexing a preference across all 10 Mihon-style categories.
 */
data class SettingsSearchResult(
    val key: String,
    val title: String,
    val subtitle: String,
    val category: SettingsCategory,
    val groupTitle: String,
    val keywords: List<String> = emptyList(),
) {
    val breadcrumb: String
        get() = "${category.title} > $groupTitle"
}

/**
 * Pure JVM-testable index of every preference across all 10 Settings sub-screens.
 */
fun buildSettingsSearchIndex(
    isAuthenticated: Boolean = true,
): List<SettingsSearchResult> = buildList {
    // 1. Account
    if (!isAuthenticated) {
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_GUEST_SIGN_IN,
                title = "Sign In or Create Account",
                subtitle = "Sign in to sync your library, profile, sessions, and reminders",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Account",
                keywords = listOf("login", "sign in", "sign up", "register", "auth"),
            )
        )
    } else {
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_EDIT_PROFILE,
                title = "Edit Profile",
                subtitle = "Edit display name, username, biography, avatar, and banner",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Profile",
                keywords = listOf("edit profile", "avatar", "banner", "username", "nickname", "bio", "profile"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_DISPLAY_NAME,
                title = "Display Name",
                subtitle = "Update your public Kurozora profile name",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Profile",
                keywords = listOf("nickname", "name", "profile"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_BIO,
                title = "Biography",
                subtitle = "Edit the bio shown on your profile",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Profile",
                keywords = listOf("bio", "about me", "description", "profile"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_AVATAR,
                title = "Upload Avatar",
                subtitle = "Pick a new profile photo from your device",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Profile",
                keywords = listOf("avatar", "photo", "picture", "image"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_BANNER,
                title = "Upload Banner",
                subtitle = "Pick a new header banner image from your device",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Profile",
                keywords = listOf("banner", "cover", "header", "image"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_EMAIL_VERIFICATION,
                title = "Confirm Your Email Address",
                subtitle = "Verify your email address or resend the verification link",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Account & Security",
                keywords = listOf("verify", "email", "confirm", "resend", "verification"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_USERNAME_EMAIL,
                title = "Personal Information",
                subtitle = "Update your @username, email address, and verification status",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Account & Security",
                keywords = listOf("email", "username", "handle", "personal info", "pending email"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_PASSWORD_RESET,
                title = "Change Password",
                subtitle = "Update your password or send a password reset link",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Account & Security",
                keywords = listOf("password", "change password", "reset", "security", "forgot"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_2FA,
                title = "Two-Factor Authentication",
                subtitle = "Set up an authenticator app and manage recovery codes",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Account & Security",
                keywords = listOf("2fa", "mfa", "totp", "security", "two factor", "recovery codes", "authenticator"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_PASSKEYS,
                title = "Passkeys",
                subtitle = "Manage passwordless passkeys for sign-in and identity confirmation",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Account & Security",
                keywords = listOf("passkey", "passkeys", "webauthn", "fido", "biometric", "passwordless"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_APP_LOCK,
                title = "App Lock",
                subtitle = "Require fingerprint, face unlock, or screen lock to open Kurozora",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Account & Security",
                keywords = listOf("app lock", "biometric", "fingerprint", "face", "pin", "privacy", "security"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_APP_LOCK_TIMEOUT,
                title = "Auto-Lock Timer",
                subtitle = "Choose how soon App Lock engages after leaving the app",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Account & Security",
                keywords = listOf("app lock", "timeout", "timer", "auto lock", "immediately"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_SWITCHER,
                title = "Switch Saved Account",
                subtitle = "Switch between accounts saved on this device or add another",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Account & Security",
                keywords = listOf("multi account", "accounts", "switch", "add account"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_SESSIONS,
                title = "Active Sessions",
                subtitle = "Review and sign out active devices and tokens",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Account & Security",
                keywords = listOf("sessions", "devices", "tokens", "security"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_CONTRIBUTIONS,
                title = "Contributions",
                subtitle = "Suggest catalog edits, follow your contributions, and review changes",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Account & Security",
                keywords = listOf("contributions", "contribute", "edit", "catalog", "review", "staff", "suggest"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_BLOCKED,
                title = "Blocked Accounts",
                subtitle = "Manage and unblock blocked users",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Account & Security",
                keywords = listOf("blocked", "unblock", "block list", "mute"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_CHILD,
                title = "Create Child Account",
                subtitle = "Create a managed child account for kids 12 and younger",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Account & Security",
                keywords = listOf("child", "family", "kids", "parental"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_FAMILY_WEB,
                title = "Manage Family on Web",
                subtitle = "Open Kurozora family group settings in your browser",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Account & Security",
                keywords = listOf("family", "group", "invite"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_SIGN_OUT,
                title = "Sign Out",
                subtitle = "Revoke this session token and return to guest mode",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Session & Danger Zone",
                keywords = listOf("logout", "sign out", "exit"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_DELETE_ACCOUNT,
                title = "Delete Account",
                subtitle = "Permanently delete your Kurozora account and all data",
                category = SettingsCategory.ACCOUNT,
                groupTitle = "Session & Danger Zone",
                keywords = listOf("delete account", "remove account", "danger"),
            )
        )
    }

    // 2. Appearance
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_THEME_CAROUSEL,
            title = "App Theme",
            subtitle = "Choose a built-in Kurozora theme preset",
            category = SettingsCategory.APPEARANCE,
            groupTitle = "Theme",
            keywords = listOf("theme", "dark", "light", "sakura", "day", "night", "color"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_THEME_STORE,
            title = "Theme Store",
            subtitle = "Browse and download official community themes",
            category = SettingsCategory.APPEARANCE,
            groupTitle = "Theme",
            keywords = listOf("theme store", "download", "themes", "palette"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_APP_ICON,
            title = "App Icon",
            subtitle = "Choose both your Android launcher icon and in-app Kurozora icon (78 icons)",
            category = SettingsCategory.APPEARANCE,
            groupTitle = "Theme",
            keywords = listOf("icon", "app icon", "launcher", "logo", "emblem"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_SHOW_SPOILERS,
            title = "Show Spoilers by Default",
            subtitle = "Automatically reveal spoiler-tagged reviews and feed posts",
            category = SettingsCategory.APPEARANCE,
            groupTitle = "Display",
            keywords = listOf("spoiler", "spoilers", "blur", "reveal", "reviews"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_HAPTICS,
            title = "Haptic Feedback",
            subtitle = "Gently vibrate on library, favorite, and slider interactions",
            category = SettingsCategory.APPEARANCE,
            groupTitle = "Display",
            keywords = listOf("haptic", "haptics", "vibration", "tactile"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_IMAGE_CROSSFADE,
            title = "Image Crossfade Transitions",
            subtitle = "Smoothly fade in artwork and posters as they load",
            category = SettingsCategory.APPEARANCE,
            groupTitle = "Display",
            keywords = listOf("crossfade", "animation", "images", "coil", "fade"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_LANGUAGE,
            title = "App Language",
            subtitle = "Select your preferred display language",
            category = SettingsCategory.APPEARANCE,
            groupTitle = "Display",
            keywords = listOf("language", "locale", "english", "japanese", "turkish"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_TIMEZONE,
            title = "Timezone",
            subtitle = "Adapt broadcast schedules and countdowns to your timezone",
            category = SettingsCategory.APPEARANCE,
            groupTitle = "Display",
            keywords = listOf("timezone", "time", "clock", "schedule", "utc"),
        )
    )

    // 3. Library
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_DEFAULT_TAB,
            title = "Default Library Tab",
            subtitle = "Choose Anime, Manga, or Games when opening Library",
            category = SettingsCategory.LIBRARY,
            groupTitle = "Display Defaults",
            keywords = listOf("default tab", "anime", "manga", "games", "library"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_DEFAULT_VIEW_MODE,
            title = "Default View Mode",
            subtitle = "Choose Compact grid, Overlay grid, or List layout for Library, Favorites, and Reminders",
            category = SettingsCategory.LIBRARY,
            groupTitle = "Display Defaults",
            keywords = listOf("view mode", "compact", "overlay", "big", "list", "layout"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_GRID_COLUMNS,
            title = "Default Grid Columns",
            subtitle = "Set how many cards appear per row in Library grid view",
            category = SettingsCategory.LIBRARY,
            groupTitle = "Display Defaults",
            keywords = listOf("grid", "columns", "size", "cards", "per row"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_RATING_STYLE,
            title = "Rating Style",
            subtitle = "Choose Quick Reaction, Standard, or Detailed Review input",
            category = SettingsCategory.LIBRARY,
            groupTitle = "Tracking & Episodes",
            keywords = listOf("rating", "stars", "review", "score"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_HIDE_FILLERS,
            title = "Hide Filler Episodes by Default",
            subtitle = "Filter out filler episodes automatically on season pages",
            category = SettingsCategory.LIBRARY,
            groupTitle = "Tracking & Episodes",
            keywords = listOf("filler", "fillers", "episodes", "canon", "season"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_IMPORT_XML,
            title = "Import Library (MAL / Kitsu XML)",
            subtitle = "Import an XML export file from MyAnimeList or Kitsu",
            category = SettingsCategory.LIBRARY,
            groupTitle = "Manage Library",
            keywords = listOf("xml", "import", "mal", "myanimelist", "kitsu", "migrate"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_DELETE_LIBRARY,
            title = "Delete Library",
            subtitle = "Permanently clear tracked Anime, Manga, or Games library",
            category = SettingsCategory.LIBRARY,
            groupTitle = "Manage Library",
            keywords = listOf("clear library", "delete library", "erase", "danger"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_EXPORT_REMINDERS_ICS,
            title = "Export Reminders Calendar (.ics)",
            subtitle = "Download your episode reminders as an iCalendar .ics file",
            category = SettingsCategory.LIBRARY,
            groupTitle = "Reminders",
            keywords = listOf("ics", "ical", "calendar", "export", "reminders"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_EMBEDS,
            title = "Library Embeds",
            subtitle = "Show your library on other websites",
            category = SettingsCategory.LIBRARY,
            groupTitle = "Manage Library",
            keywords = listOf("embed", "widget", "website", "iframe", "share library"),
        )
    )

    // 4. Browse & Content
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.BROWSE_DEFAULT_VIEW_MODE,
            title = "Default Browse Card View",
            subtitle = "Choose Auto, Compact grid, Overlay grid, or List for Search, Seasons, and Browse lists",
            category = SettingsCategory.BROWSE,
            groupTitle = "Display Defaults",
            keywords = listOf("view mode", "browse", "compact", "overlay", "big", "list", "card", "layout"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.BROWSE_GRID_COLUMNS,
            title = "Default Browse Grid Columns",
            subtitle = "Choose Auto or 2 to 5 cards per row on Browse, Search, and Season grids",
            category = SettingsCategory.BROWSE,
            groupTitle = "Display Defaults",
            keywords = listOf("grid", "columns", "browse", "cards", "per row", "size"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.BROWSE_TV_RATING,
            title = "Preferred TV Rating",
            subtitle = "Filter catalog titles by your preferred age rating",
            category = SettingsCategory.BROWSE,
            groupTitle = "Browse & Content",
            keywords = listOf("tv rating", "age", "nsfw", "r18", "pg12", "filter"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.BROWSE_SEARCH_SCOPE,
            title = "Default Search Scope",
            subtitle = "Search all of Kurozora or My Library by default",
            category = SettingsCategory.BROWSE,
            groupTitle = "Browse & Content",
            keywords = listOf("search scope", "kurozora", "library", "search"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.BROWSE_CLEAR_SEARCH_HISTORY,
            title = "Clear Search History",
            subtitle = "Remove recent search queries saved on this device",
            category = SettingsCategory.BROWSE,
            groupTitle = "Browse & Content",
            keywords = listOf("search history", "recent searches", "clear"),
        )
    )

    // 5. Playback & Media
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.PLAYBACK_MUSIC_MODE,
            title = "Default Playback Mode",
            subtitle = "Choose 30s preview, in-app YouTube video, or preferred streaming app",
            category = SettingsCategory.PLAYBACK,
            groupTitle = "Music Playback",
            keywords = listOf("music", "audio", "spotify", "apple music", "youtube", "youtube music", "deezer", "amazon", "preview", "full song"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.PLAYBACK_MUSIC_SERVICE,
            title = "Preferred Music Service",
            subtitle = "Choose Apple Music, Spotify, YouTube Music, YouTube, Deezer, or Amazon Music",
            category = SettingsCategory.PLAYBACK,
            groupTitle = "Music Playback",
            keywords = listOf("music", "audio", "spotify", "apple music", "youtube", "youtube music", "deezer", "amazon", "preview", "full song"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.PLAYBACK_PREVIEW_SOURCE,
            title = "Preview Audio Source",
            subtitle = "Prioritize Apple Music or Deezer for 30-second in-app audio previews",
            category = SettingsCategory.PLAYBACK,
            groupTitle = "Music Playback",
            keywords = listOf("music", "audio", "spotify", "apple music", "youtube", "youtube music", "deezer", "amazon", "preview", "full song"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.PLAYBACK_TRAILER_AUTOPLAY,
            title = "Auto-Play Trailers",
            subtitle = "Start playing anime trailers automatically when opened",
            category = SettingsCategory.PLAYBACK,
            groupTitle = "Trailers",
            keywords = listOf("trailer", "trailers", "autoplay", "video", "youtube"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.PLAYBACK_WARN_CELLULAR,
            title = "Warn Before Trailers on Cellular Data",
            subtitle = "Ask for confirmation before streaming trailers on metered networks",
            category = SettingsCategory.PLAYBACK,
            groupTitle = "Trailers",
            keywords = listOf("cellular", "metered", "mobile data", "trailer", "warning"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.PLAYBACK_LYRICS_ROMAJI,
            title = "Show Romaji Lyrics by Default",
            subtitle = "Display romanized readings in the synchronized lyrics player",
            category = SettingsCategory.PLAYBACK,
            groupTitle = "Music & Synced Lyrics",
            keywords = listOf("lyrics", "romaji", "music", "songs"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.PLAYBACK_LYRICS_TRANSLATION,
            title = "Default Lyrics Translation",
            subtitle = "Choose the default translation language for synced lyrics",
            category = SettingsCategory.PLAYBACK,
            groupTitle = "Music & Synced Lyrics",
            keywords = listOf("lyrics", "translation", "subtitles", "music"),
        )
    )

    // 6. Notifications
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.NOTIFICATIONS_EPISODE_REMINDERS,
            title = "Episode Broadcast Reminders",
            subtitle = "Get notified when your reminded anime episodes are about to air",
            category = SettingsCategory.NOTIFICATIONS,
            groupTitle = "Episode Broadcast Reminders",
            keywords = listOf("episode", "broadcast", "reminders", "alerts", "airing", "notifications", "schedule"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.NOTIFICATIONS_REMINDER_TIMING,
            title = "Reminder Timing",
            subtitle = "Choose how early to notify before an episode airs (at air time, 15m, 30m, 1h)",
            category = SettingsCategory.NOTIFICATIONS,
            groupTitle = "Episode Broadcast Reminders",
            keywords = listOf("timing", "lead time", "before", "minutes", "broadcast", "reminders"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.NOTIFICATIONS_SYNC_REMINDERS_NOW,
            title = "Sync Reminders Now",
            subtitle = "Refresh upcoming episode reminder alerts from your Kurozora account",
            category = SettingsCategory.NOTIFICATIONS,
            groupTitle = "Episode Broadcast Reminders",
            keywords = listOf("sync", "reminders", "refresh", "alerts", "scheduled"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.NOTIFICATIONS_UNREAD_BADGE,
            title = "Show Unread Badge in Top Bar",
            subtitle = "Display an unread indicator dot on the Notifications bell",
            category = SettingsCategory.NOTIFICATIONS,
            groupTitle = "Notifications",
            keywords = listOf("badge", "unread", "dot", "bell", "notifications"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.NOTIFICATIONS_ANDROID_CHANNELS,
            title = "Manage Android Notification Channels",
            subtitle = "Open Android system notification settings for Kurozora",
            category = SettingsCategory.NOTIFICATIONS,
            groupTitle = "Notifications",
            keywords = listOf("channels", "android", "system", "alerts", "push"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.NOTIFICATIONS_OPEN_INBOX,
            title = "Open Notifications",
            subtitle = "View your Kurozora notification inbox",
            category = SettingsCategory.NOTIFICATIONS,
            groupTitle = "Notifications",
            keywords = listOf("inbox", "notifications", "messages"),
        )
    )

    // 7. Data and Storage
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.DATA_STORAGE_BAR,
            title = "Device Storage",
            subtitle = "View available internal storage on this device",
            category = SettingsCategory.DATA_STORAGE,
            groupTitle = "Storage Usage",
            keywords = listOf("storage", "disk", "space", "available"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.DATA_CLEAR_IMAGE_CACHE,
            title = "Clear Image Cache",
            subtitle = "Free up disk and memory space used by cached artwork",
            category = SettingsCategory.DATA_STORAGE,
            groupTitle = "Storage Usage",
            keywords = listOf("cache", "coil", "image cache", "clear", "disk", "memory"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.DATA_SYNC_OFFLINE_QUEUE,
            title = "Sync Now",
            subtitle = "Manually replay queued offline library, favorite, reminder, and episode actions",
            category = SettingsCategory.DATA_STORAGE,
            groupTitle = "Offline Sync",
            keywords = listOf("sync", "sync now", "offline", "queue", "replay"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.DATA_OFFLINE_QUEUE,
            title = "Pending Offline Actions",
            subtitle = "Inspect or clear queued offline library and favorite syncs",
            category = SettingsCategory.DATA_STORAGE,
            groupTitle = "Offline Sync",
            keywords = listOf("offline", "queue", "sync", "pending"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.DATA_TRANSLATION_WIFI_ONLY,
            title = "Download translation models on Wi-Fi only",
            subtitle = "Avoid using cellular data when downloading offline language packs",
            category = SettingsCategory.DATA_STORAGE,
            groupTitle = "On-Device Translation",
            keywords = listOf("translation", "translate", "wifi", "wi-fi", "models", "ml kit", "offline", "language"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.DATA_TRANSLATION_MODELS,
            title = "Downloaded Translation Models",
            subtitle = "Manage and delete offline ML Kit translation language models",
            category = SettingsCategory.DATA_STORAGE,
            groupTitle = "On-Device Translation",
            keywords = listOf("translation", "translate", "models", "language pack", "delete", "offline", "ml kit"),
        )
    )

    // 8. Advanced
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ADVANCED_CRASH_REPORTING,
            title = "Crash Reporting",
            subtitle = "Send anonymous crash diagnostics without personal data to help fix bugs",
            category = SettingsCategory.ADVANCED,
            groupTitle = "Advanced",
            keywords = listOf("crash", "sentry", "diagnostics", "reporting", "errors", "privacy", "telemetry"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ADVANCED_LOG_LEVEL,
            title = "SDK Log Level",
            subtitle = "Set minimum KurozoraKit log verbosity captured in memory",
            category = SettingsCategory.ADVANCED,
            groupTitle = "Advanced",
            keywords = listOf("log", "log level", "verbose", "debug", "sdk"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ADVANCED_SHARE_LOGS,
            title = "Share Sanitized Debug Logs",
            subtitle = "Export token-redacted SDK logs via Android Share Sheet",
            category = SettingsCategory.ADVANCED,
            groupTitle = "Advanced",
            keywords = listOf("logs", "share", "debug", "export", "sanitized"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ADVANCED_CLEAR_LOGS,
            title = "Clear Debug Logs",
            subtitle = "Empty the in-memory sanitized SDK log buffer",
            category = SettingsCategory.ADVANCED,
            groupTitle = "Advanced",
            keywords = listOf("clear logs", "debug", "buffer"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ADVANCED_COPY_DIAGNOSTICS,
            title = "Copy Device & App Diagnostics",
            subtitle = "Copy version, Android OS, device model, and API info to clipboard",
            category = SettingsCategory.ADVANCED,
            groupTitle = "Advanced",
            keywords = listOf("diagnostics", "clipboard", "copy", "device", "bug report"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ADVANCED_RESET_PREFS,
            title = "Reset Local Preferences",
            subtitle = "Restore display, library, playback, and theme defaults without signing out",
            category = SettingsCategory.ADVANCED,
            groupTitle = "Advanced",
            keywords = listOf("reset", "defaults", "restore", "preferences"),
        )
    )

    // 9. Kurozora+ & Extras
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.EXTRAS_KUROZORA_PLUS,
            title = "Kurozora+",
            subtitle = "Explore Kurozora+ membership perks and features",
            category = SettingsCategory.EXTRAS,
            groupTitle = "Extras",
            keywords = listOf("kurozora+", "plus", "subscription", "pro", "premium"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.EXTRAS_TIP_JAR,
            title = "Tip Jar",
            subtitle = "Support Kurozora development with a one-time tip",
            category = SettingsCategory.EXTRAS,
            groupTitle = "Extras",
            keywords = listOf("tip", "tip jar", "donate", "support"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.EXTRAS_STICKERS,
            title = "Kuro-chan Stickers",
            subtitle = "Browse adorable Kuro-chan sticker packs",
            category = SettingsCategory.EXTRAS,
            groupTitle = "Extras",
            keywords = listOf("stickers", "kuro-chan", "mascot"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.EXTRAS_PATREON,
            title = "Patreon",
            subtitle = "Support Kurozora on Patreon",
            category = SettingsCategory.EXTRAS,
            groupTitle = "Support Us",
            keywords = listOf("patreon", "donate", "support"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.EXTRAS_KOFI,
            title = "Ko-Fi",
            subtitle = "Buy the Kurozora team a coffee on Ko-Fi",
            category = SettingsCategory.EXTRAS,
            groupTitle = "Support Us",
            keywords = listOf("kofi", "ko-fi", "coffee", "donate"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.EXTRAS_OPEN_COLLECTIVE,
            title = "Open Collective",
            subtitle = "Transparent community funding via Open Collective",
            category = SettingsCategory.EXTRAS,
            groupTitle = "Support Us",
            keywords = listOf("open collective", "funding", "sponsor"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.EXTRAS_PAYPAL,
            title = "PayPal",
            subtitle = "Support Kurozora directly via PayPal",
            category = SettingsCategory.EXTRAS,
            groupTitle = "Support Us",
            keywords = listOf("paypal", "donate", "support"),
        )
    )

    // 10. About
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ABOUT_VERSION,
            title = "Version",
            subtitle = "Tap to copy full device & app diagnostics",
            category = SettingsCategory.ABOUT,
            groupTitle = "About",
            keywords = listOf("version", "build", "api", "diagnostics"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ABOUT_PRIVACY_POLICY,
            title = "Privacy Policy",
            subtitle = "Read how Kurozora protects your data",
            category = SettingsCategory.ABOUT,
            groupTitle = "Legal",
            keywords = listOf("privacy", "policy", "legal", "gdpr"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ABOUT_TERMS_OF_USE,
            title = "Terms of Use",
            subtitle = "Read the Kurozora Terms of Use",
            category = SettingsCategory.ABOUT,
            groupTitle = "Legal",
            keywords = listOf("terms", "tos", "legal", "rules"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ABOUT_CONTACT,
            title = "Contact Support",
            subtitle = "Get help or send feedback to the Kurozora team",
            category = SettingsCategory.ABOUT,
            groupTitle = "Kurozora",
            keywords = listOf("contact", "support", "help", "email", "feedback"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ABOUT_SERVER_STATUS,
            title = "Server Status",
            subtitle = "Check live Kurozora API and website uptime",
            category = SettingsCategory.ABOUT,
            groupTitle = "Kurozora",
            keywords = listOf("status", "server", "uptime", "outage"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ABOUT_DEVELOPER_API,
            title = "Developer & API",
            subtitle = "Documentation for the Kurozora API and SDKs",
            category = SettingsCategory.ABOUT,
            groupTitle = "Kurozora",
            keywords = listOf("developer", "api", "docs", "sdk"),
        )
    )
}

/**
 * Pure JVM-testable filter matching every whitespace-separated query token against
 * title, subtitle, category title, group title, and keywords (case-insensitive).
 */
fun filterSettingsSearch(
    index: List<SettingsSearchResult>,
    query: String,
): List<SettingsSearchResult> {
    val clean = query.trim().lowercase()
    if (clean.isEmpty()) return emptyList()
    val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
    if (tokens.isEmpty()) return emptyList()

    return index.filter { entry ->
        val searchable = buildString {
            append(entry.title.lowercase())
            append(' ')
            append(entry.subtitle.lowercase())
            append(' ')
            append(entry.category.title.lowercase())
            append(' ')
            append(entry.groupTitle.lowercase())
            if (entry.keywords.isNotEmpty()) {
                append(' ')
                append(entry.keywords.joinToString(" ").lowercase())
            }
        }
        tokens.all { token -> searchable.contains(token) }
    }.sortedWith(
        compareByDescending<SettingsSearchResult> { it.title.lowercase().startsWith(clean) }
            .thenByDescending { it.title.lowercase().contains(clean) }
            .thenBy { it.category.ordinal }
    )
}

/**
 * Mihon-exact live Settings Search screen:
 * `TopAppBar` with Back arrow, auto-focused `BasicTextField("Search settings")`, Clear button,
 * full-width `HorizontalDivider()`, and clickable rows showing `title` + `Category > Group` breadcrumb.
 */
@Composable
fun SettingsSearchScreen(
    isAuthenticated: Boolean,
    onBack: () -> Unit,
    onSelectResult: (SettingsSearchResult) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val focusRequester = remember { FocusRequester() }
    var query by rememberSaveable { mutableStateOf("") }
    val searchIndex = remember(isAuthenticated) { buildSettingsSearchIndex(isAuthenticated) }
    val localizedCategoryTitles = SettingsCategory.entries.associateWith { it.localizedTitle() }
    val results = remember(searchIndex, query, localizedCategoryTitles) {
        val base = filterSettingsSearch(searchIndex, query)
        if (base.isNotEmpty() || query.isBlank()) {
            base
        } else {
            val clean = query.trim().lowercase()
            searchIndex.filter { entry ->
                localizedCategoryTitles[entry.category]?.lowercase()?.contains(clean) == true
            }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary)
    ) {
        // Mihon Search TopAppBar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(colors.bgPrimary)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = colors.textPrimary,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_search_placeholder),
                        color = colors.textSecondary,
                        fontSize = 17.sp,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = colors.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                    cursorBrush = SolidColor(colors.tint),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { query = "" }) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.action_clear),
                        tint = colors.textSecondary,
                    )
                }
            }
        }
        HorizontalDivider(color = colors.borderPrimary)

        when {
            query.isBlank() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = colors.textSecondary.copy(alpha = 0.55f),
                            modifier = Modifier.size(36.dp),
                        )
                        Text(
                            text = stringResource(R.string.settings_search_empty_prompt),
                            color = colors.textSecondary,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
            results.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.settings_search_no_matches, query),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        items = results,
                        key = { "${it.category.slug}_${it.key}" },
                    ) { result ->
                        val catTitle = localizedCategoryTitles[result.category] ?: result.category.title
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectResult(result) }
                                .padding(horizontal = 24.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = result.title,
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$catTitle > ${result.groupTitle}",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    item {
                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}
