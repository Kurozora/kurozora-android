package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.screens.detail.character.CharacterDetailViewModel
import app.kurozora.ui.screens.detail.episode.EpisodeDetailViewModel
import app.kurozora.ui.screens.detail.person.PersonDetailViewModel
import app.kurozora.ui.screens.detail.season.EpisodeSortOption
import app.kurozora.ui.screens.detail.season.SeasonDetailViewModel
import app.kurozora.ui.screens.detail.song.SongDetailViewModel
import app.kurozora.ui.screens.detail.studio.StudioDetailViewModel
import app.kurozora.ui.screens.list.ItemListSource
import app.kurozora.ui.screens.list.ItemListViewModel
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.WatchStatus
import kurozorakit.data.models.character.CharacterIdentity
import kurozorakit.data.models.character.CharacterIdentityResponse
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.episode.EpisodeIdentity
import kurozorakit.data.models.episode.EpisodeIdentityResponse
import kurozorakit.data.models.episode.EpisodeResponse
import kurozorakit.data.models.game.GameIdentity
import kurozorakit.data.models.game.GameIdentityResponse
import kurozorakit.data.models.literature.LiteratureIdentity
import kurozorakit.data.models.literature.LiteratureIdentityResponse
import kurozorakit.data.models.person.PersonIdentity
import kurozorakit.data.models.person.PersonIdentityResponse
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.review.ReviewResponse
import kurozorakit.data.models.show.ShowIdentity
import kurozorakit.data.models.show.ShowIdentityResponse
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.studio.StudioIdentity
import kurozorakit.data.models.studio.StudioIdentityResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class Phase5SecondaryDetailsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun seasonDetailViewModelPaginatesBeyond50EpisodesAndRequeriesOnHideFillers() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val season = seedKit.mockState!!.seasons.first()

        // Generate 61 synthetic episodes (mirroring One Piece Season 1 East Blue)
        val allEpisodes = (1..61).map { num ->
            Episode(
                id = "ep-$num",
                attributes = Episode.Attributes(
                    number = num,
                    numberTotal = num,
                    seasonNumber = 1,
                    title = "Episode $num",
                    isFiller = num in 54..61,
                    duration = "24m",
                    startedAtTimestamp = 940_000_000L + (num * 604_800L),
                )
            )
        }
        val epById = allEpisodes.associateBy { it.id }

        val hideFillersSeen = AtomicBoolean(false)
        val page1Json = json.encodeToString(
            EpisodeIdentityResponse(
                data = (1..25).map { EpisodeIdentity(id = "ep-$it") },
                next = "/v1/seasons/${season.id}/episodes?page=2"
            )
        )
        val page2Json = json.encodeToString(
            EpisodeIdentityResponse(
                data = (26..50).map { EpisodeIdentity(id = "ep-$it") },
                next = "/v1/seasons/${season.id}/episodes?page=3"
            )
        )
        val page3Json = json.encodeToString(
            EpisodeIdentityResponse(
                data = (51..61).map { EpisodeIdentity(id = "ep-$it") },
                next = null
            )
        )
        val canonOnlyPage1Json = json.encodeToString(
            EpisodeIdentityResponse(
                data = (1..25).map { EpisodeIdentity(id = "ep-$it") },
                next = "/v1/seasons/${season.id}/episodes?page=2&hide_fillers=1"
            )
        )

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("seasons/${season.id}/episodes") { ctx, _ ->
                val pageParam = ctx.queryParameters["page"]
                val hideFillersParam = ctx.queryParameters["hide_fillers"]
                if (hideFillersParam == "1") {
                    hideFillersSeen.set(true)
                    MockRouteResponse(200, canonOnlyPage1Json)
                } else when (pageParam) {
                    "3" -> MockRouteResponse(200, page3Json)
                    "2" -> MockRouteResponse(200, page2Json)
                    else -> MockRouteResponse(200, page1Json)
                }
            }
            onRoute("episodes") { ctx, _ ->
                val rawIds = ctx.queryParameters["ids"] ?: ctx.queryParameters["ids[]"] ?: ""
                val idsList = rawIds.split(",").map { it.trim() }.filter { it.isNotBlank() }
                val matched = if (idsList.isNotEmpty()) {
                    idsList.mapNotNull { epById[it] }
                } else {
                    allEpisodes
                }
                MockRouteResponse(200, json.encodeToString(EpisodeResponse(data = matched)))
            }
        }

        val vm = mainDispatcherRule.track(SeasonDetailViewModel(kit, ItemBatchFetcher(kit)))
        vm.fetchSeasonEpisodes(season.id)

        // Page 1: 25 episodes
        awaitUntil { vm.state.value.episodeIds.size == 25 && vm.state.value.hydratedEpisodes.size == 25 }
        assertTrue(vm.state.value.hasMore)

        // Page 2: 50 episodes (Page 1 NOT wiped!)
        vm.loadMoreEpisodes()
        awaitUntil { vm.state.value.episodeIds.size == 50 && vm.state.value.hydratedEpisodes.size == 50 }
        assertEquals("ep-1", vm.state.value.episodeIds.first())
        assertEquals("ep-50", vm.state.value.episodeIds.last())
        assertTrue(vm.state.value.hasMore)

        // Page 3: 61 episodes (>50 cap removed!)
        vm.loadMoreEpisodes()
        awaitUntil { vm.state.value.episodeIds.size == 61 && vm.state.value.hydratedEpisodes.size == 61 }
        assertEquals("ep-61", vm.state.value.episodeIds.last())
        assertFalse(vm.state.value.hasMore)

        // Sorting option updates cleanly
        vm.selectSortOption(EpisodeSortOption.EPISODE_DESC)
        assertEquals(EpisodeSortOption.EPISODE_DESC, vm.state.value.sortOption)

        // Server-side Hide Fillers resets pagination cursor and queries hide_fillers=1
        vm.selectCanonFilter("HIDE FILLERS")
        awaitUntil { hideFillersSeen.get() && vm.state.value.episodeIds.size == 25 && vm.state.value.hideFillers }
        assertTrue(hideFillersSeen.get())
        assertTrue(vm.state.value.hasMore)
    }

    @Test
    fun episodeDetailViewModelHydratesLiveReviewsAndSupportsVotingAndRating() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val episode = seedKit.mockState!!.episodes.first()
        val sampleReview = Review(
            id = "ep-rev-1",
            attributes = Review.Attributes(score = 4.5, description = "Incredible premiere!", helpfulCount = 3, unhelpfulCount = 0)
        )
        val reviewsJson = json.encodeToString(ReviewResponse(data = listOf(sampleReview), next = null))
        val rateCalled = AtomicInteger(0)

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("episodes/${episode.id}/reviews") { _, _ -> MockRouteResponse(200, reviewsJson) }
            onRoute("episodes/${episode.id}/rate") { _, _ ->
                rateCalled.incrementAndGet()
                MockRouteResponse(200, """{"data":[]}""")
            }
        }

        val vm = mainDispatcherRule.track(EpisodeDetailViewModel(kit, ItemBatchFetcher(kit)))
        vm.fetchEpisodeDetails(episode.id)

        awaitUntil { vm.state.value.episode != null && vm.state.value.reviews.isNotEmpty() }
        assertEquals(episode.id, vm.state.value.episode?.id)
        assertEquals("ep-rev-1", vm.state.value.reviews.first().id)

        // Vote helpful immutably
        val voteErr = vm.voteReview("ep-rev-1", true)
        assertNull(voteErr)
        assertEquals(4, vm.state.value.reviews.first().attributes.helpfulCount)
        assertEquals(true, vm.state.value.reviews.first().attributes.isHelpful)

        // Submit episode rating via KurozoraAppState (target-scoped)
        val appState = KurozoraAppState(initialAuthenticated = true, kurozoraKit = kit)
        val submitErr = appState.submitReviewAsync(
            targetId = episode.id,
            targetKind = "episode",
            score = 5.0,
            reviewText = "Masterpiece episode!",
            recommendation = "Recommended",
            hasSpoiler = false,
        )
        assertNull(submitErr)
        assertEquals(1, rateCalled.get())
        assertEquals(1, appState.getSubmittedReviewsFor("episode", episode.id).size)
        assertTrue(appState.getSubmittedReviewsFor("episode", "other-episode-id").isEmpty())
    }

    @Test
    fun songDetailViewModelHydratesLiveSyncedLyricsGamesShowsAndReviews() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val mockState = seedKit.mockState!!
        val song = mockState.songs.first()
        val show1 = mockState.shows.first()
        val game1 = mockState.games.first()

        // Live API shape with structured agent objects `[{"key":"v1","type":"person"}]`
        val syncedLyricsRawJson = """
            {
              "data": [
                {
                  "id": "lyric-21189",
                  "type": "lyrics",
                  "attributes": {
                    "source": "Kurozora",
                    "language": "ja",
                    "timing": "word",
                    "durationMs": 240000,
                    "agents": [{"key": "v1", "type": "person"}],
                    "lines": [
                      {
                        "key": "L1",
                        "position": 1,
                        "agent": "v1",
                        "beginMs": 12000,
                        "endMs": 16500,
                        "text": "ありったけの夢をかき集め",
                        "transliterations": [{"language": "ja-Latn", "text": "Arittake no yume wo kakiatsume"}],
                        "translations": [{"language": "en", "text": "Gather up all of your dreams"}]
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()
        val showsJson = json.encodeToString(ShowIdentityResponse(data = listOf(ShowIdentity(id = show1.id)), next = null))
        val gamesJson = json.encodeToString(GameIdentityResponse(data = listOf(GameIdentity(id = game1.id)), next = null))
        val reviewsJson = json.encodeToString(
            ReviewResponse(data = listOf(Review(id = "song-rev-1", attributes = Review.Attributes(score = 5.0, description = "Iconic OP!"))), next = null)
        )

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("songs/${song.id}/lyrics") { _, _ -> MockRouteResponse(200, syncedLyricsRawJson) }
            onRoute("songs/${song.id}/shows") { _, _ -> MockRouteResponse(200, showsJson) }
            onRoute("songs/${song.id}/games") { _, _ -> MockRouteResponse(200, gamesJson) }
            onRoute("songs/${song.id}/reviews") { _, _ -> MockRouteResponse(200, reviewsJson) }
        }

        val vm = mainDispatcherRule.track(SongDetailViewModel(kit, ItemBatchFetcher(kit)))
        vm.fetchSongDetails(song.id)

        awaitUntil {
            val s = vm.state.value
            s.song != null && s.lyrics != null && s.relatedShows.isNotEmpty() && s.relatedGames.isNotEmpty() && s.reviews.isNotEmpty()
        }

        val state = vm.state.value
        assertEquals("lyric-21189", state.lyrics?.id)
        assertEquals("v1", state.lyrics?.attributes?.agents?.firstOrNull()?.key)
        assertEquals("person", state.lyrics?.attributes?.agents?.firstOrNull()?.type)
        assertEquals("ありったけの夢をかき集め", state.lyrics?.attributes?.lines?.firstOrNull()?.text)
        assertEquals("Arittake no yume wo kakiatsume", state.lyrics?.attributes?.lines?.firstOrNull()?.transliterations?.firstOrNull()?.text)
        assertEquals(show1.id, state.relatedShows.first().id)
        assertEquals(game1.id, state.relatedGames.first().id)
        assertEquals("song-rev-1", state.reviews.first().id)

        // Verify external streaming URL builders
        val sampleSong = Song(
            id = "21189",
            attributes = Song.Attributes(
                title = "We Are!",
                artist = "Hiroshi Kitadani",
                amID = 123456L,
                spotifyID = "sp123",
                youtubeID = "yt123",
                deezerID = 98765L,
                amazonID = "amz123",
            )
        )
        assertEquals("https://music.apple.com/song/123456", ExternalLinkUtils.buildSongServiceUrl(sampleSong, "Apple Music"))
        assertEquals("https://open.spotify.com/track/sp123", ExternalLinkUtils.buildSongServiceUrl(sampleSong, "Spotify"))
        assertEquals("https://www.youtube.com/watch?v=yt123", ExternalLinkUtils.buildSongServiceUrl(sampleSong, "YouTube"))
        assertEquals("https://www.deezer.com/track/98765", ExternalLinkUtils.buildSongServiceUrl(sampleSong, "Deezer"))
        assertEquals("https://music.amazon.com/tracks/amz123", ExternalLinkUtils.buildSongServiceUrl(sampleSong, "Amazon Music"))
    }

    @Test
    fun characterPersonStudioViewModelsAndPaginatedSubRoutesHydrateFullCrossMedia() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val mockState = seedKit.mockState!!
        val character = mockState.characters.first()
        val person = mockState.people.first()
        val studio = mockState.studios.first()
        val show1 = mockState.shows.first()
        val show2 = mockState.shows.last()
        val lit1 = mockState.literatures.first()
        val game1 = mockState.games.first()

        val showPage1Json = json.encodeToString(
            ShowIdentityResponse(data = listOf(ShowIdentity(id = show1.id)), next = "/v1/studios/${studio.id}/anime?page=2")
        )
        val showPage2Json = json.encodeToString(
            ShowIdentityResponse(data = listOf(ShowIdentity(id = show2.id)), next = null)
        )
        val litJson = json.encodeToString(LiteratureIdentityResponse(data = listOf(LiteratureIdentity(id = lit1.id)), next = null))
        val gameJson = json.encodeToString(GameIdentityResponse(data = listOf(GameIdentity(id = game1.id)), next = null))
        val personJson = json.encodeToString(PersonIdentityResponse(data = listOf(PersonIdentity(id = person.id)), next = null))
        val charJson = json.encodeToString(CharacterIdentityResponse(data = listOf(CharacterIdentity(id = character.id)), next = null))
        val revJson = json.encodeToString(
            ReviewResponse(data = listOf(Review(id = "cross-rev-1", attributes = Review.Attributes(score = 4.5, description = "Great!"))), next = null)
        )

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("characters/${character.id}/anime") { _, _ -> MockRouteResponse(200, showPage1Json) }
            onRoute("characters/${character.id}/literatures") { _, _ -> MockRouteResponse(200, litJson) }
            onRoute("characters/${character.id}/games") { _, _ -> MockRouteResponse(200, gameJson) }
            onRoute("characters/${character.id}/people") { _, _ -> MockRouteResponse(200, personJson) }
            onRoute("characters/${character.id}/reviews") { _, _ -> MockRouteResponse(200, revJson) }

            onRoute("people/${person.id}/characters") { _, _ -> MockRouteResponse(200, charJson) }
            onRoute("people/${person.id}/anime") { _, _ -> MockRouteResponse(200, showPage1Json) }
            onRoute("people/${person.id}/literatures") { _, _ -> MockRouteResponse(200, litJson) }
            onRoute("people/${person.id}/games") { _, _ -> MockRouteResponse(200, gameJson) }
            onRoute("people/${person.id}/reviews") { _, _ -> MockRouteResponse(200, revJson) }

            onRoute("studios/${studio.id}/anime") { ctx, _ ->
                if (ctx.queryParameters["page"] == "2") MockRouteResponse(200, showPage2Json)
                else MockRouteResponse(200, showPage1Json)
            }
            onRoute("studios/${studio.id}/literatures") { _, _ -> MockRouteResponse(200, litJson) }
            onRoute("studios/${studio.id}/games") { _, _ -> MockRouteResponse(200, gameJson) }
            onRoute("studios/${studio.id}/reviews") { _, _ -> MockRouteResponse(200, revJson) }
        }

        val fetcher = ItemBatchFetcher(kit)

        // Character
        val charVm = mainDispatcherRule.track(CharacterDetailViewModel(kit, fetcher))
        charVm.fetchCharacterDetails(character.id)
        awaitUntil {
            val s = charVm.state.value
            s.character != null && s.appearances.isNotEmpty() && s.literatures.isNotEmpty() &&
                s.games.isNotEmpty() && s.people.isNotEmpty() && s.reviews.isNotEmpty()
        }
        assertEquals(person.id, charVm.state.value.people.first().id)

        // Person
        val personVm = mainDispatcherRule.track(PersonDetailViewModel(kit, fetcher))
        personVm.fetchPersonDetails(person.id)
        awaitUntil {
            val s = personVm.state.value
            s.person != null && s.voicedCharacters.isNotEmpty() && s.shows.isNotEmpty() &&
                s.literatures.isNotEmpty() && s.games.isNotEmpty() && s.reviews.isNotEmpty()
        }
        assertEquals(character.id, personVm.state.value.voicedCharacters.first().id)

        // Studio
        val studioVm = mainDispatcherRule.track(StudioDetailViewModel(kit, fetcher))
        studioVm.fetchStudioDetails(studio.id)
        awaitUntil {
            val s = studioVm.state.value
            s.studio != null && s.producedWorks.isNotEmpty() && s.literatures.isNotEmpty() &&
                s.games.isNotEmpty() && s.reviews.isNotEmpty()
        }
        assertEquals(show1.id, studioVm.state.value.producedWorks.first().id)

        // Paginated ItemListViewModel for StudioShows (Page 1 -> Page 2)
        val listVm = mainDispatcherRule.track(ItemListViewModel(kit, fetcher))
        listVm.loadSource(ItemListSource.StudioShows(studio.id))
        awaitUntil { listVm.state.value.itemIds == listOf(show1.id) && listVm.state.value.hasMore }

        listVm.loadMore()
        awaitUntil { listVm.state.value.itemIds.size >= 2 || (!listVm.state.value.hasMore && !listVm.state.value.isLoadingMore) }
        assertTrue(listVm.state.value.itemIds.contains(show1.id))
        if (show1.id != show2.id) {
            assertEquals(listOf(show1.id, show2.id), listVm.state.value.itemIds)
        }
        assertFalse(listVm.state.value.hasMore)
    }

    @Test
    fun episodeDetailViewModelHydratesPreviousAndNextWithoutFallingBackToSuggestions() = runBlocking {
        val prevEp = Episode(
            id = "ep-prev-1",
            attributes = Episode.Attributes(number = 1, numberTotal = 1, seasonNumber = 1, title = "Episode 1", showTitle = "FMAB")
        )
        val currEp = Episode(
            id = "ep-curr-2",
            attributes = Episode.Attributes(
                number = 2,
                numberTotal = 2,
                seasonNumber = 1,
                title = "Episode 2",
                previousEpisodeTitle = "Episode 1",
                nextEpisodeTitle = "Episode 3",
                showTitle = "FMAB",
            ),
            relationships = Episode.Relationships(
                previousEpisodes = EpisodeIdentityResponse(data = listOf(EpisodeIdentity(id = prevEp.id))),
                nextEpisodes = EpisodeIdentityResponse(data = listOf(EpisodeIdentity(id = "ep-next-3"))),
            )
        )
        val nextEp = Episode(
            id = "ep-next-3",
            attributes = Episode.Attributes(number = 3, numberTotal = 3, seasonNumber = 1, title = "Episode 3", showTitle = "FMAB")
        )
        val finaleEp = Episode(
            id = "ep-finale-64",
            attributes = Episode.Attributes(
                number = 64,
                numberTotal = 64,
                seasonNumber = 1,
                title = "Journey's End",
                previousEpisodeTitle = "The Other Side of the Gateway",
                nextEpisodeTitle = null,
                showTitle = "FMAB",
                isFinale = true,
            ),
            relationships = Episode.Relationships(
                previousEpisodes = EpisodeIdentityResponse(data = listOf(EpisodeIdentity(id = prevEp.id))),
                nextEpisodes = EpisodeIdentityResponse(data = emptyList()),
            )
        )
        val unrelatedSuggestion = Episode(
            id = "ep-other-show-2",
            attributes = Episode.Attributes(number = 2, numberTotal = 2, seasonNumber = 1, title = "Episode 2", showTitle = "Berserk (2016)")
        )

        val allEpisodesById = mapOf(
            prevEp.id to prevEp,
            currEp.id to currEp,
            nextEp.id to nextEp,
            finaleEp.id to finaleEp,
            unrelatedSuggestion.id to unrelatedSuggestion,
        )

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("episodes/${currEp.id}/suggestions") { _, _ ->
                MockRouteResponse(
                    200,
                    json.encodeToString(
                        EpisodeIdentityResponse(
                            data = listOf(
                                EpisodeIdentity(id = nextEp.id),
                                EpisodeIdentity(id = prevEp.id),
                                EpisodeIdentity(id = unrelatedSuggestion.id),
                            )
                        )
                    )
                )
            }
            onRoute("episodes/${finaleEp.id}/suggestions") { _, _ ->
                MockRouteResponse(
                    200,
                    json.encodeToString(
                        EpisodeIdentityResponse(data = listOf(EpisodeIdentity(id = unrelatedSuggestion.id)))
                    )
                )
            }
            onRoute("episodes/${currEp.id}/reviews") { _, _ ->
                MockRouteResponse(200, json.encodeToString(ReviewResponse(data = emptyList())))
            }
            onRoute("episodes/${finaleEp.id}/reviews") { _, _ ->
                MockRouteResponse(200, json.encodeToString(ReviewResponse(data = emptyList())))
            }
            onRoute("episodes/${currEp.id}") { _, _ ->
                MockRouteResponse(200, json.encodeToString(EpisodeResponse(data = listOf(currEp))))
            }
            onRoute("episodes/${finaleEp.id}") { _, _ ->
                MockRouteResponse(200, json.encodeToString(EpisodeResponse(data = listOf(finaleEp))))
            }
            onRoute("episodes") { ctx, _ ->
                val rawIds = ctx.queryParameters["ids"] ?: ctx.queryParameters["ids[]"] ?: ""
                val ids = rawIds.split(",").map { it.trim() }.filter { it.isNotBlank() }
                val matched = ids.mapNotNull { allEpisodesById[it] }
                MockRouteResponse(200, json.encodeToString(EpisodeResponse(data = matched)))
            }
        }

        // 1. Middle episode hydrates both previousEpisode and upNext and excludes them from suggestions
        val middleVm = mainDispatcherRule.track(EpisodeDetailViewModel(kit, ItemBatchFetcher(kit)))
        middleVm.fetchEpisodeDetails(currEp.id)
        awaitUntil { middleVm.state.value.previousEpisode != null && middleVm.state.value.upNext != null }
        assertEquals(prevEp.id, middleVm.state.value.previousEpisode?.id)
        assertEquals(nextEp.id, middleVm.state.value.upNext?.id)
        assertEquals(listOf(unrelatedSuggestion.id), middleVm.state.value.suggestions.map { it.id })

        // 2. Finale with empty nextEpisodes must keep upNext == null (never fall back to unrelated suggestions)
        val finaleVm = mainDispatcherRule.track(EpisodeDetailViewModel(kit, ItemBatchFetcher(kit)))
        finaleVm.fetchEpisodeDetails(finaleEp.id)
        awaitUntil { finaleVm.state.value.previousEpisode != null && finaleVm.state.value.suggestions.isNotEmpty() }
        assertEquals(prevEp.id, finaleVm.state.value.previousEpisode?.id)
        assertNull(finaleVm.state.value.upNext)
        assertEquals(listOf(unrelatedSuggestion.id), finaleVm.state.value.suggestions.map { it.id })
    }

    @Test
    fun episodeDetailViewModelTogglesPreviousEpisodeWatchedWithRollbackOnError() = runBlocking {
        val prevEp = Episode(
            id = "ep-prev-watch",
            attributes = Episode.Attributes(number = 1, numberTotal = 1, seasonNumber = 1, title = "Episode 1", showTitle = "FMAB")
                .updated(WatchStatus.notWatched)
        )
        val currEp = Episode(
            id = "ep-curr-watch",
            attributes = Episode.Attributes(number = 2, numberTotal = 2, seasonNumber = 1, title = "Episode 2", showTitle = "FMAB"),
            relationships = Episode.Relationships(
                previousEpisodes = EpisodeIdentityResponse(data = listOf(EpisodeIdentity(id = prevEp.id))),
                nextEpisodes = EpisodeIdentityResponse(data = emptyList()),
            )
        )
        var failNextWatchCall = false
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("episodes/${currEp.id}/suggestions") { _, _ ->
                MockRouteResponse(200, json.encodeToString(EpisodeIdentityResponse(data = emptyList())))
            }
            onRoute("episodes/${currEp.id}/reviews") { _, _ ->
                MockRouteResponse(200, json.encodeToString(ReviewResponse(data = emptyList())))
            }
            onRoute("episodes/${prevEp.id}/watched") { _, _ ->
                if (failNextWatchCall) {
                    MockRouteResponse(500, """{"errors":[{"status":500,"title":"Server Error","detail":"boom"}]}""")
                } else {
                    MockRouteResponse(200, """{"data":{"isWatched":true}}""")
                }
            }
            onRoute("episodes/${currEp.id}") { _, _ ->
                MockRouteResponse(200, json.encodeToString(EpisodeResponse(data = listOf(currEp))))
            }
            onRoute("episodes") { _, _ ->
                MockRouteResponse(200, json.encodeToString(EpisodeResponse(data = listOf(prevEp))))
            }
        }

        val vm = mainDispatcherRule.track(EpisodeDetailViewModel(kit, ItemBatchFetcher(kit)))
        vm.fetchEpisodeDetails(currEp.id)
        awaitUntil { vm.state.value.previousEpisode != null }

        // Success toggle updates previousEpisode.watchStatus to watched
        val (watchedAfter, err1) = vm.toggleSuggestionWatched(prevEp.id)
        assertNull(err1)
        assertEquals(true, watchedAfter)
        assertEquals(WatchStatus.watched, vm.state.value.previousEpisode?.attributes?.watchStatus)

        // Error toggle rolls previousEpisode.watchStatus back to watched
        failNextWatchCall = true
        val (watchedAfterErr, err2) = vm.toggleSuggestionWatched(prevEp.id)
        assertNull(watchedAfterErr)
        assertNotNull(err2)
        assertEquals(WatchStatus.watched, vm.state.value.previousEpisode?.attributes?.watchStatus)
    }
}
