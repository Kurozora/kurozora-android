package app.kurozora

import app.kurozora.core.network.ConnectivityStatus
import app.kurozora.core.network.StaticConnectivityObserver
import app.kurozora.ui.components.messages.FeedAttachment
import app.kurozora.ui.components.messages.FeedLinkPreviewResolver
import app.kurozora.ui.components.messages.hostOfUrl
import app.kurozora.ui.components.messages.isAnimatedMediaUrl
import app.kurozora.ui.components.messages.isDirectImageUrl
import app.kurozora.ui.components.messages.isGifSharePageUrl
import app.kurozora.ui.components.messages.parseFeedMessageContent
import app.kurozora.ui.components.messages.parseHexColorOrNull
import app.kurozora.ui.components.messages.parseOpenGraphHtml
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase P-3 unit tests covering:
 * 1. `FeedMessageTokenizer` (URL extraction, trailing punctuation stripping, deduplication,
 *    4-attachment cap, standalone image cleanup, direct image/GIF/Tenor/Giphy detection).
 * 2. `parseOpenGraphHtml` (OpenGraph, Twitter Card, `theme-color`, relative URL resolution,
 *    HTML entity decoding, `<title>` fallback).
 * 3. `FeedLinkPreviewResolver` (instant zero-HTTP direct image/GIF resolution, LRU cache hits,
 *    offline YouTube fallback, offline general URL guard).
 */
class PhaseP3DiscordEmbedsAndRepliesTest {

    @Test
    fun tokenizerExtractsLinksStripsTrailingPunctuationAndPreservesExactSpans() {
        val text = "Check out https://kurozora.app/anime/1! Also (https://example.com/path?a=1&b=2), " +
            "and https://en.wikipedia.org/wiki/One_Piece_(anime)."
        val parsed = parseFeedMessageContent(text)

        assertEquals(
            listOf(
                "https://kurozora.app/anime/1",
                "https://example.com/path?a=1&b=2",
                "https://en.wikipedia.org/wiki/One_Piece_(anime)",
            ),
            parsed.attachmentUrls,
        )
        assertEquals(3, parsed.links.size)
        parsed.links.forEach { span ->
            assertEquals(span.url, parsed.displayText.substring(span.start, span.end))
        }
    }

    @Test
    fun tokenizerDeduplicatesUrlsAndCapsAttachmentsAtFour() {
        val text = """
            https://kurozora.app/1
            https://kurozora.app/1
            https://kurozora.app/2
            https://kurozora.app/3
            https://kurozora.app/4
            https://kurozora.app/5
        """.trimIndent()

        val parsed = parseFeedMessageContent(text)

        assertEquals(
            listOf(
                "https://kurozora.app/1",
                "https://kurozora.app/2",
                "https://kurozora.app/3",
                "https://kurozora.app/4",
            ),
            parsed.attachmentUrls,
        )
        // All links in displayText remain clickable
        assertEquals(6, parsed.links.size)
    }

    @Test
    fun tokenizerHidesStandaloneDirectImageLineAndTrimsBlankLines() {
        val text = "Look at this awesome scene!\n\n\nhttps://media.tenor.com/abc123/luffy.gif\n\n"
        val parsed = parseFeedMessageContent(text)

        assertEquals("Look at this awesome scene!", parsed.displayText)
        assertTrue(parsed.links.isEmpty())
        assertEquals(listOf("https://media.tenor.com/abc123/luffy.gif"), parsed.attachmentUrls)
    }

    @Test
    fun tokenizerDetectsDirectImagesAnimatedMediaAndGifSharePages() {
        assertTrue(isDirectImageUrl("https://cdn.example.com/poster.png"))
        assertTrue(isDirectImageUrl("https://cdn.example.com/photo.JPEG?width=800#top"))
        assertTrue(isDirectImageUrl("https://media.tenor.com/abc/dance.gif"))
        assertTrue(isDirectImageUrl("https://media.tenor.com/abc/dance.webp"))
        assertFalse(isDirectImageUrl("https://kurozora.app/anime/one-piece"))
        assertFalse(isDirectImageUrl("https://example.png"))

        assertTrue(isAnimatedMediaUrl("https://cdn.example.com/reaction.gif?v=2"))
        assertTrue(isAnimatedMediaUrl("https://media.tenor.com/abc/reaction.webp"))
        assertTrue(isAnimatedMediaUrl("https://i.giphy.com/media/xyz/giphy.webp"))
        assertFalse(isAnimatedMediaUrl("https://cdn.example.com/static.png"))
        assertFalse(isAnimatedMediaUrl("https://cdn.example.com/static.webp"))

        assertTrue(isGifSharePageUrl("https://tenor.com/view/one-piece-luffy-gif-123456"))
        assertTrue(isGifSharePageUrl("https://giphy.com/gifs/anime-excited-abc123"))
        assertFalse(isGifSharePageUrl("https://media.tenor.com/abc/dance.gif"))
        assertFalse(isGifSharePageUrl("https://kurozora.app/feed"))

        assertEquals("media.tenor.com", hostOfUrl("https://media.tenor.com/abc/dance.gif"))
        assertEquals("kurozora.app", hostOfUrl("https://KUROZORA.APP/anime/1"))
    }

