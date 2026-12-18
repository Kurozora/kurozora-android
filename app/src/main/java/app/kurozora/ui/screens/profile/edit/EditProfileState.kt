package app.kurozora.ui.screens.profile.edit

import kurozorakit.data.models.user.User

/**
 * Pure-JVM validation helper matching `kurozora-web` profile update rules.
 */
object EditProfileValidator {
    const val MIN_USERNAME_LENGTH = 3
    const val MAX_USERNAME_LENGTH = 30
    const val MIN_NICKNAME_LENGTH = 1
    const val MAX_NICKNAME_LENGTH = 30
    const val MAX_BIOGRAPHY_LENGTH = 500

    private val USERNAME_REGEX = Regex("^[A-Za-z0-9_-]{3,30}$")
    private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    private val ONLY_SPACES_HYPHENS_UNDERSCORES_REGEX = Regex("^[\\s_-]+$")

    /**
     * Validated `@username` slug: 3..30 ASCII alphanumeric, hyphen, or underscore characters.
     */
    fun isValidUsername(value: String): Boolean = USERNAME_REGEX.matches(value)

    /**
     * Validated display name: trimmed length 1..30, not only spaces/hyphens/underscores,
     * and not an email address.
     */
    fun isValidNickname(value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.length !in MIN_NICKNAME_LENGTH..MAX_NICKNAME_LENGTH) return false
        if (ONLY_SPACES_HYPHENS_UNDERSCORES_REGEX.matches(trimmed)) return false
        if (EMAIL_REGEX.matches(trimmed)) return false
        return true
    }

    /**
     * Validated biography: length <= 500 (empty string is valid and clears the biography).
     */
    fun isValidBiography(value: String): Boolean = value.length <= MAX_BIOGRAPHY_LENGTH
}

