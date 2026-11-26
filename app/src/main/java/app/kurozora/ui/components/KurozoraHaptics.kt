package app.kurozora.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Centralized semantic Android haptics helper respecting [LocalHapticsEnabled] (`SettingsManager.PREF_HAPTICS`).
 *
 * Uses native [View.performHapticFeedback] constants with API 30+ (`R`) graceful fallbacks:
 * - [tap]: subtle crisp tick ([HapticFeedbackConstants.CLOCK_TICK]) for tab switches, chips, star steps
 * - [confirm]: positive confirmation ([HapticFeedbackConstants.CONFIRM] on API 30+, else [HapticFeedbackConstants.VIRTUAL_KEY])
 * - [reject]: destructive/negative feedback ([HapticFeedbackConstants.REJECT] on API 30+, else [HapticFeedbackConstants.LONG_PRESS])
 */
@Immutable
class KurozoraHaptics(
    private val view: View?,
    val enabled: Boolean,
) {
    fun tap() {
        perform(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun confirm() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        perform(constant)
    }

    fun reject() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        perform(constant)
    }

    private fun perform(feedbackConstant: Int) {
        if (!enabled) return
        view?.performHapticFeedback(feedbackConstant)
    }
}

@Composable
fun rememberKurozoraHaptics(): KurozoraHaptics {
    val view = LocalView.current
    val enabled = LocalHapticsEnabled.current
    return remember(view, enabled) { KurozoraHaptics(view = view, enabled = enabled) }
}
