package app.kurozora.core.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.kurozora.core.media.MusicPlaybackMode
import app.kurozora.core.media.MusicPreviewSource
import app.kurozora.core.media.MusicStreamingService
import app.kurozora.core.notifications.EpisodeReminderPlanner
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.theme.KurozoraColorTokens
import app.kurozora.ui.theme.KurozoraThemes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.api.AccountUser
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.shared.logging.KurozoraLogger

@Serializable
data class PersistedThemeTokens(
    val id: String,
    val name: String,
    val description: String,
    val isLight: Boolean,
    val isPremium: Boolean,
    val tintArgb: Int,
    val tintHover800Argb: Int,
    val bgPrimaryArgb: Int,
    val bgSecondaryArgb: Int,
    val bgTertiaryArgb: Int,
    val bgTintedArgb: Int,
    val bgBlurArgb: Int,
    val navTintArgb: Int,
    val textPrimaryArgb: Int,
    val textSecondaryArgb: Int,
    val btnTintedTextArgb: Int,
    val borderPrimaryArgb: Int,
    val primarySeparatorArgb: Int,
    val secondarySeparatorArgb: Int,
) {
    fun toColorTokens(): KurozoraColorTokens = KurozoraColorTokens(
        id = id,
        name = name,
        description = description,
        isLight = isLight,
        isPremium = isPremium,
        tint = Color(tintArgb),
        tintHover800 = Color(tintHover800Argb),
        bgPrimary = Color(bgPrimaryArgb),
        bgSecondary = Color(bgSecondaryArgb),
        bgTertiary = Color(bgTertiaryArgb),
        bgTinted = Color(bgTintedArgb),
        bgBlur = Color(bgBlurArgb),
        navTint = Color(navTintArgb),
        textPrimary = Color(textPrimaryArgb),
        textSecondary = Color(textSecondaryArgb),
        btnTintedText = Color(btnTintedTextArgb),
        borderPrimary = Color(borderPrimaryArgb),
        primarySeparator = Color(primarySeparatorArgb),
        secondarySeparator = Color(secondarySeparatorArgb),
    )

    companion object {
        fun from(tokens: KurozoraColorTokens): PersistedThemeTokens = PersistedThemeTokens(
            id = tokens.id,
            name = tokens.name,
            description = tokens.description,
            isLight = tokens.isLight,
            isPremium = tokens.isPremium,
            tintArgb = tokens.tint.toArgb(),
            tintHover800Argb = tokens.tintHover800.toArgb(),
            bgPrimaryArgb = tokens.bgPrimary.toArgb(),
            bgSecondaryArgb = tokens.bgSecondary.toArgb(),
            bgTertiaryArgb = tokens.bgTertiary.toArgb(),
            bgTintedArgb = tokens.bgTinted.toArgb(),
            bgBlurArgb = tokens.bgBlur.toArgb(),
            navTintArgb = tokens.navTint.toArgb(),
            textPrimaryArgb = tokens.textPrimary.toArgb(),
            textSecondaryArgb = tokens.textSecondary.toArgb(),
            btnTintedTextArgb = tokens.btnTintedText.toArgb(),
            borderPrimaryArgb = tokens.borderPrimary.toArgb(),
            primarySeparatorArgb = tokens.primarySeparator.toArgb(),
            secondarySeparatorArgb = tokens.secondarySeparator.toArgb(),
        )
    }
}

class AccountScopedSettings(
    private val store: KeyValueStore,
    private val namespace: String,
    private val onChange: (key: String, value: String) -> Unit = { _, _ -> },
) {
    private fun fullKey(key: String): String = "$namespace.$key"

    operator fun get(key: String): String? = store.getStringOrNull(fullKey(key))

    operator fun set(key: String, value: String) {
        store.putString(fullKey(key), value)
        onChange(key, value)
    }

    fun remove(key: String) = store.remove(fullKey(key))

    fun clear() {
        val prefix = "$namespace."
        store.keys().filter { it.startsWith(prefix) }.forEach { store.remove(it) }
    }
}

/**
 * Multi-account & app-level settings persistence backed by [KeyValueStore] ([SharedPreferences] on Android).
 * Persists accounts, selected Theme (built-in, Theme Store, or custom), App Icon, Rating Style,
 * language/timezone/TV rating, and local UI preferences cleanly across cold restarts.
 */
