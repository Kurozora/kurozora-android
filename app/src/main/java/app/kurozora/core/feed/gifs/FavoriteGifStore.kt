package app.kurozora.core.feed.gifs

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * The GIFs the user starred, newest first, as Discord keeps them: from the composer's GIF panel
 * or from a GIF in the feed. They are saved per account through [read] and [write], so they work
 * whether or not the app can search GIFs.
 */
class FavoriteGifStore(
    private val read: () -> String?,
    private val write: (String) -> Unit,
    private val limit: Int = DEFAULT_LIMIT,
) {
    @Serializable
    private data class Stored(val url: String, val previewUrl: String, val description: String = "")

    private val serializer = ListSerializer(Stored.serializer())
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private var cachedRaw: String? = null
    private var cachedList: List<FeedGif>? = null
    private val _version = MutableStateFlow(0)

    /** Changes whenever a GIF is starred or unstarred, so a screen showing a star can redraw. */
    val version: StateFlow<Int> = _version.asStateFlow()

    fun favorites(): List<FeedGif> {
        val raw = read()
        synchronized(lock) {
            if (raw == cachedRaw && cachedList != null) return cachedList.orEmpty()
            val parsed = if (raw == null) {
                emptyList()
            } else {
                runCatching { json.decodeFromString(serializer, raw) }
                    .getOrDefault(emptyList())
                    .filter { it.url.isNotBlank() }
                    .distinctBy { it.url }
                    .map { FeedGif(it.url, it.previewUrl.ifBlank { it.url }, it.description) }
            }
            cachedRaw = raw
            cachedList = parsed
            return parsed
        }
    }

    fun isFavorite(url: String): Boolean = favorites().any { it.url == url }

    /** Stars [gif], or unstars it when it is starred, and returns the new list. */
    fun toggle(gif: FeedGif): List<FeedGif> {
        val current = favorites()
        val updated = if (current.any { it.url == gif.url }) {
            current.filterNot { it.url == gif.url }
        } else {
            (listOf(gif) + current).take(limit)
        }
        val encoded = json.encodeToString(serializer, updated.map { Stored(it.url, it.previewUrl, it.description) })
        synchronized(lock) {
            cachedRaw = encoded
            cachedList = updated
        }
        write(encoded)
        _version.value++
        return updated
    }

    companion object {
        const val DEFAULT_LIMIT = 100
    }
}
