package app.kurozora.core.ml

import java.text.Normalizer
import java.util.Locale

/**
 * Validation outcome for 1–3 character profile avatar/banner monograms.
 */
sealed class MonogramValidationResult {
    /**
     * Valid monogram ready for preview and bitmap rendering.
     */
    data class Valid(val monogram: String) : MonogramValidationResult()

    /**
     * Rejected monogram with structured flags for localized UI feedback
     * (such as triggering a shake animation on profanity rejection).
     */
    data class Invalid(
        val reason: String,
        val isProfane: Boolean = false,
        val exceedsMaxLength: Boolean = false,
        val isEmpty: Boolean = false,
    ) : MonogramValidationResult()
}

/**
 * Dedicated 1–3 character Monogram profanity filter & Unicode grapheme/emoji validator.
 *
 * Scope: Used ONLY for profile avatar & banner Studio input — never applied to
 * feed messages, replies, or reviews.
 *
 * Uses Unicode NFKC + NFD diacritic stripping, confusable/homoglyph folding (e.g. `µ`/`μ` -> `U`),
 * and leet-speak folding (`0->O`, `1->I`, `3->E`, `4->A`, `5->S`, `7->T`, `8->B`, `@->A`, `$->S`,
 * `!->I`, `|->I`) while preserving legitimate everyday initials such as `KZ`, `OP`, `SR`, `A1`,
 * `JD`, `MK`, `JP`, `LU`, and `Z0`.
 */
object ProfanityFilter {

    const val MAX_MONOGRAM_LENGTH: Int = 3
    const val MAX_EMOJI_GRAPHEMES: Int = 2

    private const val ZWJ = 0x200D
    private const val VARIATION_SELECTOR_TEXT = 0xFE0E
    private const val VARIATION_SELECTOR_EMOJI = 0xFE0F
    private const val COMBINING_ENCLOSING_KEYCAP = 0x20E3

    private val DIACRITICS_REGEX = Regex("""\p{Mn}+""")
    private val NON_ASCII_LETTERS_REGEX = Regex("""[^A-Z]""")

    /**
     * Curated set of explicit, profane, and slur 2–3 letter monograms (post-normalization).
     * Carefully curated to avoid blocking common initials (`KZ`, `OP`, `SR`, `A1`, `JD`, `MK`,
     * `JP`, `LU`, `Z0`, etc.).
     */
    private val BLOCKED_NORMALIZED_MONOGRAMS: Set<String> = setOf(
        // 3-letter profanity, explicit, and slur abbreviations
        "ASS",
        "AZS",
        "FUK",
        "FCK",
        "FUC",
        "FUQ",
        "FUX",
        "PHK",
        "PHQ",
        "SHT",
        "SHZ",
        "CNT",
        "KNT",
        "BCH",
        "BTC",
        "DIK",
        "DCK",
        "COK",
        "CCK",
        "CUM",
        "KUM",
        "SEX",
        "SXX",
        "KKK",
        "NIG",
        "NGR",
        "FAG",
        "FGT",
        "TIT",
        "PIS",
        "PNS",
        "WTF",
        "STF",
        "HOE",
        "SLU",
        "SLT",
        "KYS",
        "VAG",
        "JIZ",
        "JZZ",
        "FAP",
        "XXX",
        "ANL",
        "TWT",
        "WHR",
        "PRN",
        "WKR",
        "SOB",
        "FML",
        "PUS",
        "DYK",
        "KKE",
        // Unmistakable 2-letter explicit abbreviations
        "BJ",
        "FU",
    )

    /**
     * Raw trimmed uppercase patterns blocked prior to letter-only stripping (e.g. numeric sexual slang).
     */
    private val BLOCKED_RAW_MONOGRAMS: Set<String> = setOf(
        "69",
    )

    /**
     * Normalizes [raw] into an ASCII uppercase string suitable for profanity matching:
     * 1. Unicode NFKC compatibility decomposition (fullwidth, mathematical styles, superscripts).
     * 2. NFD decomposition + combining diacritic stripping (`fúk` -> `fuk`).
     * 3. Homoglyph & leet-speak folding (`µ`/`μ` -> `U`, `0->O`, `1->I`, `3->E`, `4->A`, `5->S`,
     *    `7->T`, `8->B`, `@->A`, `$->S`, `!->I`, `|->I`).
     * 4. Uppercasing and stripping non-letter characters.
     */
    fun normalizeMonogram(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""

        val nfkc = Normalizer.normalize(trimmed, Normalizer.Form.NFKC)
        val noDiacritics = DIACRITICS_REGEX.replace(
            Normalizer.normalize(nfkc, Normalizer.Form.NFD),
            "",
        )

        val folded = buildString(noDiacritics.length) {
            for (ch in noDiacritics) {
                val mapped = foldChar(ch)
                if (mapped != null) {
                    append(mapped)
                }
            }
        }

        return NON_ASCII_LETTERS_REGEX.replace(folded.uppercase(Locale.ROOT), "")
    }

