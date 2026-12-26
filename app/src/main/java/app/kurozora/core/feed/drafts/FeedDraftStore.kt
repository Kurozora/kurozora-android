package app.kurozora.core.feed.drafts

import app.kurozora.core.feed.mentions.MentionRef
import app.kurozora.core.feed.mentions.MentionType
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** A catalog tag kept with a draft. */
@Serializable
data class DraftMention(val type: MentionType, val id: String, val slug: String) {
    fun toRef() = MentionRef(type, id, slug)

    companion object {
        fun of(ref: MentionRef) = DraftMention(ref.type, ref.id, ref.slug)
    }
}

/**
 * What a draft keeps: the text, flags, poll and catalog tags. Images are not kept, since the
 * Photo Picker's access to them ends with the process.
 */
@Serializable
data class FeedDraft(
    val text: String,
    val isNSFW: Boolean = false,
    val isSpoiler: Boolean = false,
    val pollOptions: List<String>? = null,
    val pollDurationMinutes: Int? = null,
    val mentions: List<DraftMention> = emptyList(),
    val savedAtMillis: Long = 0L,
) {
    val isEmpty: Boolean get() = text.isBlank() && pollOptions == null
}

/**
 * Where a draft lives, as on kurozora.app: one for new posts and one per message replied to.
 * Quotes get their own, so a reply's text never turns up in a quote. Edits keep no draft.
 */
object FeedDraftSlot {
    const val NEW_POST = "new"
    fun reply(messageId: String) = "reply:$messageId"
    fun quote(messageId: String) = "quote:$messageId"
}

/**
 * The composer's drafts for the active account, through [read] and [write], which the app scopes
 * per account. [scope] names that account, so a draft started under one is never saved under
 * another after a switch.
 */
class FeedDraftStore(
    private val read: () -> String?,
    private val write: (String?) -> Unit,
    val scope: () -> String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val limit: Int = DEFAULT_LIMIT,
) {
    private val serializer = MapSerializer(String.serializer(), FeedDraft.serializer())
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private var cachedRaw: String? = null
    private var cachedMap: Map<String, FeedDraft>? = null

    fun get(slot: String): FeedDraft? = all()[slot]?.takeUnless { it.isEmpty }

    /** Saves [draft], or removes the slot when it is empty; keeps the newest [limit] drafts. */
    fun save(slot: String, draft: FeedDraft) {
        if (draft.isEmpty) return remove(slot)
        val updated = (all() - slot + (slot to draft.copy(savedAtMillis = clock())))
            .entries
            .sortedByDescending { it.value.savedAtMillis }
            .take(limit)
            .associate { it.key to it.value }
        store(updated)
    }

    fun remove(slot: String) {
        val current = all()
        if (slot in current) store(current - slot)
    }

    private fun all(): Map<String, FeedDraft> {
        val raw = read()
        synchronized(lock) {
            if (raw == cachedRaw && cachedMap != null) return cachedMap.orEmpty()
            val parsed = if (raw == null) {
                emptyMap()
            } else {
                runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyMap())
            }
            cachedRaw = raw
            cachedMap = parsed
            return parsed
        }
    }

    private fun store(drafts: Map<String, FeedDraft>) {
        val encoded = if (drafts.isEmpty()) null else json.encodeToString(serializer, drafts)
        synchronized(lock) {
            cachedRaw = encoded
            cachedMap = drafts
        }
        write(encoded)
    }

    companion object {
        const val DEFAULT_LIMIT = 20
    }
}