    @Test
    fun openGraphParserExtractsFullMetadataResolvesRelativeImagesAndDecodesEntities() {
        val html = """
            <!doctype html>
            <html>
            <head>
                <title>Fallback Title</title>
                <meta property="og:site_name" content="Kurozora &amp; Friends" />
                <meta content="One Piece &quot;Egghead&quot; Arc &#39;Live&#x27;" property="og:title" />
                <meta property='og:description' content='Luffy &amp; crew set sail &lt;today&gt;&nbsp;!' />
                <meta property="og:image" content="/assets/covers/one-piece.png" />
                <meta name="theme-color" content="#FF9300" />
                <meta name="twitter:card" content="summary_large_image" />
            </head>
            <body>Hello</body>
            </html>
        """.trimIndent()

        val meta = parseOpenGraphHtml(html, "https://kurozora.app/anime/one-piece")

        assertEquals("Kurozora & Friends", meta.siteName)
        assertEquals("One Piece \"Egghead\" Arc 'Live'", meta.title)
        assertEquals("Luffy & crew set sail <today> !", meta.description)
        assertEquals("https://kurozora.app/assets/covers/one-piece.png", meta.imageUrl)
        assertEquals("#FF9300", meta.themeColorHex)
        assertEquals("summary_large_image", meta.twitterCard)
    }

    @Test
    fun openGraphParserSupportsProtocolRelativeImagesAndTitleTagFallback() {
        val html = """
            <html>
            <head>
                <title>  Kurozora &#039;Charts&#039;  </title>
                <meta name="description" content="Top anime rankings &amp; stats" />
                <meta name="twitter:image" content="//cdn.example.com/a.jpg" />
            </head>
            </html>
        """.trimIndent()

        val meta = parseOpenGraphHtml(html, "https://kurozora.app/charts")

        assertEquals("Kurozora 'Charts'", meta.title)
        assertEquals("Top anime rankings & stats", meta.description)
        assertEquals("https://cdn.example.com/a.jpg", meta.imageUrl)
        assertNull(meta.siteName)
        assertNull(meta.twitterCard)
    }

    @Test
    fun resolverHandlesDirectImagesInstantlyWithoutNetworkAndCachesHits() = runBlocking {
        // Offline observer proves zero HTTP requests are attempted for direct images & cache hits.
        val offlineObserver = StaticConnectivityObserver(initialStatus = ConnectivityStatus.Offline)
        val resolver = FeedLinkPreviewResolver(offlineObserver)

        val gifUrl = "https://cdn.example.com/party.gif"
        val pngUrl = "https://cdn.example.com/poster.png"
        val tenorWebpUrl = "https://media.tenor.com/xyz/hype.webp"

        val gifAttachment = resolver.resolve(gifUrl)
        val gifAttachmentCached = resolver.resolve(gifUrl)
        val pngAttachment = resolver.resolve(pngUrl)
        val tenorWebpAttachment = resolver.resolve(tenorWebpUrl)

        assertTrue(gifAttachment is FeedAttachment.Image)
        assertEquals(FeedAttachment.Image(url = gifUrl, isGif = true), gifAttachment)
        assertSame(gifAttachment, gifAttachmentCached)

        assertEquals(FeedAttachment.Image(url = pngUrl, isGif = false), pngAttachment)
        assertEquals(FeedAttachment.Image(url = tenorWebpUrl, isGif = true), tenorWebpAttachment)
    }

    @Test
    fun resolverReturnsYouTubeCardOfflineAndGuardsGeneralWebUrlsOffline() = runBlocking {
        val offlineObserver = StaticConnectivityObserver(initialStatus = ConnectivityStatus.Offline)
        val resolver = FeedLinkPreviewResolver(offlineObserver)

        val ytUrl = "https://youtu.be/dQw4w9WgXcQ"
        val ytAttachment = resolver.resolve(ytUrl)
        assertTrue(ytAttachment is FeedAttachment.YouTubeEmbed)
        val yt = ytAttachment as FeedAttachment.YouTubeEmbed
        assertEquals("dQw4w9WgXcQ", yt.videoId)
        assertEquals("YouTube", yt.siteName)
        assertEquals("https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg", yt.thumbnailUrl)

        // General web URL returns null immediately when offline
        assertNull(resolver.resolve("https://kurozora.app/anime/one-piece"))
    }

    @Test
    fun hexColorParserHandlesThreeSixAndEightDigitHexValues() {
        assertNotNull(parseHexColorOrNull("#F90"))
        assertNotNull(parseHexColorOrNull("#FF9300"))
        assertNotNull(parseHexColorOrNull("#80FF9300"))
        assertNull(parseHexColorOrNull("not-a-color"))
        assertNull(parseHexColorOrNull(""))
        assertNull(parseHexColorOrNull(null))
    }
}
