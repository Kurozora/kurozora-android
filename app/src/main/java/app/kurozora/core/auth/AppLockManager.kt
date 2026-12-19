package app.kurozora.core.auth

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.settings.SettingsManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pure-JVM testable App Lock state engine managing biometric/device-credential lock state
 * across cold launches and background-to-foreground transitions.
 */
class AppLockManager(
    private val settingsManager: SettingsManager,
    private val clockElapsedMs: () -> Long = { SystemClock.elapsedRealtime() },
) {
    private val _isLocked = MutableStateFlow(settingsManager.isAppLockEnabled())
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _isEnabled = MutableStateFlow(settingsManager.isAppLockEnabled())
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _timeoutSeconds = MutableStateFlow(settingsManager.getAppLockTimeoutSeconds())
    val timeoutSeconds: StateFlow<Int> = _timeoutSeconds.asStateFlow()

    private var lastBackgroundedAtMs: Long? = null

    fun onAppBackgrounded() {
        if (!settingsManager.isAppLockEnabled()) return
        lastBackgroundedAtMs = clockElapsedMs()
    }

    fun onAppForegrounded() {
        val enabled = settingsManager.isAppLockEnabled()
        _isEnabled.value = enabled
        if (!enabled) {
            _isLocked.value = false
            lastBackgroundedAtMs = null
            return
        }
        val bgAt = lastBackgroundedAtMs ?: return
        val elapsedMs = (clockElapsedMs() - bgAt).coerceAtLeast(0L)
        val timeoutMs = settingsManager.getAppLockTimeoutSeconds().toLong() * 1_000L
        if (elapsedMs >= timeoutMs) {
            _isLocked.value = true
        }
        lastBackgroundedAtMs = null
    }

    fun unlock() {
        _isLocked.value = false
        lastBackgroundedAtMs = null
    }

    fun setAppLockEnabled(enabled: Boolean) {
        settingsManager.setAppLockEnabled(enabled)
        _isEnabled.value = enabled
        if (!enabled) {
            _isLocked.value = false
            lastBackgroundedAtMs = null
        }
    }

    fun setTimeoutSeconds(seconds: Int) {
        settingsManager.setAppLockTimeoutSeconds(seconds)
        _timeoutSeconds.value = settingsManager.getAppLockTimeoutSeconds()
    }
}

/**
 * AndroidX BiometricPrompt wrapper supporting Strong/Weak Biometrics and Device Credential
 * (PIN / pattern / password) on API 26+.
 */
object BiometricPromptHelper {

    private fun supportedAuthenticators(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }

    fun canAuthenticate(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        return manager.canAuthenticate(supportedAuthenticators()) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit = {},
    ) {
        val activity = context.findFragmentActivity()
        if (activity == null) {
            onError("Biometric authentication is unavailable right now.")
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        onError(errString.toString())
                    }
                }
            },
        )
        val promptInfoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(supportedAuthenticators())

        AndroidAppIconManager.suppressNextBackgroundApply()
        runCatching {
            prompt.authenticate(promptInfoBuilder.build())
        }.onFailure { err ->
            onError(err.message ?: "Biometric authentication failed.")
        }
    }

    private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
        is FragmentActivity -> this
        is ContextWrapper -> baseContext.findFragmentActivity()
        else -> null
    }
}