    /**
     * Returns `true` if [input] matches a blocked profane/slur/explicit monogram directly
     * or after NFKC + diacritic + homoglyph + leet-speak normalization.
     */
    fun isProfaneMonogram(input: String): Boolean {
        val trimmedUpper = input.trim().uppercase(Locale.ROOT)
        if (trimmedUpper.isEmpty()) return false

        if (trimmedUpper in BLOCKED_RAW_MONOGRAMS || trimmedUpper in BLOCKED_NORMALIZED_MONOGRAMS) {
            return true
        }

        val normalized = normalizeMonogram(input)
        if (normalized.isEmpty()) return false

        if (normalized in BLOCKED_NORMALIZED_MONOGRAMS) {
            return true
        }

        // Also inspect the truncated 3-char prefix so appending filler characters cannot bypass checks
        if (normalized.length > MAX_MONOGRAM_LENGTH) {
            val prefix = normalized.take(MAX_MONOGRAM_LENGTH)
            if (prefix in BLOCKED_NORMALIZED_MONOGRAMS) {
                return true
            }
        }

        return false
    }

    /**
     * Splits [text] into user-perceived Unicode extended grapheme clusters without breaking
     * ZWJ sequences (`\u200D`), variation selectors (`\uFE0F`), Fitzpatrick skin-tone modifiers
     * (`U+1F3FB..U+1F3FF`), keycap sequences (`\u20E3`), emoji tag sequences, or regional
     * indicator flag pairs (`U+1F1E6..U+1F1FF`).
     */
    fun extractGraphemes(text: String): List<String> {
        if (text.isEmpty()) return emptyList()

        val codePoints = ArrayList<Int>(text.length)
        var offset = 0
        while (offset < text.length) {
            val cp = Character.codePointAt(text, offset)
            codePoints.add(cp)
            offset += Character.charCount(cp)
        }

        val clusters = ArrayList<String>(codePoints.size)
        var i = 0
        while (i < codePoints.size) {
            val start = i
            val first = codePoints[i]
            i++

            if (first == 0x0D && i < codePoints.size && codePoints[i] == 0x0A) {
                i++
            } else if (isRegionalIndicator(first)) {
                if (i < codePoints.size && isRegionalIndicator(codePoints[i])) {
                    i++
                }
                while (i < codePoints.size && isClusterExtender(codePoints[i])) {
                    i++
                }
            } else {
                while (i < codePoints.size) {
                    val next = codePoints[i]
                    if (next == ZWJ) {
                        i++
                        if (i < codePoints.size) {
                            i++
                        }
                    } else if (isClusterExtender(next)) {
                        i++
                    } else {
                        break
                    }
                }
            }

            val builder = StringBuilder()
            for (j in start until i) {
                builder.appendCodePoint(codePoints[j])
            }
            clusters.add(builder.toString())
        }

        return clusters
    }

    /**
     * Counts user-perceived Unicode grapheme clusters in [text].
     */
    fun countGraphemes(text: String): Int = extractGraphemes(text).size

    /**
     * Returns at most the first [maxCount] Unicode grapheme clusters from [text] without
     * splitting compound emojis, flags, skin-tone modifiers, or combining diacritics.
     */
    fun takeGraphemes(text: String, maxCount: Int): String {
        if (text.isEmpty() || maxCount <= 0) return ""
        val graphemes = extractGraphemes(text)
        return if (graphemes.size <= maxCount) {
            text
        } else {
            graphemes.take(maxCount).joinToString("")
        }
    }

