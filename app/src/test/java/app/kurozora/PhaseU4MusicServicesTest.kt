package app.kurozora

import app.kurozora.core.media.MusicPlaybackMode
import app.kurozora.core.media.MusicPreviewSource
import app.kurozora.core.media.MusicStreamingService
import app.kurozora.core.media.SongLinkResolver
import app.kurozora.core.media.SongPreviewHttpClient
import app.kurozora.core.media.SongPreviewResolver
import app.kurozora.core.media.SyncedLyricsHelper
import app.kurozora.core.media.parseDeezerSearchPreviewUrl
import app.kurozora.core.media.parseOdesliLinksByPlatform
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.components.buildYouTubeMusicIframeHtml
import app.kurozora.ui.components.sanitizeYouTubeMusicVideoId
import app.kurozora.ui.screens.profile.settings.SettingsCategory
import app.kurozora.ui.screens.profile.settings.SettingsPrefKeys
import app.kurozora.ui.screens.profile.settings.buildSettingsSearchIndex
import app.kurozora.ui.screens.profile.settings.filterSettingsSearch
import app.kurozora.test.ResourceStrings
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.runBlocking
import kurozorakit.data.models.song.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class PhaseU4MusicServicesTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeHttpClient(
        private val responder: suspend (url: String) -> String?,
    ) : SongPreviewHttpClient {
        val requestedUrls = mutableListOf<String>()
        override suspend fun getText(url: String): String? {
            requestedUrls += url
            return responder(url)
        }
    }

    private fun sampleSong(
        id: String = "u4-song",
        title: String = "We Are!",
        artist: String = "Hiroshi Kitadani",
        amId: Long? = null,
        spotifyId: String? = null,
        youtubeId: String? = null,
        deezerId: Long? = null,
        amazonId: String? = null,
    ): Song = Song(
        id = id,
        type = "songs",
        href = "/v1/songs/$id",
        attributes = Song.Attributes(
            title = title,
            artist = artist,
            amID = amId,
            spotifyID = spotifyId,
            youtubeID = youtubeId,
            deezerID = deezerId,
            amazonID = amazonId,
        ),
    )

    private fun findMainDir(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    private fun findProguardFile(): File =
        listOf(File("proguard-rules.pro"), File("app/proguard-rules.pro")).first { it.exists() }

    // -------------------------------------------------------------------------
    // 1. Enums, SettingsManager Persistence, Reset & KurozoraAppState Routing
    // -------------------------------------------------------------------------

    @Test
    fun musicPreferences_roundTripPersistAndResetCleanly() {
        // Round-trip every enum value + fallback on unknown/blank
        MusicPlaybackMode.entries.forEach { mode ->
            assertEquals(mode, MusicPlaybackMode.fromKey(mode.key))
        }
        assertEquals(MusicPlaybackMode.IN_APP_PREVIEW, MusicPlaybackMode.fromKey("invalid"))
        assertEquals(MusicPlaybackMode.IN_APP_PREVIEW, MusicPlaybackMode.fromKey(null))

        MusicStreamingService.entries.forEach { svc ->
            assertEquals(svc, MusicStreamingService.fromKey(svc.key))
            assertEquals(svc, MusicStreamingService.fromKey(svc.displayName))
        }
        assertEquals(MusicStreamingService.AUTO, MusicStreamingService.fromKey("unknown"))

        MusicPreviewSource.entries.forEach { src ->
            assertEquals(src, MusicPreviewSource.fromKey(src.key))
        }
        assertEquals(MusicPreviewSource.AUTO, MusicPreviewSource.fromKey(""))

        // Persist across cold restart in SettingsManager & KurozoraAppState
        val store = InMemoryKeyValueStore()
        val sm1 = SettingsManager(store)
        val appState1 = KurozoraAppState(settingsManager = sm1)
        assertEquals(MusicPlaybackMode.IN_APP_PREVIEW, appState1.musicPlaybackMode)
        assertEquals(MusicStreamingService.AUTO, appState1.preferredMusicService)
        assertEquals(MusicPreviewSource.AUTO, appState1.musicPreviewSource)

        appState1.updateMusicPlaybackMode(MusicPlaybackMode.IN_APP_YOUTUBE_VIDEO)
        appState1.updatePreferredMusicService(MusicStreamingService.YOUTUBE_MUSIC)
        appState1.updateMusicPreviewSource(MusicPreviewSource.DEEZER)

        val sm2 = SettingsManager(store)
        val appState2 = KurozoraAppState(settingsManager = sm2)
        assertEquals(MusicPlaybackMode.IN_APP_YOUTUBE_VIDEO, appState2.musicPlaybackMode)
        assertEquals(MusicStreamingService.YOUTUBE_MUSIC, appState2.preferredMusicService)
        assertEquals(MusicPreviewSource.DEEZER, appState2.musicPreviewSource)

        // resetLocalPreferences restores all 3 cleanly
        appState2.resetLocalPreferences()
        assertEquals(MusicPlaybackMode.IN_APP_PREVIEW, appState2.musicPlaybackMode)
        assertEquals(MusicStreamingService.AUTO, appState2.preferredMusicService)
        assertEquals(MusicPreviewSource.AUTO, appState2.musicPreviewSource)
        assertEquals(MusicPlaybackMode.IN_APP_PREVIEW, sm2.getMusicPlaybackMode())
        assertEquals(MusicStreamingService.AUTO, sm2.getPreferredMusicService())
        assertEquals(MusicPreviewSource.AUTO, sm2.getMusicPreviewSource())
    }

    @Test
    fun appStatePlayAction_routesVideoModeExternalModeAndFallbackCleanly() {
        val appState = KurozoraAppState()
        val songWithYt = sampleSong(id = "s-yt", youtubeId = "dQw4w9WgXcQ")
        val songWithoutYt = sampleSong(id = "s-no-yt", youtubeId = null)

        // 1. IN_APP_YOUTUBE_VIDEO with youtubeID opens overlay in Full Video mode
        appState.updateMusicPlaybackMode(MusicPlaybackMode.IN_APP_YOUTUBE_VIDEO)
        appState.playOrPauseSong(songWithYt)
        assertTrue(appState.isFullscreenVideoMode)
        assertTrue(appState.isLyricsOverlayOpen)
        assertEquals("s-yt", appState.nowPlayingSong?.id)

        // Updating YouTube playback state & stopping resets all YouTube flags
        appState.updateYoutubePlaybackState(positionMs = 42_000L, durationMs = 215_000L, isPlaying = true)
        assertEquals(42_000L, appState.youtubePlaybackPositionMs)
        assertEquals(215_000L, appState.youtubePlaybackDurationMs)
        assertTrue(appState.isYoutubeVideoPlaying)

        appState.stopSongPlayback()
        assertFalse(appState.isFullscreenVideoMode)
        assertFalse(appState.isLyricsOverlayOpen)
        assertEquals(0L, appState.youtubePlaybackPositionMs)
        assertEquals(0L, appState.youtubePlaybackDurationMs)
        assertFalse(appState.isYoutubeVideoPlaying)

        // 2. IN_APP_YOUTUBE_VIDEO without youtubeID gracefully falls back to 30s preview
        appState.playOrPauseSong(songWithoutYt)
        assertFalse(appState.isFullscreenVideoMode)
        assertTrue(appState.isSongPlaying)
        assertEquals("s-no-yt", appState.nowPlayingSong?.id)
        appState.stopSongPlayback()

        // 3. OPEN_PREFERRED_SERVICE invokes external launcher with configured service
        appState.updateMusicPlaybackMode(MusicPlaybackMode.OPEN_PREFERRED_SERVICE)
        appState.updatePreferredMusicService(MusicStreamingService.SPOTIFY)
        var openedPair: Pair<String, MusicStreamingService>? = null
        appState.handleSongPlayAction(
            song = songWithYt,
            onOpenExternalSong = { song, svc -> openedPair = song.id to svc },
        )
        assertEquals("s-yt" to MusicStreamingService.SPOTIFY, openedPair)
        assertNull("External launch should not start in-app preview", appState.nowPlayingSong)
    }

    // -------------------------------------------------------------------------
    // 2. ExternalLinkUtils Separated YouTube Music vs YouTube & Preferred Service
    // -------------------------------------------------------------------------

    @Test
    fun externalLinkUtils_separatesYoutubeMusicAndYoutubeAndResolvesPreferredService() {
        assertEquals(
            listOf("Apple Music", "Spotify", "YouTube Music", "YouTube", "Deezer", "Amazon Music"),
            ExternalLinkUtils.SongStreamingServices,
        )

        val songWithYt = sampleSong(title = "Idol", artist = "YOASOBI", youtubeId = "ZRtdQ81jPUQ")
        assertEquals(
            "https://music.youtube.com/watch?v=ZRtdQ81jPUQ",
            ExternalLinkUtils.buildSongServiceUrl(songWithYt, MusicStreamingService.YOUTUBE_MUSIC),
        )
        assertEquals(
            "https://www.youtube.com/watch?v=ZRtdQ81jPUQ",
            ExternalLinkUtils.buildSongServiceUrl(songWithYt, MusicStreamingService.YOUTUBE),
        )
        assertEquals(
            "https://music.youtube.com/watch?v=ZRtdQ81jPUQ",
            ExternalLinkUtils.buildSongServiceUrl(songWithYt, "YouTube Music"),
        )
        assertEquals(
            "https://www.youtube.com/watch?v=ZRtdQ81jPUQ",
            ExternalLinkUtils.buildSongServiceUrl(songWithYt, "YouTube"),
        )

        val songNoIds = sampleSong(title = "Idol", artist = "YOASOBI")
        assertTrue(
            ExternalLinkUtils.buildSongServiceUrl(songNoIds, MusicStreamingService.YOUTUBE_MUSIC)
                .startsWith("https://music.youtube.com/search?q=")
        )
        assertTrue(
            ExternalLinkUtils.buildSongServiceUrl(songNoIds, MusicStreamingService.YOUTUBE)
                .startsWith("https://www.youtube.com/results?search_query=")
        )

        // Preferred service resolution: explicit preference beats AUTO
        val spotifyOnlySong = sampleSong(spotifyId = "sp999")
        assertEquals(
            MusicStreamingService.SPOTIFY,
            ExternalLinkUtils.resolvePreferredStreamingService(spotifyOnlySong, MusicStreamingService.AUTO),
        )
        assertEquals(
            MusicStreamingService.DEEZER,
            ExternalLinkUtils.resolvePreferredStreamingService(spotifyOnlySong, MusicStreamingService.DEEZER),
        )
        assertEquals("Spotify", SyncedLyricsHelper.preferredExternalService(spotifyOnlySong))
        assertEquals(
            "YouTube Music",
            SyncedLyricsHelper.preferredExternalService(spotifyOnlySong, MusicStreamingService.YOUTUBE_MUSIC),
        )
    }

    // -------------------------------------------------------------------------
    // 3. SongPreviewResolver Priority Order & Deezer Public Search Fallback
    // -------------------------------------------------------------------------

    @Test
    fun songPreviewResolver_honorsPreviewSourcePriorityAndDeezerSearchFallback() = runBlocking {
        // Pure parser checks for Deezer Search payload
        val deezerSearchJson = """
            {"data": [
                {"id": 1, "preview": ""},
                {"id": 2, "preview": "https://cdns-preview-d.dzcdn.net/stream/search-hit.mp3"}
            ]}
        """.trimIndent()
        assertEquals(
            "https://cdns-preview-d.dzcdn.net/stream/search-hit.mp3",
            parseDeezerSearchPreviewUrl(deezerSearchJson),
        )
        assertNull(parseDeezerSearchPreviewUrl("""{"data": []}"""))
        assertNull(parseDeezerSearchPreviewUrl("bad json"))

        // Song having BOTH Apple Music and Deezer IDs
        val dualSong = sampleSong(id = "dual", title = "Otonoke", artist = "Creepy Nuts", amId = 1001L, deezerId = 2002L)
        val http = FakeHttpClient { url ->
            when {
                url.startsWith("https://itunes.apple.com/lookup?id=1001") ->
                    """{"resultCount":1,"results":[{"previewUrl":"https://itunes.example/dual.m4a"}]}"""
                url == "https://api.deezer.com/track/2002" ->
                    """{"id":2002,"preview":"https://dzcdn.example/dual.mp3"}"""
                else -> null
            }
        }
        val resolver = SongPreviewResolver(http)

        // DEEZER mode prioritizes Deezer Track first (and caches separately from APPLE_MUSIC / AUTO!)
        val deezerFirst = resolver.resolvePreview(dualSong, MusicPreviewSource.DEEZER)
        assertNotNull(deezerFirst)
        assertEquals("https://dzcdn.example/dual.mp3", deezerFirst!!.url)
        assertEquals(SongPreviewResolver.LABEL_DEEZER, deezerFirst.sourceLabel)
        assertEquals("https://api.deezer.com/track/2002", http.requestedUrls.first())

        // APPLE_MUSIC mode on same song prioritizes Apple Music instead of returning DEEZER cache!
        val appleFirst = resolver.resolvePreview(dualSong, MusicPreviewSource.APPLE_MUSIC)
        assertNotNull(appleFirst)
        assertEquals("https://itunes.example/dual.m4a", appleFirst!!.url)
        assertEquals(SongPreviewResolver.LABEL_APPLE_MUSIC, appleFirst.sourceLabel)

        // DEEZER mode without deezerID uses Deezer public search fallback
        val searchOnlyHttp = FakeHttpClient { url ->
            if (url.startsWith("https://api.deezer.com/search?q=")) deezerSearchJson else null
        }
        val searchSong = sampleSong(id = "no-dz-id", title = "Bling-Bang-Bang-Born", artist = "Creepy Nuts")
        val deezerSearchHit = SongPreviewResolver(searchOnlyHttp).resolvePreview(searchSong, MusicPreviewSource.DEEZER)
        assertNotNull(deezerSearchHit)
        assertEquals("https://cdns-preview-d.dzcdn.net/stream/search-hit.mp3", deezerSearchHit!!.url)
        assertEquals(SongPreviewResolver.LABEL_DEEZER, deezerSearchHit.sourceLabel)
        assertEquals(1, searchOnlyHttp.requestedUrls.size)
        assertTrue(searchOnlyHttp.requestedUrls[0].startsWith("https://api.deezer.com/search?q="))
    }

    // -------------------------------------------------------------------------
    // 4. SongLinkResolver (Direct Bypass, Odesli Parsing & Cache, Graceful Fallback)
    // -------------------------------------------------------------------------

    @Test
    fun songLinkResolver_bypassesDirectIdsCachesOdesliAndFallsBackGracefully() = runBlocking {
        // Pure parser test
        val odesliPayload = """
            {
              "linksByPlatform": {
                "spotify": { "url": "https://open.spotify.com/track/resolvedSp123" },
                "youtubeMusic": { "url": "https://music.youtube.com/watch?v=resolvedYt1" },
                "deezer": { "url": "https://www.deezer.com/track/77777" }
              }
            }
        """.trimIndent()
        val parsed = parseOdesliLinksByPlatform(odesliPayload)
        assertEquals("https://open.spotify.com/track/resolvedSp123", parsed["spotify"])
        assertEquals("https://music.youtube.com/watch?v=resolvedYt1", parsed["youtubeMusic"])

        // 1. Direct ID bypasses network completely
        val networkCalls = AtomicInteger(0)
        val resolver = SongLinkResolver { _ ->
            networkCalls.incrementAndGet()
            odesliPayload
        }
        val appleOnlySong = sampleSong(id = "am-only", title = "Idol", artist = "YOASOBI", amId = 555111L)
        val directApple = resolver.resolveServiceUrl(appleOnlySong, MusicStreamingService.APPLE_MUSIC)
        assertEquals("https://music.apple.com/song/555111", directApple)
        assertEquals(0, networkCalls.get())

        // 2. Missing target ID (Spotify) resolves via Odesli using Apple Music seed URL & caches map
        val resolvedSpotify = resolver.resolveServiceUrl(appleOnlySong, MusicStreamingService.SPOTIFY)
        assertEquals("https://open.spotify.com/track/resolvedSp123", resolvedSpotify)
        assertEquals(1, networkCalls.get())

        // Subsequent request for another missing platform (Deezer) hits cache with 0 extra network calls!
        val resolvedDeezer = resolver.resolveServiceUrl(appleOnlySong, MusicStreamingService.DEEZER)
        assertEquals("https://www.deezer.com/track/77777", resolvedDeezer)
        assertEquals(1, networkCalls.get())

        // 3. Network failure / exception silently falls back to official search URL
        val failingResolver = SongLinkResolver { _ -> throw RuntimeException("Simulated 429 timeout") }
        val fallbackSpotify = failingResolver.resolveServiceUrl(appleOnlySong, MusicStreamingService.SPOTIFY)
        assertTrue(
            "Expected official Spotify search fallback, got: $fallbackSpotify",
            fallbackSpotify.startsWith("https://open.spotify.com/search/"),
        )

        // 4. Song with zero platform IDs skips network and immediately returns search URL
        val zeroSeedCalls = AtomicInteger(0)
        val zeroSeedResolver = SongLinkResolver { _ ->
            zeroSeedCalls.incrementAndGet()
            odesliPayload
        }
        val bareSong = sampleSong(id = "bare", title = "Specialz", artist = "King Gnu")
        val bareFallback = zeroSeedResolver.resolveServiceUrl(bareSong, MusicStreamingService.SPOTIFY)
        assertEquals(0, zeroSeedCalls.get())
        assertTrue(bareFallback.startsWith("https://open.spotify.com/search/"))
    }

    // -------------------------------------------------------------------------
    // 5. Settings Search Index & Slug Aliases
    // -------------------------------------------------------------------------

    @Test
    fun settingsSearchAndCategorySlugs_indexAllThreeMusicPreferences() {
        assertEquals(SettingsCategory.PLAYBACK, SettingsCategory.fromSlug("music"))
        assertEquals(SettingsCategory.PLAYBACK, SettingsCategory.fromSlug("audio"))
        assertEquals(SettingsCategory.PLAYBACK, SettingsCategory.fromSlug("songs"))

        val index = buildSettingsSearchIndex(isAuthenticated = true)
        val spotifyHits = filterSettingsSearch(index, "spotify", ResourceStrings.English)
        assertTrue(spotifyHits.any { it.key == SettingsPrefKeys.PLAYBACK_MUSIC_MODE })
        assertTrue(spotifyHits.any { it.key == SettingsPrefKeys.PLAYBACK_MUSIC_SERVICE })
        assertTrue(spotifyHits.any { it.key == SettingsPrefKeys.PLAYBACK_PREVIEW_SOURCE })

        val fullSongHits = filterSettingsSearch(index, "full song", ResourceStrings.English)
        assertTrue(fullSongHits.all { it.category == SettingsCategory.PLAYBACK })
        assertTrue(fullSongHits.any { it.key == SettingsPrefKeys.PLAYBACK_MUSIC_MODE })
    }

    // -------------------------------------------------------------------------
    // 6. Static Play Store Compliance, Artwork & ProGuard Verification
    // -------------------------------------------------------------------------

    @Test
    fun youtubeMusicPlayerAndOverlay_satisfyPlayStoreComplianceAndArtworkRequirements() {
        // HTML builder & ID sanitizer checks
        assertEquals("dQw4w9WgXcQ", sanitizeYouTubeMusicVideoId("https://youtu.be/dQw4w9WgXcQ?t=42"))
        val html = buildYouTubeMusicIframeHtml("dQw4w9WgXcQ", autoPlay = true)
        assertTrue(html.contains("https://www.youtube.com/iframe_api"))
        assertTrue(html.contains("origin: 'https://kurozora.app'"))
        assertTrue(html.contains("strict-origin-when-cross-origin"))
        assertTrue(html.contains("YT.Player"))
        assertTrue(html.contains("KurozoraYtBridge"))

        val mainDir = findMainDir()
        val ytPlayerFile = File(mainDir, "java/app/kurozora/ui/components/InAppYouTubeMusicPlayer.kt")
        assertTrue("Missing InAppYouTubeMusicPlayer.kt", ytPlayerFile.exists())
        val ytSource = ytPlayerFile.readText()
        assertTrue("Must enforce >= 200.dp visible height", ytSource.contains("heightIn(min = 200.dp)"))
        assertTrue("Must pause on ON_PAUSE for foreground-only compliance", ytSource.contains("Lifecycle.Event.ON_PAUSE"))
        assertTrue(
            "Must load with https://kurozora.app baseUrl to prevent Error 153",
            ytSource.contains("loadDataWithBaseURL(\n                            \"https://kurozora.app\"") ||
                ytSource.contains("loadDataWithBaseURL(\"https://kurozora.app\""),
        )
        assertTrue("Must keep KurozoraYtBridge with @Keep", ytSource.contains("@Keep\nclass KurozoraYtBridge"))

        val shellFile = File(mainDir, "java/app/kurozora/ui/components/KurozoraShell.kt")
        val shellSource = shellFile.readText()
        val overlayStart = shellSource.indexOf("fun FullscreenLyricsOverlay(")
        assertTrue("FullscreenLyricsOverlay must exist in KurozoraShell.kt", overlayStart >= 0)
        val overlayEnd = shellSource.indexOf("fun GlobalAlertModal(", overlayStart)
        val overlayBody = shellSource.substring(overlayStart, overlayEnd)
        assertTrue("Overlay must render album artwork via AsyncImage", overlayBody.contains("AsyncImage("))
        assertTrue("Overlay must use placeholder_music_album fallback", overlayBody.contains("placeholder_music_album"))
        assertTrue("Overlay must use artwork backgroundColor tint", overlayBody.contains("attrs.artwork?.backgroundColor"))
        assertTrue("Overlay must always render the large hero artwork", overlayBody.contains("item(key = \"hero_album_artwork\")"))
        assertFalse("Hero artwork must not depend on lyrics or video state", overlayBody.contains("if (!isVideoMode && lyricLines.isEmpty())"))
        assertTrue("Overlay must use the tablet width breakpoint", overlayBody.contains("maxWidth >= 840.dp"))
        assertTrue("Overlay must use the desktop width breakpoint", overlayBody.contains("maxWidth >= 1200.dp"))
        assertTrue("Wide overlay content must cap its width", overlayBody.contains("widthIn(max ="))
        assertTrue("Compact hero artwork must be accounted for during lyric auto-scroll", overlayBody.contains("heroListItemOffset = if (isWideLayout) 0 else 1"))
        assertTrue("Overlay must mount InAppYouTubeMusicPlayer in video mode", overlayBody.contains("InAppYouTubeMusicPlayer("))
        assertFalse(
            "Overlay must not render the redundant music_listen_full_on button",
            overlayBody.contains("music_listen_full_on"),
        )
        assertTrue(
            "Overlay must render authentic brand vector icons via brandIconRes()",
            overlayBody.contains("brandIconRes()"),
        )
        assertTrue(
            "KurozoraShell must map Apple Music & Spotify brand vector drawables",
            shellSource.contains("ic_brand_apple_music") && shellSource.contains("ic_brand_spotify"),
        )

        val proguardFile = findProguardFile()
        val proguardText = proguardFile.readText()
        assertTrue("ProGuard must preserve KurozoraYtBridge", proguardText.contains("KurozoraYtBridge"))
        assertTrue("ProGuard must preserve @JavascriptInterface methods", proguardText.contains("JavascriptInterface"))
    }
}
