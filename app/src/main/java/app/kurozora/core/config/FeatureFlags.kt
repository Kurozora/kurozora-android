package app.kurozora.core.config

import app.kurozora.ui.BuildConfig

/**
 * Features that are built but not yet shipped. Each flag says when it turns on for everyone.
 */
object FeatureFlags {

    /**
     * The full-screen feed composer opened from a floating button (docs/feed-composer-plan.md).
     * On in debug builds only, until feed messages render the web's markdown (phase 9).
     */
    val feedComposerV2: Boolean = BuildConfig.DEBUG
}
