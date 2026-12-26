package app.kurozora.core.feed

import app.kurozora.core.feed.gifs.FavoriteGifStore
import app.kurozora.core.feed.gifs.FeedGif
import app.kurozora.core.feed.gifs.GifPage
import app.kurozora.core.feed.gifs.GifPicker
import app.kurozora.core.feed.gifs.GifSource
import app.kurozora.core.feed.gifs.UnavailableGifSource
import app.kurozora.core.settings.InMemoryKeyValueStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GifPickerTest {

    private class FakeGifs(var failing: Boolean = false, var failPageOne: Boolean = false) : GifSource {
        val searches = mutableListOf<Pair<String, Int>>()
        override val isAvailable = true
        override val providerName: String = "TestGif"
        override suspend fun trending(page: Int) = GifPage(listOf(gif("trend-$page")), hasMore = page == 0)
        override suspend fun search(query: String, page: Int): GifPage {
            searches += query to page
            if (failing || (failPageOne && page > 0)) error("offline")
            // Page 1 repeats the last GIF of page 0, as a live provider sometimes does.
            val gifs = (0..2).map { gif("$query-${page * 2 + it}") }
            return GifPage(gifs, hasMore = page == 0)
        }
    }

    private fun favorites(): FavoriteGifStore {
        val saved = InMemoryKeyValueStore()
        return FavoriteGifStore({ saved.getStringOrNull("gifs") }, { saved.putString("gifs", it) })
    }

    @Test
    fun aSearchWaitsForTypingToPauseAndOnlyTheLastWordIsSearched() = runTest {
        val source = FakeGifs()
        val picker = GifPicker(source, null, backgroundScope, debounceMillis = 400)

        picker.setQuery("ha")
        advanceTimeBy(200)
        picker.setQuery("hug")
        assertTrue(picker.state.value.isLoading)
        advanceTimeBy(399)
        runCurrent()
        assertTrue(source.searches.isEmpty())
        advanceTimeBy(2)
        runCurrent()

        assertEquals(listOf("hug" to 0), source.searches)
        assertEquals(listOf("hug-0", "hug-1", "hug-2"), picker.state.value.results.map { it.url })
        assertTrue(picker.state.value.hasMore)
    }

    @Test
    fun theNextPageAddsOnlyNewGifsAndStopsAtTheEnd() = runTest {
        val source = FakeGifs()
        val picker = GifPicker(source, null, backgroundScope)
        picker.openCategory("pat")
        runCurrent()

        picker.loadMore()
        runCurrent()
        assertEquals(listOf("pat-0", "pat-1", "pat-2", "pat-3", "pat-4"), picker.state.value.results.map { it.url })
        assertFalse(picker.state.value.hasMore)

        picker.loadMore()
        runCurrent()
        assertEquals(2, source.searches.size)
    }

    @Test
    fun aFailedSearchSaysSoAndRetryTriesAgain() = runTest {
        val source = FakeGifs(failing = true)
        val picker = GifPicker(source, null, backgroundScope)
        picker.openCategory("cry")
        runCurrent()
        assertTrue(picker.state.value.hasFailed)
        assertFalse(picker.state.value.isLoading)

        source.failing = false
        picker.retry()
        runCurrent()
        assertFalse(picker.state.value.hasFailed)
        assertEquals(3, picker.state.value.results.size)
    }

    @Test
    fun withoutAGifSearchNothingIsSearchedButFavoritesStillWork() = runTest {
        val store = favorites()
        val picker = GifPicker(UnavailableGifSource, store, backgroundScope)
        assertFalse(picker.state.value.canSearch)

        picker.setQuery("wave")
        advanceUntilIdle()
        assertFalse(picker.state.value.isLoading)
        assertTrue(picker.state.value.results.isEmpty())

        picker.toggleFavorite(gif("a"))
        picker.toggleFavorite(gif("b"))
        assertEquals(listOf("b", "a"), picker.state.value.favorites.map { it.url })
        picker.toggleFavorite(gif("a"))
        assertEquals(listOf("b"), store.favorites().map { it.url })
    }

    @Test
    fun aGifStarredInTheFeedShowsInTheComposer() = runTest {
        val store = favorites()
        val picker = GifPicker(UnavailableGifSource, store, backgroundScope)
        val version = store.version.value

        store.toggle(FeedGif("https://tenor.com/view/wave-1", "https://media.tenor.com/wave.gif"))
        assertTrue(store.version.value > version)
        assertTrue(store.isFavorite("https://tenor.com/view/wave-1"))

        picker.refreshFavorites()
        assertEquals("https://media.tenor.com/wave.gif", picker.state.value.favorites.single().previewUrl)
    }

    @Test
    fun trendingLoadsAndPaginationFailurePreservesResultsWithRetry() = runTest {
        val source = FakeGifs(failPageOne = true)
        val picker = GifPicker(source, null, backgroundScope)
        assertEquals("TestGif", picker.state.value.providerName)

        picker.openTrending()
        runCurrent()
        assertTrue(picker.state.value.isShowingTrending)
        assertEquals(listOf("trend-0"), picker.state.value.results.map { it.url })

        picker.openCategory("dance")
        runCurrent()
        assertFalse(picker.state.value.isShowingTrending)
        assertEquals(3, picker.state.value.results.size)

        picker.loadMore()
        runCurrent()
        assertTrue(picker.state.value.hasLoadMoreError)
        assertEquals(3, picker.state.value.results.size)

        source.failPageOne = false
        picker.retryLoadMore()
        runCurrent()
        assertFalse(picker.state.value.hasLoadMoreError)
        assertEquals(5, picker.state.value.results.size)
    }

    private companion object {
        fun gif(id: String) = FeedGif(url = id, previewUrl = "$id.gif")
    }
}