    /**
     * Truncates [raw] to at most [maxLength] Unicode grapheme clusters after trimming outer whitespace.
     */
    fun truncateToMaxMonogram(raw: String, maxLength: Int = MAX_MONOGRAM_LENGTH): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || maxLength <= 0) return ""
        return takeGraphemes(trimmed, maxLength)
    }

    /**
     * Validates that [text] is a non-blank emoji input containing 1–2 grapheme clusters where
     * every cluster represents a valid emoji glyph (rejecting plain ASCII letters, digits, or
     * text like `"FU"` or `"69"`).
     */
    fun isValidEmojiInput(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        val graphemes = extractGraphemes(trimmed)
        if (graphemes.isEmpty() || graphemes.size > MAX_EMOJI_GRAPHEMES) return false
        return graphemes.all { isEmojiGraphemeCluster(it) }
    }

    /**
     * Validates monogram text against non-empty, max 3 grapheme characters, and [isProfaneMonogram].
     */
    fun validateMonogramInput(raw: String): MonogramValidationResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return MonogramValidationResult.Invalid(
                reason = "Enter 1–3 characters for your monogram.",
                isEmpty = true,
            )
        }

        val graphemeCount = countGraphemes(trimmed)
        if (graphemeCount > MAX_MONOGRAM_LENGTH) {
            return MonogramValidationResult.Invalid(
                reason = "Monograms can be at most $MAX_MONOGRAM_LENGTH characters.",
                exceedsMaxLength = true,
            )
        }

        if (isProfaneMonogram(trimmed)) {
            return MonogramValidationResult.Invalid(
                reason = "This monogram isn't allowed. Please choose different initials.",
                isProfane = true,
            )
        }

        return MonogramValidationResult.Valid(trimmed.uppercase(Locale.ROOT))
    }

    private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

    private fun isSkinToneModifier(cp: Int): Boolean = cp in 0x1F3FB..0x1F3FF

    private fun isEmojiTagChar(cp: Int): Boolean = cp in 0xE0020..0xE007F

    private fun isClusterExtender(cp: Int): Boolean {
        if (cp == VARIATION_SELECTOR_EMOJI || cp == VARIATION_SELECTOR_TEXT || cp == COMBINING_ENCLOSING_KEYCAP) {
            return true
        }
        if (isSkinToneModifier(cp) || isEmojiTagChar(cp)) {
            return true
        }
        val type = Character.getType(cp)
        return type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt()
    }

    private fun isEmojiGraphemeCluster(cluster: String): Boolean {
        if (cluster.isEmpty()) return false
        var hasKeycap = false
        var hasEmojiPresentation = false
        var hasEmojiCodepoint = false
        var hasPlainAlphaNum = false
        var firstCp = -1

        var offset = 0
        while (offset < cluster.length) {
            val cp = Character.codePointAt(cluster, offset)
            if (firstCp == -1) firstCp = cp
            when {
                cp == COMBINING_ENCLOSING_KEYCAP -> hasKeycap = true
                cp == VARIATION_SELECTOR_EMOJI -> hasEmojiPresentation = true
                isEmojiCodepoint(cp) -> hasEmojiCodepoint = true
                cp in '0'.code..'9'.code || cp in 'A'.code..'Z'.code || cp in 'a'.code..'z'.code -> {
                    hasPlainAlphaNum = true
                }
            }
            offset += Character.charCount(cp)
        }

        if (hasKeycap) {
            return firstCp in '0'.code..'9'.code || firstCp == '#'.code || firstCp == '*'.code
        }
        if (hasPlainAlphaNum) return false
        if (hasEmojiCodepoint) return true
        return hasEmojiPresentation && firstCp > 0x7F && !Character.isWhitespace(firstCp)
    }

    private fun isEmojiCodepoint(cp: Int): Boolean = when (cp) {
        in 0x1F000..0x1FAFF -> true // Emoji pictographs, emoticons, flags, transport, supplemental, ext-A
        in 0x2600..0x27BF -> true // Misc Symbols & Dingbats (⚡, ✨, ⚔, ❄, ☀, ☁, ❤, ✌, ⛩, etc.)
        in 0x2300..0x23FF -> true // Misc Technical emoji (⌚, ⌛, ⏰, ⏳, etc.)
        in 0x2B05..0x2B55 -> true // Arrows, ⭐, ⭕, ⬛, ⬜
        in 0x2194..0x21AA -> true // Directional arrows
        in 0x25AA..0x25FE -> true // Geometric emoji squares/triangles
        0x00A9, 0x00AE, 0x203C, 0x2049, 0x2122, 0x2139, 0x2934, 0x2935, 0x3030, 0x303D, 0x3297, 0x3299 -> true
        else -> false
    }

    private fun foldChar(ch: Char): Char? = when (ch.lowercaseChar()) {
        // Leet-speak substitutions
        '0' -> 'O'
        '1', '!', '|' -> 'I'
        '3' -> 'E'
        '4', '@' -> 'A'
        '5', '$' -> 'S'
        '7' -> 'T'
        '8' -> 'B'
        // Micro sign & Greek / Cyrillic visual homoglyphs
        '\u00B5', '\u03BC', '\u03C5', '\u0443' -> 'U' // µ, μ, υ, у
        '\u03B1', '\u0430' -> 'A' // α, а
        '\u03B2', '\u0432' -> 'B' // β, в
        '\u0441' -> 'C' // с
        '\u03B5', '\u0435' -> 'E' // ε, е
        '\u03B9', '\u0456' -> 'I' // ι, і
        '\u03BA', '\u043A' -> 'K' // κ, к
        '\u03BF', '\u043E' -> 'O' // ο, о
        '\u03C1', '\u0440' -> 'P' // ρ, р
        '\u0455' -> 'S' // ѕ
        '\u03C4', '\u0442' -> 'T' // τ, т
        '\u03C7', '\u0445' -> 'X' // χ, х
        '\u043D' -> 'H' // н
        '\u043C' -> 'M' // м
        // Standard ASCII letters pass through
        in 'a'..'z' -> ch.uppercaseChar()
        else -> null
    }
}
