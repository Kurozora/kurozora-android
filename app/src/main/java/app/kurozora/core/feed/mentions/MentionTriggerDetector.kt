package app.kurozora.core.feed.mentions

enum class MentionTriggerKind {
    /** `[[`, `『` or `《`: a catalog item (anime, manga, game, character, person, studio, song). */
    Catalog,

    /** `@`: a user. */
    User,

    /** `#`: a hashtag. */
    Hashtag,
}

/**
 * A mention being typed: [query] is what follows [opener] up to the caret, starting at
 * [queryStart] (the opener's offset). [closer] is added when a catalog item is picked.
 */
data class MentionTrigger(
    val kind: MentionTriggerKind,
    val opener: String,
    val closer: String,
    val queryStart: Int,
    val query: String,
)

/** Finds the mention being typed just before the caret, with the kurozora.app composer's rules. */
object MentionTriggerDetector {

    private val catalog = Regex("(\\[\\[|『|《)([\\p{L}\\p{N}\\-_ :;,'!?.]{1,100})\\z")
    private val user = Regex("(?<![\\p{L}\\p{N}._%+\\-])(@)([A-Za-z0-9\\-_]{1,30})\\z")
    private val hashtag = Regex("(#)([\\p{L}\\p{N}_]{1,100})\\z")

    private val closers = mapOf("[[" to "]]", "『" to "』", "《" to "》")

    fun detect(text: String, caret: Int): MentionTrigger? {
        val beforeCaret = text.substring(0, caret.coerceIn(0, text.length))
        val (kind, match) = catalog.find(beforeCaret)?.let { MentionTriggerKind.Catalog to it }
            ?: user.find(beforeCaret)?.let { MentionTriggerKind.User to it }
            ?: hashtag.find(beforeCaret)?.let { MentionTriggerKind.Hashtag to it }
            ?: return null
        val opener = match.groupValues[1]
        return MentionTrigger(
            kind = kind,
            opener = opener,
            closer = if (kind == MentionTriggerKind.Catalog) closers.getValue(opener) else "",
            queryStart = beforeCaret.length - match.value.length,
            query = match.groupValues[2],
        )
    }
}
