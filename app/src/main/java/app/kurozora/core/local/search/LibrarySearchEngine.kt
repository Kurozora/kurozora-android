package app.kurozora.core.local.search

import app.kurozora.core.local.db.LibraryJoinedItem
import app.kurozora.core.local.db.LocalTrackableEntity
import kurozorakit.data.enums.KKLibrary
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/**
 * Pure-JVM offline search, fuzzy ranking, and local sorting engine over [LibraryJoinedItem].
 *
 * Performs Unicode NFKD normalization (stripping combining marks so `"Pokémon"` matches `"pokemon"`),
 * field-weighted multi-token matching (`title` 4 > `sortTitle` 3 > `tagline` 2 > `genres` 1 / `studioName` 1),
 * and Damerau-Levenshtein typo tolerance without any first-character gate (so `"anruto"` matches `"Naruto"`).
 */
object LibrarySearchEngine {

    private const val WEIGHT_TITLE = 4
    private const val WEIGHT_SORT_TITLE = 3
    private const val WEIGHT_TAGLINE = 2
    private const val WEIGHT_GENRES = 1
    private const val WEIGHT_STUDIO = 1

    private const val SCORE_EXACT = 300
    private const val SCORE_PREFIX = 200
    private const val SCORE_CONTAINS = 150
    private const val SCORE_FUZZY_DIST_1 = 90
    private const val SCORE_FUZZY_DIST_2 = 50

    private val combiningMarksRegex = Regex("\\p{Mn}+")
    private val nonWordRegex = Regex("[^\\p{L}\\p{Nd}]+")

