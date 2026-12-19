package app.kurozora.ui.screens.profile.settings

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import app.kurozora.ui.BuildConfig
import app.kurozora.ui.R

/**
 * Exact 10 Mihon-style Settings hub categories.
 */
enum class SettingsCategory(
    val slug: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    @param:StringRes val titleRes: Int,
    @param:StringRes val subtitleRes: Int,
) {
    ACCOUNT(
        slug = "account",
        title = "Account",
        subtitle = "Profile, sessions, blocked users, sync",
        icon = Icons.Outlined.AccountCircle,
        titleRes = R.string.settings_cat_account,
        subtitleRes = R.string.settings_cat_account_sub,
    ),
    APPEARANCE(
        slug = "appearance",
        title = "Appearance",
        subtitle = "Theme, theme store, app icon, spoilers",
        icon = Icons.Outlined.Palette,
        titleRes = R.string.settings_cat_appearance,
        subtitleRes = R.string.settings_cat_appearance_sub,
    ),
    LIBRARY(
        slug = "library",
        title = "Library",
        subtitle = "Import, delete, default view, grid columns, rating style",
        icon = Icons.Outlined.CollectionsBookmark,
        titleRes = R.string.settings_cat_library,
        subtitleRes = R.string.settings_cat_library_sub,
    ),
    BROWSE(
        slug = "browse",
        title = "Browse & Content",
        subtitle = "TV rating, search scope, search history",
        icon = Icons.Outlined.Explore,
        titleRes = R.string.settings_cat_browse,
        subtitleRes = R.string.settings_cat_browse_sub,
    ),
    PLAYBACK(
        slug = "playback",
        title = "Playback & Media",
        subtitle = "Trailers, metered data warning, synced lyrics",
        icon = Icons.Outlined.PlayCircle,
        titleRes = R.string.settings_cat_playback,
        subtitleRes = R.string.settings_cat_playback_sub,
    ),
    NOTIFICATIONS(
        slug = "notifications",
        title = "Notifications",
        subtitle = "Notification badge, Android channels",
        icon = Icons.Outlined.Notifications,
        titleRes = R.string.settings_cat_notifications,
        subtitleRes = R.string.settings_cat_notifications_sub,
    ),
    DATA_STORAGE(
        slug = "data",
        title = "Data and Storage",
        subtitle = "Image cache, offline sync queue, storage",
        icon = Icons.Outlined.Storage,
        titleRes = R.string.settings_cat_data_storage,
        subtitleRes = R.string.settings_cat_data_storage_sub,
    ),
    ADVANCED(
        slug = "advanced",
        title = "Advanced",
        subtitle = "SDK log level, debug logs, diagnostics",
        icon = Icons.Outlined.Code,
        titleRes = R.string.settings_cat_advanced,
        subtitleRes = R.string.settings_cat_advanced_sub,
    ),
    EXTRAS(
        slug = "extras",
        title = "Kurozora+ & Extras",
        subtitle = "Kurozora+, Tip Jar, Kuro-chan Stickers",
        icon = Icons.Outlined.AutoAwesome,
        titleRes = R.string.settings_cat_extras,
        subtitleRes = R.string.settings_cat_extras_sub,
    ),
    ABOUT(
        slug = "about",
        title = "About",
        subtitle = "Kurozora ${BuildConfig.VERSION_NAME}",
        icon = Icons.Outlined.Info,
        titleRes = R.string.settings_cat_about,
        subtitleRes = R.string.settings_cat_about_sub,
    );

    @Composable
    fun localizedTitle(): String = stringResource(titleRes)

    @Composable
    fun localizedSubtitle(): String = if (this == ABOUT) {
        stringResource(subtitleRes, BuildConfig.VERSION_NAME)
    } else {
        stringResource(subtitleRes)
    }

    companion object {
        fun fromSlug(slug: String?): SettingsCategory? {
            val clean = slug?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
            return when (clean) {
                "account", "profile" -> ACCOUNT
                "appearance", "theme", "themes" -> APPEARANCE
                "library" -> LIBRARY
                "browse", "content" -> BROWSE
                "playback", "media", "trailers", "music", "audio", "songs" -> PLAYBACK
                "notifications", "notification" -> NOTIFICATIONS
                "data", "storage", "data-storage", "data_storage" -> DATA_STORAGE
                "advanced", "diagnostics", "logs" -> ADVANCED
                "extras", "plus", "kurozora-plus" -> EXTRAS
                "about", "legal" -> ABOUT
                else -> entries.firstOrNull { it.slug == clean }
            }
        }
    }
}

