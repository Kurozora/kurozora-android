package app.kurozora.core.media

/**
 * Play-Store-compliant user preference controlling what happens when tapping Play on a song.
 */
enum class MusicPlaybackMode(val key: String) {
    /** Stream zero-auth 30-second previews from Apple Music / Deezer inside the app. */
    IN_APP_PREVIEW("in_app_preview"),

    /** Open the expanded player in visible 16:9 YouTube IFrame Video mode with synced lyrics. */
    IN_APP_YOUTUBE_VIDEO("in_app_youtube_video"),

    /** Open the full track directly in the user's preferred streaming service app. */
    OPEN_PREFERRED_SERVICE("open_preferred_service");

    companion object {
        fun fromKey(key: String?): MusicPlaybackMode {
            val clean = key?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull {
                it.key == clean || it.name.equals(clean, ignoreCase = true)
            } ?: IN_APP_PREVIEW
        }
    }
}

/**
 * Supported official music streaming services for full-song handoff links.
 */
enum class MusicStreamingService(
    val key: String,
    val displayName: String,
) {
    AUTO("auto", "Auto"),
    APPLE_MUSIC("apple_music", "Apple Music"),
    SPOTIFY("spotify", "Spotify"),
    YOUTUBE_MUSIC("youtube_music", "YouTube Music"),
    YOUTUBE("youtube", "YouTube"),
    DEEZER("deezer", "Deezer"),
    AMAZON_MUSIC("amazon_music", "Amazon Music");

    companion object {
        val ConcreteServices: List<MusicStreamingService> = listOf(
            APPLE_MUSIC,
            SPOTIFY,
            YOUTUBE_MUSIC,
            YOUTUBE,
            DEEZER,
            AMAZON_MUSIC,
        )

        fun fromKey(key: String?): MusicStreamingService {
            val clean = key?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull {
                it.key == clean ||
                    it.displayName.equals(clean, ignoreCase = true) ||
                    it.name.equals(clean, ignoreCase = true)
            } ?: AUTO
        }
    }
}

/**
 * Priority order used by [SongPreviewResolver] when resolving zero-auth 30s audio previews.
 */
enum class MusicPreviewSource(val key: String) {
    AUTO("auto"),
    APPLE_MUSIC("apple_music"),
    DEEZER("deezer");

    companion object {
        fun fromKey(key: String?): MusicPreviewSource {
            val clean = key?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull {
                it.key == clean || it.name.equals(clean, ignoreCase = true)
            } ?: AUTO
        }
    }
}
