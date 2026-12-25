package app.kurozora.core.feed.poll

/**
 * A poll being written in the composer, with the kurozora.app composer's rules: four option
 * fields (the first two required), each at most [MAX_OPTION_LENGTH] characters, no option twice
 * (ignoring case), and a duration from [DURATIONS_MINUTES].
 */
data class PollDraft(
    val options: List<String> = List(OPTION_COUNT) { "" },
    val durationMinutes: Int = DEFAULT_DURATION_MINUTES,
) {
    init {
        require(options.size == OPTION_COUNT) { "A poll has $OPTION_COUNT option fields" }
        require(durationMinutes in DURATIONS_MINUTES) { "Unsupported poll duration: $durationMinutes" }
    }

    /** The options that will be sent: `<` and `>` removed, trimmed, empty ones left out. */
    val cleanOptions: List<String>
        get() = options.map { it.replace(angleBrackets, "").trim() }.filter { it.isNotEmpty() }

    val hasDuplicates: Boolean
        get() = cleanOptions.map { it.lowercase() }.toSet().size != cleanOptions.size

    val isValid: Boolean
        get() = cleanOptions.size >= MIN_OPTIONS && !hasDuplicates

    /** Sets option [index], cut to [MAX_OPTION_LENGTH] without splitting a surrogate pair. */
    fun withOption(index: Int, value: String): PollDraft =
        copy(options = options.toMutableList().also { it[index] = value.limitTo(MAX_OPTION_LENGTH) })

    fun withDuration(minutes: Int): PollDraft = copy(durationMinutes = minutes)

    companion object {
        const val OPTION_COUNT = 4
        const val MIN_OPTIONS = 2

        /** The web's `maxlength="25"`, which counts UTF-16 units. */
        const val MAX_OPTION_LENGTH = 25

        /** 1 hour, 6 hours, 12 hours, 1 day, 3 days and 7 days. */
        val DURATIONS_MINUTES: List<Int> = listOf(60, 360, 720, 1440, 4320, 10080)
        const val DEFAULT_DURATION_MINUTES = 1440

        private val angleBrackets = Regex("[<>]")

        private fun String.limitTo(length: Int): String {
            if (this.length <= length) return this
            val cut = if (Character.isHighSurrogate(this[length - 1])) length - 1 else length
            return substring(0, cut)
        }
    }
}