/**
 * Shared preference keys bridging every preference item across all 10 sub-screens
 * and [buildSettingsSearchIndex] so search-to-highlight navigation always hits exact rows.
 */
object SettingsPrefKeys {
    // 1. Account
    const val ACCOUNT_GUEST_SIGN_IN = "account_guest_sign_in"
    const val ACCOUNT_PROFILE_HEADER = "account_profile_header"
    const val ACCOUNT_EDIT_PROFILE = "account_edit_profile"
    const val ACCOUNT_DISPLAY_NAME = "account_display_name"
    const val ACCOUNT_BIO = "account_bio"
    const val ACCOUNT_AVATAR = "account_avatar"
    const val ACCOUNT_BANNER = "account_banner"
    const val ACCOUNT_EMAIL_VERIFICATION = "account_email_verification"
    const val ACCOUNT_USERNAME_EMAIL = "account_username_email"
    const val ACCOUNT_PASSWORD_RESET = "account_password_reset"
    const val ACCOUNT_2FA = "account_2fa"
    const val ACCOUNT_PASSKEYS = "account_passkeys"
    const val ACCOUNT_APP_LOCK = "account_app_lock"
    const val ACCOUNT_APP_LOCK_TIMEOUT = "account_app_lock_timeout"
    const val ACCOUNT_SWITCHER = "account_switcher"
    const val ACCOUNT_SESSIONS = "account_sessions"
    const val ACCOUNT_CONTRIBUTIONS = "account_contributions"
    const val ACCOUNT_BLOCKED = "account_blocked"
    const val ACCOUNT_CHILD = "account_child"
    const val ACCOUNT_FAMILY_WEB = "account_family_web"
    const val ACCOUNT_SIGN_OUT = "account_sign_out"
    const val ACCOUNT_DELETE_ACCOUNT = "account_delete_account"

    // 2. Appearance
    const val APPEARANCE_THEME_CAROUSEL = "appearance_theme_carousel"
    const val APPEARANCE_THEME_STORE = "appearance_theme_store"
    const val APPEARANCE_CREATE_THEME = "appearance_create_theme"
    const val APPEARANCE_APP_ICON = "appearance_app_icon"
    const val APPEARANCE_SHOW_SPOILERS = "appearance_show_spoilers"
    const val APPEARANCE_HAPTICS = "appearance_haptics"
    const val APPEARANCE_IMAGE_CROSSFADE = "appearance_image_crossfade"
    const val APPEARANCE_LANGUAGE = "appearance_language"
    const val APPEARANCE_TIMEZONE = "appearance_timezone"

    // 3. Library
    const val LIBRARY_DEFAULT_TAB = "library_default_tab"
    const val LIBRARY_DEFAULT_VIEW_MODE = "library_default_view_mode"
    const val LIBRARY_GRID_COLUMNS = "library_grid_columns"
    const val LIBRARY_RATING_STYLE = "library_rating_style"
    const val LIBRARY_HIDE_FILLERS = "library_hide_fillers"
    const val LIBRARY_IMPORT_XML = "library_import_xml"
    const val LIBRARY_DELETE_LIBRARY = "library_delete_library"
    const val LIBRARY_EXPORT_REMINDERS_ICS = "library_export_reminders_ics"
    const val LIBRARY_EMBEDS = "library_embeds"

