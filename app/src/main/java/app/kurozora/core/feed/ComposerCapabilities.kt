package app.kurozora.core.feed

/**
 * What the feed API accepts in a message besides text. `POST /v1/feed` takes only content,
 * parent, NSFW and spoiler today (kurozora-web `PostFeedRequest`), so images and polls are off
 * until the backend and SDK take them; the composer then refuses to post rather than drop them
 * silently. Catalog tags are text, so they still go out, without the `mentions` list that links
 * them, and the composer says so.
 */
data class ComposerCapabilities(val images: Boolean, val polls: Boolean, val mentions: Boolean = false) {
    companion object {
        val Current = ComposerCapabilities(images = false, polls = false, mentions = false)
    }
}
