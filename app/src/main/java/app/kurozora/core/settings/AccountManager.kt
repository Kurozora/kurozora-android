package app.kurozora.core.settings

import app.kurozora.core.offline.LocalSnapshotCache
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.api.AccountUser
import kurozorakit.data.models.user.User
import kurozorakit.shared.logging.KurozoraLogger

/**
 * Multi-account session & `User.current` manager matching `kurozora-android`'s `AccountManager`.
 * Automatically keeps `kurozorakit.data.models.user.User.current` in sync with active credentials
 * and clears account-scoped [LocalSnapshotCache] snapshots on sign-out or account removal.
 */
class AccountManager(
    private val settingsManager: SettingsManager,
    private val localSnapshotCache: LocalSnapshotCache? = null,
    onAccountRemoved: ((String) -> Unit)? = null,
) {
    @Volatile
    private var accountRemovedListener: ((String) -> Unit)? = onAccountRemoved

    fun setOnAccountRemovedListener(listener: ((String) -> Unit)?) {
        accountRemovedListener = listener
    }
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        explicitNulls = false
    }

    private val _activeAccount = MutableStateFlow<AccountUser?>(null)
    val activeAccount: StateFlow<AccountUser?> = _activeAccount.asStateFlow()

    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _sessionExpiredEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val sessionExpiredEvents: SharedFlow<Unit> = _sessionExpiredEvents.asSharedFlow()

    fun notifySessionExpired() {
        _sessionExpiredEvents.tryEmit(Unit)
    }

    init {
        val activeId = settingsManager.getActiveAccountId()
        val stored = activeId?.let { settingsManager.getAccountById(it) }
        if (stored != null && stored.token.isNotBlank()) {
            _activeAccount.value = stored
            restoreUserCurrent()
        } else if (activeId != null && stored != null && stored.token.isBlank()) {
            settingsManager.removeAccount(activeId)
            settingsManager.setActiveAccountId(null)
        }
    }

    fun hasActiveSession(): Boolean = !_activeAccount.value?.token.isNullOrBlank()

    private fun restoreUserCurrent() {
        val account = _activeAccount.value
        val userJson = account?.userJson.orEmpty()
        if (userJson.isBlank()) {
            _currentUser.value = null
            User.current = null
            return
        }
        try {
            val restored = json.decodeFromString<User>(userJson)
            _currentUser.value = restored
            User.current = restored
        } catch (_: Exception) {
            // Preserve the valid bearer token so /v1/me can re-hydrate the User on startup.
            KurozoraLogger.warning("[AccountManager]", "Could not deserialize cached User JSON; will re-hydrate from /v1/me")
            _currentUser.value = null
            User.current = null
        }
    }

    fun getAllAccounts(): List<AccountUser> = settingsManager.getAccounts()

    fun addAccount(account: AccountUser) {
        settingsManager.addOrUpdateAccount(account)
        switchAccount(account.id)
    }

    fun switchAccount(id: String) {
        val user = settingsManager.getAccountById(id) ?: return
        settingsManager.setActiveAccountId(id)
        _activeAccount.value = user
        restoreUserCurrent()
    }

    fun removeAccount(
        id: String,
        clearSnapshots: Boolean = true,
        clearScopedPreferences: Boolean = true,
        switchToAccountId: String? = null,
    ): AccountUser? {
        val wasActive = _activeAccount.value?.id == id
        val nextCandidateId = if (wasActive) {
            switchToAccountId?.takeIf { it != id }
        } else {
            null
        }
        settingsManager.removeAccount(
            id = id,
            clearScopedPreferences = clearScopedPreferences,
            nextActiveAccountId = nextCandidateId,
        )
        if (clearSnapshots) {
            localSnapshotCache?.clearScopeSync(id)
        }
        val switchedNext = if (wasActive) {
            val nextAccount = nextCandidateId?.let { settingsManager.getAccountById(it) }
                ?.takeIf { it.token.isNotBlank() }
            if (nextAccount != null) {
                _activeAccount.value = nextAccount
                restoreUserCurrent()
                nextAccount
            } else {
                _activeAccount.value = null
                _currentUser.value = null
                User.current = null
                null
            }
        } else {
            null
        }
        if (id.isNotBlank()) {
            accountRemovedListener?.invoke(id)
        }
        return switchedNext
    }

    fun getScopedSettings(): AccountScopedSettings? {
        val id = _activeAccount.value?.id ?: return null
        return settingsManager.getAccountScopedSettings(id)
    }

    fun logout(clearSnapshots: Boolean = true) {
        val previousId = _activeAccount.value?.id
        settingsManager.setActiveAccountId(null)
        _activeAccount.value = null
        _currentUser.value = null
        User.current = null
        if (clearSnapshots && !previousId.isNullOrBlank()) {
            localSnapshotCache?.clearScopeSync(previousId)
        }
        if (!previousId.isNullOrBlank()) {
            accountRemovedListener?.invoke(previousId)
        }
    }

    fun updateCurrentUser(user: User, token: String? = null) {
        _currentUser.value = user
        User.current = user
        val userJson = json.encodeToString(user)
        val existing = _activeAccount.value
        val resolvedToken = token?.takeIf { it.isNotBlank() }
            ?: existing?.token?.takeIf { it.isNotBlank() }
            ?: settingsManager.getAccountById(user.id)?.token.orEmpty()
        val updated = AccountUser(
            id = user.id,
            token = resolvedToken,
            username = user.attributes.username,
            profileUrl = user.attributes.profile?.url ?: existing?.profileUrl,
            userJson = userJson,
        )
        _activeAccount.value = updated
        settingsManager.addOrUpdateAccount(updated)
        settingsManager.setActiveAccountId(updated.id)
    }
}