class SettingsManager(
    private val rootStore: KeyValueStore,
    private val authStore: KeyValueStore = rootStore,
) {
    companion object {
        const val ACCOUNTS_KEY = "app.kurozora.accounts"
        const val ACTIVE_ACCOUNT_ID_KEY = "app.kurozora.active_account_id"
        const val PREF_CRASH_REPORTING_ENABLED = "app.kurozora.crash_reporting_enabled"
        const val PREF_PENDING_LAUNCHER_ICON_ID = "app.kurozora.pending_launcher_icon_id"
        const val PREF_APP_LOCK_ENABLED = "app.kurozora.app_lock_enabled"
        const val PREF_APP_LOCK_TIMEOUT_SECONDS = "app.kurozora.app_lock_timeout_seconds"
        val ALLOWED_APP_LOCK_TIMEOUT_SECONDS = setOf(0, 30, 60, 120, 180, 240, 300)
        private const val SCOPED_NAMESPACE_PREFIX = "user."

        const val GUEST_SCOPE = "guest"
        private const val USER_SCOPE_PREFIX = "user_"
        private const val SCOPE_SEPARATOR = "__"
        private const val SCOPE_MIGRATION_VERSION_KEY = "app.kurozora.settings_scope_migration_v"
        private const val CURRENT_SCOPE_MIGRATION_VERSION = "1"

        fun scopeForAccount(accountId: String?): String =
            accountId?.trim()?.takeIf { it.isNotEmpty() }?.let { "$USER_SCOPE_PREFIX$it" } ?: GUEST_SCOPE

        fun scopedKey(scope: String, baseKey: String): String = "$scope$SCOPE_SEPARATOR$baseKey"

        private const val SELECTED_THEME_ID_KEY = "app.kurozora.selected_theme_id"
        private const val SELECTED_THEME_JSON_KEY = "app.kurozora.selected_theme_json"
        private const val CUSTOM_THEME_JSON_KEY = "app.kurozora.custom_theme_json"
        private const val SELECTED_APP_ICON_KEY = "app.kurozora.selected_app_icon"

        private const val RATING_STYLE_KEY = "app.kurozora.rating_style"
        const val PREFERRED_LANGUAGE_KEY = "app.kurozora.preferred_language"
        private const val PREFERRED_TIMEZONE_KEY = "app.kurozora.preferred_timezone"
        private const val PREFERRED_TV_RATING_KEY = "app.kurozora.preferred_tv_rating"

        const val PREF_SOUND_EFFECTS = "app.kurozora.pref.sound_effects"
        const val PREF_HAPTICS = "app.kurozora.pref.haptics"
        const val PREF_SHOW_SPOILERS = "app.kurozora.pref.show_spoilers"
        const val PREF_TRAILER_AUTO_PLAY = "app.kurozora.pref.trailer_auto_play"
        const val PREF_WARN_TRAILERS_ON_CELLULAR = "app.kurozora.pref.warn_trailers_on_cellular"

        const val PREF_IMAGE_CROSSFADE = "app.kurozora.pref.image_crossfade"
        const val PREF_DEFAULT_LIBRARY_KIND = "app.kurozora.pref.default_library_kind"
        const val PREF_DEFAULT_LIBRARY_VIEW_MODE = "app.kurozora.pref.default_library_view_mode"
        const val PREF_DEFAULT_LIBRARY_GRID_COLUMNS = "app.kurozora.pref.default_library_grid_columns"
        const val PREF_DEFAULT_BROWSE_VIEW_MODE = "app.kurozora.pref.default_browse_view_mode"
        const val PREF_DEFAULT_BROWSE_GRID_COLUMNS = "app.kurozora.pref.default_browse_grid_columns"
        const val PREF_HIDE_FILLERS_DEFAULT = "app.kurozora.pref.hide_fillers_default"
        const val PREF_DEFAULT_SEARCH_SCOPE = "app.kurozora.pref.default_search_scope"
        const val PREF_LYRICS_SHOW_ROMAJI = "app.kurozora.pref.lyrics_show_romaji"
        const val PREF_LYRICS_DEFAULT_TRANSLATION = "app.kurozora.pref.lyrics_default_translation"
        const val PREF_MUSIC_PLAYBACK_MODE = "app.kurozora.pref.music_playback_mode"
        const val PREF_MUSIC_STREAMING_SERVICE = "app.kurozora.pref.music_streaming_service"
        const val PREF_MUSIC_PREVIEW_SOURCE = "app.kurozora.pref.music_preview_source"
        const val PREF_SHOW_UNREAD_NOTIFICATION_BADGE = "app.kurozora.pref.show_unread_notification_badge"
        const val PREF_TRANSLATION_WIFI_ONLY = "app.kurozora.translation_wifi_only"
        const val PREF_EPISODE_REMINDER_NOTIFICATIONS = "app.kurozora.pref.episode_reminder_notifications"
        const val PREF_EPISODE_REMINDER_LEAD_MINUTES = "app.kurozora.pref.episode_reminder_lead_minutes"
        const val PREF_NOTIFIED_BROADCAST_KEYS = "app.kurozora.pref.notified_broadcast_keys"
        const val PREF_SCHEDULED_REMINDER_COUNT = "app.kurozora.pref.scheduled_reminder_count"
        const val PREF_IDENTITY_CONFIRMATION_METHOD = "app.kurozora.pref.identity_confirmation_method"
        const val PREF_FEED_RECENT_GLYPHS = "app.kurozora.pref.feed_recent_glyphs"
        const val PREF_FEED_DRAFTS = "app.kurozora.pref.feed_drafts"
        const val PREF_FEED_FAVORITE_GIFS = "app.kurozora.pref.feed_favorite_gifs"
        const val PREF_FEED_KEYBOARD_HEIGHT_PX = "app.kurozora.pref.feed_keyboard_height_px"

        const val DEFAULT_EPISODE_REMINDER_LEAD_MINUTES = 15
        val ALLOWED_EPISODE_REMINDER_LEAD_MINUTES = setOf(0, 15, 30, 60)
        const val DEFAULT_TV_RATING = "PG-12 (Parental Guidance)"

        private val LOCAL_PREFERENCE_KEYS = listOf(
            SELECTED_THEME_ID_KEY,
            SELECTED_THEME_JSON_KEY,
            CUSTOM_THEME_JSON_KEY,
            SELECTED_APP_ICON_KEY,
            RATING_STYLE_KEY,
            PREFERRED_LANGUAGE_KEY,
            PREFERRED_TIMEZONE_KEY,
            PREFERRED_TV_RATING_KEY,
            PREF_SOUND_EFFECTS,
            PREF_HAPTICS,
            PREF_SHOW_SPOILERS,
            PREF_TRAILER_AUTO_PLAY,
            PREF_WARN_TRAILERS_ON_CELLULAR,
            PREF_IMAGE_CROSSFADE,
            PREF_DEFAULT_LIBRARY_KIND,
            PREF_DEFAULT_LIBRARY_VIEW_MODE,
            PREF_DEFAULT_LIBRARY_GRID_COLUMNS,
            PREF_DEFAULT_BROWSE_VIEW_MODE,
            PREF_DEFAULT_BROWSE_GRID_COLUMNS,
            PREF_HIDE_FILLERS_DEFAULT,
            PREF_DEFAULT_SEARCH_SCOPE,
            PREF_LYRICS_SHOW_ROMAJI,
            PREF_LYRICS_DEFAULT_TRANSLATION,
            PREF_MUSIC_PLAYBACK_MODE,
            PREF_MUSIC_STREAMING_SERVICE,
            PREF_MUSIC_PREVIEW_SOURCE,
            PREF_SHOW_UNREAD_NOTIFICATION_BADGE,
            PREF_TRANSLATION_WIFI_ONLY,
            PREF_EPISODE_REMINDER_NOTIFICATIONS,
            PREF_EPISODE_REMINDER_LEAD_MINUTES,
            PREF_NOTIFIED_BROADCAST_KEYS,
            PREF_SCHEDULED_REMINDER_COUNT,
            PREF_IDENTITY_CONFIRMATION_METHOD,
            PREF_FEED_RECENT_GLYPHS,
            PREF_FEED_DRAFTS,
            PREF_FEED_FAVORITE_GIFS,
        )
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val accountFlows = mutableMapOf<String, MutableMap<String, MutableStateFlow<String?>>>()

    private val _activeScope = MutableStateFlow(GUEST_SCOPE)
    val activeScope: StateFlow<String> = _activeScope.asStateFlow()

    init {
        migrateLegacyPlaintextAccountsIfNeeded()
        val initialScope = scopeForAccount(getActiveAccountId())
        _activeScope.value = initialScope
        migrateLegacyUnscopedPreferencesIfNeeded(initialScope)
    }

    private fun migrateLegacyPlaintextAccountsIfNeeded() {
        if (authStore === rootStore) return
        val legacyPlaintext = rootStore.getStringOrNull(ACCOUNTS_KEY) ?: return
        if (authStore.getStringOrNull(ACCOUNTS_KEY) == null) {
            authStore.putString(ACCOUNTS_KEY, legacyPlaintext)
        }
        rootStore.remove(ACCOUNTS_KEY)
    }

    fun removeRootKey(key: String) {
        rootStore.remove(key)
    }

    fun setActiveScope(scope: String) {
        val clean = scope.trim().ifEmpty { GUEST_SCOPE }
        if (_activeScope.value != clean) {
            _activeScope.value = clean
        }
    }

    fun setActiveScopeForAccount(accountId: String?) {
        setActiveScope(scopeForAccount(accountId))
    }

    fun clearScopePreferences(scope: String) {
        val clean = scope.trim().ifEmpty { GUEST_SCOPE }
        LOCAL_PREFERENCE_KEYS.forEach { key ->
            rootStore.remove(scopedKey(clean, key))
        }
    }

    private fun readScoped(baseKey: String): String? =
        rootStore.getStringOrNull(scopedKey(_activeScope.value, baseKey))

    private fun writeScoped(baseKey: String, value: String) {
        rootStore.putString(scopedKey(_activeScope.value, baseKey), value)
    }

    private fun removeScoped(baseKey: String) {
        rootStore.remove(scopedKey(_activeScope.value, baseKey))
    }

    private fun migrateLegacyUnscopedPreferencesIfNeeded(targetScope: String) {
        if (rootStore.getStringOrNull(SCOPE_MIGRATION_VERSION_KEY) == CURRENT_SCOPE_MIGRATION_VERSION) return
        LOCAL_PREFERENCE_KEYS.forEach { baseKey ->
            val legacyValue = rootStore.getStringOrNull(baseKey)
            if (legacyValue != null) {
                val targetKey = scopedKey(targetScope, baseKey)
                if (rootStore.getStringOrNull(targetKey) == null) {
                    rootStore.putString(targetKey, legacyValue)
                }
                rootStore.remove(baseKey)
            }
        }
        rootStore.putString(SCOPE_MIGRATION_VERSION_KEY, CURRENT_SCOPE_MIGRATION_VERSION)
    }

    // --- Accounts ---

    fun getAccounts(): List<AccountUser> {
        val raw = authStore.getStringOrNull(ACCOUNTS_KEY) ?: return emptyList()
        return runCatching { json.decodeFromString<List<AccountUser>>(raw) }
            .onFailure { KurozoraLogger.error("[SettingsManager]", "Failed to decode saved accounts list") }
            .getOrDefault(emptyList())
    }

    private fun putAccounts(accounts: List<AccountUser>) {
        authStore.putString(ACCOUNTS_KEY, json.encodeToString(accounts))
    }

    fun addOrUpdateAccount(account: AccountUser) {
        val accounts = getAccounts().toMutableList()
        val idx = accounts.indexOfFirst { it.id == account.id }
        if (idx >= 0) accounts[idx] = account else accounts.add(account)
        putAccounts(accounts)
    }

    fun removeAccount(
        id: String,
        clearScopedPreferences: Boolean = true,
        nextActiveAccountId: String? = null,
    ) {
        val accounts = getAccounts().filterNot { it.id == id }
        putAccounts(accounts)
        val wasActive = getActiveAccountId() == id
        val resolvedNextId = nextActiveAccountId
            ?.takeIf { candidate ->
                candidate != id && accounts.any { it.id == candidate && it.token.isNotBlank() }
            }
        if (clearScopedPreferences) {
            accountFlows.remove(id)?.values?.forEach { it.value = null }
            getAccountScopedSettings(id).clear()
            clearScopePreferences(scopeForAccount(id))
        }
        if (wasActive) {
            if (resolvedNextId != null) {
                rootStore.putString(ACTIVE_ACCOUNT_ID_KEY, resolvedNextId)
                _activeScope.value = scopeForAccount(resolvedNextId)
            } else {
                rootStore.remove(ACTIVE_ACCOUNT_ID_KEY)
                _activeScope.value = GUEST_SCOPE
            }
        }
    }

    fun getActiveAccountId(): String? = rootStore.getStringOrNull(ACTIVE_ACCOUNT_ID_KEY)

    fun setActiveAccountId(id: String?) {
        if (id == null) rootStore.remove(ACTIVE_ACCOUNT_ID_KEY)
        else rootStore.putString(ACTIVE_ACCOUNT_ID_KEY, id)
        _activeScope.value = scopeForAccount(id)
    }

    fun getAccountById(id: String): AccountUser? = getAccounts().firstOrNull { it.id == id }

    fun clearAll() {
        rootStore.clear()
        if (authStore !== rootStore) {
            authStore.clear()
        }
        accountFlows.values.forEach { account -> account.values.forEach { it.value = null } }
        accountFlows.clear()
        _activeScope.value = GUEST_SCOPE
    }

    fun getAccountScopedSettings(accountId: String): AccountScopedSettings =
        AccountScopedSettings(
            store = rootStore,
            namespace = "$SCOPED_NAMESPACE_PREFIX$accountId",
            onChange = { key, value ->
                accountFlows[accountId]?.get(key)?.value = value
            },
        )

    fun accountSettingFlow(accountId: String, key: String): StateFlow<String?> {
        val flows = accountFlows.getOrPut(accountId) { mutableMapOf() }
        return flows.getOrPut(key) {
            MutableStateFlow(rootStore.getStringOrNull("$SCOPED_NAMESPACE_PREFIX$accountId.$key"))
        }.asStateFlow()
    }

    // --- Theme & App Icon Persistence ---

    /** The composer's recently used emoji and stickers, as JSON, for the active account. */
    fun getFeedRecentGlyphs(): String? = readScoped(PREF_FEED_RECENT_GLYPHS)

    fun setFeedRecentGlyphs(raw: String) {
        writeScoped(PREF_FEED_RECENT_GLYPHS, raw)
    }

    /** The GIFs the active account starred, as JSON. */
    fun getFeedFavoriteGifs(): String? = readScoped(PREF_FEED_FAVORITE_GIFS)

    fun setFeedFavoriteGifs(raw: String) {
        writeScoped(PREF_FEED_FAVORITE_GIFS, raw)
    }

    /** The composer's drafts, as JSON, for the active account; signing out clears them. */
    fun getFeedDrafts(): String? = readScoped(PREF_FEED_DRAFTS)

    fun setFeedDrafts(raw: String?) {
        if (raw == null) removeScoped(PREF_FEED_DRAFTS) else writeScoped(PREF_FEED_DRAFTS, raw)
    }

    /** Device-level soft keyboard height in pixels so the expression panel opens without jump. */
    fun getFeedKeyboardHeightPx(): Int = rootStore.getStringOrNull(PREF_FEED_KEYBOARD_HEIGHT_PX)?.toIntOrNull()?.coerceAtLeast(0) ?: 0

    fun setFeedKeyboardHeightPx(heightPx: Int) {
        if (heightPx > 0) rootStore.putString(PREF_FEED_KEYBOARD_HEIGHT_PX, heightPx.toString())
    }

    fun getSelectedThemeId(): String? = readScoped(SELECTED_THEME_ID_KEY)

    fun saveSelectedTheme(tokens: KurozoraColorTokens) {
        writeScoped(SELECTED_THEME_ID_KEY, tokens.id)
        val encoded = runCatching {
            json.encodeToString(PersistedThemeTokens.from(tokens))
        }.getOrNull()
        if (encoded != null) {
            writeScoped(SELECTED_THEME_JSON_KEY, encoded)
        }
    }

    fun restoreSelectedTheme(): KurozoraColorTokens {
        val savedId = readScoped(SELECTED_THEME_ID_KEY)
        if (!savedId.isNullOrBlank()) {
            KurozoraThemes.AllPresetThemes.firstOrNull { it.id == savedId }?.let { return it }
        }
        val rawJson = readScoped(SELECTED_THEME_JSON_KEY)
        if (!rawJson.isNullOrBlank()) {
            runCatching { json.decodeFromString<PersistedThemeTokens>(rawJson).toColorTokens() }
                .getOrNull()
                ?.let { return it }
        }
        return KurozoraThemes.KurozoraDefault
    }

    fun saveCustomThemeTokens(tokens: KurozoraColorTokens) {
        val encoded = runCatching {
            json.encodeToString(PersistedThemeTokens.from(tokens))
        }.getOrNull() ?: return
        writeScoped(CUSTOM_THEME_JSON_KEY, encoded)
    }

    fun getCustomThemeTokens(): KurozoraColorTokens? {
        val rawJson = readScoped(CUSTOM_THEME_JSON_KEY) ?: return null
        return runCatching { json.decodeFromString<PersistedThemeTokens>(rawJson).toColorTokens() }.getOrNull()
    }

    fun getSelectedAppIconName(): String? = readScoped(SELECTED_APP_ICON_KEY)

    fun setSelectedAppIconName(name: String) {
        writeScoped(SELECTED_APP_ICON_KEY, name)
    }

    // --- Account & App Preferences Persistence ---

    fun getRatingStyle(): String? = readScoped(RATING_STYLE_KEY)

    fun setRatingStyle(style: String) {
        writeScoped(RATING_STYLE_KEY, style)
    }

    fun getPreferredLanguage(): String? = readScoped(PREFERRED_LANGUAGE_KEY)

    fun setPreferredLanguage(language: String) {
        writeScoped(PREFERRED_LANGUAGE_KEY, language)
    }

    fun getAppLanguageCode(): String =
        app.kurozora.core.i18n.AppLocaleManager.normalizeLanguageSetting(getPreferredLanguage())

    fun setAppLanguageCode(code: String) {
        val normalized = app.kurozora.core.i18n.AppLocaleManager.normalizeLanguageSetting(code)
        writeScoped(PREFERRED_LANGUAGE_KEY, normalized)
    }

    fun getPreferredTimezone(): String? = readScoped(PREFERRED_TIMEZONE_KEY)

    fun setPreferredTimezone(timezone: String) {
        writeScoped(PREFERRED_TIMEZONE_KEY, timezone)
    }

    fun getPreferredTvRating(): String = readScoped(PREFERRED_TV_RATING_KEY) ?: DEFAULT_TV_RATING

    fun setPreferredTvRating(tvRating: String) {
        writeScoped(PREFERRED_TV_RATING_KEY, tvRating)
    }

    fun getBooleanPref(key: String, default: Boolean): Boolean {
        val raw = readScoped(key) ?: return default
        return raw.equals("true", ignoreCase = true) || raw == "1"
    }

    fun setBooleanPref(key: String, value: Boolean) {
        writeScoped(key, if (value) "true" else "false")
    }

    // --- Native Android Display, Library, Browse, Playback & Notification Preferences ---

    fun isImageCrossfadeEnabled(): Boolean = getBooleanPref(PREF_IMAGE_CROSSFADE, true)

    fun setImageCrossfadeEnabled(enabled: Boolean) {
        setBooleanPref(PREF_IMAGE_CROSSFADE, enabled)
    }

    fun getDefaultLibraryKind(): KKLibrary.Kind {
        val raw = readScoped(PREF_DEFAULT_LIBRARY_KIND) ?: return KKLibrary.Kind.SHOWS
        return runCatching { KKLibrary.Kind.valueOf(raw) }.getOrDefault(KKLibrary.Kind.SHOWS)
    }

    fun setDefaultLibraryKind(kind: KKLibrary.Kind) {
        writeScoped(PREF_DEFAULT_LIBRARY_KIND, kind.name)
    }

    fun getDefaultLibraryViewMode(): MediaCardViewMode {
        val raw = readScoped(PREF_DEFAULT_LIBRARY_VIEW_MODE) ?: return MediaCardViewMode.Compact
        return runCatching { MediaCardViewMode.valueOf(raw) }.getOrDefault(MediaCardViewMode.Compact)
    }

    fun setDefaultLibraryViewMode(mode: MediaCardViewMode) {
        writeScoped(PREF_DEFAULT_LIBRARY_VIEW_MODE, mode.name)
    }

    fun getDefaultLibraryGridColumns(): Int {
        val raw = readScoped(PREF_DEFAULT_LIBRARY_GRID_COLUMNS)?.toIntOrNull() ?: 3
        return raw.coerceIn(2, 5)
    }

    fun setDefaultLibraryGridColumns(columns: Int) {
        writeScoped(PREF_DEFAULT_LIBRARY_GRID_COLUMNS, columns.coerceIn(2, 5).toString())
    }

    fun getDefaultBrowseViewMode(): MediaCardViewMode? {
        val raw = readScoped(PREF_DEFAULT_BROWSE_VIEW_MODE)?.trim() ?: return null
        if (raw.isEmpty() || raw.equals("auto", ignoreCase = true)) return null
        return runCatching { MediaCardViewMode.valueOf(raw) }.getOrNull()
    }

    fun setDefaultBrowseViewMode(mode: MediaCardViewMode?) {
        if (mode == null) {
            writeScoped(PREF_DEFAULT_BROWSE_VIEW_MODE, "auto")
        } else {
            writeScoped(PREF_DEFAULT_BROWSE_VIEW_MODE, mode.name)
        }
    }

    fun getDefaultBrowseGridColumns(): Int {
        val raw = readScoped(PREF_DEFAULT_BROWSE_GRID_COLUMNS)?.toIntOrNull() ?: 0
        return if (raw <= 0) 0 else raw.coerceIn(2, 5)
    }

    fun setDefaultBrowseGridColumns(columns: Int) {
        val normalized = if (columns <= 0) 0 else columns.coerceIn(2, 5)
        writeScoped(PREF_DEFAULT_BROWSE_GRID_COLUMNS, normalized.toString())
    }

    fun isHideFillersByDefault(): Boolean = getBooleanPref(PREF_HIDE_FILLERS_DEFAULT, false)

    fun setHideFillersByDefault(enabled: Boolean) {
        setBooleanPref(PREF_HIDE_FILLERS_DEFAULT, enabled)
    }

    fun getDefaultSearchScope(): KKSearchScope {
        val raw = readScoped(PREF_DEFAULT_SEARCH_SCOPE) ?: return KKSearchScope.kurozora
        return runCatching { KKSearchScope.valueOf(raw) }.getOrDefault(KKSearchScope.kurozora)
    }

    fun setDefaultSearchScope(scope: KKSearchScope) {
        writeScoped(PREF_DEFAULT_SEARCH_SCOPE, scope.name)
    }

    fun isLyricsShowRomajiByDefault(): Boolean = getBooleanPref(PREF_LYRICS_SHOW_ROMAJI, true)

    fun setLyricsShowRomajiByDefault(enabled: Boolean) {
        setBooleanPref(PREF_LYRICS_SHOW_ROMAJI, enabled)
    }

    fun getLyricsDefaultTranslation(): String =
        readScoped(PREF_LYRICS_DEFAULT_TRANSLATION).orEmpty()

    fun setLyricsDefaultTranslation(language: String) {
        writeScoped(PREF_LYRICS_DEFAULT_TRANSLATION, language.trim())
    }

    fun getMusicPlaybackMode(): MusicPlaybackMode =
        MusicPlaybackMode.fromKey(readScoped(PREF_MUSIC_PLAYBACK_MODE))

    fun setMusicPlaybackMode(mode: MusicPlaybackMode) {
        writeScoped(PREF_MUSIC_PLAYBACK_MODE, mode.key)
    }

    fun getPreferredMusicService(): MusicStreamingService =
        MusicStreamingService.fromKey(readScoped(PREF_MUSIC_STREAMING_SERVICE))

    fun setPreferredMusicService(service: MusicStreamingService) {
        writeScoped(PREF_MUSIC_STREAMING_SERVICE, service.key)
    }

    fun getMusicPreviewSource(): MusicPreviewSource =
        MusicPreviewSource.fromKey(readScoped(PREF_MUSIC_PREVIEW_SOURCE))

    fun setMusicPreviewSource(source: MusicPreviewSource) {
        writeScoped(PREF_MUSIC_PREVIEW_SOURCE, source.key)
    }

    fun isShowUnreadNotificationBadge(): Boolean = getBooleanPref(PREF_SHOW_UNREAD_NOTIFICATION_BADGE, true)

    fun setShowUnreadNotificationBadge(enabled: Boolean) {
        setBooleanPref(PREF_SHOW_UNREAD_NOTIFICATION_BADGE, enabled)
    }

    fun isTranslationWifiOnly(): Boolean = getBooleanPref(PREF_TRANSLATION_WIFI_ONLY, false)

    fun setTranslationWifiOnly(enabled: Boolean) {
        setBooleanPref(PREF_TRANSLATION_WIFI_ONLY, enabled)
    }

    // --- Episode Broadcast Reminder Notification Preferences & Dedupe History ---

    fun isEpisodeReminderNotificationsEnabled(): Boolean =
        getBooleanPref(PREF_EPISODE_REMINDER_NOTIFICATIONS, false)

    fun setEpisodeReminderNotificationsEnabled(enabled: Boolean) {
        setBooleanPref(PREF_EPISODE_REMINDER_NOTIFICATIONS, enabled)
    }

    fun getEpisodeReminderLeadMinutes(): Int {
        val raw = readScoped(PREF_EPISODE_REMINDER_LEAD_MINUTES)?.toIntOrNull()
        return if (raw != null && raw in ALLOWED_EPISODE_REMINDER_LEAD_MINUTES) {
            raw
        } else {
            DEFAULT_EPISODE_REMINDER_LEAD_MINUTES
        }
    }

    fun setEpisodeReminderLeadMinutes(minutes: Int) {
        val normalized = if (minutes in ALLOWED_EPISODE_REMINDER_LEAD_MINUTES) {
            minutes
        } else {
            DEFAULT_EPISODE_REMINDER_LEAD_MINUTES
        }
        writeScoped(PREF_EPISODE_REMINDER_LEAD_MINUTES, normalized.toString())
    }

    fun getNotifiedBroadcastKeys(): Set<String> {
        val raw = readScoped(PREF_NOTIFIED_BROADCAST_KEYS)?.trim()
        if (raw.isNullOrEmpty()) return emptySet()
        return runCatching {
            json.decodeFromString<List<String>>(raw).filter { it.isNotBlank() }.toSet()
        }.getOrElse {
            raw.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        }
    }

    fun setNotifiedBroadcastKeys(keys: Set<String>) {
        if (keys.isEmpty()) {
            removeScoped(PREF_NOTIFIED_BROADCAST_KEYS)
        } else {
            writeScoped(PREF_NOTIFIED_BROADCAST_KEYS, json.encodeToString(keys.toList().sorted()))
        }
    }

    fun pruneNotifiedBroadcastKeys(nowEpochSeconds: Long): Set<String> {
        val current = getNotifiedBroadcastKeys()
        val pruned = EpisodeReminderPlanner.pruneExpiredNotifiedKeys(current, nowEpochSeconds)
        if (pruned != current) {
            setNotifiedBroadcastKeys(pruned)
        }
        return pruned
    }

    fun markBroadcastNotified(dedupeKey: String, nowEpochSeconds: Long): Set<String> {
        val pruned = EpisodeReminderPlanner.pruneExpiredNotifiedKeys(getNotifiedBroadcastKeys(), nowEpochSeconds)
        val updated = pruned + dedupeKey
        setNotifiedBroadcastKeys(updated)
        return updated
    }

    fun getScheduledReminderCount(): Int =
        readScoped(PREF_SCHEDULED_REMINDER_COUNT)?.toIntOrNull()?.coerceAtLeast(0) ?: 0

    fun setScheduledReminderCount(count: Int) {
        writeScoped(PREF_SCHEDULED_REMINDER_COUNT, count.coerceAtLeast(0).toString())
    }

    fun getIdentityConfirmationMethod(): String? =
        readScoped(PREF_IDENTITY_CONFIRMATION_METHOD)?.trim()?.takeIf { it.isNotEmpty() }

    fun setIdentityConfirmationMethod(method: String?) {
        val clean = method?.trim()
        if (clean.isNullOrEmpty()) {
            removeScoped(PREF_IDENTITY_CONFIRMATION_METHOD)
        } else {
            writeScoped(PREF_IDENTITY_CONFIRMATION_METHOD, clean)
        }
    }

    // --- Root-Level Device Preferences (survive account switches & Process Death) ---

    fun isAppLockEnabled(): Boolean {
        val raw = rootStore.getStringOrNull(PREF_APP_LOCK_ENABLED) ?: return false
        return raw.equals("true", ignoreCase = true) || raw == "1"
    }

    fun setAppLockEnabled(enabled: Boolean) {
        rootStore.putString(PREF_APP_LOCK_ENABLED, if (enabled) "true" else "false")
    }

    fun getAppLockTimeoutSeconds(): Int {
        val raw = rootStore.getStringOrNull(PREF_APP_LOCK_TIMEOUT_SECONDS)?.toIntOrNull()
        return if (raw != null && raw in ALLOWED_APP_LOCK_TIMEOUT_SECONDS) raw else 0
    }

    fun setAppLockTimeoutSeconds(seconds: Int) {
        val normalized = if (seconds in ALLOWED_APP_LOCK_TIMEOUT_SECONDS) seconds else 0
        rootStore.putString(PREF_APP_LOCK_TIMEOUT_SECONDS, normalized.toString())
    }

    fun isCrashReportingEnabled(): Boolean {
        val raw = rootStore.getStringOrNull(PREF_CRASH_REPORTING_ENABLED) ?: return false
        return raw.equals("true", ignoreCase = true) || raw == "1"
    }

    fun setCrashReportingEnabled(enabled: Boolean) {
        rootStore.putString(PREF_CRASH_REPORTING_ENABLED, if (enabled) "true" else "false")
    }

    fun getPendingLauncherIconId(): String? =
        rootStore.getStringOrNull(PREF_PENDING_LAUNCHER_ICON_ID)?.trim()?.takeIf { it.isNotEmpty() }

    fun setPendingLauncherIconId(iconId: String?) {
        val clean = iconId?.trim()
        if (clean.isNullOrEmpty()) {
            rootStore.remove(PREF_PENDING_LAUNCHER_ICON_ID)
        } else {
            rootStore.putString(PREF_PENDING_LAUNCHER_ICON_ID, clean)
        }
    }

    /**
     * Resets all local display, library, browse, playback, notification, and appearance preferences
     * for ONLY the currently active scope back to their clean defaults WITHOUT touching auth tokens,
     * saved accounts stored for [AccountManager], or any other account's settings.
     */
    fun resetLocalPreferences() {
        clearScopePreferences(_activeScope.value)
    }
}
