package app.kurozora.ui.screens.profile.settings

import app.kurozora.ui.R
import app.kurozora.core.i18n.AppStrings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.PagedState
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.user.session.Session
import kurozorakit.data.models.user.tokens.AccessToken
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

/**
 * `ActiveSessionsViewModel` wired directly to `kurozorakit-android` `Session` and `AccessToken`
 * endpoints (`me/sessions` for web sessions + `me/access-tokens` for mobile/API token sessions).
 * Supports cursor pagination (`PagedState`), current-device identification, single & batch
 * revocation with rollback, and strict auth gating.
 */
class ActiveSessionsViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
    private val strings: AppStrings = AppStrings.ResourceIds,
) : ViewModel() {
    private val _state = MutableStateFlow(ActiveSessionsState())
    val state: StateFlow<ActiveSessionsState> = _state.asStateFlow()

    val kit: KurozoraKit
        get() = kurozoraKit

    private var lastLoadedScope: String? = null

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    private fun activeScope(): String =
        accountManager?.activeAccount?.value?.id?.takeIf { it.isNotBlank() }
            ?: if (kurozoraKit.mockState != null) "mock" else "guest"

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

    fun fetchSessions(isRefresh: Boolean = false, forceRefresh: Boolean = false) {
        if (!hasSession()) {
            lastLoadedScope = null
            _state.update {
                it.copy(
                    paged = PagedState(),
                    accessTokenIds = emptySet(),
                    accessTokensNextUrl = null,
                    webSessionsNextUrl = null,
                    isSelectMode = false,
                    selectedIds = emptySet(),
                    actionError = null,
                )
            }
            return
        }
        val scope = activeScope()
        if (!forceRefresh &&
            !isRefresh &&
            lastLoadedScope == scope &&
            _state.value.paged.items.isNotEmpty()
        ) {
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    paged = it.paged.startInitialLoad(clearExisting = false),
                    actionError = null,
                    statusMessage = null,
                )
            }

            coroutineScope {
                val webDef = async { kurozoraKit.user().getMySessions(next = null, limit = 25) }
                val tokensDef = async { kurozoraKit.user().getAccessTokens(next = null, limit = 25) }

                val webRes = webDef.await()
                val tokensRes = tokensDef.await()

                if (webRes is Result.Error && tokensRes is Result.Error) {
                    _state.update {
                        it.copy(
                            paged = it.paged.withInitialError(
                                message = ErrorMessageProvider.getMessage(webRes.error),
                                offline = webRes.error is KurozoraError.OfflineError,
                            )
                        )
                    }
                    return@coroutineScope
                }

                val webSessions = if (webRes is Result.Success) {
                    hydrateSessions(webRes.data.data.map { it.id })
                } else emptyList()

                val tokenSessions = if (tokensRes is Result.Success) {
                    tokensRes.data.data.map { it.toSession() }
                } else emptyList()

                val tokenIds = tokenSessions.map { it.id }.toSet()
                val currentId = currentTokenId()

                // Combine web sessions and mobile/API access token sessions, placing this device first
                val combinedRaw = LinkedHashMap<String, Session>(webSessions.size + tokenSessions.size)
                webSessions.forEach { combinedRaw[it.id] = it }
                tokenSessions.forEach { combinedRaw.putIfAbsent(it.id, it) }

                val ordered = if (currentId != null && combinedRaw.containsKey(currentId)) {
                    val mine = combinedRaw.remove(currentId)!!
                    listOf(mine) + combinedRaw.values
                } else {
                    combinedRaw.values.toList()
                }

                val webNext = (webRes as? Result.Success)?.data?.next
                val tokenNext = (tokensRes as? Result.Success)?.data?.next
                val combinedNext = webNext ?: tokenNext

                lastLoadedScope = scope
                _state.update {
                    it.copy(
                        paged = it.paged.replaceItems(
                            newItems = ordered,
                            newNext = combinedNext,
                            keySelector = { sess -> sess.id },
                        ),
                        accessTokenIds = tokenIds,
                        webSessionsNextUrl = webNext,
                        accessTokensNextUrl = tokenNext,
                    )
                }
            }
        }
    }

    fun loadMore() {
        if (!hasSession()) return
        val s = _state.value
        if (!s.paged.canLoadMore) return
        val webCursor = s.webSessionsNextUrl
        val tokenCursor = s.accessTokensNextUrl
        if (webCursor.isNullOrBlank() && tokenCursor.isNullOrBlank()) return

        viewModelScope.launch {
            _state.update { it.copy(paged = it.paged.startLoadMore()) }
            if (!webCursor.isNullOrBlank()) {
                when (val identitiesRes = kurozoraKit.user().getMySessions(next = webCursor, limit = 25)) {
                    is Result.Success -> {
                        val hydrated = hydrateSessions(identitiesRes.data.data.map { it.id })
                        val nextWeb = identitiesRes.data.next
                        val combinedNext = nextWeb ?: _state.value.accessTokensNextUrl
                        _state.update {
                            it.copy(
                                paged = it.paged.appendItems(
                                    newItems = hydrated,
                                    newNext = combinedNext,
                                    keySelector = { sess -> sess.id },
                                ),
                                webSessionsNextUrl = nextWeb,
                            )
                        }
                    }
                    is Result.Error -> {
                        _state.update {
                            it.copy(
                                paged = it.paged.withLoadMoreError(
                                    message = ErrorMessageProvider.getMessage(identitiesRes.error),
                                    offline = identitiesRes.error is KurozoraError.OfflineError,
                                )
                            )
                        }
                    }
                }
            } else if (!tokenCursor.isNullOrBlank()) {
                when (val tokensRes = kurozoraKit.user().getAccessTokens(next = tokenCursor, limit = 25)) {
                    is Result.Success -> {
                        val mapped = tokensRes.data.data.map { it.toSession() }
                        val nextToken = tokensRes.data.next
                        _state.update {
                            it.copy(
                                paged = it.paged.appendItems(
                                    newItems = mapped,
                                    newNext = nextToken,
                                    keySelector = { sess -> sess.id },
                                ),
                                accessTokenIds = it.accessTokenIds + mapped.map { m -> m.id },
                                accessTokensNextUrl = nextToken,
                            )
                        }
                    }
                    is Result.Error -> {
                        _state.update {
                            it.copy(
                                paged = it.paged.withLoadMoreError(
                                    message = ErrorMessageProvider.getMessage(tokensRes.error),
                                    offline = tokensRes.error is KurozoraError.OfflineError,
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun hydrateSessions(ids: List<String>): List<Session> = coroutineScope {
        ids.distinct().map { id ->
            async {
                when (val detail = kurozoraKit.user().getMySession(id)) {
                    is Result.Success -> detail.data.data.firstOrNull()
                    is Result.Error -> null
                }
            }
        }.awaitAll().filterNotNull()
    }

    private suspend fun revokeSingleById(id: String): Result<Unit> {
        return if (id in _state.value.accessTokenIds) {
            kurozoraKit.user().deleteAccessToken(id)
        } else {
            kurozoraKit.user().deleteMySession(id)
        }
    }

    fun toggleSelectMode() {
        _state.update {
            it.copy(
                isSelectMode = !it.isSelectMode,
                selectedIds = emptySet(),
                actionError = null,
            )
        }
    }

    fun toggleSelection(id: String) {
        _state.update { current ->
            val next = if (id in current.selectedIds) current.selectedIds - id else current.selectedIds + id
            current.copy(selectedIds = next)
        }
    }

    fun requestDeleteSession(session: Session) {
        _state.update { it.copy(confirmDeleteSession = session, actionError = null) }
    }

    fun dismissDeleteSession() {
        _state.update { it.copy(confirmDeleteSession = null) }
    }

    fun confirmDeleteSession() {
        val target = _state.value.confirmDeleteSession ?: return
        val currentId = _state.value.sessions.firstOrNull()?.id
        if (target.id == currentId) {
            _state.update {
                it.copy(
                    confirmDeleteSession = null,
                    actionError = strings.get(R.string.sessions_error_current_device)
                )
            }
            return
        }
        val snapshot = _state.value.sessions
        _state.update { current ->
            current.copy(
                paged = current.paged.copy(items = current.paged.items.filterNot { it.id == target.id }),
                confirmDeleteSession = null,
                selectedIds = current.selectedIds - target.id,
                isMutating = true,
                actionError = null,
            )
        }
        if (!hasSession()) {
            _state.update { it.copy(isMutating = false) }
            return
        }
        viewModelScope.launch {
            when (val res = revokeSingleById(target.id)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            isMutating = false,
                            statusMessage = strings.get(R.string.sessions_status_signed_out),
                            actionError = null,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update { current ->
                        current.copy(
                            paged = current.paged.copy(items = snapshot),
                            isMutating = false,
                            actionError = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun signOutSelected() {
        val currentId = _state.value.sessions.firstOrNull()?.id
        val selected = _state.value.selectedIds.filter { it != currentId }
        if (selected.isEmpty()) return
        val snapshot = _state.value.sessions

        _state.update { current ->
            current.copy(
                paged = current.paged.copy(items = current.paged.items.filter { it.id == currentId || it.id !in selected }),
                isSelectMode = false,
                selectedIds = emptySet(),
                isMutating = true,
                actionError = null,
            )
        }
        if (!hasSession()) {
            _state.update { it.copy(isMutating = false) }
            return
        }
        viewModelScope.launch {
            val failed = mutableSetOf<String>()
            var firstError: String? = null
            for (id in selected) {
                val res = revokeSingleById(id)
                if (res is Result.Error) {
                    failed += id
                    if (firstError == null) firstError = ErrorMessageProvider.getMessage(res.error)
                }
            }
            if (failed.isEmpty()) {
                _state.update {
                    it.copy(
                        isMutating = false,
                        statusMessage = strings.get(R.string.sessions_status_selected_signed_out),
                        actionError = null,
                    )
                }
            } else {
                val restored = snapshot.filter { it.id == currentId || it.id !in selected || it.id in failed }
                _state.update { current ->
                    current.copy(
                        paged = current.paged.copy(items = restored),
                        isMutating = false,
                        actionError = firstError,
                    )
                }
            }
        }
    }

    fun requestSignOutAllOthers() {
        if (_state.value.sessions.size > 1) {
            _state.update { it.copy(isSignOutAllConfirmOpen = true, actionError = null) }
        }
    }

    fun dismissSignOutAllOthers() {
        _state.update { it.copy(isSignOutAllConfirmOpen = false) }
    }

    fun signOutAllOthers(password: String? = null) {
        if (!password.isNullOrBlank()) {
            signOutAllOthers(IdentityCredential.Password(password.trim()))
            return
        }
        val currentId = _state.value.sessions.firstOrNull()?.id
        val otherIds = _state.value.sessions.drop(1).map { it.id }
        if (otherIds.isEmpty()) {
            _state.update { it.copy(isSignOutAllConfirmOpen = false) }
            return
        }
        val snapshot = _state.value.sessions

        _state.update { current ->
            current.copy(
                paged = current.paged.copy(items = current.paged.items.filter { it.id == currentId }),
                isSelectMode = false,
                selectedIds = emptySet(),
                isSignOutAllConfirmOpen = false,
                isMutating = true,
                actionError = null,
            )
        }
        if (!hasSession()) {
            _state.update { it.copy(isMutating = false) }
            return
        }
        viewModelScope.launch {
            val failed = mutableSetOf<String>()
            var firstError: String? = null
            for (id in otherIds) {
                val res = revokeSingleById(id)
                if (res is Result.Error) {
                    failed += id
                    if (firstError == null) firstError = ErrorMessageProvider.getMessage(res.error)
                }
            }
            if (failed.isEmpty()) {
                _state.update {
                    it.copy(
                        isMutating = false,
                        statusMessage = strings.get(R.string.sessions_status_all_others_signed_out),
                        actionError = null,
                    )
                }
            } else {
                val restored = snapshot.filter { it.id == currentId || it.id in failed }
                _state.update { current ->
                    current.copy(
                        paged = current.paged.copy(items = restored),
                        isMutating = false,
                        actionError = firstError,
                    )
                }
            }
        }
    }

    fun signOutAllOthers(identity: IdentityCredential) {
        val currentId = _state.value.sessions.firstOrNull()?.id
        val otherIds = _state.value.sessions.drop(1).map { it.id }
        if (otherIds.isEmpty()) {
            _state.update { it.copy(isSignOutAllConfirmOpen = false) }
            return
        }
        val snapshot = _state.value.sessions
        val tokenIdSet = _state.value.accessTokenIds

        _state.update { current ->
            current.copy(
                paged = current.paged.copy(items = current.paged.items.filter { it.id == currentId }),
                isSelectMode = false,
                selectedIds = emptySet(),
                isSignOutAllConfirmOpen = false,
                isMutating = true,
                actionError = null,
            )
        }
        if (!hasSession()) {
            _state.update { it.copy(isMutating = false) }
            return
        }
        viewModelScope.launch {
            val otherTokenIds = otherIds.filter { it in tokenIdSet }
            val otherWebIds = otherIds.filterNot { it in tokenIdSet }
            var firstError: String? = null
            if (otherTokenIds.isNotEmpty()) {
                val res = kurozoraKit.user().deleteAccessTokens(identity, listOf("all"))
                if (res is Result.Error) firstError = ErrorMessageProvider.getMessage(res.error)
            }
            if (otherWebIds.isNotEmpty()) {
                val res = kurozoraKit.user().deleteMySessions(identity, listOf("all"))
                if (res is Result.Error && firstError == null) firstError = ErrorMessageProvider.getMessage(res.error)
            }
            if (firstError == null) {
                _state.update {
                    it.copy(
                        isMutating = false,
                        statusMessage = strings.get(R.string.sessions_status_all_others_signed_out),
                        actionError = null,
                    )
                }
            } else {
                _state.update { current ->
                    current.copy(
                        paged = current.paged.copy(items = snapshot),
                        isMutating = false,
                        actionError = firstError,
                    )
                }
            }
        }
    }

    fun clearBanners() {
        _state.update { it.copy(statusMessage = null, actionError = null) }
    }
}