    /**
     * Normalizes a string using Unicode NFKD decomposition, strips combining diacritical marks,
     * lowercases with [Locale.ROOT], and collapses punctuation/whitespace into single spaces.
     */
    fun normalize(input: String): String {
        if (input.isBlank()) return ""
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFKD)
        val withoutMarks = combiningMarksRegex.replace(decomposed, "")
        val lower = withoutMarks.lowercase(Locale.ROOT)
        return nonWordRegex.replace(lower, " ").trim()
    }

    /**
     * Tokenizes normalized text into non-empty alphanumeric word tokens.
     */
    fun tokenize(input: String): List<String> {
        val normalized = normalize(input)
        if (normalized.isEmpty()) return emptyList()
        return normalized.split(' ').filter { it.isNotEmpty() }
    }

    /**
     * Computes Optimal String Alignment / Damerau-Levenshtein edit distance (insert, delete,
     * substitute, and adjacent character transposition each cost 1).
     *
     * Returns a value greater than [maxDistance] early when no alignment can fit within [maxDistance].
     */
    fun damerauLevenshteinDistance(
        a: String,
        b: String,
        maxDistance: Int = Int.MAX_VALUE,
    ): Int {
        if (a == b) return 0
        val m = a.length
        val n = b.length
        if (m == 0) return n
        if (n == 0) return m
        if (abs(m - n) > maxDistance) return maxDistance + 1

        val d = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) d[i][0] = i
        for (j in 0..n) d[0][j] = j

        for (i in 1..m) {
            var rowMin = Int.MAX_VALUE
            val aChar = a[i - 1]
            for (j in 1..n) {
                val cost = if (aChar == b[j - 1]) 0 else 1
                var best = minOf(
                    d[i - 1][j] + 1,
                    d[i][j - 1] + 1,
                    d[i - 1][j - 1] + cost,
                )
                if (i > 1 && j > 1 && aChar == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = minOf(best, d[i - 2][j - 2] + 1)
                }
                d[i][j] = best
                if (best < rowMin) rowMin = best
            }
            if (rowMin > maxDistance) return maxDistance + 1
        }
        return d[m][n]
    }

    /**
     * Searches and ranks [items] against [query]. Returns items sorted by relevance score descending
     * (tie-breaking by normalized `sortTitle` ascending, then `trackableId` ascending).
     */
    fun search(
        items: List<LibraryJoinedItem>,
        query: String,
    ): List<LibraryJoinedItem> {
        val normalizedQuery = normalize(query)
        if (normalizedQuery.isEmpty()) return items
        val queryTokens = normalizedQuery.split(' ').filter { it.isNotEmpty() }
        if (queryTokens.isEmpty()) return items

        return items
            .mapNotNull { item ->
                val score = scoreItem(item, normalizedQuery, queryTokens)
                if (score > 0) item to score else null
            }
            .sortedWith(
                compareByDescending<Pair<LibraryJoinedItem, Int>> { it.second }
                    .thenBy { effectiveSortTitle(it.first) }
                    .thenBy { it.first.entry.trackableId }
            )
            .map { it.first }
    }

    /**
     * Sorts [items] locally according to [sortType] and [sortOption], matching Kurozora's
     * server-side sort semantics and using article-stripped `sortTitle` for alphabetical order.
     */
    fun sortItems(
        items: List<LibraryJoinedItem>,
        sortType: KKLibrary.SortType,
        sortOption: KKLibrary.Option,
    ): List<LibraryJoinedItem> {
        if (items.size <= 1) return items
        return when (sortType) {
            KKLibrary.SortType.NONE -> items.sortedWith(
                compareByDescending<LibraryJoinedItem> { it.entry.updatedAtEpoch }
                    .thenBy { effectiveSortTitle(it) }
                    .thenBy { it.entry.trackableId }
            )

            KKLibrary.SortType.ALPHABETICALLY -> {
                val descending = sortOption == KKLibrary.Option.DESCENDING
                val comparator = if (descending) {
                    compareByDescending<LibraryJoinedItem> { effectiveSortTitle(it) }
                        .thenBy { it.entry.trackableId }
                } else {
                    compareBy<LibraryJoinedItem> { effectiveSortTitle(it) }
                        .thenBy { it.entry.trackableId }
                }
                items.sortedWith(comparator)
            }

            KKLibrary.SortType.POPULARITY -> {
                // Lower popularityRank (#1, #2, ...) = MORE popular; unranked (null / <= 0) always last.
                val leastPopularFirst = sortOption == KKLibrary.Option.LEAST ||
                    sortOption == KKLibrary.Option.DESCENDING
                items.sortedWith(
                    compareBy<LibraryJoinedItem> {
                        val rank = it.trackable?.popularityRank
                        if (rank == null || rank <= 0) 1 else 0
                    }.thenComparator { a, b ->
                        val ra = a.trackable?.popularityRank?.takeIf { it > 0 }
                        val rb = b.trackable?.popularityRank?.takeIf { it > 0 }
                        when {
                            ra == null && rb == null -> 0
                            ra == null -> 1
                            rb == null -> -1
                            leastPopularFirst -> rb.compareTo(ra)
                            else -> ra.compareTo(rb)
                        }
                    }
                        .thenBy { effectiveSortTitle(it) }
                        .thenBy { it.entry.trackableId }
                )
            }

            KKLibrary.SortType.DATE -> {
                val oldestFirst = sortOption == KKLibrary.Option.OLDEST ||
                    sortOption == KKLibrary.Option.ASCENDING
                items.sortedWith(
                    compareBy<LibraryJoinedItem> {
                        if (effectiveDateEpoch(it) == null) 1 else 0
                    }.thenComparator { a, b ->
                        val da = effectiveDateEpoch(a)
                        val db = effectiveDateEpoch(b)
                        when {
                            da == null && db == null -> 0
                            da == null -> 1
                            db == null -> -1
                            oldestFirst -> da.compareTo(db)
                            else -> db.compareTo(da)
                        }
                    }
                        .thenBy { effectiveSortTitle(it) }
                        .thenBy { it.entry.trackableId }
                )
            }

            KKLibrary.SortType.RATING -> {
                val worstFirst = sortOption == KKLibrary.Option.WORST ||
                    sortOption == KKLibrary.Option.ASCENDING
                items.sortedWith(
                    compareBy<LibraryJoinedItem> {
                        val r = it.trackable?.publicRating
                        if (r == null || r <= 0.0) 1 else 0
                    }.thenComparator { a, b ->
                        val ra = a.trackable?.publicRating?.takeIf { it > 0.0 }
                        val rb = b.trackable?.publicRating?.takeIf { it > 0.0 }
                        when {
                            ra == null && rb == null -> 0
                            ra == null -> 1
                            rb == null -> -1
                            worstFirst -> ra.compareTo(rb)
                            else -> rb.compareTo(ra)
                        }
                    }
                        .thenBy { effectiveSortTitle(it) }
                        .thenBy { it.entry.trackableId }
                )
            }

            KKLibrary.SortType.MYRATING -> {
                val worstFirst = sortOption == KKLibrary.Option.WORST ||
                    sortOption == KKLibrary.Option.ASCENDING
                items.sortedWith(
                    compareBy<LibraryJoinedItem> {
                        if (it.review == null) 1 else 0
                    }.thenComparator { a, b ->
                        val ra = a.review?.score
                        val rb = b.review?.score
                        when {
                            ra == null && rb == null -> 0
                            ra == null -> 1
                            rb == null -> -1
                            worstFirst -> ra.compareTo(rb)
                            else -> rb.compareTo(ra)
                        }
                    }
                        .thenBy { effectiveSortTitle(it) }
                        .thenBy { it.entry.trackableId }
                )
            }
        }
    }

    private fun scoreItem(
        item: LibraryJoinedItem,
        normalizedQuery: String,
        queryTokens: List<String>,
    ): Int {
        val trackable = item.trackable ?: return 0

        val normalizedTitle = normalize(trackable.title)
        val normalizedSortTitle = normalize(trackable.sortTitle)
        val normalizedTagline = trackable.tagline?.let(::normalize).orEmpty()
        val normalizedStudio = trackable.studioName?.let(::normalize).orEmpty()
        val normalizedGenres = trackable.genresList().map(::normalize).filter { it.isNotEmpty() }

        val titleTokens = splitNormalized(normalizedTitle)
        val sortTitleTokens = splitNormalized(normalizedSortTitle)
        val taglineTokens = splitNormalized(normalizedTagline)
        val studioTokens = splitNormalized(normalizedStudio)
        val genreTokens = normalizedGenres.flatMap(::splitNormalized)

        var totalScore = 0
        for (queryToken in queryTokens) {
            val bestTokenScore = maxOf(
                scoreTokenAgainstField(queryToken, normalizedTitle, titleTokens) * WEIGHT_TITLE,
                scoreTokenAgainstField(queryToken, normalizedSortTitle, sortTitleTokens) * WEIGHT_SORT_TITLE,
                scoreTokenAgainstField(queryToken, normalizedTagline, taglineTokens) * WEIGHT_TAGLINE,
                scoreTokenAgainstField(queryToken, normalizedStudio, studioTokens) * WEIGHT_STUDIO,
                scoreTokenAgainstGenreList(queryToken, normalizedGenres, genreTokens) * WEIGHT_GENRES,
            )
            if (bestTokenScore == 0) {
                return 0
            }
            totalScore += bestTokenScore
        }

        // Phrase-level bonus against full normalized title / sortTitle so exact titles always rank first.
        val phraseBonus = maxOf(
            scorePhraseAgainstText(normalizedQuery, normalizedTitle) * WEIGHT_TITLE,
            scorePhraseAgainstText(normalizedQuery, normalizedSortTitle) * WEIGHT_SORT_TITLE,
        )
        return totalScore + phraseBonus
    }

    private fun scorePhraseAgainstText(normalizedQuery: String, normalizedField: String): Int {
        if (normalizedField.isEmpty()) return 0
        return when {
            normalizedField == normalizedQuery -> SCORE_EXACT
            normalizedField.startsWith(normalizedQuery) -> SCORE_PREFIX
            normalizedField.contains(normalizedQuery) -> SCORE_CONTAINS
            else -> {
                val maxDist = maxAllowedTypoDistance(normalizedQuery.length)
                if (maxDist <= 0) return 0
                val dist = damerauLevenshteinDistance(normalizedQuery, normalizedField, maxDistance = maxDist)
                if (dist > maxDist) return 0
                when (dist) {
                    1 -> SCORE_FUZZY_DIST_1
                    2 -> SCORE_FUZZY_DIST_2
                    else -> 0
                }
            }
        }
    }

    private fun scoreTokenAgainstGenreList(
        queryToken: String,
        normalizedGenres: List<String>,
        genreTokens: List<String>,
    ): Int {
        var best = 0
        for (genre in normalizedGenres) {
            val s = scoreSingleCandidate(queryToken, genre)
            if (s > best) best = s
            if (best == SCORE_EXACT) return best
        }
        for (token in genreTokens) {
            val s = scoreSingleCandidate(queryToken, token)
            if (s > best) best = s
            if (best == SCORE_EXACT) return best
        }
        return best
    }

    private fun scoreTokenAgainstField(
        queryToken: String,
        normalizedField: String,
        fieldTokens: List<String>,
    ): Int {
        if (normalizedField.isEmpty()) return 0
        var best = scoreSingleCandidate(queryToken, normalizedField)
        if (best == SCORE_EXACT) return best

        for (fieldToken in fieldTokens) {
            val candidateScore = scoreSingleCandidate(queryToken, fieldToken)
            if (candidateScore > best) best = candidateScore
            if (best == SCORE_EXACT) return best
        }
        return best
    }

    private fun scoreSingleCandidate(queryToken: String, candidate: String): Int {
        if (candidate.isEmpty()) return 0
        if (candidate == queryToken) return SCORE_EXACT
        if (candidate.startsWith(queryToken)) return SCORE_PREFIX
        if (candidate.contains(queryToken)) return SCORE_CONTAINS

        val maxDist = maxAllowedTypoDistance(queryToken.length)
        if (maxDist <= 0) return 0

        val distance = damerauLevenshteinDistance(queryToken, candidate, maxDistance = maxDist)
        if (distance > maxDist) return 0
        return when (distance) {
            1 -> SCORE_FUZZY_DIST_1
            2 -> SCORE_FUZZY_DIST_2
            else -> 0
        }
    }

    private fun maxAllowedTypoDistance(tokenLength: Int): Int = when {
        tokenLength >= 7 -> 2
        tokenLength >= 4 -> 1
        else -> 0
    }

    private fun splitNormalized(normalized: String): List<String> =
        if (normalized.isEmpty()) emptyList() else normalized.split(' ').filter { it.isNotEmpty() }

    private fun effectiveSortTitle(item: LibraryJoinedItem): String {
        val trackable = item.trackable ?: return ""
        val explicit = trackable.sortTitle.trim()
        val raw = if (explicit.isNotEmpty()) explicit else LocalTrackableEntity.normalizedSortTitle(trackable.title)
        return normalize(raw)
    }

    private fun effectiveDateEpoch(item: LibraryJoinedItem): Long? =
        item.trackable?.startedAtEpoch
            ?: item.entry.startedAtEpoch
            ?: item.entry.createdAtEpoch.takeIf { it > 0L }
}
