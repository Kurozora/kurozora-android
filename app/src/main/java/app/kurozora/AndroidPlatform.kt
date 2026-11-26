package app.kurozora

import android.os.Build
import kurozorakit.api.Platform

/**
 * Android [Platform] implementation required by `KurozoraKit.Builder.platform(...)`
 * when running against the live Kurozora API.
 */
class AndroidPlatform : Platform {
    override val platform: String = "Android"
    override val platformVersion: String = Build.VERSION.RELEASE ?: "Unknown"
    override val deviceVendor: String = Build.MANUFACTURER ?: "Unknown"
    override val deviceModel: String = Build.MODEL ?: "Unknown"
}
