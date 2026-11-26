package app.kurozora.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Observes Android connectivity via [ConnectivityManager], requiring both
 * `NET_CAPABILITY_INTERNET` and `NET_CAPABILITY_VALIDATED` (matching `kurozora-android`).
 */
class AndroidConnectivityObserver(context: Context) : ConnectivityObserver {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _status = MutableStateFlow(checkCurrentConnectivity())
    override val status: StateFlow<ConnectivityStatus> = _status.asStateFlow()

    private val _isMetered = MutableStateFlow(checkCurrentMetered())
    override val isMetered: StateFlow<Boolean> = _isMetered.asStateFlow()

    private var isRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = updateFromActiveNetwork()
        override fun onLost(network: Network) = updateFromActiveNetwork(excludedNetwork = network)
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            updateFromActiveNetwork()
        }
    }

    init {
        runCatching { register() }
    }

    fun register() {
        if (isRegistered) return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        connectivityManager.registerNetworkCallback(request, networkCallback)
        isRegistered = true
    }

    fun close() {
        if (isRegistered) {
            connectivityManager.unregisterNetworkCallback(networkCallback)
            isRegistered = false
        }
    }

    private fun updateFromActiveNetwork(excludedNetwork: Network? = null) {
        val snapshot = activeNetworkSnapshot(excludedNetwork = excludedNetwork)
        _status.value = connectivityStatusFrom(snapshot)
        _isMetered.value = snapshot?.isMetered ?: _isMetered.value
    }

    private fun activeNetworkSnapshot(excludedNetwork: Network? = null): NetworkCapabilitySnapshot? =
        runCatching {
            val active = connectivityManager.activeNetwork
            if (active == null || active == excludedNetwork) {
                null
            } else {
                connectivityManager.getNetworkCapabilities(active)?.toSnapshot()
            }
        }.getOrNull()

    private fun checkCurrentConnectivity(): ConnectivityStatus =
        connectivityStatusFrom(activeNetworkSnapshot())

    private fun checkCurrentMetered(): Boolean = activeNetworkSnapshot()?.isMetered ?: false
}

private fun NetworkCapabilities.toSnapshot(): NetworkCapabilitySnapshot =
    NetworkCapabilitySnapshot(
        hasInternet = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
        isValidated = hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
        isMetered = !hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
    )
