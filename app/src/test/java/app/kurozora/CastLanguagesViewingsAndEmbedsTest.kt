package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.util.ViewingDateSupport
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.screens.detail.episode.EpisodeDetailViewModel
import app.kurozora.ui.screens.list.ItemListSource
import app.kurozora.ui.screens.list.ItemListViewModel
import app.kurozora.ui.screens.list.supportsCastLanguages
import app.kurozora.ui.screens.profile.settings.LibraryEmbedsViewModel
import app.kurozora.ui.screens.profile.settings.normalizeWebsite
import app.kurozora.ui.screens.upnext.UpNextTab
import app.kurozora.ui.screens.upnext.UpNextViewModel
import app.kurozora.ui.screens.upnext.groupJournal
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.LibraryEmbedLayout
import kurozorakit.data.enums.ViewingDatePrecision
import kurozorakit.data.models.episode.EpisodeIdentity
import kurozorakit.data.models.episode.EpisodeIdentityResponse
import kurozorakit.data.models.episode.viewing.EpisodeViewing
import kurozorakit.data.models.language.Language
import kurozorakit.data.models.language.LanguageResponse
import kurozorakit.data.models.library.embed.LibraryEmbed
import kurozorakit.data.models.library.embed.LibraryEmbedUpdate
import kurozorakit.data.models.show.cast.CastIdentity
import kurozorakit.data.models.show.cast.CastIdentityResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicReference

class CastLanguagesViewingsAndEmbedsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun mockKit() = KurozoraKit.mock {
        latencyMs = 0L
        jitterMs = 0L
    }

    private fun viewing(id: String, episodeId: String, seconds: Long?, precision: ViewingDatePrecision) = EpisodeViewing(
        id = id,
        attributes = EpisodeViewing.Attributes(
            watchedAtTimestamp = seconds,
            loggedAtTimestamp = if (seconds == null) 1_700_000_000L else null,
            datePrecision = precision,
        ),
        relationships = EpisodeViewing.Relationships(
            episodes = EpisodeIdentityResponse(listOf(EpisodeIdentity(episodeId, "episodes", "/v1/episodes/$episodeId")), next = null),
        ),
    )

    // -- Cast language ------------------------------------------------------------------------

    @Test
    fun castLanguagesAreOnlySupportedOnCastSources() {
        assertTrue(ItemListSource.ShowSubList("1", "cast").supportsCastLanguages)
        assertTrue(ItemListSource.EpisodeSubList("100", "cast").supportsCastLanguages)
        assertFalse(ItemListSource.EpisodeSubList("100", "staff").supportsCastLanguages)
        assertFalse(ItemListSource.ShowSubList("1", "staff").supportsCastLanguages)
    }

    @Test
    fun itemListLoadsCastLanguagesAndSwitchesCast() = runBlocking {
        val kit = mockKit()
        val vm = mainDispatcherRule.track(ItemListViewModel(kit, ItemBatchFetcher(kit)))
        vm.loadSource(ItemListSource.ShowSubList("1", "cast"))

        awaitUntil { !vm.state.value.isLoading && vm.state.value.itemIds.isNotEmpty() && vm.state.value.castLanguages.size == 2 }
        assertEquals(listOf("ja", "en"), vm.state.value.castLanguages.map { it.code })
        assertEquals(listOf("701"), vm.state.value.itemIds)

        vm.selectCastLanguage("en")
        awaitUntil { !vm.state.value.isLoading && vm.state.value.itemIds == listOf("702") }
        assertEquals("en", vm.state.value.selectedCastLanguage)
        // Languages are kept while switching.
        assertEquals(2, vm.state.value.castLanguages.size)
    }

    @Test
    fun episodeDetailPrefersJapaneseCastWhenAvailable() = runBlocking {
        val seedKit = mockKit()
        val episode = seedKit.mockState!!.episodes.first()
        val languageJson = json.encodeToString(LanguageResponse(listOf(Language("Japanese", "ja", "jpn"))))
        val castJson = json.encodeToString(
            CastIdentityResponse(listOf(CastIdentity("701", "cast", "")), next = null)
        )
        val requestedLanguage = AtomicReference<String?>(null)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("episodes/${episode.id}/cast-languages") { _, _ -> MockRouteResponse(200, languageJson) }
            onRoute("episodes/${episode.id}/cast") { ctx, _ ->
                requestedLanguage.set(ctx.queryParameters["language"])
                MockRouteResponse(200, castJson)
            }
        }
        val vm = mainDispatcherRule.track(EpisodeDetailViewModel(kit, ItemBatchFetcher(kit)))

        vm.fetchEpisodeDetails(episode.id)
        awaitUntil { vm.state.value.cast.isNotEmpty() }

        assertEquals("ja", requestedLanguage.get())
        assertEquals("701", vm.state.value.cast.first().id)
        assertNull(vm.state.value.errorMessage)
    }

    @Test
    fun episodeDetailUsesDefaultCastWhenJapaneseIsUnavailable() = runBlocking {
        val seedKit = mockKit()
        val episode = seedKit.mockState!!.episodes.first()
        val languageJson = json.encodeToString(LanguageResponse(listOf(Language("English", "en", "eng"))))
        val castJson = json.encodeToString(
            CastIdentityResponse(listOf(CastIdentity("701", "cast", "")), next = null)
        )
        val requestedLanguage = AtomicReference<String?>(null)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("episodes/${episode.id}/cast-languages") { _, _ -> MockRouteResponse(200, languageJson) }
            onRoute("episodes/${episode.id}/cast") { ctx, _ ->
                requestedLanguage.set(ctx.queryParameters["language"])
                MockRouteResponse(200, castJson)
            }
        }
        val vm = mainDispatcherRule.track(EpisodeDetailViewModel(kit, ItemBatchFetcher(kit)))

        vm.fetchEpisodeDetails(episode.id)
        awaitUntil { vm.state.value.cast.isNotEmpty() }

        assertNull(requestedLanguage.get())
        assertEquals("701", vm.state.value.cast.first().id)
        assertNull(vm.state.value.errorMessage)
    }

    @Test
    fun episodeDetailFallsBackToDefaultCastWhenLanguageDiscoveryFails() = runBlocking {
        val seedKit = mockKit()
        val episode = seedKit.mockState!!.episodes.first()
        val castJson = json.encodeToString(
            CastIdentityResponse(listOf(CastIdentity("701", "cast", "")), next = null)
        )
        val requestedLanguage = AtomicReference<String?>("not-called")
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("episodes/${episode.id}/cast-languages") { _, _ -> MockRouteResponse(500, "{}") }
            onRoute("episodes/${episode.id}/cast") { ctx, _ ->
                requestedLanguage.set(ctx.queryParameters["language"])
                MockRouteResponse(200, castJson)
            }
        }
        val vm = mainDispatcherRule.track(EpisodeDetailViewModel(kit, ItemBatchFetcher(kit)))

        vm.fetchEpisodeDetails(episode.id)
        awaitUntil { vm.state.value.cast.isNotEmpty() }

        assertNull(requestedLanguage.get())
        assertEquals("701", vm.state.value.cast.first().id)
        assertNull(vm.state.value.errorMessage)
    }

    @Test
    fun episodeDetailFallsBackWhenJapaneseCastIsEmptyOrFails() = runBlocking {
        val seedKit = mockKit()
        val episode = seedKit.mockState!!.episodes.first()
        val languageJson = json.encodeToString(LanguageResponse(listOf(Language("Japanese", "ja", "jpn"))))
        val emptyCastJson = json.encodeToString(CastIdentityResponse(emptyList(), next = null))
        val defaultCastJson = json.encodeToString(
            CastIdentityResponse(listOf(CastIdentity("701", "cast", "")), next = null)
        )

        listOf(MockRouteResponse(200, emptyCastJson), MockRouteResponse(500, "{}")).forEach { japaneseCastResponse ->
            val japaneseCalls = AtomicReference(0)
            val defaultCalls = AtomicReference(0)
            val kit = KurozoraKit.mock {
                latencyMs = 0L
                jitterMs = 0L
                onRoute("episodes/${episode.id}/cast-languages") { _, _ -> MockRouteResponse(200, languageJson) }
                onRoute("episodes/${episode.id}/cast") { ctx, _ ->
                    if (ctx.queryParameters["language"] == "ja") {
                        japaneseCalls.set(japaneseCalls.get() + 1)
                        japaneseCastResponse
                    } else {
                        defaultCalls.set(defaultCalls.get() + 1)
                        MockRouteResponse(200, defaultCastJson)
                    }
                }
            }
            val vm = mainDispatcherRule.track(EpisodeDetailViewModel(kit, ItemBatchFetcher(kit)))

            vm.fetchEpisodeDetails(episode.id)
            awaitUntil { vm.state.value.cast.isNotEmpty() }

            assertEquals(1, japaneseCalls.get())
            assertEquals(1, defaultCalls.get())
            assertEquals("701", vm.state.value.cast.first().id)
            assertNull(vm.state.value.errorMessage)
        }
    }

    // -- Watch history ------------------------------------------------------------------------

    @Test
    fun episodeViewingsCanBeAddedAndRemoved() = runBlocking {
        val kit = mockKit()
        val vm = mainDispatcherRule.track(EpisodeDetailViewModel(kit, ItemBatchFetcher(kit)))
        vm.fetchEpisodeDetails("100")
        awaitUntil { vm.state.value.episode?.id == "100" }

        vm.loadViewings()
        awaitUntil { vm.state.value.viewings != null }
        val before = vm.state.value.viewings!!.size
        assertTrue(before >= 1)

        val (watched, error) = vm.addViewings(ViewingDatePrecision.DAY, 1_710_000_000L, times = 2)
        assertNull(error)
        assertEquals(true, watched)
        assertEquals(before + 2, vm.state.value.viewings!!.size)

        vm.state.value.viewings!!.map { it.id }.forEach { id -> vm.deleteViewing(id) }
        assertTrue(vm.state.value.viewings!!.isEmpty())
        assertFalse(vm.state.value.isMutatingViewings)
    }

    @Test
    fun unknownDateViewingsSendNoDate() {
        assertNull(ViewingDateSupport.watchedAtSeconds(ViewingDatePrecision.UNKNOWN, 0L, 10, 30))
        val utc = ZoneOffset.UTC
        val dayMillis = LocalDate.of(2026, 3, 4).atStartOfDay(utc).toInstant().toEpochMilli()
        assertEquals(
            LocalDate.of(2026, 3, 4).atTime(12, 0).toEpochSecond(utc),
            ViewingDateSupport.watchedAtSeconds(ViewingDatePrecision.DAY, dayMillis, 3, 3, utc),
        )
        assertEquals(
            LocalDate.of(2026, 3, 4).atTime(21, 15).toEpochSecond(utc),
            ViewingDateSupport.watchedAtSeconds(ViewingDatePrecision.EXACT, dayMillis, 21, 15, utc),
        )
        assertEquals(100L, ViewingDateSupport.clampToNow(500L, nowSeconds = 100L))
    }

    @Test
    fun journalGroupsByDayNewestFirstWithUndatedLast() {
        val zone = ZoneId.of("UTC")
        val day1 = LocalDate.of(2026, 1, 1).atTime(9, 0).toEpochSecond(ZoneOffset.UTC)
        val day2 = LocalDate.of(2026, 1, 2).atTime(9, 0).toEpochSecond(ZoneOffset.UTC)
        val days = groupJournal(
            listOf(
                viewing("1", "100", day1, ViewingDatePrecision.EXACT),
                viewing("2", "101", null, ViewingDatePrecision.UNKNOWN),
                viewing("3", "102", day2, ViewingDatePrecision.DAY),
                viewing("4", "103", day2 + 60, ViewingDatePrecision.EXACT),
            ),
            zone,
        )
        assertEquals(listOf(LocalDate.of(2026, 1, 2), LocalDate.of(2026, 1, 1), null), days.map { it.day })
        assertEquals(listOf("4", "3"), days[0].viewings.map { it.id })
        assertEquals(listOf("2"), days[2].viewings.map { it.id })
    }

    @Test
    fun upNextLoadsEachTab() = runBlocking {
        val kit = mockKit()
        val vm = mainDispatcherRule.track(UpNextViewModel(kit, ItemBatchFetcher(kit)))
        assertEquals(UpNextTab.JOURNAL, UpNextTab.fromRouteKey("journal"))
        assertEquals(UpNextTab.UP_NEXT, UpNextTab.fromRouteKey("nope"))

        vm.selectTab(UpNextTab.UP_NEXT)
        awaitUntil { !vm.state.value.upNext.isLoading && (vm.state.value.upNext.totalCount > 0 || vm.state.value.upNext.error != null) }
        assertNull(vm.state.value.upNext.error)

        vm.selectTab(UpNextTab.JOURNAL)
        awaitUntil { !vm.state.value.journal.isLoading && vm.state.value.journal.totalCount > 0 }
        val episodeId = vm.state.value.journal.items.first().relationships.episodeId
        assertNotNull(episodeId)
        awaitUntil { vm.state.value.journalEpisodes.containsKey(episodeId) }
        assertEquals(UpNextTab.JOURNAL, vm.state.value.activeTab)
    }

    // -- Library embeds -----------------------------------------------------------------------

    @Test
    fun libraryEmbedsCanBeCreatedEditedAndDeleted() = runBlocking {
        val kit = mockKit()
        val vm = mainDispatcherRule.track(LibraryEmbedsViewModel(kit))
        vm.load()
        awaitUntil { vm.state.value.hasLoaded }
        assertTrue(vm.state.value.embeds.isEmpty())

        val created = vm.create()
        assertNotNull(created)
        assertEquals(1, vm.state.value.embeds.size)

        val saved = vm.save(
            created!!.id,
            LibraryEmbedUpdate(
                status = KKLibrary.Status.COMPLETED,
                layout = LibraryEmbedLayout.GRID,
                titleCount = 12,
                websites = listOf("https://example.com"),
            ),
        )
        assertTrue(saved)
        val attrs = vm.state.value.embeds.single().attributes
        assertEquals(KKLibrary.Status.COMPLETED, attrs.libraryStatus)
        assertEquals(LibraryEmbedLayout.GRID, attrs.layout)
        assertEquals(12, attrs.titleCount)
        assertEquals(listOf("https://example.com"), attrs.websites)

        assertTrue(vm.delete(created.id))
        assertTrue(vm.state.value.embeds.isEmpty())
        assertTrue(vm.state.value.mutatingIds.isEmpty())
    }

    @Test
    fun libraryEmbedCreationStopsAtTheLimit() = runBlocking {
        val kit = mockKit()
        val vm = mainDispatcherRule.track(LibraryEmbedsViewModel(kit))
        vm.load()
        awaitUntil { vm.state.value.hasLoaded }
        repeat(LibraryEmbed.MAXIMUM_EMBEDS) { assertNotNull(vm.create()) }
        assertFalse(vm.state.value.canCreate)
        assertNull(vm.create())
        assertEquals(LibraryEmbed.MAXIMUM_EMBEDS, vm.state.value.embeds.size)
    }

    @Test
    fun websitesAreNormalizedToOrigins() {
        assertEquals("https://example.com", normalizeWebsite("example.com/"))
        assertEquals("http://blog.example.com", normalizeWebsite(" HTTP://Blog.Example.com/path "))
        assertNull(normalizeWebsite(""))
        assertNull(normalizeWebsite("not a site"))
        assertNull(normalizeWebsite("intranet"))
    }
}
