package app.kurozora.ui.screens.profile.settings

import app.kurozora.core.settings.SettingsManager
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.model.AppIconOption
import app.kurozora.ui.model.StickerItem
import app.kurozora.ui.theme.KurozoraColorTokens
import app.kurozora.ui.theme.KurozoraThemes
import kurozorakit.api.AccountUser
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.models.theme.app.AppTheme
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.session.Session
import kurozorakit.shared.logging.LogLevel

data class ImportFileSelection(
    val fileName: String,
    val bytes: ByteArray,
) {
    val sizeBytes: Long get() = bytes.size.toLong()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ImportFileSelection) return false
        return fileName == other.fileName && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = fileName.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}

data class SettingsState(
    // Personalization (Theme Store, App Icons, Stickers)
    val selectedLetter: String = "All",
    val presetThemes: List<KurozoraColorTokens> = KurozoraThemes.AllPresetThemes,
    val storeThemes: List<AppTheme> = emptyList(),
    val storeThemeTokensById: Map<String, KurozoraColorTokens> = emptyMap(),
    val isLoadingThemeStore: Boolean = false,
    val themeStoreError: String? = null,
    val downloadingThemeId: String? = null,
    val activeEditingSlot: String? = null,
    val themeNameInput: String = "My Kurozora Theme",
    val appIconsByCategory: Map<String, List<AppIconOption>> = emptyMap(),
    val stickers: List<StickerItem> = emptyList(),

    // Account & Profile Information (hydrated from live API / AccountManager, never hardcoded fake values)
    val emailInput: String = "",
    val usernameInput: String = "",
    val canChangeUsername: Boolean = false,
    val displayNameInput: String = "",
    val bioInput: String = "",
    val profileImageUrl: String? = null,
    val bannerImageUrl: String? = null,

    // Multi-account state (backed by AccountManager)
    val savedAccounts: List<AccountUser> = emptyList(),
    val activeAccountId: String? = null,

    // Preferences (persisted in SettingsManager + synced with KurozoraKit when authenticated)
    val selectedLanguage: String = "English (United States)",
    val selectedTimezone: String = "UTC (+00:00)",
    val selectedTvRating: String = SettingsManager.DEFAULT_TV_RATING,
    val selectedRatingStyle: String = "Standard",
    val soundEffectsEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val showSpoilersByDefault: Boolean = false,
    val scrobbleThreshold: Int = 80,
    val discordRichPresenceEnabled: Boolean = false,
    val defaultLibraryKind: KKLibrary.Kind = KKLibrary.Kind.SHOWS,
    val defaultLibraryViewMode: MediaCardViewMode = MediaCardViewMode.Compact,
    val defaultLibraryGridColumns: Int = 3,
    val defaultBrowseViewMode: MediaCardViewMode? = null,
    val defaultBrowseGridColumns: Int = 0,
    val hideFillersByDefault: Boolean = false,
    val defaultSearchScope: KKSearchScope = KKSearchScope.kurozora,

    // Library Import & Reminders Export (real Android OpenDocument XML picker + CreateDocument .ics)
    val importLibraryKind: String = "Anime",
    val importService: String = "MyAnimeList",
    val importBehavior: String = "Merge",
    val selectedImportFile: ImportFileSelection? = null,
    val isImportingLibrary: Boolean = false,
    val isExportingReminders: Boolean = false,
    val exportedRemindersBytes: ByteArray? = null,

    // Active Sessions Preview (real sessions from me/access-tokens + me/sessions)
    val activeSessionsPreview: List<Session> = emptyList(),
    val totalActiveSessionsCount: Int = 0,
    val isLoadingSessions: Boolean = false,

    // Blocked Accounts (real hydrated User objects with Unblock action)
    val blockedUsers: List<User> = emptyList(),
    val unblockingUserIds: Set<String> = emptySet(),
    val isLoadingBlocked: Boolean = false,

    // Diagnostics, Storage, Search History & Offline Sync Queue
    val appApiVersion: String? = null,
    val recentSearchCount: Int = 0,
    val pendingOfflineActionsCount: Int = 0,
    val isSyncingOfflineQueue: Boolean = false,
    val isOnline: Boolean = true,
    val sdkLogLevel: LogLevel = LogLevel.INFO,
    val debugLogCount: Int = 0,
    val crashReportingEnabled: Boolean = false,

    // Danger Zone
    val deleteLibraryKind: String = "Anime",
    val isDangerActionLoading: Boolean = false,
    val dangerActionError: String? = null,

    // Request & Feedback States
    val isLoading: Boolean = false,
    val isSavingProfile: Boolean = false,
    val isSavingMedia: Boolean = false,
    val isSavingPreferences: Boolean = false,
    val isSendingPasswordReset: Boolean = false,
    val statusBannerMessage: String? = null,
    val statusBannerIsError: Boolean = false,
    val errorMessage: String? = null,
) {
    val selectedImportFileName: String? get() = selectedImportFile?.fileName
    val selectedImportFileSizeBytes: Long? get() = selectedImportFile?.sizeBytes

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SettingsState) return false
        return selectedLetter == other.selectedLetter &&
            presetThemes == other.presetThemes &&
            storeThemes == other.storeThemes &&
            storeThemeTokensById == other.storeThemeTokensById &&
            isLoadingThemeStore == other.isLoadingThemeStore &&
            themeStoreError == other.themeStoreError &&
            downloadingThemeId == other.downloadingThemeId &&
            activeEditingSlot == other.activeEditingSlot &&
            themeNameInput == other.themeNameInput &&
            appIconsByCategory == other.appIconsByCategory &&
            stickers == other.stickers &&
            emailInput == other.emailInput &&
            usernameInput == other.usernameInput &&
            canChangeUsername == other.canChangeUsername &&
            displayNameInput == other.displayNameInput &&
            bioInput == other.bioInput &&
            profileImageUrl == other.profileImageUrl &&
            bannerImageUrl == other.bannerImageUrl &&
            savedAccounts == other.savedAccounts &&
            activeAccountId == other.activeAccountId &&
            selectedLanguage == other.selectedLanguage &&
            selectedTimezone == other.selectedTimezone &&
            selectedTvRating == other.selectedTvRating &&
            selectedRatingStyle == other.selectedRatingStyle &&
            soundEffectsEnabled == other.soundEffectsEnabled &&
            hapticsEnabled == other.hapticsEnabled &&
            showSpoilersByDefault == other.showSpoilersByDefault &&
            scrobbleThreshold == other.scrobbleThreshold &&
            discordRichPresenceEnabled == other.discordRichPresenceEnabled &&
            defaultLibraryKind == other.defaultLibraryKind &&
            defaultLibraryViewMode == other.defaultLibraryViewMode &&
            defaultLibraryGridColumns == other.defaultLibraryGridColumns &&
            defaultBrowseViewMode == other.defaultBrowseViewMode &&
            defaultBrowseGridColumns == other.defaultBrowseGridColumns &&
            hideFillersByDefault == other.hideFillersByDefault &&
            defaultSearchScope == other.defaultSearchScope &&
            importLibraryKind == other.importLibraryKind &&
            importService == other.importService &&
            importBehavior == other.importBehavior &&
            selectedImportFile == other.selectedImportFile &&
            isImportingLibrary == other.isImportingLibrary &&
            isExportingReminders == other.isExportingReminders &&
            exportedRemindersBytes.contentEquals(other.exportedRemindersBytes) &&
            activeSessionsPreview == other.activeSessionsPreview &&
            totalActiveSessionsCount == other.totalActiveSessionsCount &&
            isLoadingSessions == other.isLoadingSessions &&
            blockedUsers == other.blockedUsers &&
            unblockingUserIds == other.unblockingUserIds &&
            isLoadingBlocked == other.isLoadingBlocked &&
            appApiVersion == other.appApiVersion &&
            recentSearchCount == other.recentSearchCount &&
            pendingOfflineActionsCount == other.pendingOfflineActionsCount &&
            isSyncingOfflineQueue == other.isSyncingOfflineQueue &&
            isOnline == other.isOnline &&
            sdkLogLevel == other.sdkLogLevel &&
            debugLogCount == other.debugLogCount &&
            crashReportingEnabled == other.crashReportingEnabled &&
            deleteLibraryKind == other.deleteLibraryKind &&
            isDangerActionLoading == other.isDangerActionLoading &&
            dangerActionError == other.dangerActionError &&
            isLoading == other.isLoading &&
            isSavingProfile == other.isSavingProfile &&
            isSavingMedia == other.isSavingMedia &&
            isSavingPreferences == other.isSavingPreferences &&
            isSendingPasswordReset == other.isSendingPasswordReset &&
            statusBannerMessage == other.statusBannerMessage &&
            statusBannerIsError == other.statusBannerIsError &&
            errorMessage == other.errorMessage
    }

    override fun hashCode(): Int {
        var result = selectedLetter.hashCode()
        result = 31 * result + presetThemes.hashCode()
        result = 31 * result + storeThemes.hashCode()
        result = 31 * result + storeThemeTokensById.hashCode()
        result = 31 * result + isLoadingThemeStore.hashCode()
        result = 31 * result + (themeStoreError?.hashCode() ?: 0)
        result = 31 * result + (downloadingThemeId?.hashCode() ?: 0)
        result = 31 * result + (activeEditingSlot?.hashCode() ?: 0)
        result = 31 * result + themeNameInput.hashCode()
        result = 31 * result + appIconsByCategory.hashCode()
        result = 31 * result + stickers.hashCode()
        result = 31 * result + emailInput.hashCode()
        result = 31 * result + usernameInput.hashCode()
        result = 31 * result + canChangeUsername.hashCode()
        result = 31 * result + displayNameInput.hashCode()
        result = 31 * result + bioInput.hashCode()
        result = 31 * result + (profileImageUrl?.hashCode() ?: 0)
        result = 31 * result + (bannerImageUrl?.hashCode() ?: 0)
        result = 31 * result + savedAccounts.hashCode()
        result = 31 * result + (activeAccountId?.hashCode() ?: 0)
        result = 31 * result + selectedLanguage.hashCode()
        result = 31 * result + selectedTimezone.hashCode()
        result = 31 * result + selectedTvRating.hashCode()
        result = 31 * result + selectedRatingStyle.hashCode()
        result = 31 * result + soundEffectsEnabled.hashCode()
        result = 31 * result + hapticsEnabled.hashCode()
        result = 31 * result + showSpoilersByDefault.hashCode()
        result = 31 * result + scrobbleThreshold
        result = 31 * result + discordRichPresenceEnabled.hashCode()
        result = 31 * result + defaultLibraryKind.hashCode()
        result = 31 * result + defaultLibraryViewMode.hashCode()
        result = 31 * result + defaultLibraryGridColumns
        result = 31 * result + (defaultBrowseViewMode?.hashCode() ?: 0)
        result = 31 * result + defaultBrowseGridColumns
        result = 31 * result + hideFillersByDefault.hashCode()
        result = 31 * result + defaultSearchScope.hashCode()
        result = 31 * result + importLibraryKind.hashCode()
        result = 31 * result + importService.hashCode()
        result = 31 * result + importBehavior.hashCode()
        result = 31 * result + (selectedImportFile?.hashCode() ?: 0)
        result = 31 * result + isImportingLibrary.hashCode()
        result = 31 * result + isExportingReminders.hashCode()
        result = 31 * result + (exportedRemindersBytes?.contentHashCode() ?: 0)
        result = 31 * result + activeSessionsPreview.hashCode()
        result = 31 * result + totalActiveSessionsCount
        result = 31 * result + isLoadingSessions.hashCode()
        result = 31 * result + blockedUsers.hashCode()
        result = 31 * result + unblockingUserIds.hashCode()
        result = 31 * result + isLoadingBlocked.hashCode()
        result = 31 * result + (appApiVersion?.hashCode() ?: 0)
        result = 31 * result + recentSearchCount
        result = 31 * result + pendingOfflineActionsCount
        result = 31 * result + isSyncingOfflineQueue.hashCode()
        result = 31 * result + isOnline.hashCode()
        result = 31 * result + sdkLogLevel.hashCode()
        result = 31 * result + debugLogCount
        result = 31 * result + crashReportingEnabled.hashCode()
        result = 31 * result + deleteLibraryKind.hashCode()
        result = 31 * result + isDangerActionLoading.hashCode()
        result = 31 * result + (dangerActionError?.hashCode() ?: 0)
        result = 31 * result + isLoading.hashCode()
        result = 31 * result + isSavingProfile.hashCode()
        result = 31 * result + isSavingMedia.hashCode()
        result = 31 * result + isSavingPreferences.hashCode()
        result = 31 * result + isSendingPasswordReset.hashCode()
        result = 31 * result + (statusBannerMessage?.hashCode() ?: 0)
        result = 31 * result + statusBannerIsError.hashCode()
        result = 31 * result + (errorMessage?.hashCode() ?: 0)
        return result
    }
}
