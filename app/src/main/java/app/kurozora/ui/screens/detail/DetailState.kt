package app.kurozora.ui.screens.detail

import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.language.Language
import kurozorakit.data.models.language.MediaLanguage
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.parentalguide.ParentalGuideEntry
import kurozorakit.data.models.parentalguide.ParentalGuideResponseData
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.season.Season
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.show.cast.Cast
import kurozorakit.data.models.show.related.RelatedGame
import kurozorakit.data.models.show.related.RelatedLiterature
import kurozorakit.data.models.show.related.RelatedShow
import kurozorakit.data.models.show.song.ShowSong
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.staff.Staff
import kurozorakit.data.models.studio.Studio

enum class SectionType {
    MainShow,
    MainLiterature,
    MainGame,
    RelatedShows,
    RelatedLiteratures,
    RelatedGames,
    MoreByStudio,
}

data class InfoCard(
    val title: String,
    val value: String,
    val subtitle: String = "",
)

/**
 * Unified detail projection holding direct `kurozorakit-android` SDK models for Show, Literature, and Game.
 */
data class DetailData(
    val kind: KKLibrary.Kind,
    val id: String,
    val slug: String,
    val title: String,
    val originalTitle: String? = null,
    val tagline: String? = null,
    val synopsisTitle: String = "Synopsis",
    val synopsis: String,
    val mediaType: String,
    val tvRating: String,
    val airingStatus: String,
    val episodesOrChapters: String,
    val duration: String,
    val seasonAndYear: String,
    val studioName: String,
    val primaryStudioId: String? = null,
    val country: String,
    val languages: String,
    val score: Double,
    val ratingsCount: Int,
    val rank: Int?,
    val positivePercent: Int,
    val posterUrl: String?,
    val bannerUrl: String?,
    val videoUrl: String? = null,
    val primaryColorHex: String? = null,
    val accentColorHex: String? = null,
    val nextReleaseLabel: String? = null,
    val nextReleaseEpochSeconds: Long? = null,
    val infos: List<InfoCard>,
    val libraryStatus: KKLibrary.Status = KKLibrary.Status.NONE,
    val isFavorited: Boolean = false,
    val isReminded: Boolean = false,
    val givenRating: Double? = null,
    val givenReview: String? = null,
    val seasons: List<Season> = emptyList(),
    val cast: List<Cast> = emptyList(),
    /** Languages the cast is voiced in; the picker shows only with two or more. */
    val castLanguages: List<Language> = emptyList(),
    /** The picked cast language code, or null for the server default (the first language). */
    val selectedCastLanguage: String? = null,
    val isLoadingCast: Boolean = false,
    val characters: List<Character> = emptyList(),
    val staff: List<Staff> = emptyList(),
    val people: List<Person> = emptyList(),
    val showSongs: List<ShowSong> = emptyList(),
    val songs: List<Song> = emptyList(),
    val studios: List<Studio> = emptyList(),
    val relatedShows: List<RelatedShow> = emptyList(),
    val relatedLiteratures: List<RelatedLiterature> = emptyList(),
    val relatedGames: List<RelatedGame> = emptyList(),
    val moreByStudioShows: List<Show> = emptyList(),
    val moreByStudioLiteratures: List<Literature> = emptyList(),
    val moreByStudioGames: List<Game> = emptyList(),
    val reviews: List<Review> = emptyList(),
    val reviewsError: String? = null,
    val parentalGuide: ParentalGuideResponseData? = null,
    val parentalGuideError: String? = null,
    val supportedLanguages: List<MediaLanguage> = emptyList(),
    val isLoadingLanguages: Boolean = false,
    val languagesLoaded: Boolean = false,
) {
    val primaryStudioName: String
        get() = studioName.takeIf { it.isNotBlank() }
            ?: studios.firstOrNull { it.attributes.isStudio == true }?.attributes?.name?.takeIf { it.isNotBlank() }
            ?: moreByStudioShows.firstOrNull()?.attributes?.studio?.takeIf { it.isNotBlank() }
            ?: moreByStudioLiteratures.firstOrNull()?.attributes?.studio?.takeIf { it.isNotBlank() }
            ?: moreByStudioGames.firstOrNull()?.attributes?.studio?.takeIf { it.isNotBlank() }
            ?: studios.firstOrNull()?.attributes?.name?.takeIf { it.isNotBlank() }
            ?: ""

    val hasMoreByStudio: Boolean
        get() = moreByStudioShows.isNotEmpty() ||
            moreByStudioLiteratures.isNotEmpty() ||
            moreByStudioGames.isNotEmpty()
}

/**
 * Pure immutable vote calculation for a [Review], never mutating existing instances in place.
 */
fun Review.withImmutableVote(targetVote: Boolean?): Review {
    val oldVote = attributes.isHelpful
    val nextVote = if (oldVote == targetVote) null else targetVote
    var helpful = attributes.helpfulCount
    var unhelpful = attributes.unhelpfulCount
    if (oldVote == true) helpful = (helpful - 1).coerceAtLeast(0)
    if (oldVote == false) unhelpful = (unhelpful - 1).coerceAtLeast(0)
    if (nextVote == true) helpful += 1
    if (nextVote == false) unhelpful += 1
    return copy(
        attributes = attributes.copy(
            helpfulCount = helpful,
            unhelpfulCount = unhelpful,
            isHelpful = nextVote,
        )
    )
}

/**
 * Pure immutable vote calculation for a [ParentalGuideEntry], never mutating existing instances in place.
 */
fun ParentalGuideEntry.withImmutableVote(targetVote: Boolean?): ParentalGuideEntry {
    val oldVote = attributes.isHelpful
    val nextVote = if (oldVote == targetVote) null else targetVote
    var helpful = attributes.helpfulCount
    var unhelpful = attributes.unhelpfulCount
    if (oldVote == true) helpful = (helpful - 1).coerceAtLeast(0)
    if (oldVote == false) unhelpful = (unhelpful - 1).coerceAtLeast(0)
    if (nextVote == true) helpful += 1
    if (nextVote == false) unhelpful += 1
    return copy(
        attributes = attributes.copy(
            helpfulCount = helpful,
            unhelpfulCount = unhelpful,
            isHelpful = nextVote,
        )
    )
}
