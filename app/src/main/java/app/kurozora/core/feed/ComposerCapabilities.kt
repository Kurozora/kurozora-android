package app.kurozora.core.feed

/**
 * What the feed API accepts in a message besides text. `POST /v1/feed` takes only content,
 * parent, NSFW and spoiler today (kurozora-web `PostFeedRequest`), so images and polls are off
 * until the backend and SDK take them; the composer then refuses to post rather than drop them
 * silently.
 */
data class ComposerCapabilities(val images: Boolean, val polls: Boolean) {
    companion object {
        val Current = ComposerCapabilities(images = false, polls = false)
    }
}
