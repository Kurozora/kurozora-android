package app.kurozora.ui.screens.detail.character

import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.show.Show

data class CharacterDetailState(
    val character: Character? = null,
    val appearances: List<Show> = emptyList(),
    val literatures: List<Literature> = emptyList(),
    val games: List<Game> = emptyList(),
    val people: List<Person> = emptyList(),
    val episodes: List<Episode> = emptyList(),
    val reviews: List<Review> = emptyList(),
    val reviewsError: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)
