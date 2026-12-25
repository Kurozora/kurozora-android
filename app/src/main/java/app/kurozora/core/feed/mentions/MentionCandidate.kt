package app.kurozora.core.feed.mentions

import kotlinx.serialization.Serializable
import app.kurozora.core.feed.editing.ComposerText

/** What a mention points to, named as kurozora.app names it in the `mentions` list. */
@Serializable
enum class MentionType(val apiName: String) {
    User("User"),
    Anime("Anime"),
    Manga("Manga"),
    Game("Game"),
    Character("Character"),
    Person("Person"),
    Studio("Studio"),
}

/** A suggestion under the editor. [slug] is what goes into the text, as on the web. */
data class MentionCandidate(
    val type: MentionType,
    val id: String,
    val slug: String,
    val title: String,
    val imageUrl: String? = null,
)

/** A catalog item tagged in the text, kept for the API's `mentions` list. */
data class MentionRef(val type: MentionType, val id: String, val slug: String)

/** The kurozora.app composer's rules for putting a picked suggestion into the text. */
object MentionInsertion {

    private val catalogBrackets = listOf("[[" to "]]", "『" to "』", "《" to "》")

    /**
     * Replaces what was typed after the opener with `opener + slug + closer + " "`, as the web
     * does, and puts the caret after it. A closer the user had already typed is not doubled.
     */
    fun insert(value: ComposerText, trigger: MentionTrigger, candidate: MentionCandidate): ComposerText {
        val caret = value.end
        val start = trigger.queryStart.coerceIn(0, caret)
        var tail = value.text.substring(caret)
        if (trigger.closer.isNotEmpty() && tail.startsWith(trigger.closer)) tail = tail.removePrefix(trigger.closer)
        val token = "${trigger.opener}${candidate.slug}${trigger.closer} "
        if (tail.startsWith(" ")) tail = tail.substring(1)
        val text = value.text.substring(0, start) + token + tail
        val newCaret = start + token.length
        return ComposerText(text, newCaret, newCaret)
    }

    /** Adds [candidate] to [refs] once, for catalog tags only: users are found by their `@handle`. */
    fun remember(refs: List<MentionRef>, trigger: MentionTrigger, candidate: MentionCandidate): List<MentionRef> {
        if (trigger.kind != MentionTriggerKind.Catalog) return refs
        if (refs.any { it.type == candidate.type && it.id == candidate.id }) return refs
        return refs + MentionRef(candidate.type, candidate.id, candidate.slug)
    }

    /** The tags still in [text]; one deleted from the text is no longer sent. */
    fun active(refs: List<MentionRef>, text: String): List<MentionRef> = refs.filter { ref ->
        catalogBrackets.any { (opener, closer) -> text.contains("$opener${ref.slug}$closer") }
    }

    /**
     * One of each kind in turn, as the web lists them (an anime, a manga, a game…), so a query
     * that matches many anime still shows the other kinds.
     */
    fun interleave(groups: List<List<MentionCandidate>>, limit: Int): List<MentionCandidate> {
        val result = mutableListOf<MentionCandidate>()
        var index = 0
        while (result.size < limit && groups.any { index < it.size }) {
            groups.forEach { group -> group.getOrNull(index)?.let { if (result.size < limit) result += it } }
            index++
        }
        return result.distinctBy { it.type to it.id }
    }
}
