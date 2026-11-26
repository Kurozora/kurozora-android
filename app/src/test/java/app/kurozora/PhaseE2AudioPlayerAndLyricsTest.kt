package app.kurozora

import app.kurozora.core.media.PlatformAudioEngine
import app.kurozora.core.media.SongAudioPlayerManager
import app.kurozora.core.media.SongPreviewHttpClient
import app.kurozora.core.media.SongPreviewResolver
import app.kurozora.core.media.SyncedLyricsHelper
import app.kurozora.core.media.WordHighlightState
import app.kurozora.core.media.parseDeezerPreviewUrl
import app.kurozora.core.media.parseItunesPreviewUrl
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.song.lyric.SongLyric
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhaseE2AudioPlayerAndLyricsTest {

    private class FakeHttpClient(
        private val responder: suspend (url: String) -> String?,
    ) : SongPreviewHttpClient {
        val requestedUrls = mutableListOf<String>()

        override suspend fun getText(url: String): String? {
            requestedUrls += url
            return responder(url)
        }
    }

    private class FakeAudioEngine(
        private val autoPrepareDurationMs: Long? = 29_800L,
    ) : PlatformAudioEngine {
        data class PrepareCall(
            val url: String,
            val onPrepared: (Long) -> Unit,
            val onCompletion: () -> Unit,
            val onError: (String) -> Unit,
            val onExternalPause: () -> Unit,
        )

        val prepareCalls = mutableListOf<PrepareCall>()
        var pauseCount = 0
        var resumeCount = 0
        var stopCount = 0
        val seekHistory = mutableListOf<Long>()

        var positionMs: Long = 0L
        var duration: Long = 0L
        var playing: Boolean = false

        override fun prepareAndPlay(
            url: String,
            onPrepared: (durationMs: Long) -> Unit,
            onCompletion: () -> Unit,
            onError: (message: String) -> Unit,
            onExternalPause: () -> Unit,
        ) {
            val call = PrepareCall(url, onPrepared, onCompletion, onError, onExternalPause)
            prepareCalls += call
            if (autoPrepareDurationMs != null) {
                duration = autoPrepareDurationMs
                positionMs = 0L
                playing = true
                onPrepared(autoPrepareDurationMs)
            }
        }

        override fun pause() {
            pauseCount++
            playing = false
        }

        override fun resume() {
            resumeCount++
            playing = true
        }

        override fun seekTo(positionMs: Long) {
            this.positionMs = positionMs
            seekHistory += positionMs
        }

        override fun stop() {
            stopCount++
            playing = false
            positionMs = 0L
            duration = 0L
        }

        override fun currentPositionMs(): Long = positionMs
        override fun durationMs(): Long = duration
        override fun isPlaying(): Boolean = playing
    }

    private fun sampleSong(
        id: String = "21189",
        title: String = "We Are!",
        artist: String = "Hiroshi Kitadani",
        amId: Long? = 1440857781L,
        deezerId: Long? = 987654321L,
        spotifyId: String? = null,
        youtubeId: String? = null,
    ): Song = Song(
        id = id,
        type = "songs",
        href = "/v1/songs/$id",
        attributes = Song.Attributes(
            title = title,
            artist = artist,
            amID = amId,
            deezerID = deezerId,
            spotifyID = spotifyId,
            youtubeID = youtubeId,
        ),
    )

    @Test
    fun parseItunesAndDeezerPreviewUrlParsersHandleValidAndInvalidPayloads() {
        val itunesValid = """
            {"resultCount": 2, "results": [
                {"trackId": 1, "previewUrl": ""},
                {"trackId": 2, "previewUrl": "https://audio-ssl.itunes.apple.com/itunes-assets/sample.m4a"}
            ]}
        """.trimIndent()
        assertEquals(
            "https://audio-ssl.itunes.apple.com/itunes-assets/sample.m4a",
            parseItunesPreviewUrl(itunesValid),
        )
        assertNull(parseItunesPreviewUrl("""{"resultCount": 0, "results": []}"""))
        assertNull(parseItunesPreviewUrl("""{"results": [{"previewUrl": "ftp://invalid"}]}"""))
        assertNull(parseItunesPreviewUrl("not valid json"))

        val deezerValid = """
            {"id": 987654321, "title": "We Are!", "preview": "https://cdns-preview-a.dzcdn.net/stream/c-abc.mp3"}
        """.trimIndent()
        assertEquals(
            "https://cdns-preview-a.dzcdn.net/stream/c-abc.mp3",
            parseDeezerPreviewUrl(deezerValid),
        )
        assertNull(parseDeezerPreviewUrl("""{"id": 1, "preview": ""}"""))
        assertNull(parseDeezerPreviewUrl("""{"error": {"type": "DataException", "message": "no data", "code": 800}}"""))
        assertNull(parseDeezerPreviewUrl(""))
    }

    @Test
    fun songPreviewResolverWaterfallCoversAllThreeTiersAndJpFallback() = runTest {
        // Tier 1 (Default US hit)
        val tier1UsHttp = FakeHttpClient { url ->
            if (url == "https://itunes.apple.com/lookup?id=1440857781") {
                """{"resultCount":1,"results":[{"previewUrl":"https://itunes.example/us.m4a"}]}"""
            } else null
        }
        val r1 = SongPreviewResolver(tier1UsHttp).resolve(sampleSong(id = "s1"))
        assertNotNull(r1)
        assertEquals("https://itunes.example/us.m4a", r1!!.url)
        assertEquals(SongPreviewResolver.LABEL_APPLE_MUSIC, r1.sourceLabel)
        assertEquals(1, tier1UsHttp.requestedUrls.size)

        // Tier 1 (US miss -> JP fallback hit for JP-only anime OST)
        val tier1JpHttp = FakeHttpClient { url ->
            when (url) {
                "https://itunes.apple.com/lookup?id=1440857781" -> """{"resultCount":0,"results":[]}"""
                "https://itunes.apple.com/lookup?id=1440857781&country=JP" ->
                    """{"resultCount":1,"results":[{"previewUrl":"https://itunes.example/jp.m4a"}]}"""
                else -> null
            }
        }
        val r1Jp = SongPreviewResolver(tier1JpHttp).resolve(sampleSong(id = "s2"))
        assertNotNull(r1Jp)
        assertEquals("https://itunes.example/jp.m4a", r1Jp!!.url)
        assertEquals(SongPreviewResolver.LABEL_APPLE_MUSIC, r1Jp.sourceLabel)
        assertEquals(2, tier1JpHttp.requestedUrls.size)

        // Tier 2 (Tier 1 misses -> Deezer Public Track API hit)
        val tier2Http = FakeHttpClient { url ->
            when {
                url.startsWith("https://itunes.apple.com/lookup") -> """{"resultCount":0,"results":[]}"""
                url == "https://api.deezer.com/track/987654321" ->
                    """{"id":987654321,"preview":"https://dzcdn.example/track.mp3"}"""
                else -> null
            }
        }
        val r2 = SongPreviewResolver(tier2Http).resolve(sampleSong(id = "s3"))
        assertNotNull(r2)
        assertEquals("https://dzcdn.example/track.mp3", r2!!.url)
        assertEquals(SongPreviewResolver.LABEL_DEEZER, r2.sourceLabel)
        assertEquals(3, tier2Http.requestedUrls.size)

        // Tier 3 (No IDs -> iTunes Search default miss -> JP search hit)
        val tier3Http = FakeHttpClient { url ->
            when {
                url.contains("itunes.apple.com/search?") && url.contains("&country=JP") ->
                    """{"resultCount":1,"results":[{"previewUrl":"https://itunes.example/search-jp.m4a"}]}"""
                url.contains("itunes.apple.com/search?") -> """{"resultCount":0,"results":[]}"""
                else -> null
            }
        }
        val r3 = SongPreviewResolver(tier3Http).resolve(
            sampleSong(id = "s4", title = "Idol", artist = "YOASOBI", amId = null, deezerId = null)
        )
        assertNotNull(r3)
        assertEquals("https://itunes.example/search-jp.m4a", r3!!.url)
        assertEquals(SongPreviewResolver.LABEL_APPLE_MUSIC, r3.sourceLabel)
        assertEquals(2, tier3Http.requestedUrls.size)
        assertTrue(tier3Http.requestedUrls[0].contains("entity=song&limit=3"))

        // All tiers miss -> null (and misses are NOT cached permanently)
        var shouldSucceedNow = false
        val retryHttp = FakeHttpClient { url ->
            if (shouldSucceedNow && url == "https://api.deezer.com/track/987654321") {
                """{"preview":"https://dzcdn.example/recovered.mp3"}"""
            } else {
                null
            }
        }
        val retryResolver = SongPreviewResolver(retryHttp)
        val missSong = sampleSong(id = "s5", amId = null, deezerId = 987654321L, title = "", artist = "")
        assertNull(retryResolver.resolve(missSong))
        shouldSucceedNow = true
        val recovered = retryResolver.resolve(missSong)
        assertNotNull(recovered)
        assertEquals("https://dzcdn.example/recovered.mp3", recovered!!.url)
    }

    @Test
    fun songPreviewResolverCachesForTenMinutesAndExpiresCleanly() = runTest {
        var nowMs = 1_000_000L
        var callCount = 0
        val http = FakeHttpClient { _ ->
            callCount++
            """{"resultCount":1,"results":[{"previewUrl":"https://itunes.example/v$callCount.m4a"}]}"""
        }
        val resolver = SongPreviewResolver(
            httpClient = http,
            clockMs = { nowMs },
            cacheTtlMs = 10L * 60L * 1000L,
        )
        val song = sampleSong(id = "cache-song")

        val first = resolver.resolve(song)
        assertEquals("https://itunes.example/v1.m4a", first?.url)
        assertEquals(1, callCount)

        // 5 minutes later -> cache hit with 0 extra HTTP requests
        nowMs += 5L * 60L * 1000L
        val second = resolver.resolve(song)
        assertEquals("https://itunes.example/v1.m4a", second?.url)
        assertEquals(1, callCount)

        // 11 minutes total -> cache expired, re-fetches fresh HMAC/preview link
        nowMs += 6L * 60L * 1000L
        val third = resolver.resolve(song)
        assertEquals("https://itunes.example/v2.m4a", third?.url)
        assertEquals(2, callCount)
    }

    @Test
    fun audioPlayerManagerLifecycleTickerSeekCompletionAndStopWorkDeterministically() = runTest {
        val http = FakeHttpClient { _ ->
            """{"resultCount":1,"results":[{"previewUrl":"https://itunes.example/otonoke.m4a"}]}"""
        }
        val engine = FakeAudioEngine(autoPrepareDurationMs = 30_000L)
        val manager = SongAudioPlayerManager(
            previewResolver = SongPreviewResolver(http),
            audioEngine = engine,
            scope = backgroundScope,
            tickerIntervalMs = 100L,
        )
        val song = sampleSong(id = "601", title = "Otonoke", artist = "Creepy Nuts")

        manager.playOrToggle(song)
        runCurrent()

        assertEquals("601", manager.state.value.activeSong?.id)
        assertFalse(manager.state.value.isLoading)
        assertTrue(manager.state.value.isPlaying)
        assertEquals(30_000L, manager.state.value.durationMs)
        assertEquals(SongPreviewResolver.LABEL_APPLE_MUSIC, manager.state.value.previewSourceLabel)
        assertNull(manager.state.value.errorMessage)

        // Advance engine clock & verify 100ms ticker syncs positionMs smoothly
        engine.positionMs = 4_250L
        advanceTimeBy(100L)
        runCurrent()
        assertEquals(4_250L, manager.state.value.positionMs)

        // Pause stops the ticker and keeps position
        manager.togglePlayPause()
        assertFalse(manager.state.value.isPlaying)
        assertEquals(1, engine.pauseCount)
        engine.positionMs = 9_999L
        advanceTimeBy(300L)
        runCurrent()
        assertEquals(4_250L, manager.state.value.positionMs)

        // Seek clamps cleanly to 0..durationMs
        manager.seekTo(-500L)
        assertEquals(0L, manager.state.value.positionMs)
        manager.seekTo(99_999L)
        assertEquals(30_000L, manager.state.value.positionMs)
        manager.seekTo(12_345L)
        assertEquals(12_345L, manager.state.value.positionMs)
        assertEquals(listOf(0L, 30_000L, 12_345L), engine.seekHistory)

        // Resume restarts playback & ticker
        manager.togglePlayPause()
        assertTrue(manager.state.value.isPlaying)
        assertEquals(1, engine.resumeCount)
        engine.positionMs = 15_000L
        advanceTimeBy(100L)
        runCurrent()
        assertEquals(15_000L, manager.state.value.positionMs)

        // External pause (headphone unplug / focus loss) pauses state cleanly
        engine.prepareCalls.last().onExternalPause()
        assertFalse(manager.state.value.isPlaying)

        // Completion resets isPlaying = false and positionMs = 0
        manager.togglePlayPause()
        assertTrue(manager.state.value.isPlaying)
        engine.prepareCalls.last().onCompletion()
        assertFalse(manager.state.value.isPlaying)
        assertEquals(0L, manager.state.value.positionMs)

        // Stop releases engine & clears active song
        val stopsBefore = engine.stopCount
        manager.stop()
        assertNull(manager.state.value.activeSong)
        assertFalse(manager.state.value.isPlaying)
        assertFalse(manager.state.value.isLoading)
        assertEquals(0L, manager.state.value.positionMs)
        assertEquals(stopsBefore + 1, engine.stopCount)
    }

    @Test
    fun rapidSongSwitchGenerationGuardDiscardsStaleSongACallbacks() = runTest {
        val songAGate = CompletableDeferred<String?>()
        val http = FakeHttpClient { url ->
            when {
                url.contains("id=111") -> songAGate.await()
                url.contains("id=222") -> """{"resultCount":1,"results":[{"previewUrl":"https://itunes.example/songB.m4a"}]}"""
                else -> null
            }
        }
        val engine = FakeAudioEngine(autoPrepareDurationMs = null)
        val manager = SongAudioPlayerManager(
            previewResolver = SongPreviewResolver(http),
            audioEngine = engine,
            scope = backgroundScope,
        )
        val songA = sampleSong(id = "A", title = "Song A", amId = 111L, deezerId = null)
        val songB = sampleSong(id = "B", title = "Song B", amId = 222L, deezerId = null)

        // User taps Song A (still resolving)
        manager.playOrToggle(songA)
        runCurrent()
        assertEquals("A", manager.state.value.activeSong?.id)
        assertTrue(manager.state.value.isLoading)

        // User immediately taps Song B before Song A resolves
        manager.playOrToggle(songB)
        runCurrent()
        assertEquals("B", manager.state.value.activeSong?.id)
        assertEquals(1, engine.prepareCalls.size)
        assertEquals("https://itunes.example/songB.m4a", engine.prepareCalls[0].url)

        // Song A's delayed HTTP response arrives -> discarded!
        songAGate.complete("""{"resultCount":1,"results":[{"previewUrl":"https://itunes.example/songA.m4a"}]}""")
        runCurrent()
        assertEquals(1, engine.prepareCalls.size)
        assertEquals("B", manager.state.value.activeSong?.id)

        // Now test stale engine callback after switching from B -> C
        val songBPrepareCall = engine.prepareCalls[0]
        val songC = sampleSong(id = "C", title = "Song C", amId = 222L, deezerId = null)
        manager.playOrToggle(songC)
        runCurrent()
        assertEquals("C", manager.state.value.activeSong?.id)

        // Stale Song B onPrepared / onError callbacks must be ignored
        songBPrepareCall.onPrepared(25_000L)
        assertTrue(manager.state.value.isLoading)
        assertFalse(manager.state.value.isPlaying)
        songBPrepareCall.onError("stale error")
        assertNull(manager.state.value.errorMessage)

        // Song C's real onPrepared succeeds
        engine.prepareCalls.last().onPrepared(29_500L)
        assertFalse(manager.state.value.isLoading)
        assertTrue(manager.state.value.isPlaying)
        assertEquals(29_500L, manager.state.value.durationMs)
    }

    @Test
    fun errorStatesAndAppStateBridgeBehaveHonestly() = runTest {
        val failingHttp = FakeHttpClient { _ -> null }
        val engine = FakeAudioEngine(autoPrepareDurationMs = 30_000L)
        val manager = SongAudioPlayerManager(
            previewResolver = SongPreviewResolver(failingHttp),
            audioEngine = engine,
            scope = backgroundScope,
        )
        val song = sampleSong(id = "no-preview", amId = null, deezerId = null, spotifyId = "sp123")
        val appState = KurozoraAppState(songAudioPlayerManager = manager)

        // Open lyrics overlay before playback starts: initial idle manager state must NOT wipe nowPlayingSong
        appState.openSyncedLyricsOverlay(song)
        appState.syncAudioPlaybackState(manager.state.value)
        assertEquals("no-preview", appState.nowPlayingSong?.id)
        assertTrue(appState.isLyricsOverlayOpen)

        // Attempt to play song with no preview -> honest error synced into appState
        appState.playOrPauseSong(song)
        runCurrent()
        appState.syncAudioPlaybackState(manager.state.value)
        assertFalse(appState.isSongBuffering)
        assertFalse(appState.isSongPlaying)
        assertEquals(SongAudioPlayerManager.NO_PREVIEW_ERROR_MESSAGE, appState.songPlaybackError)
        assertEquals("Spotify", SyncedLyricsHelper.preferredExternalService(song))

        // Stop closes overlay and clears player cleanly
        appState.stopSongPlayback()
        assertNull(appState.nowPlayingSong)
        assertFalse(appState.isLyricsOverlayOpen)
        assertNull(appState.songPlaybackError)
    }

    @Test
    fun syncedLyricsHelpersHandleOffsetActiveLinesAndWordLevelTimings() {
        // Offset compensation
        assertEquals(5_500L, SyncedLyricsHelper.computeEffectiveLyricPositionMs(5_000L, 500))
        assertEquals(0L, SyncedLyricsHelper.computeEffectiveLyricPositionMs(200L, -1_000))
        assertEquals(4_500L, SyncedLyricsHelper.lyricTimestampToPlaybackMs(5_000L, 500))
        assertEquals(0L, SyncedLyricsHelper.lyricTimestampToPlaybackMs(200L, 500))

        val words = listOf(
            SongLyric.Word(beginMs = 1_000, endMs = 1_500, text = "We", trailingSpace = true),
            SongLyric.Word(beginMs = 1_501, endMs = 2_200, text = "Are!", trailingSpace = false),
        )
        val lines = listOf(
            SongLyric.Line(position = 0, beginMs = 1_000, endMs = 2_200, text = "We Are!", words = words),
            SongLyric.Line(position = 1, beginMs = 5_000, endMs = 8_000, text = "Second line"),
            SongLyric.Line(position = 2, beginMs = 10_000, endMs = 13_000, text = "Third line"),
        )

        // Before first timed line -> -1
        assertEquals(-1, SyncedLyricsHelper.findActiveLineIndex(lines, 500L))
        assertEquals(-1, SyncedLyricsHelper.findActiveLineIndex(emptyList(), 2_000L))
        // Exact boundary and mid-line matches
        assertEquals(0, SyncedLyricsHelper.findActiveLineIndex(lines, 1_000L))
        assertEquals(0, SyncedLyricsHelper.findActiveLineIndex(lines, 3_500L))
        assertEquals(1, SyncedLyricsHelper.findActiveLineIndex(lines, 5_000L))
        assertEquals(2, SyncedLyricsHelper.findActiveLineIndex(lines, 15_000L))

        // Word-level karaoke highlight states
        assertTrue(SyncedLyricsHelper.hasTimedWords(lines[0]))
        assertFalse(SyncedLyricsHelper.hasTimedWords(lines[1]))

        // At 1200ms: "We" is ACTIVE, "Are!" is UPCOMING
        assertEquals(
            WordHighlightState.ACTIVE,
            SyncedLyricsHelper.resolveWordHighlightState(words[0], 1_200L, lineIsActive = true, lineIsPast = false),
        )
        assertEquals(
            WordHighlightState.UPCOMING,
            SyncedLyricsHelper.resolveWordHighlightState(words[1], 1_200L, lineIsActive = true, lineIsPast = false),
        )

        // At 1800ms: "We" is SUNG, "Are!" is ACTIVE
        assertEquals(
            WordHighlightState.SUNG,
            SyncedLyricsHelper.resolveWordHighlightState(words[0], 1_800L, lineIsActive = true, lineIsPast = false),
        )
        assertEquals(
            WordHighlightState.ACTIVE,
            SyncedLyricsHelper.resolveWordHighlightState(words[1], 1_800L, lineIsActive = true, lineIsPast = false),
        )

        // Formatting & duration resolution
        assertEquals("00:00", SyncedLyricsHelper.formatPlaybackTime(0L))
        assertEquals("00:30", SyncedLyricsHelper.formatPlaybackTime(30_000L))
        assertEquals("02:05", SyncedLyricsHelper.formatPlaybackTime(125_400L))
    }
}
