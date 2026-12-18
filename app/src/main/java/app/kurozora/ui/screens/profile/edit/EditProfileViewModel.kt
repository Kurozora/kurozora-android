package app.kurozora.ui.screens.profile.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.offline.LocalSnapshotCache
import app.kurozora.core.offline.ProfileSnapshot
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.media.Media
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.update.UserUpdate
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

/**
 * ViewModel powering the dedicated Edit Profile screen (`/profile/edit`).
 *
 * Seeds immediately from cached user state for zero blank flash, refreshes in the background
 * without clobbering unsaved user edits, sends diff-only [UserUpdate] payloads, and keeps
 * [AccountManager] and [LocalSnapshotCache] immediately synchronized.
 */
class EditProfileViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
    private val localSnapshotCache: LocalSnapshotCache? = null,
) : ViewModel() {

    val kit: KurozoraKit
        get() = kurozoraKit

    private val _state = MutableStateFlow(EditProfileState())
    val state: StateFlow<EditProfileState> = _state.asStateFlow()

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    fun loadProfile(fallbackUser: User? = null) {
        val seedUser = fallbackUser ?: accountManager?.currentUser?.value
        if (seedUser != null) {
            _state.update { current ->
                if (current.originalUser == null || !current.hasUnsavedChanges) {
                    seedFromUser(current, seedUser, isLoading = false)
                } else {
                    current
                }
            }
        } else {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
        }

        if (!hasSession()) {
            _state.update { it.copy(isLoading = false) }
            return
        }

        viewModelScope.launch {
            when (val res = kurozoraKit.user().getMyProfile()) {
                is Result.Success -> {
                    val freshUser = res.data.data.firstOrNull()
                    if (freshUser != null) {
                        _state.update { current ->
                            if (!current.hasUnsavedChanges) {
                                seedFromUser(current, freshUser, isLoading = false)
                            } else {
                                // Preserve in-progress user edits while refreshing authoritative flags & remote URLs.
                                val attrs = freshUser.attributes
                                current.copy(
                                    originalUser = freshUser,
                                    canChangeUsername = attrs.canChangeUsername == true,
                                    isSubscribed = attrs.isSubscribed,
                                    isPro = attrs.isPro,
                                    remoteProfileImageUrl = attrs.profile.usableImageUrl(),
                                    remoteBannerImageUrl = attrs.banner.usableImageUrl(),
                                    remoteProfileFocalX = attrs.profile?.focalX,
                                    remoteProfileFocalY = attrs.profile?.focalY,
                                    remoteBannerFocalX = attrs.banner?.focalX,
                                    remoteBannerFocalY = attrs.banner?.focalY,
                                    isLoading = false,
                                )
                            }
                        }
                    } else {
                        _state.update { it.copy(isLoading = false) }
                    }
                }
                is Result.Error -> {
                    _state.update { current ->
                        current.copy(
                            isLoading = false,
                            errorMessage = if (current.originalUser == null) {
                                ErrorMessageProvider.getMessage(res.error)
                            } else {
                                current.errorMessage
                            },
                        )
                    }
                }
            }
        }
    }

    private fun seedFromUser(
        current: EditProfileState,
        user: User,
        isLoading: Boolean,
    ): EditProfileState {
        val attrs = user.attributes
        val displayName = attrs.username
        val handle = attrs.slug.ifBlank { attrs.username }
        val bio = attrs.biography.orEmpty()
        return current.copy(
            originalUser = user,
            originalNickname = displayName,
            originalUsername = handle,
            originalBiography = bio,
            nicknameInput = displayName,
            usernameInput = handle,
            biographyInput = bio,
            canChangeUsername = attrs.canChangeUsername == true,
            isSubscribed = attrs.isSubscribed,
            isPro = attrs.isPro,
            remoteProfileImageUrl = attrs.profile.usableImageUrl(),
            remoteBannerImageUrl = attrs.banner.usableImageUrl(),
            remoteProfileFocalX = attrs.profile?.focalX,
            remoteProfileFocalY = attrs.profile?.focalY,
            remoteBannerFocalX = attrs.banner?.focalX,
            remoteBannerFocalY = attrs.banner?.focalY,
            isLoading = isLoading,
            errorMessage = null,
        )
    }

    fun updateNickname(value: String) {
        _state.update { it.copy(nicknameInput = value, errorMessage = null, savedSuccess = false) }
    }

    fun updateUsername(value: String) {
        _state.update { it.copy(usernameInput = value, errorMessage = null, savedSuccess = false) }
    }

    fun updateBiography(value: String) {
        _state.update { it.copy(biographyInput = value, errorMessage = null, savedSuccess = false) }
    }

    fun setPendingAvatar(bytes: ByteArray, previewPath: String?) {
        _state.update {
            it.copy(
                pendingAvatarBytes = bytes,
                pendingAvatarPreviewPath = previewPath,
                pendingRemoveAvatar = false,
                errorMessage = null,
                savedSuccess = false,
            )
        }
    }

    fun markRemoveAvatar() {
        _state.update {
            it.copy(
                pendingAvatarBytes = null,
                pendingAvatarPreviewPath = null,
                pendingRemoveAvatar = true,
                errorMessage = null,
                savedSuccess = false,
            )
        }
    }

    fun clearPendingAvatar() {
        _state.update {
            it.copy(
                pendingAvatarBytes = null,
                pendingAvatarPreviewPath = null,
                pendingRemoveAvatar = false,
            )
        }
    }

    fun setPendingBanner(bytes: ByteArray, previewPath: String?) {
        _state.update {
            it.copy(
                pendingBannerBytes = bytes,
                pendingBannerPreviewPath = previewPath,
                pendingRemoveBanner = false,
                errorMessage = null,
                savedSuccess = false,
            )
        }
    }

    fun markRemoveBanner() {
        _state.update {
            it.copy(
                pendingBannerBytes = null,
                pendingBannerPreviewPath = null,
                pendingRemoveBanner = true,
                errorMessage = null,
                savedSuccess = false,
            )
        }
    }

    fun clearPendingBanner() {
        _state.update {
            it.copy(
                pendingBannerBytes = null,
                pendingBannerPreviewPath = null,
                pendingRemoveBanner = false,
            )
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun saveProfile(
        onSaved: (User) -> Unit,
        onBackgroundRefreshed: ((User) -> Unit)? = null,
    ) {
        val current = _state.value
        if (!current.canSave) return

        val update = UserUpdate(
            username = if (current.isUsernameChanged) current.usernameInput.trim() else null,
            nickname = if (current.isNicknameChanged) current.nicknameInput.trim() else null,
            biography = if (current.isBiographyChanged) current.biographyInput.trim() else null,
            profile = current.pendingAvatarBytes,
            banner = current.pendingBannerBytes,
            removeProfile = current.pendingRemoveAvatar,
            removeBanner = current.pendingRemoveBanner,
        )

        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, errorMessage = null, savedSuccess = false) }
            when (val result = kurozoraKit.user().updateMyProfile(update)) {
                is Result.Success -> {
                    val responseData = result.data.data
                    val baseUser = current.originalUser
                        ?: accountManager?.currentUser?.value
                        ?: User(
                            id = accountManager?.activeAccount?.value?.id.orEmpty(),
                            attributes = User.Attributes(),
                        )
                    val isMockMode = kurozoraKit.mockState != null

                    val updatedNickname = responseData.nickname?.takeIf { it.isNotBlank() }
                        ?: if (current.isNicknameChanged) current.nicknameInput.trim() else baseUser.attributes.username
                    val updatedUsername = responseData.username?.takeIf { it.isNotBlank() }
                        ?: if (current.isUsernameChanged) current.usernameInput.trim() else baseUser.attributes.slug
                    val updatedBiography = if (current.isBiographyChanged) {
                        responseData.biography ?: current.biographyInput.trim()
                    } else {
                        responseData.biography ?: baseUser.attributes.biography
                    }

                    val updatedProfileMedia = when {
                        current.pendingRemoveAvatar -> null
                        current.pendingAvatarBytes != null -> {
                            val resolvedUrl = responseData.profileImageURL?.takeIf { it.isNotBlank() }
                                ?: if (isMockMode) current.pendingAvatarPreviewPath?.let { "file://$it" } else null
                            if (resolvedUrl != null) Media(url = resolvedUrl) else baseUser.attributes.profile
                        }
                        else -> {
                            responseData.profileImageURL?.takeIf {
                                it.isNotBlank() && !it.contains("ui-avatars.com", ignoreCase = true)
                            }?.let { Media(url = it) }
                                ?: baseUser.attributes.profile
                        }
                    }

                    val updatedBannerMedia = when {
                        current.pendingRemoveBanner -> null
                        current.pendingBannerBytes != null -> {
                            val resolvedUrl = responseData.bannerImageURL?.takeIf { it.isNotBlank() }
                                ?: if (isMockMode) current.pendingBannerPreviewPath?.let { "file://$it" } else null
                            if (resolvedUrl != null) Media(url = resolvedUrl) else baseUser.attributes.banner
                        }
                        else -> {
                            responseData.bannerImageURL?.takeIf { it.isNotBlank() }?.let { Media(url = it) }
                                ?: baseUser.attributes.banner
                        }
                    }

                    val updatedCanChangeUsername = if (current.isUsernameChanged && !current.isSubscribed) {
                        false
                    } else {
                        baseUser.attributes.canChangeUsername
                    }

                    val updatedUser = baseUser.copy(
                        attributes = baseUser.attributes.copy(
                            username = updatedNickname,
                            slug = updatedUsername,
                            biography = updatedBiography,
                            profile = updatedProfileMedia,
                            banner = updatedBannerMedia,
                            canChangeUsername = updatedCanChangeUsername,
                        )
                    )

                    persistUpdatedUser(updatedUser)

                    _state.update {
                        seedFromUser(it, updatedUser, isLoading = false).copy(
                            pendingAvatarBytes = null,
                            pendingAvatarPreviewPath = null,
                            pendingBannerBytes = null,
                            pendingBannerPreviewPath = null,
                            pendingRemoveAvatar = false,
                            pendingRemoveBanner = false,
                            isSaving = false,
                            errorMessage = null,
                            savedSuccess = true,
                        )
                    }

                    onSaved(updatedUser)

                    // Quiet live refresh to pick up server-computed Media dimensions/colors/focal points.
                    if (!isMockMode) {
                        viewModelScope.launch {
                            val refreshRes = kurozoraKit.user().getMyProfile()
                            if (refreshRes is Result.Success) {
                                val refreshedUser = refreshRes.data.data.firstOrNull()
                                if (refreshedUser != null) {
                                    persistUpdatedUser(refreshedUser)
                                    onBackgroundRefreshed?.invoke(refreshedUser)
                                }
                            }
                        }
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = resolveSaveErrorMessage(result.error),
                        )
                    }
                }
            }
        }
    }

    private fun resolveSaveErrorMessage(error: KurozoraError): String = when (error) {
        is KurozoraError.ValidationError -> error.message.takeIf { it.isNotBlank() }
            ?: ErrorMessageProvider.getMessage(error)
        is KurozoraError.ApiError -> error.message.takeIf { it.isNotBlank() }
            ?: ErrorMessageProvider.getMessage(error)
        else -> ErrorMessageProvider.getMessage(error)
    }

    private suspend fun persistUpdatedUser(updatedUser: User) {
        val activeToken = accountManager?.activeAccount?.value?.token
        if (accountManager != null &&
            (accountManager.activeAccount.value?.id == updatedUser.id || !activeToken.isNullOrBlank())
        ) {
            accountManager.updateCurrentUser(updatedUser, activeToken)
        }
        val cache = localSnapshotCache ?: return
        val scope = LocalSnapshotCache.scopeForAccount(
            accountManager?.activeAccount?.value?.id ?: updatedUser.id.takeIf { it.isNotBlank() }
        )
        val existingSnapshot = cache.readSelfProfile(scope)?.data ?: ProfileSnapshot()
        cache.writeSelfProfile(scope, existingSnapshot.copy(user = updatedUser))
    }
}
