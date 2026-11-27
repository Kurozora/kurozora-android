package app.kurozora.core.config

import app.kurozora.ui.BuildConfig
import kurozorakit.core.KurozoraApi

/**
 * Centralized runtime configuration for `KurozoraKit`.
 *
 * - By default (`KUROZORA_API_KEY` empty or `KUROZORA_USE_MOCK=true`), runs on
 *   `kurozorakit-android`'s built-in stateful offline mock engine.
 * - When `KUROZORA_API_KEY` is provided and `KUROZORA_USE_MOCK=false`, connects to
 *   live `https://api.kurozora.app/v1` using the registered [UserAgent] bundle identifier.
 */
data class AppConfig(
    val apiEndpoint: String = KurozoraApi.V1.baseUrl,
    val apiKey: String = BuildConfig.KUROZORA_API_KEY,
    val useMockKit: Boolean = BuildConfig.USE_MOCK_KIT || BuildConfig.KUROZORA_API_KEY.isBlank(),
    val appName: String = "Kurozora",
    val appVersion: String = BuildConfig.VERSION_NAME,
    val appId: String = BuildConfig.KUROZORA_API_APP_ID.ifBlank { BuildConfig.APPLICATION_ID },
)
