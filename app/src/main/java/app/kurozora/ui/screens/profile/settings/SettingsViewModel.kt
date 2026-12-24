package app.kurozora.ui.screens.profile.settings

import app.kurozora.ui.R
import app.kurozora.core.i18n.AppStrings
import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.diagnostics.KurozoraSentry
import app.kurozora.core.i18n.AppLocaleManager
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.local.outbox.LibraryOutbox
import app.kurozora.core.local.store.LibraryStore
import app.kurozora.core.local.sync.LibraryRealtimeBridge
import app.kurozora.core.local.sync.LibrarySyncEngine
import app.kurozora.core.local.sync.LibrarySyncProgressSnapshot
import app.kurozora.core.logging.SanitizingMemoryBufferSink
import app.kurozora.core.network.ConnectivityObserver
import app.kurozora.core.network.ConnectivityStatus
import app.kurozora.core.offline.LocalSnapshotCache
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.offline.OfflineSyncCoordinator
import app.kurozora.core.offline.ProfileSnapshot
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.KeyValueStore
import app.kurozora.core.settings.SessionCleanupUtils
import app.kurozora.core.settings.SettingsManager
import app.kurozora.ui.BuildConfig
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.model.UiCatalogData
import app.kurozora.ui.screens.explore.ItemType
import app.kurozora.ui.screens.search.SearchViewModel
import app.kurozora.ui.theme.KurozoraColorTokens
import app.kurozora.ui.theme.KurozoraThemes
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kurozorakit.api.AccountUser
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.enums.RatingStyle
import kurozorakit.data.enums.TVRating
import kurozorakit.data.models.media.Media
import kurozorakit.data.models.misc.LibraryImport
import kurozorakit.data.models.theme.app.AppTheme
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.session.Session
import kurozorakit.data.models.user.tokens.AccessToken
import kurozorakit.data.models.user.update.UserUpdate
import kurozorakit.shared.Result
import kurozorakit.shared.logging.KurozoraLogger
import kurozorakit.shared.logging.LogLevel

/**
 * `SettingsViewModel` wired directly to `kurozorakit-android` (`user().getMyProfile`, `updateMyProfile`,
 * `getMySettings`, `updateMySettings`, `importToLibrary`, `downloadMyReminders`, `clearMyLibrary`,
 * `getMyBlockedList`, `getAccessTokens`, `getMySessions`, `auth().updateBlockStatus`,
 * `auth().resetPassword`, `auth().deleteUser`, `misc().getAppInfo`, and
 * `themeStore().getThemeStore` / `downloadTheme`).
 */
class SettingsViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
    private val settingsManager: SettingsManager? = null,
    private val itemBatchFetcher: ItemBatchFetcher? = null,
    private val keyValueStore: KeyValueStore? = null,
    private val offlineActionQueue: OfflineActionQueue? = null,
    private val memoryBufferSink: SanitizingMemoryBufferSink? = null,
    private val offlineSyncCoordinator: OfflineSyncCoordinator? = null,
    private val connectivityObserver: ConnectivityObserver? = null,
    private val localSnapshotCache: LocalSnapshotCache? = null,
    private val libraryStore: LibraryStore? = null,
    private val libraryOutbox: LibraryOutbox? = null,
    private val librarySyncEngine: LibrarySyncEngine? = null,
    private val libraryRealtimeBridge: LibraryRealtimeBridge? = null,
    private val strings: AppStrings = AppStrings.ResourceIds,
) : ViewModel() {

    val kit: KurozoraKit
        get() = kurozoraKit

    private val fallbackLibrarySyncProgress = MutableStateFlow(LibrarySyncProgressSnapshot())
    val librarySyncProgress: StateFlow<LibrarySyncProgressSnapshot>
        get() = librarySyncEngine?.progress ?: fallbackLibrarySyncProgress.asStateFlow()

    @Volatile
    private var legacyPendingCount: Int = offlineActionQueue?.pendingCount?.value ?: offlineActionQueue?.load()?.size ?: 0
    @Volatile
    private var localOutboxPendingCount: Int = librarySyncEngine?.progress?.value?.pendingOutboxCount ?: 0
    @Volatile
    private var isCoordinatorSyncing: Boolean = offlineSyncCoordinator?.isSyncing?.value ?: false
    @Volatile
    private var isEngineSyncing: Boolean = librarySyncEngine?.progress?.value?.isSyncing ?: false

    companion object {
        val LanguageOptions = listOf(
            "English (United States)" to "en",
            "日本語" to "ja",
            "Türkçe" to "tr",
            "Deutsch" to "de",
            "Français" to "fr",
            "Español" to "es",
        )

        val TimezoneOptions = listOf(
            "UTC (+00:00)" to "UTC",
            "Europe/Istanbul (+03:00)" to "Europe/Istanbul",
            "Europe/London (+00:00)" to "Europe/London",
            "Europe/Berlin (+01:00)" to "Europe/Berlin",
            "Asia/Tokyo (+09:00)" to "Asia/Tokyo",
            "America/New_York (-05:00)" to "America/New_York",
            "America/Los_Angeles (-08:00)" to "America/Los_Angeles",
        )

        val TvRatingOptions = listOf(
            "R18+ (Allow All Titles)" to TVRating.R_18.rawValue,
            "R15+ (Violence & Profanity)" to TVRating.R_15.rawValue,
            "PG-12 (Parental Guidance)" to TVRating.PG_12.rawValue,
            "G - All Ages" to TVRating.ALL_AGES.rawValue,
            "NR - Not Rated" to TVRating.NOT_RATED.rawValue,
        )

        val RatingStyleOptions = listOf(
            "Quick Reaction",
            "Standard",
            "Detailed Review",
        )

        val ImportKindOptions = listOf("Anime", "Manga", "Games")
        val ImportServiceOptions = listOf("MyAnimeList", "Kitsu")
        val ImportBehaviorOptions = listOf("Merge", "Overwrite")
    }

    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(
        SettingsState(
            presetThemes = KurozoraThemes.AllPresetThemes,
            appIconsByCategory = UiCatalogData.appIcons.groupBy { it.category },
            stickers = UiCatalogData.stickers,
            savedAccounts = accountManager?.getAllAccounts().orEmpty(),
            activeAccountId = accountManager?.activeAccount?.value?.id,
            selectedLanguage = settingsManager?.getPreferredLanguage() ?: "English (United States)",
            selectedTimezone = settingsManager?.getPreferredTimezone() ?: "UTC (+00:00)",
            selectedTvRating = settingsManager?.getPreferredTvRating() ?: SettingsManager.DEFAULT_TV_RATING,
            selectedRatingStyle = settingsManager?.getRatingStyle() ?: "Standard",
            soundEffectsEnabled = settingsManager?.getBooleanPref(SettingsManager.PREF_SOUND_EFFECTS, true) ?: true,
            hapticsEnabled = settingsManager?.getBooleanPref(SettingsManager.PREF_HAPTICS, true) ?: true,
            showSpoilersByDefault = settingsManager?.getBooleanPref(SettingsManager.PREF_SHOW_SPOILERS, false) ?: false,
            defaultLibraryKind = settingsManager?.getDefaultLibraryKind() ?: KKLibrary.Kind.SHOWS,
            defaultLibraryViewMode = settingsManager?.getDefaultLibraryViewMode() ?: MediaCardViewMode.Compact,
            defaultLibraryGridColumns = settingsManager?.getDefaultLibraryGridColumns() ?: 3,
            defaultBrowseViewMode = settingsManager?.getDefaultBrowseViewMode(),
            defaultBrowseGridColumns = settingsManager?.getDefaultBrowseGridColumns() ?: 0,
            hideFillersByDefault = settingsManager?.isHideFillersByDefault() ?: false,
            defaultSearchScope = settingsManager?.getDefaultSearchScope() ?: KKSearchScope.kurozora,
            recentSearchCount = readRecentSearchCount(),
            pendingOfflineActionsCount = offlineActionQueue?.pendingCount?.value ?: offlineActionQueue?.load()?.size ?: 0,
            isSyncingOfflineQueue = offlineSyncCoordinator?.isSyncing?.value ?: false,
            isOnline = (connectivityObserver?.status?.value ?: ConnectivityStatus.Online) == ConnectivityStatus.Online,
            sdkLogLevel = memoryBufferSink?.getMinLogLevel() ?: if (BuildConfig.DEBUG) LogLevel.INFO else LogLevel.WARN,
            debugLogCount = memoryBufferSink?.snapshot()?.size ?: 0,
            crashReportingEnabled = settingsManager?.isCrashReportingEnabled() ?: false,
        )
    )
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        if (offlineActionQueue != null) {
            viewModelScope.launch {
                offlineActionQueue.pendingCount.collect { count ->
                    legacyPendingCount = count
                    _state.update { it.copy(pendingOfflineActionsCount = legacyPendingCount + localOutboxPendingCount) }
                }
            }
        }
        if (offlineSyncCoordinator != null) {
            viewModelScope.launch {
                offlineSyncCoordinator.isSyncing.collect { syncing ->
                    isCoordinatorSyncing = syncing
                    _state.update { it.copy(isSyncingOfflineQueue = isCoordinatorSyncing || isEngineSyncing) }
                }
            }
        }
        if (librarySyncEngine != null) {
            viewModelScope.launch {
                librarySyncEngine.progress.collect { snap ->
                    val currentAccount = activeAccountIdForLocal()
                    if (snap.accountId == null || currentAccount == null || snap.accountId == currentAccount) {
                        isEngineSyncing = snap.isSyncing
                        localOutboxPendingCount = snap.pendingOutboxCount
                        _state.update {
                            it.copy(
                                pendingOfflineActionsCount = legacyPendingCount + localOutboxPendingCount,
                                isSyncingOfflineQueue = isCoordinatorSyncing || isEngineSyncing,
                            )
                        }
                    }
                }
            }
        }
        if (libraryStore != null && libraryOutbox != null) {
            viewModelScope.launch {
                libraryStore.changeGeneration.drop(1).collect {
                    val accountId = activeAccountIdForLocal() ?: return@collect
                    localOutboxPendingCount = libraryOutbox.pendingCount(accountId)
                    _state.update {
                        it.copy(pendingOfflineActionsCount = legacyPendingCount + localOutboxPendingCount)
                    }
                }
            }
        }
        if (connectivityObserver != null) {
            viewModelScope.launch {
                connectivityObserver.status.collect { status ->
                    _state.update { it.copy(isOnline = status == ConnectivityStatus.Online) }
                }
            }
        }
        if (settingsManager != null) {
            viewModelScope.launch {
                settingsManager.activeScope.drop(1).collect {
                    syncPreferencesFromSettings()
                    val accountId = activeAccountIdForLocal()
                    localOutboxPendingCount = if (accountId != null && libraryOutbox != null) {
                        libraryOutbox.pendingCount(accountId)
                    } else {
                        0
                    }
                    _state.update {
                        it.copy(
                            savedAccounts = accountManager?.getAllAccounts().orEmpty(),
                            activeAccountId = settingsManager.getActiveAccountId(),
                            pendingOfflineActionsCount = legacyPendingCount + localOutboxPendingCount,
                        )
                    }
                }
            }
        }
    }

    private fun activeAccountIdForLocal(): String? =
        accountManager?.activeAccount?.value?.id?.takeIf { it.isNotBlank() }
            ?: if (kurozoraKit.mockState != null) "1001" else null

    private fun readRecentSearchCount(): Int {
        val raw = keyValueStore?.getStringOrNull(SearchViewModel.RECENT_SEARCHES_KEY) ?: return 0
        return runCatching { json.decodeFromString<List<String>>(raw).count { it.isNotBlank() } }
            .getOrDefault(0)
    }

    /**
     * Refreshes on-device counters and local settings state (safe for both guests and authenticated users).
     */
    fun refreshLocalDiagnostics() {
        legacyPendingCount = offlineActionQueue?.load()?.size ?: 0
        _state.update {
            it.copy(
                savedAccounts = accountManager?.getAllAccounts().orEmpty(),
                activeAccountId = accountManager?.activeAccount?.value?.id,
                recentSearchCount = readRecentSearchCount(),
                pendingOfflineActionsCount = legacyPendingCount + localOutboxPendingCount,
                sdkLogLevel = memoryBufferSink?.getMinLogLevel() ?: it.sdkLogLevel,
                debugLogCount = memoryBufferSink?.snapshot()?.size ?: 0,
                crashReportingEnabled = settingsManager?.isCrashReportingEnabled() ?: it.crashReportingEnabled,
            )
        }
        val accountId = activeAccountIdForLocal()
        if (libraryOutbox != null && accountId != null) {
            viewModelScope.launch {
                localOutboxPendingCount = libraryOutbox.pendingCount(accountId)
                _state.update {
                    it.copy(pendingOfflineActionsCount = legacyPendingCount + localOutboxPendingCount)
                }
            }
        }
    }

    /**
     * Loads public API version info from `misc().getAppInfo()` (works for both guests and signed-in users).
     */
    fun fetchAppInfo() {
        viewModelScope.launch {
            when (val res = kurozoraKit.misc().getAppInfo()) {
                is Result.Success -> {
                    val version = res.data.meta.version.takeIf { it.isNotBlank() }
                    if (version != null) {
                        _state.update { it.copy(appApiVersion = version) }
                    }
                }
                is Result.Error -> Unit
            }
        }
    }

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    private fun currentTokenId(): String? =
        accountManager?.activeAccount?.value?.token?.substringBefore("|")?.takeIf { it.isNotBlank() }

    private fun AccessToken.toSession(): Session {
        val validatedDate = attributes.lastValidatedAt
            ?.toLocalDateTime(TimeZone.currentSystemDefault())
            ?.date
        return Session(
            id = id,
            type = type,
            href = href,
            attributes = Session.Attributes(
                ipAddress = attributes.ipAddress,
                lastValidatedAt = validatedDate,
                appSource = attributes.appSource,
            ),
            relationships = Session.Relationships(
                platform = relationships.platform,
                location = relationships.location,
            ),
        )
    }

    fun fetchAccountSettings() {
        if (!hasSession()) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoading = true,
                    isLoadingBlocked = true,
                    isLoadingSessions = true,
                    errorMessage = null,
                )
            }

            coroutineScope {
                val profileDef = async { kurozoraKit.user().getMyProfile() }
                val settingsDef = async { kurozoraKit.user().getMySettings() }
                val blockedDef = async { kurozoraKit.user().getMyBlockedList(next = null, limit = 25) }
                val tokensDef = async { kurozoraKit.user().getAccessTokens(next = null, limit = 10) }
                val webSessionsDef = async { kurozoraKit.user().getMySessions(next = null, limit = 10) }

                val profileRes = profileDef.await()
                val settingsRes = settingsDef.await()
                val blockedRes = blockedDef.await()
                val tokensRes = tokensDef.await()
                val webSessionsRes = webSessionsDef.await()

                // 1. Hydrate Profile & Account Preferences
                if (profileRes is Result.Success) {
                    profileRes.data.data.firstOrNull()?.let { user ->
                        val attrs = user.attributes
                        val langLabel = LanguageOptions.firstOrNull { (_, code) ->
                            code.equals(attrs.preferredLanguage, ignoreCase = true)
                        }?.first ?: _state.value.selectedLanguage
                        val tzLabel = TimezoneOptions.firstOrNull { (_, iana) ->
                            iana.equals(attrs.preferredTimezone, ignoreCase = true)
                        }?.first ?: _state.value.selectedTimezone
                        val tvLabel = TvRatingOptions.firstOrNull { (_, raw) ->
                            raw == attrs.preferredTVRating
                        }?.first ?: _state.value.selectedTvRating
                        settingsManager?.setPreferredTvRating(tvLabel)

                        if (accountManager?.activeAccount?.value?.id == user.id) {
                            accountManager.updateCurrentUser(user)
                        }

                        _state.update {
                            it.copy(
                                savedAccounts = accountManager?.getAllAccounts() ?: it.savedAccounts,
                                activeAccountId = accountManager?.activeAccount?.value?.id ?: it.activeAccountId,
                                usernameInput = attrs.slug.ifBlank { attrs.username },
                                canChangeUsername = attrs.canChangeUsername == true,
                                displayNameInput = attrs.username,
                                emailInput = attrs.email ?: it.emailInput,
                                bioInput = attrs.biography.orEmpty(),
                                profileImageUrl = attrs.profile?.url,
                                bannerImageUrl = attrs.banner?.url,
                                selectedLanguage = langLabel,
                                selectedTimezone = tzLabel,
                                selectedTvRating = tvLabel,
                            )
                        }
                    }
                }

                // 2. Hydrate Rating Style from /v1/me/settings
                if (settingsRes is Result.Success) {
                    val attrs = settingsRes.data.data.firstOrNull()?.attributes
                    if (attrs != null) {
                        val styleLabel = when (attrs.ratingStyle) {
                            RatingStyle.quickReaction -> "Quick Reaction"
                            RatingStyle.detailed -> "Detailed Review"
                            else -> "Standard"
                        }
                        settingsManager?.setRatingStyle(styleLabel)
                        _state.update {
                            it.copy(
                                selectedRatingStyle = styleLabel,
                            )
                        }
                    }
                }

                // 3. Hydrate Blocked Accounts via ItemBatchFetcher (or direct batch getUsers)
                val hydratedBlocked: List<User> = if (blockedRes is Result.Success) {
                    val ids = blockedRes.data.data.map { it.id }.distinct()
                    if (ids.isEmpty()) {
                        emptyList()
                    } else if (itemBatchFetcher != null) {
                        val map: Map<String, User> = itemBatchFetcher.fetchTyped(ItemType.User, ids)
                        ids.mapNotNull { map[it] }
                    } else {
                        when (val usersRes = kurozoraKit.user().getUsers(ids)) {
                            is Result.Success -> usersRes.data.data
                            is Result.Error -> emptyList()
                        }
                    }
                } else {
                    emptyList()
                }

                // 4. Hydrate Active Sessions Preview (top 3 real sessions, current device first)
                val webSessions: List<Session> = if (webSessionsRes is Result.Success) {
                    webSessionsRes.data.data.take(5).map { identity ->
                        async {
                            when (val detail = kurozoraKit.user().getMySession(identity.id)) {
                                is Result.Success -> detail.data.data.firstOrNull()
                                is Result.Error -> null
                            }
                        }
                    }.awaitAll().filterNotNull()
                } else {
                    emptyList()
                }

                val tokenSessions: List<Session> = if (tokensRes is Result.Success) {
                    tokensRes.data.data.map { it.toSession() }
                } else {
                    emptyList()
                }

                val combined = LinkedHashMap<String, Session>(webSessions.size + tokenSessions.size)
                webSessions.forEach { combined[it.id] = it }
                tokenSessions.forEach { combined.putIfAbsent(it.id, it) }

                val myTokenId = currentTokenId()
                val orderedSessions = if (myTokenId != null && combined.containsKey(myTokenId)) {
                    val mine = combined.remove(myTokenId)!!
                    listOf(mine) + combined.values
                } else {
                    combined.values.toList()
                }

                _state.update {
                    it.copy(
                        isLoading = false,
                        isLoadingBlocked = false,
                        isLoadingSessions = false,
                        blockedUsers = hydratedBlocked,
                        activeSessionsPreview = orderedSessions.take(3),
                        totalActiveSessionsCount = orderedSessions.size,
                    )
                }
            }
        }
    }

    fun syncFromProfile(
        displayName: String,
        email: String,
        bio: String,
        username: String = "",
        profileUrl: String? = null,
        bannerUrl: String? = null,
        hasUserObject: Boolean = false,
    ) {
        _state.update {
            if (it.isSavingProfile || it.isSavingMedia) return@update it
            it.copy(
                displayNameInput = displayName.ifBlank { it.displayNameInput },
                emailInput = email.ifBlank { it.emailInput },
                bioInput = bio,
                usernameInput = username.ifBlank { it.usernameInput },
                profileImageUrl = if (hasUserObject) profileUrl else (profileUrl ?: it.profileImageUrl),
                bannerImageUrl = if (hasUserObject) bannerUrl else (bannerUrl ?: it.bannerImageUrl),
            )
        }
    }

    /**
     * Single-source-of-truth profile save (Display Name & Biography).
     * Calls `user().updateMyProfile(...)` ONCE and invokes [onSynced] / [onSyncedUser] only on success.
     */
    fun saveProfileViaKit(
        onSyncedUser: ((User) -> Unit)? = null,
        onSynced: (displayName: String, bio: String) -> Unit = { _, _ -> },
    ) {
        if (!hasSession()) {
            setStatusBanner(strings.get(R.string.settings_msg_sign_in_profile), isError = true)
            return
        }
        val current = _state.value
        val cleanName = current.displayNameInput.trim()
        val cleanBio = current.bioInput.trim()

        viewModelScope.launch {
            _state.update { it.copy(isSavingProfile = true, statusBannerMessage = null) }
            val result = kurozoraKit.user().updateMyProfile(
                UserUpdate(
                    nickname = cleanName.ifBlank { null },
                    biography = cleanBio,
                )
            )
            when (result) {
                is Result.Success -> {
                    val updatedName = result.data.data.nickname?.takeIf { it.isNotBlank() } ?: cleanName
                    val updatedBio = result.data.data.biography ?: cleanBio
                    val cachedUser = accountManager?.currentUser?.value
                    val syncedUser = if (cachedUser != null && accountManager.activeAccount.value?.id == cachedUser.id) {
                        val updatedUser = cachedUser.copy(
                            attributes = cachedUser.attributes.copy(
                                username = updatedName.ifBlank { cachedUser.attributes.username },
                                biography = updatedBio,
                            )
                        )
                        accountManager.updateCurrentUser(updatedUser)
                        persistSelfProfileSnapshot(updatedUser)
                        updatedUser
                    } else {
                        null
                    }
                    onSynced(updatedName, updatedBio)
                    if (syncedUser != null) {
                        onSyncedUser?.invoke(syncedUser)
                    }
                    _state.update {
                        it.copy(
                            isSavingProfile = false,
                            savedAccounts = accountManager?.getAllAccounts() ?: it.savedAccounts,
                            activeAccountId = accountManager?.activeAccount?.value?.id ?: it.activeAccountId,
                            displayNameInput = updatedName,
                            bioInput = updatedBio,
                            statusBannerMessage = result.data.message.ifBlank { strings.get(R.string.settings_msg_profile_saved) },
                            statusBannerIsError = false,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isSavingProfile = false,
                            statusBannerMessage = ErrorMessageProvider.getMessage(result.error),
                            statusBannerIsError = true,
                        )
                    }
                }
            }
        }
    }

    /**
     * Uploads a user-cropped/rendered avatar or banner image via `user().updateMyProfile(...)`,
     * replacing the updated slot with a fresh [Media] object (clearing stale focal points),
     * persisting to [AccountManager] & [LocalSnapshotCache], and notifying [onSyncedUser].
     */
    fun uploadProfileImage(
        isBanner: Boolean,
        imageBytes: ByteArray,
        localPreviewPath: String? = null,
        onSyncedUser: ((User) -> Unit)? = null,
    ) {
        if (!hasSession()) {
            setStatusBanner(strings.get(R.string.settings_msg_sign_in_upload_images), isError = true)
            return
        }
        if (imageBytes.isEmpty()) {
            setStatusBanner(strings.get(R.string.settings_msg_image_empty), isError = true)
            return
        }
        if (_state.value.isSavingMedia) return

        viewModelScope.launch {
            _state.update { it.copy(isSavingMedia = true, statusBannerMessage = null) }
            val update = if (isBanner) UserUpdate(banner = imageBytes) else UserUpdate(profile = imageBytes)
            when (val res = kurozoraKit.user().updateMyProfile(update)) {
                is Result.Success -> {
                    val isMockMode = kurozoraKit.mockState != null
                    val mockPreviewUri = if (isMockMode) {
                        localPreviewPath?.takeIf { it.isNotBlank() }?.let { "file://$it" }
                    } else {
                        null
                    }
                    val newProfileUrl = res.data.data.profileImageURL?.takeIf { it.isNotBlank() }
                        ?: if (!isBanner) mockPreviewUri else null
                    val newBannerUrl = res.data.data.bannerImageURL?.takeIf { it.isNotBlank() }
                        ?: if (isBanner) mockPreviewUri else null
                    val cachedUser = accountManager?.currentUser?.value
                    val updatedUser = if (cachedUser != null &&
                        (accountManager.activeAccount.value?.id == cachedUser.id || isMockMode) &&
                        (newProfileUrl != null || newBannerUrl != null)
                    ) {
                        val updatedProfile = if (newProfileUrl != null) {
                            Media(url = newProfileUrl)
                        } else {
                            cachedUser.attributes.profile
                        }
                        val updatedBanner = if (newBannerUrl != null) {
                            Media(url = newBannerUrl)
                        } else {
                            cachedUser.attributes.banner
                        }
                        cachedUser.copy(
                            attributes = cachedUser.attributes.copy(
                                profile = updatedProfile,
                                banner = updatedBanner,
                            )
                        ).also { updated ->
                            accountManager.updateCurrentUser(updated)
                            persistSelfProfileSnapshot(updated)
                        }
                    } else {
                        null
                    }
                    if (updatedUser != null) {
                        onSyncedUser?.invoke(updatedUser)
                    }
                    _state.update {
                        it.copy(
                            isSavingMedia = false,
                            savedAccounts = accountManager?.getAllAccounts() ?: it.savedAccounts,
                            activeAccountId = accountManager?.activeAccount?.value?.id ?: it.activeAccountId,
                            profileImageUrl = newProfileUrl ?: it.profileImageUrl,
                            bannerImageUrl = newBannerUrl ?: it.bannerImageUrl,
                            statusBannerMessage = res.data.message.ifBlank {
                                if (isBanner) strings.get(R.string.settings_msg_banner_updated) else strings.get(R.string.settings_msg_avatar_updated)
                            },
                            statusBannerIsError = false,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isSavingMedia = false,
                            statusBannerMessage = ErrorMessageProvider.getMessage(res.error),
                            statusBannerIsError = true,
                        )
                    }
                }
            }
        }
    }

    /**
     * Removes the user's current avatar or banner via `user().updateMyProfile(...)`,
     * clearing the slot on [User] and [SettingsState], persisting to [AccountManager] &
     * [LocalSnapshotCache], and notifying [onSyncedUser].
     */
    fun removeProfileImage(
        isBanner: Boolean,
        onSyncedUser: ((User) -> Unit)? = null,
    ) {
        if (!hasSession()) {
            setStatusBanner(strings.get(R.string.settings_msg_sign_in_update_images), isError = true)
            return
        }
        if (_state.value.isSavingMedia) return

        viewModelScope.launch {
            _state.update { it.copy(isSavingMedia = true, statusBannerMessage = null, errorMessage = null) }
            val update = if (isBanner) UserUpdate(removeBanner = true) else UserUpdate(removeProfile = true)
            when (val res = kurozoraKit.user().updateMyProfile(update)) {
                is Result.Success -> {
                    val isMockMode = kurozoraKit.mockState != null
                    val cachedUser = accountManager?.currentUser?.value
                    val updatedUser = if (cachedUser != null &&
                        (accountManager.activeAccount.value?.id == cachedUser.id || isMockMode)
                    ) {
                        cachedUser.copy(
                            attributes = cachedUser.attributes.copy(
                                profile = if (!isBanner) null else cachedUser.attributes.profile,
                                banner = if (isBanner) null else cachedUser.attributes.banner,
                            )
                        ).also { updated ->
                            accountManager.updateCurrentUser(updated)
                            persistSelfProfileSnapshot(updated)
                        }
                    } else {
                        null
                    }
                    if (updatedUser != null) {
                        onSyncedUser?.invoke(updatedUser)
                    }
                    _state.update {
                        it.copy(
                            isSavingMedia = false,
                            savedAccounts = accountManager?.getAllAccounts() ?: it.savedAccounts,
                            activeAccountId = accountManager?.activeAccount?.value?.id ?: it.activeAccountId,
                            profileImageUrl = if (!isBanner) null else it.profileImageUrl,
                            bannerImageUrl = if (isBanner) null else it.bannerImageUrl,
                            statusBannerMessage = res.data.message.ifBlank {
                                if (isBanner) strings.get(R.string.settings_msg_banner_removed) else strings.get(R.string.settings_msg_avatar_removed)
                            },
                            statusBannerIsError = false,
                            errorMessage = null,
                        )
                    }
                }
                is Result.Error -> {
                    val message = ErrorMessageProvider.getMessage(res.error)
                    _state.update {
                        it.copy(
                            isSavingMedia = false,
                            statusBannerMessage = message,
                            statusBannerIsError = true,
                            errorMessage = message,
                        )
                    }
                }
            }
        }
    }

    private suspend fun persistSelfProfileSnapshot(updatedUser: User) {
        val cache = localSnapshotCache ?: return
        val scope = LocalSnapshotCache.scopeForAccount(
            accountManager?.activeAccount?.value?.id ?: updatedUser.id.takeIf { it.isNotBlank() }
        )
        val existing = cache.readSelfProfile(scope)?.data ?: ProfileSnapshot()
        cache.writeSelfProfile(scope, existing.copy(user = updatedUser))
    }

    fun saveLanguageViaKit(language: String = _state.value.selectedLanguage) {
        val normalizedCode = AppLocaleManager.normalizeLanguageSetting(language)
        val displayLabel = AppLocaleManager.displayLabelForCode(normalizedCode)
        selectLanguage(displayLabel)
        settingsManager?.setAppLanguageCode(normalizedCode)
        val profileCode = AppLocaleManager.toLegacyProfileLanguageCode(normalizedCode)
        if (!hasSession() || profileCode == null) {
            setStatusBanner(strings.get(R.string.settings_msg_language_saved_locally, displayLabel), isError = false)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isSavingPreferences = true) }
            when (val res = kurozoraKit.user().updateMyProfile(UserUpdate(preferredLanguage = profileCode))) {
                is Result.Success -> _state.update {
                    it.copy(
                        isSavingPreferences = false,
                        statusBannerMessage = res.data.message.ifBlank { strings.get(R.string.settings_msg_language_updated, displayLabel) },
                        statusBannerIsError = false,
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(
                        isSavingPreferences = false,
                        statusBannerMessage = ErrorMessageProvider.getMessage(res.error),
                        statusBannerIsError = true,
                    )
                }
            }
        }
    }

    fun saveTimezoneViaKit(timezone: String = _state.value.selectedTimezone) {
        selectTimezone(timezone)
        settingsManager?.setPreferredTimezone(timezone)
        if (!hasSession()) {
            setStatusBanner(strings.get(R.string.settings_msg_timezone_saved_locally, timezone), isError = false)
            return
        }
        val iana = TimezoneOptions.firstOrNull { it.first == timezone }?.second ?: "UTC"
        viewModelScope.launch {
            _state.update { it.copy(isSavingPreferences = true) }
            when (val res = kurozoraKit.user().updateMyProfile(UserUpdate(preferredTimezone = iana))) {
                is Result.Success -> _state.update {
                    it.copy(
                        isSavingPreferences = false,
                        statusBannerMessage = res.data.message.ifBlank { strings.get(R.string.settings_msg_timezone_updated, timezone) },
                        statusBannerIsError = false,
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(
                        isSavingPreferences = false,
                        statusBannerMessage = ErrorMessageProvider.getMessage(res.error),
                        statusBannerIsError = true,
                    )
                }
            }
        }
    }

    fun saveTvRatingViaKit(tvRating: String = _state.value.selectedTvRating) {
        selectTvRating(tvRating)
        settingsManager?.setPreferredTvRating(tvRating)
        if (!hasSession()) {
            setStatusBanner(strings.get(R.string.settings_msg_tv_rating_saved_locally, tvRating), isError = false)
            return
        }
        val rawValue = TvRatingOptions.firstOrNull { it.first == tvRating }?.second ?: TVRating.PG_12.rawValue
        viewModelScope.launch {
            _state.update { it.copy(isSavingPreferences = true) }
            when (val res = kurozoraKit.user().updateMyProfile(UserUpdate(preferredTVRating = rawValue))) {
                is Result.Success -> _state.update {
                    it.copy(
                        isSavingPreferences = false,
                        statusBannerMessage = res.data.message.ifBlank { strings.get(R.string.settings_msg_tv_rating_updated, tvRating) },
                        statusBannerIsError = false,
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(
                        isSavingPreferences = false,
                        statusBannerMessage = ErrorMessageProvider.getMessage(res.error),
                        statusBannerIsError = true,
                    )
                }
            }
        }
    }

    /** Localized label for a stored rating style key ("Quick Reaction", "Standard", "Detailed Review"). */
    private fun ratingStyleLabel(style: String): String = strings.get(
        when {
            style.contains("Quick", ignoreCase = true) -> R.string.settings_rating_quick
            style.contains("Detail", ignoreCase = true) -> R.string.settings_rating_detailed
            else -> R.string.settings_rating_standard
        }
    )

    fun saveRatingStyleViaKit(style: String = _state.value.selectedRatingStyle) {
        selectRatingStyle(style)
        settingsManager?.setRatingStyle(style)
        if (!hasSession()) {
            setStatusBanner(strings.get(R.string.settings_msg_rating_style_saved_locally, ratingStyleLabel(style)), isError = false)
            return
        }
        val ratingEnum = when {
            style.contains("Quick", ignoreCase = true) -> RatingStyle.quickReaction
            style.contains("Detail", ignoreCase = true) -> RatingStyle.detailed
            else -> RatingStyle.standard
        }
        viewModelScope.launch {
            _state.update { it.copy(isSavingPreferences = true) }
            when (val res = kurozoraKit.user().updateMySettings(ratingStyle = ratingEnum)) {
                is Result.Success -> _state.update {
                    it.copy(
                        isSavingPreferences = false,
                        statusBannerMessage = strings.get(R.string.settings_msg_rating_style_updated, ratingStyleLabel(style)),
                        statusBannerIsError = false,
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(
                        isSavingPreferences = false,
                        statusBannerMessage = ErrorMessageProvider.getMessage(res.error),
                        statusBannerIsError = true,
                    )
                }
            }
        }
    }

    fun toggleSoundEffects() {
        val next = !_state.value.soundEffectsEnabled
        settingsManager?.setBooleanPref(SettingsManager.PREF_SOUND_EFFECTS, next)
        _state.update { it.copy(soundEffectsEnabled = next) }
    }

    fun toggleHaptics() {
        val next = !_state.value.hapticsEnabled
        settingsManager?.setBooleanPref(SettingsManager.PREF_HAPTICS, next)
        _state.update { it.copy(hapticsEnabled = next) }
    }

    fun toggleShowSpoilersByDefault() {
        val next = !_state.value.showSpoilersByDefault
        settingsManager?.setBooleanPref(SettingsManager.PREF_SHOW_SPOILERS, next)
        _state.update { it.copy(showSpoilersByDefault = next) }
    }

    fun requestPasswordResetEmail() {
        val email = _state.value.emailInput.trim()
        if (email.isBlank()) {
            setStatusBanner(strings.get(R.string.settings_msg_no_email_for_reset), isError = true)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isSendingPasswordReset = true, statusBannerMessage = null) }
            when (val res = kurozoraKit.auth().resetPassword(email)) {
                is Result.Success -> _state.update {
                    it.copy(
                        isSendingPasswordReset = false,
                        statusBannerMessage = strings.get(R.string.change_password_reset_sent, email),
                        statusBannerIsError = false,
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(
                        isSendingPasswordReset = false,
                        statusBannerMessage = ErrorMessageProvider.getMessage(res.error),
                        statusBannerIsError = true,
                    )
                }
            }
        }
    }

    // --- Real XML File-Picker Library Import (NO hardcoded XML!) ---

    fun onImportFileSelected(fileName: String, xmlBytes: ByteArray) {
        if (xmlBytes.isEmpty()) {
            setStatusBanner(strings.get(R.string.settings_msg_import_file_empty), isError = true)
            return
        }
        _state.update {
            it.copy(
                selectedImportFile = ImportFileSelection(
                    fileName = fileName.ifBlank { "library_export.xml" },
                    bytes = xmlBytes,
                ),
                statusBannerMessage = null,
            )
        }
    }

    fun clearSelectedImportFile() {
        _state.update { it.copy(selectedImportFile = null) }
    }

    fun runLibraryImportViaKit() {
        if (!hasSession()) {
            setStatusBanner(strings.get(R.string.settings_msg_sign_in_import), isError = true)
            return
        }
        val current = _state.value
        val selectedFile = current.selectedImportFile
        if (selectedFile == null || selectedFile.bytes.isEmpty()) {
            setStatusBanner(strings.get(R.string.settings_msg_import_choose_file), isError = true)
            return
        }
        val libraryKind = when (current.importLibraryKind.lowercase()) {
            "manga" -> KKLibrary.Kind.LITERATURES
            "games", "game" -> KKLibrary.Kind.GAMES
            else -> KKLibrary.Kind.SHOWS
        }
        val service = when {
            current.importService.contains("Kitsu", ignoreCase = true) -> LibraryImport.Service.KITSU
            else -> LibraryImport.Service.MAL
        }
        val behavior = if (current.importBehavior.equals("Overwrite", ignoreCase = true)) {
            LibraryImport.Behavior.OVERWRITE
        } else {
            LibraryImport.Behavior.MERGE
        }
        viewModelScope.launch {
            _state.update { it.copy(isImportingLibrary = true, statusBannerMessage = null) }
            val res = kurozoraKit.user().importToLibrary(
                libraryKind = libraryKind,
                service = service,
                behavior = behavior,
                xmlBytes = selectedFile.bytes,
            )
            when (res) {
                is Result.Success -> _state.update {
                    it.copy(
                        isImportingLibrary = false,
                        selectedImportFile = null,
                        statusBannerMessage = res.data.message?.takeIf { m -> m.isNotBlank() }
                            ?: strings.get(R.string.settings_msg_import_queued),
                        statusBannerIsError = false,
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(
                        isImportingLibrary = false,
                        statusBannerMessage = ErrorMessageProvider.getMessage(res.error),
                        statusBannerIsError = true,
                    )
                }
            }
        }
    }

    // --- Real Blocked Accounts + Unblock with Rollback ---

    fun unblockUser(userId: String) {
        if (!hasSession()) return
        val snapshot = _state.value.blockedUsers
        val target = snapshot.firstOrNull { it.id == userId } ?: return

        _state.update {
            it.copy(
                blockedUsers = it.blockedUsers.filterNot { u -> u.id == userId },
                unblockingUserIds = it.unblockingUserIds + userId,
                statusBannerMessage = null,
            )
        }

        viewModelScope.launch {
            when (val res = kurozoraKit.auth().updateBlockStatus(userId)) {
                is Result.Success -> _state.update {
                    it.copy(
                        unblockingUserIds = it.unblockingUserIds - userId,
                        statusBannerMessage = strings.get(R.string.settings_msg_unblocked, target.attributes.username.ifBlank { "@$userId" }),
                        statusBannerIsError = false,
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(
                        blockedUsers = snapshot,
                        unblockingUserIds = it.unblockingUserIds - userId,
                        statusBannerMessage = ErrorMessageProvider.getMessage(res.error),
                        statusBannerIsError = true,
                    )
                }
            }
        }
    }

    // --- Real Danger Zone Actions (Password Confirmed) ---

    fun clearDangerActionError() {
        _state.update { it.copy(dangerActionError = null) }
    }

    fun clearLibraryViaKit(
        password: String,
        onSuccess: (KKLibrary.Kind) -> Unit = {},
    ) {
        val cleanPassword = password.trim()
        if (cleanPassword.isEmpty()) {
            _state.update { it.copy(dangerActionError = strings.get(R.string.settings_msg_enter_password_confirm)) }
            return
        }
        clearLibraryViaKit(IdentityCredential.Password(cleanPassword), onSuccess)
    }

    fun clearLibraryViaKit(
        identity: IdentityCredential,
        onSuccess: (KKLibrary.Kind) -> Unit = {},
    ) {
        if (!hasSession()) {
            _state.update { it.copy(dangerActionError = strings.get(R.string.settings_msg_sign_in_delete_library)) }
            return
        }
        val kindLabel = _state.value.deleteLibraryKind
        val kind = when (kindLabel.lowercase()) {
            "manga" -> KKLibrary.Kind.LITERATURES
            "games", "game" -> KKLibrary.Kind.GAMES
            else -> KKLibrary.Kind.SHOWS
        }
        viewModelScope.launch {
            _state.update { it.copy(isDangerActionLoading = true, dangerActionError = null) }
            when (val res = kurozoraKit.user().clearMyLibrary(kind, identity)) {
                is Result.Success -> {
                    val accountId = activeAccountIdForLocal()
                    if (accountId != null) {
                        libraryStore?.clearKind(accountId, kind.value)
                        libraryOutbox?.clearKind(accountId, kind.value)
                        localOutboxPendingCount = libraryOutbox?.pendingCount(accountId) ?: 0
                    }
                    _state.update {
                        it.copy(
                            isDangerActionLoading = false,
                            dangerActionError = null,
                            pendingOfflineActionsCount = legacyPendingCount + localOutboxPendingCount,
                            statusBannerMessage = strings.get(R.string.settings_msg_library_cleared, kindLabel),
                            statusBannerIsError = false,
                        )
                    }
                    onSuccess(kind)
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isDangerActionLoading = false,
                            dangerActionError = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun deleteAccountViaKit(
        password: String,
        onDeleted: () -> Unit = {},
    ) {
        val cleanPassword = password.trim()
        if (cleanPassword.isEmpty()) {
            _state.update { it.copy(dangerActionError = strings.get(R.string.settings_msg_enter_password_confirm)) }
            return
        }
        deleteAccountViaKit(IdentityCredential.Password(cleanPassword), onDeleted)
    }

    fun deleteAccountViaKit(
        identity: IdentityCredential,
        onDeleted: () -> Unit = {},
    ) {
        if (!hasSession()) {
            _state.update { it.copy(dangerActionError = strings.get(R.string.settings_msg_sign_in_delete_account)) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isDangerActionLoading = true, dangerActionError = null) }
            when (val res = kurozoraKit.auth().deleteUser(identity)) {
                is Result.Success -> {
                    libraryRealtimeBridge?.stop()
                    val accountId = activeAccountIdForLocal()
                    if (accountId != null) {
                        libraryStore?.clearAccount(accountId)
                        libraryOutbox?.clearAccount(accountId)
                    }
                    _state.update {
                        it.copy(
                            isDangerActionLoading = false,
                            dangerActionError = null,
                        )
                    }
                    onDeleted()
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isDangerActionLoading = false,
                            dangerActionError = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    // --- Live Theme Store (`themeStore().getThemeStore()` & `downloadTheme()`) ---

    fun fetchThemeStore(forceRefresh: Boolean = false) {
        if (!forceRefresh && _state.value.storeThemes.isNotEmpty() && !_state.value.isLoadingThemeStore) {
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoadingThemeStore = true, themeStoreError = null) }
            when (val res = kurozoraKit.themeStore().getThemeStore()) {
                is Result.Success -> {
                    val themes = res.data.data
                    val tokenMap = themes.associate { appTheme ->
                        appTheme.id to deriveTokensForStoreTheme(appTheme)
                    }
                    _state.update {
                        it.copy(
                            storeThemes = themes,
                            storeThemeTokensById = tokenMap,
                            isLoadingThemeStore = false,
                            themeStoreError = null,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isLoadingThemeStore = false,
                            themeStoreError = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun applyStoreTheme(
        appTheme: AppTheme,
        onApplied: (KurozoraColorTokens) -> Unit,
    ) {
        val fallbackTokens = _state.value.storeThemeTokensById[appTheme.id] ?: deriveTokensForStoreTheme(appTheme)
        viewModelScope.launch {
            _state.update { it.copy(downloadingThemeId = appTheme.id) }
            val resolvedTokens = when (val dl = kurozoraKit.themeStore().downloadTheme(appTheme.id)) {
                is Result.Success -> parseKzThemeBytes(appTheme, dl.data) ?: fallbackTokens
                is Result.Error -> fallbackTokens
            }
            _state.update {
                it.copy(
                    downloadingThemeId = null,
                    storeThemeTokensById = it.storeThemeTokensById + (appTheme.id to resolvedTokens),
                )
            }
            onApplied(resolvedTokens)
        }
    }

    internal fun deriveTokensForStoreTheme(appTheme: AppTheme): KurozoraColorTokens {
        val name = appTheme.attributes.name.trim()
        val matchedPreset = KurozoraThemes.AllPresetThemes.firstOrNull {
            it.name.equals(name, ignoreCase = true)
        }
        val versionSuffix = appTheme.attributes.version.takeIf { it.isNotBlank() }?.let { "v$it" }
        val downloadsSuffix = appTheme.attributes.downloadCount.takeIf { it > 0 }?.let { "$it downloads" }
        val desc = listOfNotNull(versionSuffix, downloadsSuffix).joinToString(" · ")
            .ifBlank { "Official Kurozora Theme Store theme" }

        if (matchedPreset != null) {
            return matchedPreset.copy(
                id = "store_${appTheme.id}",
                name = name.ifBlank { matchedPreset.name },
                description = desc,
                isPremium = false,
            )
        }

        val firstShot = appTheme.attributes.screenshots.firstOrNull()
        val bgPrimary = parseHexColor(firstShot?.backgroundColor) ?: KurozoraThemes.KurozoraDefault.bgPrimary
        val textPrimary = parseHexColor(firstShot?.textColor1) ?: KurozoraThemes.KurozoraDefault.textPrimary
        val textSecondary = parseHexColor(firstShot?.textColor2) ?: KurozoraThemes.KurozoraDefault.textSecondary
        val tint = parseHexColor(firstShot?.textColor3) ?: KurozoraThemes.KurozoraDefault.tint
        val bgSecondary = parseHexColor(firstShot?.textColor4) ?: blendColor(bgPrimary, Color.White, 0.08f)
        val isLight = relativeLuminance(bgPrimary) > 0.5f

        return KurozoraThemes.KurozoraDefault.copy(
            id = "store_${appTheme.id}",
            name = name.ifBlank { "Theme #${appTheme.id}" },
            description = desc,
            isLight = isLight,
            isPremium = false,
            tint = tint,
            tintHover800 = blendColor(tint, Color.Black, 0.15f),
            bgPrimary = bgPrimary,
            bgSecondary = bgSecondary,
            bgTertiary = blendColor(bgSecondary, if (isLight) Color.Black else Color.White, 0.12f),
            bgTinted = blendColor(bgPrimary, tint, 0.12f),
            bgBlur = bgPrimary.copy(alpha = 0.78f),
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            btnTintedText = if (relativeLuminance(tint) > 0.6f) Color(0xFF1F2430) else Color.White,
        )
    }

    internal fun parseKzThemeBytes(appTheme: AppTheme, rawBytes: ByteArray): KurozoraColorTokens? {
        if (rawBytes.isEmpty()) return null
        val text = runCatching { rawBytes.decodeToString() }.getOrNull()?.trim() ?: return null
        if (!text.startsWith("{")) return null
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        val colorsObj: JsonObject = root["colors"]?.let {
            runCatching { it.jsonObject }.getOrNull()
        } ?: root

        fun pickColor(vararg keys: String): Color? {
            for (k in keys) {
                val raw = colorsObj[k]?.jsonPrimitive?.content ?: root[k]?.jsonPrimitive?.content
                val parsed = parseHexColor(raw)
                if (parsed != null) return parsed
            }
            return null
        }

        val bgPrimary = pickColor("globalBackgroundColor", "bgPrimary", "backgroundColor") ?: return null
        val tint = pickColor("uiTintColor", "tintColor", "tint") ?: KurozoraThemes.KurozoraDefault.tint
        val isLight = relativeLuminance(bgPrimary) > 0.5f
        val bgSecondary = pickColor("tableViewCellBackgroundColor", "bgSecondary", "secondaryBackgroundColor")
            ?: blendColor(bgPrimary, if (isLight) Color.Black else Color.White, 0.08f)
        val bgTertiary = pickColor("bgTertiary", "tertiaryBackgroundColor")
            ?: blendColor(bgSecondary, if (isLight) Color.Black else Color.White, 0.12f)
        val textPrimary = pickColor("globalTextColor", "textPrimary", "primaryTextColor")
            ?: if (isLight) Color(0xFF1F2430) else Color(0xFFEEEEEE)
        val textSecondary = pickColor("subTextColor", "textSecondary", "secondaryTextColor")
            ?: if (isLight) Color(0xFF6B7280) else Color(0xFFAFAFAF)

        val versionSuffix = appTheme.attributes.version.takeIf { it.isNotBlank() }?.let { "v$it" }
        val downloadsSuffix = appTheme.attributes.downloadCount.takeIf { it > 0 }?.let { "$it downloads" }
        val desc = listOfNotNull(versionSuffix, downloadsSuffix).joinToString(" · ")
            .ifBlank { "Theme Store theme" }

        return KurozoraThemes.KurozoraDefault.copy(
            id = "store_${appTheme.id}",
            name = appTheme.attributes.name.ifBlank { "Theme #${appTheme.id}" },
            description = desc,
            isLight = isLight,
            isPremium = false,
            tint = tint,
            tintHover800 = blendColor(tint, Color.Black, 0.15f),
            bgPrimary = bgPrimary,
            bgSecondary = bgSecondary,
            bgTertiary = bgTertiary,
            bgTinted = blendColor(bgPrimary, tint, 0.12f),
            bgBlur = bgPrimary.copy(alpha = 0.78f),
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            btnTintedText = if (relativeLuminance(tint) > 0.6f) Color(0xFF1F2430) else Color.White,
        )
    }

    private fun parseHexColor(raw: String?): Color? {
        val clean = raw?.trim()?.removePrefix("#") ?: return null
        val value = clean.toLongOrNull(16) ?: return null
        return when (clean.length) {
            6 -> Color((0xFF000000L or value).toInt())
            8 -> Color(value.toInt())
            else -> null
        }
    }

    private fun blendColor(a: Color, b: Color, ratio: Float): Color {
        val inv = 1f - ratio
        return Color(
            red = (a.red * inv + b.red * ratio).coerceIn(0f, 1f),
            green = (a.green * inv + b.green * ratio).coerceIn(0f, 1f),
            blue = (a.blue * inv + b.blue * ratio).coerceIn(0f, 1f),
            alpha = 1f,
        )
    }

    private fun relativeLuminance(color: Color): Float =
        0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue

    // --- Phase N-4 Native Android Settings Actions (Search History, Offline Queue, Logs, .ics Export, Multi-Account) ---

    fun clearSearchHistory() {
        keyValueStore?.remove(SearchViewModel.RECENT_SEARCHES_KEY)
        _state.update {
            it.copy(
                recentSearchCount = 0,
                statusBannerMessage = strings.get(R.string.settings_msg_search_history_cleared),
                statusBannerIsError = false,
            )
        }
    }

    fun clearOfflineQueue() {
        offlineActionQueue?.clear()
        legacyPendingCount = 0
        localOutboxPendingCount = 0
        val accountId = activeAccountIdForLocal()
        if (libraryOutbox != null && accountId != null) {
            viewModelScope.launch {
                libraryOutbox.clearAccount(accountId)
            }
        }
        _state.update {
            it.copy(
                pendingOfflineActionsCount = 0,
                statusBannerMessage = strings.get(R.string.settings_msg_offline_queue_cleared),
                statusBannerIsError = false,
            )
        }
    }

    fun syncOfflineQueueNow() {
        if (!_state.value.isOnline) {
            setStatusBanner("You are offline. Reconnect to sync pending actions.", isError = true)
            return
        }
        val accountId = activeAccountIdForLocal()
        val hasLibrarySyncEngine = librarySyncEngine != null && accountId != null && hasSession()
        val legacyPending = offlineActionQueue?.load()?.size ?: 0
        val totalPending = legacyPending + localOutboxPendingCount
        if (!hasLibrarySyncEngine && totalPending <= 0) {
            setStatusBanner("All offline actions are already synced.", isError = false)
            return
        }
        val coordinator = offlineSyncCoordinator
        if (coordinator == null && !hasLibrarySyncEngine) {
            setStatusBanner("Offline sync service is unavailable.", isError = true)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(statusBannerMessage = null, statusBannerIsError = false) }
            val legacySynced = coordinator?.requestSyncNow() ?: 0
            val libResult = if (hasLibrarySyncEngine) {
                librarySyncEngine!!.syncAll(accountId = accountId!!, forceOutbox = true)
            } else {
                null
            }
            val legacyRemaining = offlineActionQueue?.load()?.size ?: 0
            val localRemaining = libResult?.remainingOutboxCount
                ?: if (libraryOutbox != null && accountId != null) libraryOutbox.pendingCount(accountId) else 0
            legacyPendingCount = legacyRemaining
            localOutboxPendingCount = localRemaining
            val synced = legacySynced + (libResult?.sentOutboxCount ?: 0)
            val remaining = legacyRemaining + localRemaining
            _state.update {
                it.copy(
                    pendingOfflineActionsCount = remaining,
                    statusBannerMessage = when {
                        remaining == 0 && synced > 0 -> strings.quantity(R.plurals.offline_sync_done, synced, synced)
                        remaining == 0 && libResult != null && libResult.succeeded ->
                            strings.quantity(R.plurals.offline_sync_library_done, libResult.syncedEntries, libResult.syncedEntries)
                        synced > 0 -> strings.quantity(R.plurals.offline_sync_partial, remaining, synced, remaining)
                        remaining > 0 -> strings.quantity(R.plurals.offline_sync_failed, remaining, remaining)
                        libResult != null && !libResult.succeeded ->
                            libResult.errorMessage ?: strings.get(R.string.offline_sync_library_failed)
                        else -> strings.get(R.string.offline_sync_nothing_pending)
                    },
                    statusBannerIsError = (remaining > 0 && synced == 0) ||
                        (libResult != null && !libResult.succeeded && synced == 0),
                )
            }
        }
    }

    fun setSdkLogLevel(level: LogLevel) {
        val safeLevel = if (!BuildConfig.DEBUG && level.value < LogLevel.WARN.value) {
            LogLevel.WARN
        } else {
            level
        }
        memoryBufferSink?.setMinLogLevel(safeLevel)
        KurozoraLogger.setMinLogLevel(safeLevel)
        _state.update {
            it.copy(
                sdkLogLevel = safeLevel,
                debugLogCount = memoryBufferSink?.snapshot()?.size ?: it.debugLogCount,
            )
        }
    }

    fun getSanitizedDebugLogsText(): String {
        val packets = memoryBufferSink?.snapshot().orEmpty()
        if (packets.isEmpty()) {
            return "No sanitized SDK debug logs recorded yet."
        }
        return buildString {
            packets.forEach { packet ->
                append('[')
                append(packet.timestamp.toString())
                append("] [")
                append(packet.level.name)
                append("] ")
                append(packet.tag)
                append(": ")
                append(packet.message)
                packet.throwable?.let { err ->
                    append(" | ")
                    append(err::class.simpleName ?: "Throwable")
                    err.message?.takeIf { it.isNotBlank() }?.let { msg ->
                        append(": ")
                        append(msg)
                    }
                }
                appendLine()
            }
        }.trimEnd()
    }

    fun clearDebugLogs() {
        memoryBufferSink?.clear()
        _state.update {
            it.copy(
                debugLogCount = 0,
                statusBannerMessage = strings.get(R.string.settings_msg_debug_log_cleared),
                statusBannerIsError = false,
            )
        }
    }

    fun clearExportedRemindersBytes() {
        _state.update { it.copy(exportedRemindersBytes = null) }
    }

    /**
     * Calls real `kurozoraKit.user().downloadMyReminders()` to fetch the `.ics` calendar bytes.
     * Surfaces `Result.Error` honestly if unauthenticated or unavailable, or invokes [onBytesReady]
     * so the UI writes the file via Android `ActivityResultContracts.CreateDocument("text/calendar")`.
     */
    fun exportRemindersCalendarViaKit(
        onBytesReady: (ByteArray) -> Unit = {},
    ) {
        if (!hasSession()) {
            setStatusBanner("Sign in to export your reminders calendar.", isError = true)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isExportingReminders = true, statusBannerMessage = null) }
            when (val res = kurozoraKit.user().downloadMyReminders()) {
                is Result.Success -> {
                    val bytes = res.data
                    if (bytes.isEmpty()) {
                        _state.update {
                            it.copy(
                                isExportingReminders = false,
                                exportedRemindersBytes = null,
                                statusBannerMessage = strings.get(R.string.settings_msg_reminders_calendar_empty),
                                statusBannerIsError = true,
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                isExportingReminders = false,
                                exportedRemindersBytes = bytes,
                                statusBannerMessage = strings.get(R.string.settings_msg_reminders_calendar_ready),
                                statusBannerIsError = false,
                            )
                        }
                        onBytesReady(bytes)
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isExportingReminders = false,
                            exportedRemindersBytes = null,
                            statusBannerMessage = ErrorMessageProvider.getMessage(res.error),
                            statusBannerIsError = true,
                        )
                    }
                }
            }
        }
    }

    fun switchSavedAccount(
        accountId: String,
        onSwitched: (AccountUser?, User?) -> Unit = { _, _ -> },
    ) {
        val manager = accountManager ?: return
        manager.switchAccount(accountId)
        syncPreferencesFromSettings()
        val active = manager.activeAccount.value
        val currentUser = manager.currentUser.value
        _state.update {
            it.copy(
                savedAccounts = manager.getAllAccounts(),
                activeAccountId = active?.id,
                usernameInput = currentUser?.attributes?.slug?.ifBlank { currentUser.attributes.username }
                    ?: active?.username.orEmpty(),
                displayNameInput = currentUser?.attributes?.username ?: active?.username.orEmpty(),
                emailInput = currentUser?.attributes?.email.orEmpty(),
                bioInput = currentUser?.attributes?.biography.orEmpty(),
                profileImageUrl = currentUser?.attributes?.profile?.url ?: active?.profileUrl,
                bannerImageUrl = currentUser?.attributes?.banner?.url,
                statusBannerMessage = active?.username?.let { name -> strings.get(R.string.settings_msg_switched_account, name) },
                statusBannerIsError = false,
            )
        }
        onSwitched(active, currentUser)
        fetchAccountSettings()
    }

    fun removeSavedAccount(
        accountId: String,
        onRemovedActive: () -> Unit = {},
    ) {
        val manager = accountManager ?: return
        val targetAccount = manager.getAllAccounts().firstOrNull { it.id == accountId }
        val wasActive = manager.activeAccount.value?.id == accountId
        val tokenId = targetAccount?.token?.let { SessionCleanupUtils.extractAccessTokenId(it) }

        fun applyLocalRemoval() {
            val nextAccount = if (wasActive) {
                manager.getAllAccounts().firstOrNull { it.id != accountId && it.token.isNotBlank() }
            } else {
                null
            }
            val switched = manager.removeAccount(
                id = accountId,
                clearSnapshots = true,
                clearScopedPreferences = true,
                switchToAccountId = nextAccount?.id,
            )
            if (switched != null) {
                syncPreferencesFromSettings()
                val restoredUser = manager.currentUser.value
                _state.update {
                    it.copy(
                        savedAccounts = manager.getAllAccounts(),
                        activeAccountId = switched.id,
                        usernameInput = restoredUser?.attributes?.slug?.ifBlank { restoredUser.attributes.username }
                            ?: switched.username,
                        displayNameInput = restoredUser?.attributes?.username ?: switched.username,
                        emailInput = restoredUser?.attributes?.email.orEmpty(),
                        bioInput = restoredUser?.attributes?.biography.orEmpty(),
                        profileImageUrl = restoredUser?.attributes?.profile?.url ?: switched.profileUrl,
                        bannerImageUrl = restoredUser?.attributes?.banner?.url,
                        statusBannerMessage = strings.get(R.string.settings_msg_removed_and_switched, switched.username),
                        statusBannerIsError = false,
                    )
                }
                fetchAccountSettings()
            } else {
                _state.update {
                    it.copy(
                        savedAccounts = manager.getAllAccounts(),
                        activeAccountId = manager.activeAccount.value?.id,
                        statusBannerMessage = strings.get(R.string.settings_msg_account_removed),
                        statusBannerIsError = false,
                    )
                }
            }
            if (wasActive) {
                onRemovedActive()
            }
        }

        if (wasActive && !tokenId.isNullOrBlank()) {
            // Revoke the active session token on the server while TokenProvider still supplies it.
            viewModelScope.launch {
                try {
                    kurozoraKit.user().deleteAccessToken(tokenId)
                } catch (_: Throwable) {
                    // Best-effort server token revocation before local account removal.
                } finally {
                    applyLocalRemoval()
                }
            }
        } else {
            if (!tokenId.isNullOrBlank()) {
                viewModelScope.launch {
                    runCatching { kurozoraKit.user().deleteAccessToken(tokenId) }
                }
            }
            applyLocalRemoval()
        }
    }

    fun updateDefaultLibraryKind(kind: KKLibrary.Kind) {
        settingsManager?.setDefaultLibraryKind(kind)
        _state.update { it.copy(defaultLibraryKind = kind) }
    }

    fun updateDefaultLibraryViewMode(mode: MediaCardViewMode) {
        settingsManager?.setDefaultLibraryViewMode(mode)
        _state.update { it.copy(defaultLibraryViewMode = mode) }
    }

    fun updateDefaultLibraryGridColumns(columns: Int) {
        val clamped = columns.coerceIn(2, 5)
        settingsManager?.setDefaultLibraryGridColumns(clamped)
        _state.update { it.copy(defaultLibraryGridColumns = clamped) }
    }

    fun updateDefaultBrowseViewMode(mode: MediaCardViewMode?) {
        settingsManager?.setDefaultBrowseViewMode(mode)
        _state.update { it.copy(defaultBrowseViewMode = mode) }
    }

    fun updateDefaultBrowseGridColumns(columns: Int) {
        val normalized = if (columns <= 0) 0 else columns.coerceIn(2, 5)
        settingsManager?.setDefaultBrowseGridColumns(normalized)
        _state.update { it.copy(defaultBrowseGridColumns = normalized) }
    }

    fun updateHideFillersByDefault(enabled: Boolean) {
        settingsManager?.setHideFillersByDefault(enabled)
        _state.update { it.copy(hideFillersByDefault = enabled) }
    }

    fun updateDefaultSearchScope(scope: KKSearchScope) {
        settingsManager?.setDefaultSearchScope(scope)
        _state.update { it.copy(defaultSearchScope = scope) }
    }

    fun setCrashReportingEnabled(enabled: Boolean, application: Application? = null) {
        val sm = settingsManager
        if (application != null && sm != null) {
            KurozoraSentry.setEnabled(application, sm, enabled)
        } else {
            sm?.setCrashReportingEnabled(enabled)
        }
        _state.update { it.copy(crashReportingEnabled = enabled) }
    }

    fun syncPreferencesFromSettings() {
        _state.update {
            it.copy(
                selectedLanguage = settingsManager?.getPreferredLanguage() ?: "English (United States)",
                selectedTimezone = settingsManager?.getPreferredTimezone() ?: "UTC (+00:00)",
                selectedTvRating = settingsManager?.getPreferredTvRating() ?: SettingsManager.DEFAULT_TV_RATING,
                selectedRatingStyle = settingsManager?.getRatingStyle() ?: "Standard",
                soundEffectsEnabled = settingsManager?.getBooleanPref(SettingsManager.PREF_SOUND_EFFECTS, true) ?: true,
                hapticsEnabled = settingsManager?.getBooleanPref(SettingsManager.PREF_HAPTICS, true) ?: true,
                showSpoilersByDefault = settingsManager?.getBooleanPref(SettingsManager.PREF_SHOW_SPOILERS, false) ?: false,
                defaultLibraryKind = settingsManager?.getDefaultLibraryKind() ?: KKLibrary.Kind.SHOWS,
                defaultLibraryViewMode = settingsManager?.getDefaultLibraryViewMode() ?: MediaCardViewMode.Compact,
                defaultLibraryGridColumns = settingsManager?.getDefaultLibraryGridColumns() ?: 3,
                defaultBrowseViewMode = settingsManager?.getDefaultBrowseViewMode(),
                defaultBrowseGridColumns = settingsManager?.getDefaultBrowseGridColumns() ?: 0,
                hideFillersByDefault = settingsManager?.isHideFillersByDefault() ?: false,
                defaultSearchScope = settingsManager?.getDefaultSearchScope() ?: KKSearchScope.kurozora,
            )
        }
    }

    fun syncAfterLocalPreferencesReset() {
        syncPreferencesFromSettings()
        setStatusBanner("Local app preferences reset to defaults.", isError = false)
    }

    // --- UI Field Updaters ---

    fun selectLetter(letter: String) = _state.update { it.copy(selectedLetter = letter) }
    fun setActiveEditingSlot(slot: String?) = _state.update { it.copy(activeEditingSlot = slot) }
    fun updateThemeNameInput(name: String) = _state.update { it.copy(themeNameInput = name) }
    fun updateDisplayNameInput(value: String) = _state.update { it.copy(displayNameInput = value) }
    fun updateBioInput(value: String) = _state.update { it.copy(bioInput = value) }
    fun selectLanguage(lang: String) = _state.update { it.copy(selectedLanguage = lang) }
    fun selectTimezone(tz: String) = _state.update { it.copy(selectedTimezone = tz) }
    fun selectTvRating(rating: String) = _state.update { it.copy(selectedTvRating = rating) }
    fun selectRatingStyle(style: String) = _state.update { it.copy(selectedRatingStyle = style) }
    fun selectImportLibraryKind(kind: String) = _state.update { it.copy(importLibraryKind = kind) }
    fun selectImportService(service: String) = _state.update { it.copy(importService = service) }
    fun selectImportBehavior(behavior: String) = _state.update { it.copy(importBehavior = behavior) }
    fun selectDeleteLibraryKind(kind: String) = _state.update { it.copy(deleteLibraryKind = kind) }

    fun setStatusBanner(message: String?, isError: Boolean = false) = _state.update {
        it.copy(statusBannerMessage = message, statusBannerIsError = isError)
    }
}
