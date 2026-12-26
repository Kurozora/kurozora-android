package app.kurozora.core.feed.contracts

/**
 * Pure-JVM route parser for all `/feed` destinations so static sub-routes like `/feed/bookmarks`
 * and `/feed/{id}/activity` are matched before `/feed/{id}`.
 */
sealed interface FeedRoute {
    data class Timeline(val initialTabKey: String?) : FeedRoute
    data object Bookmarks : FeedRoute
    data class Thread(val messageId: String) : FeedRoute
    data class Activity(
        val messageId: String,
        val initialTab: FeedActivityTab = FeedActivityTab.QUOTES,
        val initialSort: FeedActivitySort = FeedActivitySort.RECENT,
    ) : FeedRoute

    companion object {
        const val TAB_FOR_YOU = "for-you"
        const val TAB_FOLLOWING = "following"

        fun parse(segments: List<String>, queryParams: Map<String, String> = emptyMap()): FeedRoute? {
            if (segments.isEmpty() || !segments[0].equals("feed", ignoreCase = true)) return null
            val second = segments.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            val third = segments.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }
            return when {
                second == null -> Timeline(initialTabKey = normalizeTabKey(queryParams["tab"]))
                second.equals("bookmarks", ignoreCase = true) && third == null -> Bookmarks
                third != null && third.equals("activity", ignoreCase = true) -> Activity(
                    messageId = second,
                    initialTab = FeedActivityTab.fromQuery(queryParams["tab"]),
                    initialSort = FeedActivitySort.fromQuery(queryParams["sort"]),
                )
                else -> Thread(messageId = second)
            }
        }

        private fun normalizeTabKey(raw: String?): String? = when (raw?.trim()?.lowercase()) {
            "following", "home" -> TAB_FOLLOWING
            "for-you", "foryou", "explore" -> TAB_FOR_YOU
            else -> null
        }
    }
}
