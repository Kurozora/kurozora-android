package app.kurozora.core.feed.media

/**
 * An image picked for a post. [uri] is the content URI the Photo Picker granted; [altText]
 * describes it for people who cannot see it.
 */
data class ComposerMedia(
    val uri: String,
    val mimeType: String? = null,
    val altText: String = "",
) {
    val isGif: Boolean get() = mimeType.equals("image/gif", ignoreCase = true)
    val hasAltText: Boolean get() = altText.isNotBlank()
}

/** What adding picked images did: the new list and how many did not fit. */
data class MediaAddResult(val media: List<ComposerMedia>, val dropped: Int)

object ComposerMediaRules {
    /** kurozora.app allows four attachments, as X does. */
    const val MAX_ATTACHMENTS = 4

    /** As long as X allows for an image description. */
    const val MAX_ALT_TEXT_LENGTH = 1000

    /**
     * Appends [incoming] after [current], skipping what is already attached, and keeps the first
     * [MAX_ATTACHMENTS]; [MediaAddResult.dropped] counts the new ones left out for lack of room.
     */
    fun add(current: List<ComposerMedia>, incoming: List<ComposerMedia>): MediaAddResult {
        val known = current.mapTo(mutableSetOf()) { it.uri }
        val fresh = incoming.filter { it.uri.isNotBlank() && known.add(it.uri) }
        val room = (MAX_ATTACHMENTS - current.size).coerceAtLeast(0)
        return MediaAddResult(current + fresh.take(room), dropped = (fresh.size - room).coerceAtLeast(0))
    }

    fun remove(current: List<ComposerMedia>, uri: String): List<ComposerMedia> = current.filterNot { it.uri == uri }

    /** Sets the description of [uri], trimmed and cut to [MAX_ALT_TEXT_LENGTH]. */
    fun withAltText(current: List<ComposerMedia>, uri: String, altText: String): List<ComposerMedia> {
        val clean = altText.trim().take(MAX_ALT_TEXT_LENGTH)
        return current.map { if (it.uri == uri) it.copy(altText = clean) else it }
    }
}

/**
 * What the feed API accepts in a message besides text. `POST /v1/feed` takes only content,
 * parent, NSFW and spoiler today (kurozora-web `PostFeedRequest`), so images are off until the
 * backend and SDK take them; the composer then refuses to post rather than drop them silently.
 */
data class ComposerCapabilities(val images: Boolean) {
    companion object {
        val Current = ComposerCapabilities(images = false)
    }
}