data class EditProfileState(
    val originalUser: User? = null,
    val originalNickname: String = "",
    val originalUsername: String = "",
    val originalBiography: String = "",
    val nicknameInput: String = "",
    val usernameInput: String = "",
    val biographyInput: String = "",
    val canChangeUsername: Boolean = false,
    val isSubscribed: Boolean = false,
    val isPro: Boolean = false,
    val remoteProfileImageUrl: String? = null,
    val remoteBannerImageUrl: String? = null,
    val remoteProfileFocalX: Double? = null,
    val remoteProfileFocalY: Double? = null,
    val remoteBannerFocalX: Double? = null,
    val remoteBannerFocalY: Double? = null,
    val pendingAvatarBytes: ByteArray? = null,
    val pendingAvatarPreviewPath: String? = null,
    val pendingBannerBytes: ByteArray? = null,
    val pendingBannerPreviewPath: String? = null,
    val pendingRemoveAvatar: Boolean = false,
    val pendingRemoveBanner: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val savedSuccess: Boolean = false,
) {
    val canEditUsername: Boolean
        get() = canChangeUsername || isSubscribed

    val allowAnimatedGif: Boolean
        get() = isPro || isSubscribed

    val hasCustomAvatar: Boolean
        get() = !remoteProfileImageUrl.isNullOrBlank() &&
            !remoteProfileImageUrl.contains("ui-avatars.com", ignoreCase = true)

    val hasCustomBanner: Boolean
        get() = !remoteBannerImageUrl.isNullOrBlank()

    val hasPendingAvatarChange: Boolean
        get() = pendingAvatarBytes != null || pendingRemoveAvatar

    val hasPendingBannerChange: Boolean
        get() = pendingBannerBytes != null || pendingRemoveBanner

    val isNicknameChanged: Boolean
        get() = nicknameInput.trim() != originalNickname.trim()

    val isUsernameChanged: Boolean
        get() = canEditUsername && usernameInput.trim() != originalUsername.trim()

    val isBiographyChanged: Boolean
        get() = biographyInput.trim() != originalBiography.trim()

    val hasUnsavedChanges: Boolean
        get() = isNicknameChanged ||
            isUsernameChanged ||
            isBiographyChanged ||
            pendingAvatarBytes != null ||
            pendingBannerBytes != null ||
            pendingRemoveAvatar ||
            pendingRemoveBanner

    val isNicknameValid: Boolean
        get() = EditProfileValidator.isValidNickname(nicknameInput)

    val isUsernameValid: Boolean
        get() = !canEditUsername || EditProfileValidator.isValidUsername(usernameInput.trim())

    val isBiographyValid: Boolean
        get() = EditProfileValidator.isValidBiography(biographyInput)

    val isFormValid: Boolean
        get() = isNicknameValid && isUsernameValid && isBiographyValid

    val canSave: Boolean
        get() = hasUnsavedChanges && isFormValid && !isSaving && !isLoading

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EditProfileState) return false
        return originalUser == other.originalUser &&
            originalNickname == other.originalNickname &&
            originalUsername == other.originalUsername &&
            originalBiography == other.originalBiography &&
            nicknameInput == other.nicknameInput &&
            usernameInput == other.usernameInput &&
            biographyInput == other.biographyInput &&
            canChangeUsername == other.canChangeUsername &&
            isSubscribed == other.isSubscribed &&
            isPro == other.isPro &&
            remoteProfileImageUrl == other.remoteProfileImageUrl &&
            remoteBannerImageUrl == other.remoteBannerImageUrl &&
            remoteProfileFocalX == other.remoteProfileFocalX &&
            remoteProfileFocalY == other.remoteProfileFocalY &&
            remoteBannerFocalX == other.remoteBannerFocalX &&
            remoteBannerFocalY == other.remoteBannerFocalY &&
            pendingAvatarBytes.contentEquals(other.pendingAvatarBytes) &&
            pendingAvatarPreviewPath == other.pendingAvatarPreviewPath &&
            pendingBannerBytes.contentEquals(other.pendingBannerBytes) &&
            pendingBannerPreviewPath == other.pendingBannerPreviewPath &&
            pendingRemoveAvatar == other.pendingRemoveAvatar &&
            pendingRemoveBanner == other.pendingRemoveBanner &&
            isLoading == other.isLoading &&
            isSaving == other.isSaving &&
            errorMessage == other.errorMessage &&
            savedSuccess == other.savedSuccess
    }

    override fun hashCode(): Int {
        var result = originalUser?.hashCode() ?: 0
        result = 31 * result + originalNickname.hashCode()
        result = 31 * result + originalUsername.hashCode()
        result = 31 * result + originalBiography.hashCode()
        result = 31 * result + nicknameInput.hashCode()
        result = 31 * result + usernameInput.hashCode()
        result = 31 * result + biographyInput.hashCode()
        result = 31 * result + canChangeUsername.hashCode()
        result = 31 * result + isSubscribed.hashCode()
        result = 31 * result + isPro.hashCode()
        result = 31 * result + (remoteProfileImageUrl?.hashCode() ?: 0)
        result = 31 * result + (remoteBannerImageUrl?.hashCode() ?: 0)
        result = 31 * result + (remoteProfileFocalX?.hashCode() ?: 0)
        result = 31 * result + (remoteProfileFocalY?.hashCode() ?: 0)
        result = 31 * result + (remoteBannerFocalX?.hashCode() ?: 0)
        result = 31 * result + (remoteBannerFocalY?.hashCode() ?: 0)
        result = 31 * result + (pendingAvatarBytes?.contentHashCode() ?: 0)
        result = 31 * result + (pendingAvatarPreviewPath?.hashCode() ?: 0)
        result = 31 * result + (pendingBannerBytes?.contentHashCode() ?: 0)
        result = 31 * result + (pendingBannerPreviewPath?.hashCode() ?: 0)
        result = 31 * result + pendingRemoveAvatar.hashCode()
        result = 31 * result + pendingRemoveBanner.hashCode()
        result = 31 * result + isLoading.hashCode()
        result = 31 * result + isSaving.hashCode()
        result = 31 * result + (errorMessage?.hashCode() ?: 0)
        result = 31 * result + savedSuccess.hashCode()
        return result
    }
}
