package app.kurozora.core.auth

/**
 * Identity re-authentication methods supported on Android when confirming sensitive
 * account operations (`ConfirmsIdentity` on Kurozora API v1).
 */
enum class IdentityConfirmationMethod(val wireValue: String) {
    PASSKEY("passkey"),
    PASSWORD("password");

    companion object {
        fun fromWireValue(value: String?): IdentityConfirmationMethod? =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) }

        /**
         * Returns available confirmation methods in priority order (`PASSKEY` first if enabled
         * on the account and supported by the device, always falling back to `PASSWORD`).
         */
        fun available(
            passkeyIsEnabled: Boolean,
            deviceSupportsPasskeys: Boolean,
        ): List<IdentityConfirmationMethod> = buildList {
            if (passkeyIsEnabled && deviceSupportsPasskeys) {
                add(PASSKEY)
            }
            add(PASSWORD)
        }

        /**
         * Resolves the initial method to present, preferring the user's last confirmed method
         * if it is still available.
         */
        fun resolveInitial(
            available: List<IdentityConfirmationMethod>,
            lastSavedWireValue: String?,
        ): IdentityConfirmationMethod {
            val saved = fromWireValue(lastSavedWireValue)
            return if (saved != null && saved in available) {
                saved
            } else {
                available.firstOrNull() ?: PASSWORD
            }
        }
    }
}
