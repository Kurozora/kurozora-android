package app.kurozora.ui.screens.profile.settings

import androidx.annotation.StringRes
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
    @param:StringRes val titleRes: Int,
    @param:StringRes val subtitleRes: Int,
    val category: SettingsCategory,
    @param:StringRes val groupTitleRes: Int,
    /** Extra English synonyms, matched in addition to the localized title, subtitle and group. */
    val keywords: List<String> = emptyList(),
) {
    fun title(resolve: (Int) -> String): String = resolve(titleRes)

    fun subtitle(resolve: (Int) -> String): String = resolve(subtitleRes)

    fun groupTitle(resolve: (Int) -> String): String = resolve(groupTitleRes)

    /** `Category > Group` breadcrumb in the language [resolve] reads strings from. */
    fun breadcrumb(resolve: (Int) -> String): String =
        "${resolve(category.titleRes)} > ${resolve(groupTitleRes)}"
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
                titleRes = R.string.settings_search_title_sign_in_or_create_account,
                subtitleRes = R.string.settings_search_sub_sign_in_to_sync_your_library_profile_ses,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_cat_account,
                keywords = listOf("login", "sign in", "sign up", "register", "auth"),
            )
        )
    } else {
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_DISPLAY_NAME,
                titleRes = R.string.settings_display_name,
                subtitleRes = R.string.settings_search_sub_update_your_public_kurozora_profile_name,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_profile,
                keywords = listOf("nickname", "name", "profile"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_BIO,
                titleRes = R.string.settings_biography,
                subtitleRes = R.string.settings_search_sub_edit_the_bio_shown_on_your_profile,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_profile,
                keywords = listOf("bio", "about me", "description", "profile"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_EMAIL_VERIFICATION,
                titleRes = R.string.settings_confirm_email_title,
                subtitleRes = R.string.settings_search_sub_verify_your_email_address_or_resend_the_,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_account_security,
                keywords = listOf("verify", "email", "confirm", "resend", "verification"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_USERNAME_EMAIL,
                titleRes = R.string.personal_info_title,
                subtitleRes = R.string.settings_search_sub_update_your_username_email_address_and_v,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_account_security,
                keywords = listOf("email", "username", "handle", "personal info", "pending email"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_PASSWORD_RESET,
                titleRes = R.string.change_password_title,
                subtitleRes = R.string.settings_search_sub_update_your_password_or_send_a_password_,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_account_security,
                keywords = listOf("password", "change password", "reset", "security", "forgot"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_2FA,
                titleRes = R.string.settings_two_factor,
                subtitleRes = R.string.settings_search_sub_set_up_an_authenticator_app_and_manage_r,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_account_security,
                keywords = listOf("2fa", "mfa", "totp", "security", "two factor", "recovery codes", "authenticator"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_PASSKEYS,
                titleRes = R.string.passkeys_title,
                subtitleRes = R.string.settings_search_sub_manage_passwordless_passkeys_for_sign_in,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_account_security,
                keywords = listOf("passkey", "passkeys", "webauthn", "fido", "biometric", "passwordless"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_APP_LOCK,
                titleRes = R.string.settings_app_lock_title,
                subtitleRes = R.string.settings_search_sub_require_fingerprint_face_unlock_or_scree,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_account_security,
                keywords = listOf("app lock", "biometric", "fingerprint", "face", "pin", "privacy", "security"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_APP_LOCK_TIMEOUT,
                titleRes = R.string.settings_app_lock_timeout_title,
                subtitleRes = R.string.settings_search_sub_choose_how_soon_app_lock_engages_after_l,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_account_security,
                keywords = listOf("app lock", "timeout", "timer", "auto lock", "immediately"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_SWITCHER,
                titleRes = R.string.settings_search_title_switch_saved_account,
                subtitleRes = R.string.settings_search_sub_switch_between_accounts_saved_on_this_de,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_account_security,
                keywords = listOf("multi account", "accounts", "switch", "add account"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_SESSIONS,
                titleRes = R.string.settings_active_sessions,
                subtitleRes = R.string.settings_search_sub_review_and_sign_out_active_devices_and_t,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_account_security,
                keywords = listOf("sessions", "devices", "tokens", "security"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_CONTRIBUTIONS,
                titleRes = R.string.contrib_hub_title,
                subtitleRes = R.string.settings_search_sub_suggest_catalog_edits_follow_your_contri,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_account_security,
                keywords = listOf("contributions", "contribute", "edit", "catalog", "review", "staff", "suggest"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_BLOCKED,
                titleRes = R.string.settings_blocked_accounts,
                subtitleRes = R.string.settings_search_sub_manage_and_unblock_blocked_users,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_account_security,
                keywords = listOf("blocked", "unblock", "block list", "mute"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_CHILD,
                titleRes = R.string.settings_create_child_account,
                subtitleRes = R.string.settings_search_sub_create_a_managed_child_account_for_kids_,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_account_security,
                keywords = listOf("child", "family", "kids", "parental"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_FAMILY_WEB,
                titleRes = R.string.settings_manage_family,
                subtitleRes = R.string.settings_search_sub_manage_family_members_and_child_settings,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_account_security,
                keywords = listOf("family", "group", "invite"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_SIGN_OUT,
                titleRes = R.string.nav_sign_out,
                subtitleRes = R.string.settings_search_sub_revoke_this_session_token_and_return_to_,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_session_danger,
                keywords = listOf("logout", "sign out", "exit"),
            )
        )
        add(
            SettingsSearchResult(
                key = SettingsPrefKeys.ACCOUNT_DELETE_ACCOUNT,
                titleRes = R.string.settings_delete_account,
                subtitleRes = R.string.settings_account_delete_account_sub,
                category = SettingsCategory.ACCOUNT,
                groupTitleRes = R.string.settings_group_session_danger,
                keywords = listOf("delete account", "remove account", "danger"),
            )
        )
    }

    // 2. Appearance
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_THEME_CAROUSEL,
            titleRes = R.string.settings_app_theme,
            subtitleRes = R.string.settings_search_sub_choose_a_built_in_kurozora_theme_preset,
            category = SettingsCategory.APPEARANCE,
            groupTitleRes = R.string.settings_group_theme,
            keywords = listOf("theme", "dark", "light", "sakura", "day", "night", "color"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_THEME_STORE,
            titleRes = R.string.settings_theme_store,
            subtitleRes = R.string.settings_search_sub_browse_and_download_official_community_t,
            category = SettingsCategory.APPEARANCE,
            groupTitleRes = R.string.settings_group_theme,
            keywords = listOf("theme store", "download", "themes", "palette"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_APP_ICON,
            titleRes = R.string.settings_app_icon,
            subtitleRes = R.string.settings_search_sub_choose_both_your_android_launcher_icon_a,
            category = SettingsCategory.APPEARANCE,
            groupTitleRes = R.string.settings_group_theme,
            keywords = listOf("icon", "app icon", "launcher", "logo", "emblem"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_SHOW_SPOILERS,
            titleRes = R.string.settings_show_spoilers,
            subtitleRes = R.string.settings_search_sub_automatically_reveal_spoiler_tagged_revi,
            category = SettingsCategory.APPEARANCE,
            groupTitleRes = R.string.settings_group_display,
            keywords = listOf("spoiler", "spoilers", "blur", "reveal", "reviews"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_HAPTICS,
            titleRes = R.string.settings_haptic_feedback,
            subtitleRes = R.string.settings_search_sub_gently_vibrate_on_library_favorite_and_s,
            category = SettingsCategory.APPEARANCE,
            groupTitleRes = R.string.settings_group_display,
            keywords = listOf("haptic", "haptics", "vibration", "tactile"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_IMAGE_CROSSFADE,
            titleRes = R.string.settings_image_crossfade,
            subtitleRes = R.string.settings_search_sub_smoothly_fade_in_artwork_and_posters_as_,
            category = SettingsCategory.APPEARANCE,
            groupTitleRes = R.string.settings_group_display,
            keywords = listOf("crossfade", "animation", "images", "coil", "fade"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_LANGUAGE,
            titleRes = R.string.settings_app_language,
            subtitleRes = R.string.settings_search_sub_select_your_preferred_display_language,
            category = SettingsCategory.APPEARANCE,
            groupTitleRes = R.string.settings_group_display,
            keywords = listOf("language", "locale", "english", "japanese", "turkish"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.APPEARANCE_TIMEZONE,
            titleRes = R.string.settings_timezone,
            subtitleRes = R.string.settings_search_sub_adapt_broadcast_schedules_and_countdowns,
            category = SettingsCategory.APPEARANCE,
            groupTitleRes = R.string.settings_group_display,
            keywords = listOf("timezone", "time", "clock", "schedule", "utc"),
        )
    )

    // 3. Library
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_DEFAULT_TAB,
            titleRes = R.string.settings_default_library_tab,
            subtitleRes = R.string.settings_search_sub_choose_anime_manga_or_games_when_opening,
            category = SettingsCategory.LIBRARY,
            groupTitleRes = R.string.settings_browse_display_group,
            keywords = listOf("default tab", "anime", "manga", "games", "library"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_DEFAULT_VIEW_MODE,
            titleRes = R.string.settings_default_view_mode,
            subtitleRes = R.string.settings_search_sub_choose_compact_grid_overlay_grid_or_list,
            category = SettingsCategory.LIBRARY,
            groupTitleRes = R.string.settings_browse_display_group,
            keywords = listOf("view mode", "compact", "overlay", "big", "list", "layout"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_GRID_COLUMNS,
            titleRes = R.string.settings_default_grid_columns,
            subtitleRes = R.string.settings_search_sub_set_how_many_cards_appear_per_row_in_lib,
            category = SettingsCategory.LIBRARY,
            groupTitleRes = R.string.settings_browse_display_group,
            keywords = listOf("grid", "columns", "size", "cards", "per row"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_RATING_STYLE,
            titleRes = R.string.settings_rating_style,
            subtitleRes = R.string.settings_search_sub_choose_quick_reaction_standard_or_detail,
            category = SettingsCategory.LIBRARY,
            groupTitleRes = R.string.settings_group_tracking_episodes,
            keywords = listOf("rating", "stars", "review", "score"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_HIDE_FILLERS,
            titleRes = R.string.settings_hide_fillers,
            subtitleRes = R.string.settings_search_sub_filter_out_filler_episodes_automatically,
            category = SettingsCategory.LIBRARY,
            groupTitleRes = R.string.settings_group_tracking_episodes,
            keywords = listOf("filler", "fillers", "episodes", "canon", "season"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_IMPORT_XML,
            titleRes = R.string.settings_import_library_xml,
            subtitleRes = R.string.settings_search_sub_import_an_xml_export_file_from_myanimeli,
            category = SettingsCategory.LIBRARY,
            groupTitleRes = R.string.settings_group_manage_library,
            keywords = listOf("xml", "import", "mal", "myanimelist", "kitsu", "migrate"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_DELETE_LIBRARY,
            titleRes = R.string.settings_delete_library,
            subtitleRes = R.string.settings_search_sub_permanently_clear_tracked_anime_manga_or,
            category = SettingsCategory.LIBRARY,
            groupTitleRes = R.string.settings_group_manage_library,
            keywords = listOf("clear library", "delete library", "erase", "danger"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_EXPORT_REMINDERS_ICS,
            titleRes = R.string.settings_export_reminders_ics,
            subtitleRes = R.string.settings_search_sub_download_your_episode_reminders_as_an_ic,
            category = SettingsCategory.LIBRARY,
            groupTitleRes = R.string.settings_group_reminders,
            keywords = listOf("ics", "ical", "calendar", "export", "reminders"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.LIBRARY_EMBEDS,
            titleRes = R.string.embeds_title,
            subtitleRes = R.string.embeds_settings_sub,
            category = SettingsCategory.LIBRARY,
            groupTitleRes = R.string.settings_group_manage_library,
            keywords = listOf("embed", "widget", "website", "iframe", "share library"),
        )
    )

    // 4. Browse & Content
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.BROWSE_DEFAULT_VIEW_MODE,
            titleRes = R.string.settings_browse_default_view_mode,
            subtitleRes = R.string.settings_search_sub_choose_auto_compact_grid_overlay_grid_or,
            category = SettingsCategory.BROWSE,
            groupTitleRes = R.string.settings_browse_display_group,
            keywords = listOf("view mode", "browse", "compact", "overlay", "big", "list", "card", "layout"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.BROWSE_GRID_COLUMNS,
            titleRes = R.string.settings_browse_grid_columns,
            subtitleRes = R.string.settings_search_sub_choose_auto_or_2_to_5_cards_per_row_on_b,
            category = SettingsCategory.BROWSE,
            groupTitleRes = R.string.settings_browse_display_group,
            keywords = listOf("grid", "columns", "browse", "cards", "per row", "size"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.BROWSE_TV_RATING,
            titleRes = R.string.settings_tv_rating,
            subtitleRes = R.string.settings_search_sub_filter_catalog_titles_by_your_preferred_,
            category = SettingsCategory.BROWSE,
            groupTitleRes = R.string.settings_cat_browse,
            keywords = listOf("tv rating", "age", "nsfw", "r18", "pg12", "filter"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.BROWSE_SEARCH_SCOPE,
            titleRes = R.string.settings_default_search_scope,
            subtitleRes = R.string.settings_search_sub_search_all_of_kurozora_or_my_library_by_,
            category = SettingsCategory.BROWSE,
            groupTitleRes = R.string.settings_cat_browse,
            keywords = listOf("search scope", "kurozora", "library", "search"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.BROWSE_CLEAR_SEARCH_HISTORY,
            titleRes = R.string.settings_clear_search_history,
            subtitleRes = R.string.settings_search_sub_remove_recent_search_queries_saved_on_th,
            category = SettingsCategory.BROWSE,
            groupTitleRes = R.string.settings_cat_browse,
            keywords = listOf("search history", "recent searches", "clear"),
        )
    )

    // 5. Playback & Media
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.PLAYBACK_MUSIC_MODE,
            titleRes = R.string.settings_music_playback_mode,
            subtitleRes = R.string.settings_search_sub_choose_30s_preview_in_app_youtube_video_,
            category = SettingsCategory.PLAYBACK,
            groupTitleRes = R.string.settings_playback_music_group,
            keywords = listOf("music", "audio", "spotify", "apple music", "youtube", "youtube music", "deezer", "amazon", "preview", "full song"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.PLAYBACK_MUSIC_SERVICE,
            titleRes = R.string.settings_music_preferred_service,
            subtitleRes = R.string.settings_search_sub_choose_apple_music_spotify_youtube_music,
            category = SettingsCategory.PLAYBACK,
            groupTitleRes = R.string.settings_playback_music_group,
            keywords = listOf("music", "audio", "spotify", "apple music", "youtube", "youtube music", "deezer", "amazon", "preview", "full song"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.PLAYBACK_PREVIEW_SOURCE,
            titleRes = R.string.settings_music_preview_source,
            subtitleRes = R.string.settings_search_sub_prioritize_apple_music_or_deezer_for_30_,
            category = SettingsCategory.PLAYBACK,
            groupTitleRes = R.string.settings_playback_music_group,
            keywords = listOf("music", "audio", "spotify", "apple music", "youtube", "youtube music", "deezer", "amazon", "preview", "full song"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.PLAYBACK_TRAILER_AUTOPLAY,
            titleRes = R.string.settings_trailer_autoplay,
            subtitleRes = R.string.settings_search_sub_start_playing_anime_trailers_automatical,
            category = SettingsCategory.PLAYBACK,
            groupTitleRes = R.string.settings_group_trailers,
            keywords = listOf("trailer", "trailers", "autoplay", "video", "youtube"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.PLAYBACK_WARN_CELLULAR,
            titleRes = R.string.settings_warn_cellular,
            subtitleRes = R.string.settings_search_sub_ask_for_confirmation_before_streaming_tr,
            category = SettingsCategory.PLAYBACK,
            groupTitleRes = R.string.settings_group_trailers,
            keywords = listOf("cellular", "metered", "mobile data", "trailer", "warning"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.PLAYBACK_LYRICS_ROMAJI,
            titleRes = R.string.settings_lyrics_romaji,
            subtitleRes = R.string.settings_search_sub_display_romanized_readings_in_the_synchr,
            category = SettingsCategory.PLAYBACK,
            groupTitleRes = R.string.settings_group_music_lyrics,
            keywords = listOf("lyrics", "romaji", "music", "songs"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.PLAYBACK_LYRICS_TRANSLATION,
            titleRes = R.string.settings_lyrics_translation,
            subtitleRes = R.string.settings_search_sub_choose_the_default_translation_language_,
            category = SettingsCategory.PLAYBACK,
            groupTitleRes = R.string.settings_group_music_lyrics,
            keywords = listOf("lyrics", "translation", "subtitles", "music"),
        )
    )

    // 6. Notifications
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.NOTIFICATIONS_EPISODE_REMINDERS,
            titleRes = R.string.settings_episode_reminders,
            subtitleRes = R.string.settings_search_sub_get_notified_when_your_reminded_anime_ep,
            category = SettingsCategory.NOTIFICATIONS,
            groupTitleRes = R.string.settings_episode_reminders,
            keywords = listOf("episode", "broadcast", "reminders", "alerts", "airing", "notifications", "schedule"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.NOTIFICATIONS_REMINDER_TIMING,
            titleRes = R.string.settings_reminder_timing,
            subtitleRes = R.string.settings_search_sub_choose_how_early_to_notify_before_an_epi,
            category = SettingsCategory.NOTIFICATIONS,
            groupTitleRes = R.string.settings_episode_reminders,
            keywords = listOf("timing", "lead time", "before", "minutes", "broadcast", "reminders"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.NOTIFICATIONS_SYNC_REMINDERS_NOW,
            titleRes = R.string.settings_sync_reminders_now,
            subtitleRes = R.string.settings_search_sub_refresh_upcoming_episode_reminder_alerts,
            category = SettingsCategory.NOTIFICATIONS,
            groupTitleRes = R.string.settings_episode_reminders,
            keywords = listOf("sync", "reminders", "refresh", "alerts", "scheduled"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.NOTIFICATIONS_UNREAD_BADGE,
            titleRes = R.string.settings_unread_badge,
            subtitleRes = R.string.settings_search_sub_display_an_unread_indicator_dot_on_the_n,
            category = SettingsCategory.NOTIFICATIONS,
            groupTitleRes = R.string.settings_cat_notifications,
            keywords = listOf("badge", "unread", "dot", "bell", "notifications"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.NOTIFICATIONS_ANDROID_CHANNELS,
            titleRes = R.string.settings_android_channels,
            subtitleRes = R.string.settings_search_sub_open_android_system_notification_setting,
            category = SettingsCategory.NOTIFICATIONS,
            groupTitleRes = R.string.settings_cat_notifications,
            keywords = listOf("channels", "android", "system", "alerts", "push"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.NOTIFICATIONS_OPEN_INBOX,
            titleRes = R.string.settings_open_notifications,
            subtitleRes = R.string.settings_search_sub_view_your_kurozora_notification_inbox,
            category = SettingsCategory.NOTIFICATIONS,
            groupTitleRes = R.string.settings_cat_notifications,
            keywords = listOf("inbox", "notifications", "messages"),
        )
    )

    // 7. Data and Storage
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.DATA_STORAGE_BAR,
            titleRes = R.string.settings_device_storage,
            subtitleRes = R.string.settings_search_sub_view_available_internal_storage_on_this_,
            category = SettingsCategory.DATA_STORAGE,
            groupTitleRes = R.string.settings_group_storage_usage,
            keywords = listOf("storage", "disk", "space", "available"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.DATA_CLEAR_IMAGE_CACHE,
            titleRes = R.string.settings_clear_image_cache,
            subtitleRes = R.string.settings_search_sub_free_up_disk_and_memory_space_used_by_ca,
            category = SettingsCategory.DATA_STORAGE,
            groupTitleRes = R.string.settings_group_storage_usage,
            keywords = listOf("cache", "coil", "image cache", "clear", "disk", "memory"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.DATA_SYNC_OFFLINE_QUEUE,
            titleRes = R.string.settings_sync_now,
            subtitleRes = R.string.settings_search_sub_manually_replay_queued_offline_library_f,
            category = SettingsCategory.DATA_STORAGE,
            groupTitleRes = R.string.settings_group_offline_sync,
            keywords = listOf("sync", "sync now", "offline", "queue", "replay"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.DATA_OFFLINE_QUEUE,
            titleRes = R.string.settings_pending_offline_actions,
            subtitleRes = R.string.settings_search_sub_inspect_or_clear_queued_offline_library_,
            category = SettingsCategory.DATA_STORAGE,
            groupTitleRes = R.string.settings_group_offline_sync,
            keywords = listOf("offline", "queue", "sync", "pending"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.DATA_TRANSLATION_WIFI_ONLY,
            titleRes = R.string.settings_translation_wifi_only,
            subtitleRes = R.string.settings_translation_wifi_only_sub,
            category = SettingsCategory.DATA_STORAGE,
            groupTitleRes = R.string.settings_translation_section,
            keywords = listOf("translation", "translate", "wifi", "wi-fi", "models", "ml kit", "offline", "language"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.DATA_TRANSLATION_MODELS,
            titleRes = R.string.settings_translation_models_title,
            subtitleRes = R.string.settings_search_sub_manage_and_delete_offline_ml_kit_transla,
            category = SettingsCategory.DATA_STORAGE,
            groupTitleRes = R.string.settings_translation_section,
            keywords = listOf("translation", "translate", "models", "language pack", "delete", "offline", "ml kit"),
        )
    )

    // 8. Advanced
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ADVANCED_CRASH_REPORTING,
            titleRes = R.string.settings_crash_reporting,
            subtitleRes = R.string.settings_crash_reporting_sub,
            category = SettingsCategory.ADVANCED,
            groupTitleRes = R.string.settings_cat_advanced,
            keywords = listOf("crash", "sentry", "diagnostics", "reporting", "errors", "privacy", "telemetry"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ADVANCED_LOG_LEVEL,
            titleRes = R.string.settings_sdk_log_level,
            subtitleRes = R.string.settings_search_sub_set_minimum_kurozorakit_log_verbosity_ca,
            category = SettingsCategory.ADVANCED,
            groupTitleRes = R.string.settings_cat_advanced,
            keywords = listOf("log", "log level", "verbose", "debug", "sdk"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ADVANCED_SHARE_LOGS,
            titleRes = R.string.settings_share_debug_logs,
            subtitleRes = R.string.settings_search_sub_export_token_redacted_sdk_logs_via_andro,
            category = SettingsCategory.ADVANCED,
            groupTitleRes = R.string.settings_cat_advanced,
            keywords = listOf("logs", "share", "debug", "export", "sanitized"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ADVANCED_CLEAR_LOGS,
            titleRes = R.string.settings_clear_debug_logs,
            subtitleRes = R.string.settings_search_sub_empty_the_in_memory_sanitized_sdk_log_bu,
            category = SettingsCategory.ADVANCED,
            groupTitleRes = R.string.settings_cat_advanced,
            keywords = listOf("clear logs", "debug", "buffer"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ADVANCED_COPY_DIAGNOSTICS,
            titleRes = R.string.settings_copy_diagnostics,
            subtitleRes = R.string.settings_search_sub_copy_version_android_os_device_model_and,
            category = SettingsCategory.ADVANCED,
            groupTitleRes = R.string.settings_cat_advanced,
            keywords = listOf("diagnostics", "clipboard", "copy", "device", "bug report"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ADVANCED_RESET_PREFS,
            titleRes = R.string.settings_reset_local_prefs,
            subtitleRes = R.string.settings_search_sub_restore_display_library_playback_and_the,
            category = SettingsCategory.ADVANCED,
            groupTitleRes = R.string.settings_cat_advanced,
            keywords = listOf("reset", "defaults", "restore", "preferences"),
        )
    )

    // 9. Kurozora+ & Extras
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.EXTRAS_KUROZORA_PLUS,
            titleRes = R.string.settings_kurozora_plus,
            subtitleRes = R.string.settings_search_sub_explore_kurozora_membership_perks_and_fe,
            category = SettingsCategory.EXTRAS,
            groupTitleRes = R.string.settings_group_extras,
            keywords = listOf("kurozora+", "plus", "subscription", "pro", "premium"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.EXTRAS_TIP_JAR,
            titleRes = R.string.settings_tip_jar,
            subtitleRes = R.string.settings_search_sub_support_kurozora_development_with_a_one_,
            category = SettingsCategory.EXTRAS,
            groupTitleRes = R.string.settings_group_extras,
            keywords = listOf("tip", "tip jar", "donate", "support"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.EXTRAS_STICKERS,
            titleRes = R.string.settings_stickers,
            subtitleRes = R.string.settings_search_sub_browse_adorable_kuro_chan_sticker_packs,
            category = SettingsCategory.EXTRAS,
            groupTitleRes = R.string.settings_group_extras,
            keywords = listOf("stickers", "kuro-chan", "mascot"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.EXTRAS_PATREON,
            titleRes = R.string.settings_search_title_patreon,
            subtitleRes = R.string.settings_search_sub_support_kurozora_on_patreon,
            category = SettingsCategory.EXTRAS,
            groupTitleRes = R.string.settings_group_support_us,
            keywords = listOf("patreon", "donate", "support"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.EXTRAS_KOFI,
            titleRes = R.string.settings_search_title_ko_fi,
            subtitleRes = R.string.settings_search_sub_buy_the_kurozora_team_a_coffee_on_ko_fi,
            category = SettingsCategory.EXTRAS,
            groupTitleRes = R.string.settings_group_support_us,
            keywords = listOf("kofi", "ko-fi", "coffee", "donate"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.EXTRAS_OPEN_COLLECTIVE,
            titleRes = R.string.settings_search_title_open_collective,
            subtitleRes = R.string.settings_search_sub_transparent_community_funding_via_open_c,
            category = SettingsCategory.EXTRAS,
            groupTitleRes = R.string.settings_group_support_us,
            keywords = listOf("open collective", "funding", "sponsor"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.EXTRAS_PAYPAL,
            titleRes = R.string.settings_search_title_paypal,
            subtitleRes = R.string.settings_search_sub_support_kurozora_directly_via_paypal,
            category = SettingsCategory.EXTRAS,
            groupTitleRes = R.string.settings_group_support_us,
            keywords = listOf("paypal", "donate", "support"),
        )
    )

    // 10. About
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ABOUT_VERSION,
            titleRes = R.string.settings_about_version,
            subtitleRes = R.string.settings_search_sub_tap_to_copy_full_device_app_diagnostics,
            category = SettingsCategory.ABOUT,
            groupTitleRes = R.string.settings_cat_about,
            keywords = listOf("version", "build", "api", "diagnostics"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ABOUT_PRIVACY_POLICY,
            titleRes = R.string.settings_about_privacy_policy,
            subtitleRes = R.string.settings_search_sub_read_how_kurozora_protects_your_data,
            category = SettingsCategory.ABOUT,
            groupTitleRes = R.string.settings_group_legal,
            keywords = listOf("privacy", "policy", "legal", "gdpr"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ABOUT_TERMS_OF_USE,
            titleRes = R.string.settings_about_terms_of_use,
            subtitleRes = R.string.settings_search_sub_read_the_kurozora_terms_of_use,
            category = SettingsCategory.ABOUT,
            groupTitleRes = R.string.settings_group_legal,
            keywords = listOf("terms", "tos", "legal", "rules"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ABOUT_CONTACT,
            titleRes = R.string.settings_about_contact,
            subtitleRes = R.string.settings_search_sub_get_help_or_send_feedback_to_the_kurozor,
            category = SettingsCategory.ABOUT,
            groupTitleRes = R.string.app_name,
            keywords = listOf("contact", "support", "help", "email", "feedback"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ABOUT_SERVER_STATUS,
            titleRes = R.string.settings_about_server_status,
            subtitleRes = R.string.settings_search_sub_check_live_kurozora_api_and_website_upti,
            category = SettingsCategory.ABOUT,
            groupTitleRes = R.string.app_name,
            keywords = listOf("status", "server", "uptime", "outage"),
        )
    )
    add(
        SettingsSearchResult(
            key = SettingsPrefKeys.ABOUT_DEVELOPER_API,
            titleRes = R.string.settings_about_developer_api,
            subtitleRes = R.string.settings_search_sub_documentation_for_the_kurozora_api_and_s,
            category = SettingsCategory.ABOUT,
            groupTitleRes = R.string.app_name,
            keywords = listOf("developer", "api", "docs", "sdk"),
        )
    )
}

/**
 * Pure JVM-testable filter matching every whitespace-separated query token against the
 * localized title, subtitle, category title and group title (read through [resolve]) plus the
 * English keywords, case-insensitively.
 */
fun filterSettingsSearch(
    index: List<SettingsSearchResult>,
    query: String,
    resolve: (Int) -> String,
): List<SettingsSearchResult> {
    val clean = query.trim().lowercase()
    if (clean.isEmpty()) return emptyList()
    val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
    if (tokens.isEmpty()) return emptyList()

    return index.filter { entry ->
        val searchable = buildString {
            append(entry.title(resolve).lowercase())
            append(' ')
            append(entry.subtitle(resolve).lowercase())
            append(' ')
            append(resolve(entry.category.titleRes).lowercase())
            append(' ')
            append(entry.groupTitle(resolve).lowercase())
            if (entry.keywords.isNotEmpty()) {
                append(' ')
                append(entry.keywords.joinToString(" ").lowercase())
            }
        }
        tokens.all { token -> searchable.contains(token) }
    }.sortedWith(
        compareByDescending<SettingsSearchResult> { it.title(resolve).lowercase().startsWith(clean) }
            .thenByDescending { it.title(resolve).lowercase().contains(clean) }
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
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val resolve: (Int) -> String = remember(context, configuration) { { id -> context.getString(id) } }
    val results = remember(searchIndex, query, resolve) { filterSettingsSearch(searchIndex, query, resolve) }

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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectResult(result) }
                                .padding(horizontal = 24.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = result.title(resolve),
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = result.breadcrumb(resolve),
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
