package app.kurozora.core.util

import kurozorakit.data.enums.RatingStyle
import kurozorakit.data.enums.ReviewKind
import kurozorakit.data.models.review.RatingCategory
import kurozorakit.data.models.review.RatingCategoryScoreInput
import java.util.Locale

/**
 * Helpers for the 3-tier rating system (`Quick Reaction`, `Standard`, `Detailed Review`) shared by
 * `https://kurozora.app` (`RatingInput`/`ReviewBox`) and the iOS app (`TapToRateCollectionViewCell`).
 */
object RatingStyleSupport {

    /**
     * The value persisted in `SettingsManager` for [style]. These canonical English labels are kept
     * for backwards compatibility with values saved before the rating style became an enum.
     */
    fun storageKey(style: RatingStyle): String = when (style) {
        RatingStyle.quickReaction -> "Quick Reaction"
        RatingStyle.standard -> "Standard"
        RatingStyle.detailed -> "Detailed Review"
    }

    /** Parses a persisted rating style, accepting both the storage labels and raw enum names/values. */
    fun fromStorage(value: String?): RatingStyle? {
        val clean = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        clean.toIntOrNull()?.let { return RatingStyle.fromInt(it) }
        val lower = clean.lowercase(Locale.ROOT)
        return when {
            "quick" in lower -> RatingStyle.quickReaction
            "detail" in lower -> RatingStyle.detailed
            "standard" in lower -> RatingStyle.standard
            else -> null
        }
    }

    /**
     * The review kind of a rating target as the detail screens name it (`KKLibrary.Kind.displayName`
     * or the secondary detail kinds), or `null` when it is unknown.
     */
    fun reviewKindFor(targetKind: String): ReviewKind? = when (targetKind.trim().lowercase(Locale.ROOT)) {
        "anime", "show", "shows" -> ReviewKind.anime
        "manga", "literature", "literatures" -> ReviewKind.manga
        "game", "games" -> ReviewKind.game
        "character", "characters" -> ReviewKind.character
        "person", "people" -> ReviewKind.person
        "studio", "studios" -> ReviewKind.studio
        "song", "songs" -> ReviewKind.song
        "episode", "episodes" -> ReviewKind.episode
        else -> null
    }

    /** Whether the API scores the given target kind per rating category (anime, manga and games). */
    fun supportsDetailedReview(targetKind: String): Boolean = when (reviewKindFor(targetKind)) {
        ReviewKind.anime, ReviewKind.manga, ReviewKind.game -> true
        else -> false
    }

    /**
     * The style the rating UI uses for a target. Like the web's `RatingInput::getUserRatingStyleProperty`,
     * a detailed style falls back to [RatingStyle.standard] where there are no rating categories.
     */
    fun effectiveStyle(preferred: RatingStyle, targetKind: String): RatingStyle =
        if (preferred == RatingStyle.detailed && !supportsDetailedReview(targetKind)) RatingStyle.standard else preferred

    /**
     * The starting score of each category in a detailed review: the user's saved category score, else
     * the current star rating on the 0–10 scale, else the middle of the scale (`ReviewBox::loadCategoryScores`).
     */
    fun seedCategoryScores(categories: List<RatingCategory>, currentRating: Double?): Map<String, Double> {
        val fallback = currentRating?.takeIf { it > 0.0 }
            ?.let { it * (RatingCategory.MAX_SCORE / RatingCategory.MAX_STAR_RATING) }
            ?: (RatingCategory.MAX_SCORE / 2.0)
        return categories.associate { category ->
            category.id to (category.attributes.score ?: fallback).coerceIn(RatingCategory.MIN_SCORE, RatingCategory.MAX_SCORE)
        }
    }

    /** Builds the `categoryScores`/`categoryReviews` payload in the categories' display order. */
    fun buildCategoryInputs(
        categories: List<RatingCategory>,
        scores: Map<String, Double>,
        reviews: Map<String, String>,
    ): List<RatingCategoryScoreInput> = categories
        .sortedBy { it.attributes.displayOrder }
        .mapNotNull { category ->
            val score = scores[category.id] ?: return@mapNotNull null
            RatingCategoryScoreInput(
                id = category.id,
                score = roundToHalf(score.coerceIn(RatingCategory.MIN_SCORE, RatingCategory.MAX_SCORE)),
                review = reviews[category.id]?.trim()?.takeIf { it.isNotEmpty() },
            )
        }

    /** Rounds a category score to the 0.5 steps the detailed review slider offers. */
    fun roundToHalf(score: Double): Double = Math.round(score * 2.0) / 2.0
}
