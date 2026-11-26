package app.kurozora.core.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface ConnectivityStatus {
    data object Online : ConnectivityStatus
    data object Offline : ConnectivityStatus
}

/**
 * Platform-agnostic snapshot of active network capabilities (matching `kurozora-android`).
 */
data class NetworkCapabilitySnapshot(
    val hasInternet: Boolean,
    val isValidated: Boolean,
    val isMetered: Boolean,
) {
    val isOnline: Boolean get() = hasInternet && isValidated
}

fun connectivityStatusFrom(snapshot: NetworkCapabilitySnapshot?): ConnectivityStatus =
    if (snapshot?.isOnline == true) ConnectivityStatus.Online else ConnectivityStatus.Offline

interface ConnectivityObserver {
    val status: StateFlow<ConnectivityStatus>
    val isMetered: StateFlow<Boolean>
}

/**
 * Always-online observer used in JVM unit tests and offline mock mode previews.
 */
class StaticConnectivityObserver(
    initialStatus: ConnectivityStatus = ConnectivityStatus.Online,
    initialMetered: Boolean = false,
) : ConnectivityObserver {
    private val _status = MutableStateFlow(initialStatus)
    override val status: StateFlow<ConnectivityStatus> = _status.asStateFlow()

    private val _isMetered = MutableStateFlow(initialMetered)
    override val isMetered: StateFlow<Boolean> = _isMetered.asStateFlow()

    fun setStatus(newStatus: ConnectivityStatus) {
        _status.value = newStatus
    }
}
