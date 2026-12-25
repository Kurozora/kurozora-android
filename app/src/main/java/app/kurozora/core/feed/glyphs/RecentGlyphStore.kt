package app.kurozora.core.feed.glyphs

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * What the user picked last in the expression panel, newest first: an emoji as itself, a sticker
 * or custom emoji as its `:token:`. It is saved per account through [read] and [write].
 */
class RecentGlyphStore(
    private val read: () -> String?,
    private val write: (String) -> Unit,
    private val limit: Int = DEFAULT_LIMIT,
) {
    private val serializer = ListSerializer(String.serializer())

    fun recent(): List<String> {
        val raw = read() ?: return emptyList()
        return runCatching { Json.decodeFromString(serializer, raw) }
            .getOrDefault(emptyList())
            .filter { it.isNotBlank() }
            .distinct()
            .take(limit)
    }

    /** Moves [entry] to the front, dropping the oldest past the limit, and returns the new list. */
    fun record(entry: String): List<String> {
        if (entry.isBlank()) return recent()
        val updated = (listOf(entry) + recent().filterNot { it == entry }).take(limit)
        write(Json.encodeToString(serializer, updated))
        return updated
    }

    companion object {
        const val DEFAULT_LIMIT = 24

        /** True for a `:token:` entry, false for an emoji typed as itself. */
        fun isGlyphToken(entry: String): Boolean =
            entry.length > 2 && entry.startsWith(':') && entry.endsWith(':')
    }
}
