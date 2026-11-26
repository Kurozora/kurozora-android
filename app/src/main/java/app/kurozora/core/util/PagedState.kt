package app.kurozora.core.util

/**
 * Shared cursor-based pagination state supporting both direct-object lists ([items])
 * and identity-hydrating lists ([ids]).
 *
 * Guarantees:
 * - [appendItems] never wipes Page 1 and deduplicates by stable key while preserving page order.
 * - [appendIds] deduplicates identity IDs so Compose Lazy keys remain unique across pages.
 * - [canLoadMore] guards concurrent pagination requests cleanly.
 */
data class PagedState<T>(
    val items: List<T> = emptyList(),
    val ids: List<String> = emptyList(),
    val nextUrl: String? = null,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val loadMoreError: String? = null,
    val isOffline: Boolean = false,
) {
    /** Backward-compatible alias for [nextUrl]. */
    val next: String? get() = nextUrl

    /** True when the server returned a non-blank cursor for a subsequent page. */
    val hasMore: Boolean get() = !nextUrl.isNullOrBlank()

    /** True when a new `loadMore()` request is safe to dispatch. */
    val canLoadMore: Boolean get() = hasMore && !isLoading && !isLoadingMore

    val totalCount: Int get() = if (ids.isNotEmpty()) ids.size else items.size

    fun startInitialLoad(clearExisting: Boolean = false): PagedState<T> = copy(
        items = if (clearExisting) emptyList() else items,
        ids = if (clearExisting) emptyList() else ids,
        nextUrl = if (clearExisting) null else nextUrl,
        isLoading = true,
        isLoadingMore = false,
        error = null,
        loadMoreError = null,
        isOffline = false,
    )

    fun startLoadMore(): PagedState<T> = copy(
        isLoadingMore = true,
        loadMoreError = null,
    )

    fun replaceItems(
        newItems: List<T>,
        newNext: String?,
        keySelector: (T) -> String,
    ): PagedState<T> {
        val deduplicated = LinkedHashMap<String, T>(newItems.size)
        newItems.forEach { item ->
            val key = keySelector(item)
            if (key.isNotBlank()) deduplicated[key] = item
        }
        return copy(
            items = deduplicated.values.toList(),
            nextUrl = newNext.normalizeNextCursor(),
            isLoading = false,
            isLoadingMore = false,
            error = null,
            loadMoreError = null,
            isOffline = false,
        )
    }

    fun appendItems(
        newItems: List<T>,
        newNext: String?,
        keySelector: (T) -> String,
    ): PagedState<T> {
        val merged = LinkedHashMap<String, T>(items.size + newItems.size)
        items.forEach { item ->
            val key = keySelector(item)
            if (key.isNotBlank()) merged[key] = item
        }
        newItems.forEach { item ->
            val key = keySelector(item)
            if (key.isNotBlank() && !merged.containsKey(key)) {
                merged[key] = item
            }
        }
        return copy(
            items = merged.values.toList(),
            nextUrl = newNext.normalizeNextCursor(),
            isLoading = false,
            isLoadingMore = false,
            error = null,
            loadMoreError = null,
            isOffline = false,
        )
    }

    fun replaceIds(
        newIds: List<String>,
        newNext: String?,
    ): PagedState<T> = copy(
        ids = newIds.filter { it.isNotBlank() }.distinct(),
        nextUrl = newNext.normalizeNextCursor(),
        isLoading = false,
        isLoadingMore = false,
        error = null,
        loadMoreError = null,
        isOffline = false,
    )

    fun appendIds(
        newIds: List<String>,
        newNext: String?,
    ): PagedState<T> {
        val seen = LinkedHashSet<String>(ids.size + newIds.size)
        seen.addAll(ids)
        newIds.forEach { id ->
            if (id.isNotBlank()) seen.add(id)
        }
        return copy(
            ids = seen.toList(),
            nextUrl = newNext.normalizeNextCursor(),
            isLoading = false,
            isLoadingMore = false,
            error = null,
            loadMoreError = null,
            isOffline = false,
        )
    }

    fun withInitialError(message: String, offline: Boolean = false): PagedState<T> = copy(
        isLoading = false,
        isLoadingMore = false,
        error = message,
        isOffline = offline,
    )

    fun withLoadMoreError(message: String, offline: Boolean = false): PagedState<T> = copy(
        isLoadingMore = false,
        loadMoreError = message,
        isOffline = offline,
    )
}

fun String?.normalizeNextCursor(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
