package app.kurozora.core.feed.gifs

/** A GIF the panel can show; [url] is what goes into the post, [previewUrl] what the grid loads. */
data class FeedGif(
    val url: String,
    val previewUrl: String,
    val description: String = "",
)

data class GifPage(val gifs: List<FeedGif>, val hasMore: Boolean)

/**
 * Where the GIF tab gets its GIFs. kurozora.app searches them on its server; the API does not
 * offer that yet, so the app ships [UnavailableGifSource] and the tab says so.
 */
interface GifSource {
    val isAvailable: Boolean

    suspend fun trending(page: Int): GifPage

    suspend fun search(query: String, page: Int): GifPage

    companion object {
        /** The category tiles kurozora.app shows, searched as words. */
        val categories: List<String> = listOf("wave", "hug", "pat", "kiss", "dance", "cry", "blush", "laugh")

        /** At most this many GIFs go into one post. */
        const val MAX_PER_POST = 4

        /** How long kurozora.app waits after the last key before it searches. */
        const val SEARCH_DEBOUNCE_MILLIS = 400L
    }
}

object UnavailableGifSource : GifSource {
    override val isAvailable: Boolean = false

    override suspend fun trending(page: Int): GifPage = GifPage(emptyList(), hasMore = false)

    override suspend fun search(query: String, page: Int): GifPage = GifPage(emptyList(), hasMore = false)
}
