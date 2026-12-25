package app.kurozora.core.feed.editing

/**
 * Undo and redo for the composer.
 *
 * Typing a word is one step, as in most editors: a space or line break starts a step that the
 * word typed after it joins, while a paste, a deletion or a formatting command is a step of its own.
 */
class EditHistory(private val limit: Int = DEFAULT_LIMIT) {

    private val undoStack = ArrayDeque<ComposerText>()
    private val redoStack = ArrayDeque<ComposerText>()
    private var isInTypingRun = false

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** Records that [before] became [after]; changes to the selection alone are not steps. */
    fun record(before: ComposerText, after: ComposerText) {
        if (before.text == after.text) return
        val typed = typedCharacter(before, after)
        val continuesRun = typed != null && !typed.isWhitespace() && isInTypingRun
        if (!continuesRun) {
            undoStack.addLast(before)
            if (undoStack.size > limit) undoStack.removeFirst()
        }
        isInTypingRun = typed != null
        redoStack.clear()
    }

    /** The text before the last step, or null when there is nothing to undo. */
    fun undo(current: ComposerText): ComposerText? {
        val previous = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(current)
        isInTypingRun = false
        return previous
    }

    fun redo(current: ComposerText): ComposerText? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(current)
        isInTypingRun = false
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        isInTypingRun = false
    }

    private companion object {
        const val DEFAULT_LIMIT = 100

        /** The one character typed at the caret, if that is all that changed. */
        fun typedCharacter(before: ComposerText, after: ComposerText): Char? {
            if (before.start != before.end || after.text.length != before.text.length + 1) return null
            val caret = before.start
            if (after.start != caret + 1 || after.end != caret + 1) return null
            val isInsertAtCaret = after.text.regionMatches(0, before.text, 0, caret) &&
                after.text.regionMatches(caret + 1, before.text, caret, before.text.length - caret)
            return if (isInsertAtCaret) after.text[caret] else null
        }
    }
}