    // 4. Browse & Content
    const val BROWSE_DEFAULT_VIEW_MODE = "browse_default_view_mode"
    const val BROWSE_GRID_COLUMNS = "browse_grid_columns"
    const val BROWSE_TV_RATING = "browse_tv_rating"
    const val BROWSE_SEARCH_SCOPE = "browse_search_scope"
    const val BROWSE_CLEAR_SEARCH_HISTORY = "browse_clear_search_history"

    // 5. Playback & Media
    const val PLAYBACK_TRAILER_AUTOPLAY = "playback_trailer_autoplay"
    const val PLAYBACK_WARN_CELLULAR = "playback_warn_cellular"
    const val PLAYBACK_MUSIC_MODE = "playback_music_mode"
    const val PLAYBACK_MUSIC_SERVICE = "playback_music_service"
    const val PLAYBACK_PREVIEW_SOURCE = "playback_preview_source"
    const val PLAYBACK_MUSIC_COMPLIANCE_NOTE = "playback_music_compliance_note"
    const val PLAYBACK_LYRICS_ROMAJI = "playback_lyrics_romaji"
    const val PLAYBACK_LYRICS_TRANSLATION = "playback_lyrics_translation"

    // 6. Notifications
    const val NOTIFICATIONS_EPISODE_REMINDERS = "notifications_episode_reminders"
    const val NOTIFICATIONS_REMINDER_TIMING = "notifications_reminder_timing"
    const val NOTIFICATIONS_SYNC_REMINDERS_NOW = "notifications_sync_reminders_now"
    const val NOTIFICATIONS_UNREAD_BADGE = "notifications_unread_badge"
    const val NOTIFICATIONS_ANDROID_CHANNELS = "notifications_android_channels"
    const val NOTIFICATIONS_OPEN_INBOX = "notifications_open_inbox"

    // 7. Data and Storage
    const val DATA_STORAGE_BAR = "data_storage_bar"
    const val DATA_CLEAR_IMAGE_CACHE = "data_clear_image_cache"
    const val DATA_SYNC_OFFLINE_QUEUE = "data_sync_offline_queue"
    const val DATA_OFFLINE_QUEUE = "data_offline_queue"
    const val DATA_STORAGE_INFO = "data_storage_info"
    const val DATA_TRANSLATION_WIFI_ONLY = "data_translation_wifi_only"
    const val DATA_TRANSLATION_MODELS = "data_translation_models"

    // 8. Advanced
    const val ADVANCED_CRASH_REPORTING = "advanced_crash_reporting"
    const val ADVANCED_LOG_LEVEL = "advanced_log_level"
    const val ADVANCED_SHARE_LOGS = "advanced_share_logs"
    const val ADVANCED_CLEAR_LOGS = "advanced_clear_logs"
    const val ADVANCED_COPY_DIAGNOSTICS = "advanced_copy_diagnostics"
    const val ADVANCED_RESET_PREFS = "advanced_reset_prefs"

    // 9. Kurozora+ & Extras
    const val EXTRAS_KUROZORA_PLUS = "extras_kurozora_plus"
    const val EXTRAS_TIP_JAR = "extras_tip_jar"
    const val EXTRAS_STICKERS = "extras_stickers"
    const val EXTRAS_PATREON = "extras_patreon"
    const val EXTRAS_KOFI = "extras_kofi"
    const val EXTRAS_OPEN_COLLECTIVE = "extras_open_collective"
    const val EXTRAS_PAYPAL = "extras_paypal"

    // 10. About
    const val ABOUT_LOGO = "about_logo"
    const val ABOUT_VERSION = "about_version"
    const val ABOUT_PRIVACY_POLICY = "about_privacy_policy"
    const val ABOUT_TERMS_OF_USE = "about_terms_of_use"
    const val ABOUT_CONTACT = "about_contact"
    const val ABOUT_SERVER_STATUS = "about_server_status"
    const val ABOUT_DEVELOPER_API = "about_developer_api"
    const val ABOUT_SOCIAL_BAR = "about_social_bar"
}
