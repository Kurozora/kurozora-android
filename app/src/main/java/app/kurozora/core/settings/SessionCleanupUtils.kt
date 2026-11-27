package app.kurozora.core.settings

import android.webkit.CookieManager
import android.webkit.WebStorage

/**
 * Security utilities for bearer token ID extraction and WebView session cleanup during
 * sign-out, account removal, and account deletion.
 */
object SessionCleanupUtils {

    /**
     * Extracts only the public token ID prefix (before `|`) from a Sanctum-style bearer token
     * (`"{tokenId}|{secret}"`) so raw token secrets are never passed into URL paths such as
     * `DELETE /v1/me/access-tokens/{tokenId}`.
     */
    fun extractAccessTokenId(rawToken: String): String =
        rawToken.substringBefore('|').trim()

    /**
     * Clears Android WebView cookies and HTML5 storage safely. Guarded with `runCatching`
     * so pure-JVM unit tests and devices without a WebView provider never throw.
     */
    fun clearWebViewSessionData() {
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies(null)
            cookieManager.flush()
        }
        runCatching {
            WebStorage.getInstance().deleteAllData()
        }
    }
}
