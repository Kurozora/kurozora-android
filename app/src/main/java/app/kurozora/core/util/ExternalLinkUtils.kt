package app.kurozora.core.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.kurozora.core.media.MusicStreamingService
import app.kurozora.core.settings.AndroidAppIconManager
import kurozorakit.data.models.song.Song
import java.net.URI
import java.net.URLEncoder

/**
 * Shared Android Intent & external link helpers for streaming services, official websites,
 * social links, and native share sheets.
 */
object ExternalLinkUtils {

    val SongStreamingServices = listOf(
        "Apple Music",
        "Spotify",
        "YouTube Music",
        "YouTube",
        "Deezer",
        "Amazon Music",
    )

    fun resolvePreferredStreamingService(
        song: Song,
        preferred: MusicStreamingService = MusicStreamingService.AUTO,
    ): MusicStreamingService {
        if (preferred != MusicStreamingService.AUTO) return preferred
        val attrs = song.attributes
        return when {
            (attrs.amID ?: 0L) > 0L -> MusicStreamingService.APPLE_MUSIC
            !attrs.spotifyID.isNullOrBlank() -> MusicStreamingService.SPOTIFY
            !attrs.youtubeID.isNullOrBlank() -> MusicStreamingService.YOUTUBE
            (attrs.deezerID ?: 0L) > 0L -> MusicStreamingService.DEEZER
            !attrs.amazonID.isNullOrBlank() -> MusicStreamingService.AMAZON_MUSIC
            else -> MusicStreamingService.APPLE_MUSIC
        }
    }

    fun hasDirectServiceId(
        song: Song,
        service: MusicStreamingService,
    ): Boolean {
        val resolved = resolvePreferredStreamingService(song, service)
        val attrs = song.attributes
        return when (resolved) {
            MusicStreamingService.APPLE_MUSIC -> (attrs.amID ?: 0L) > 0L
            MusicStreamingService.SPOTIFY -> !attrs.spotifyID.isNullOrBlank()
            MusicStreamingService.YOUTUBE_MUSIC,
            MusicStreamingService.YOUTUBE -> !attrs.youtubeID.isNullOrBlank()
            MusicStreamingService.DEEZER -> (attrs.deezerID ?: 0L) > 0L
            MusicStreamingService.AMAZON_MUSIC -> !attrs.amazonID.isNullOrBlank()
            MusicStreamingService.AUTO -> false
        }
    }

    fun buildSongServiceUrl(
        song: Song,
        service: MusicStreamingService,
    ): String {
        val resolved = resolvePreferredStreamingService(song, service)
        return buildSongServiceUrl(song, resolved.displayName)
    }

    fun buildSongServiceUrl(song: Song, service: String): String {
        val attrs = song.attributes
        val query = listOf(attrs.title, attrs.artist)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { "Kurozora" }
        val encoded = runCatching { URLEncoder.encode(query, "UTF-8") }.getOrDefault(query)

        return when (service.trim().lowercase()) {
            "apple music", "apple_music" -> attrs.amID?.takeIf { it > 0L }?.let { "https://music.apple.com/song/$it" }
                ?: "https://music.apple.com/search?term=$encoded"
            "spotify" -> attrs.spotifyID?.takeIf { it.isNotBlank() }?.let { "https://open.spotify.com/track/$it" }
                ?: "https://open.spotify.com/search/$encoded"
            "youtube music", "youtube_music" -> attrs.youtubeID?.takeIf { it.isNotBlank() }?.let { "https://music.youtube.com/watch?v=$it" }
                ?: "https://music.youtube.com/search?q=$encoded"
            "youtube" -> attrs.youtubeID?.takeIf { it.isNotBlank() }?.let { "https://www.youtube.com/watch?v=$it" }
                ?: "https://www.youtube.com/results?search_query=$encoded"
            "deezer" -> attrs.deezerID?.takeIf { it > 0L }?.let { "https://www.deezer.com/track/$it" }
                ?: "https://www.deezer.com/search/$encoded"
            "amazon music", "amazon_music" -> attrs.amazonID?.takeIf { it.isNotBlank() }?.let { "https://music.amazon.com/tracks/$it" }
                ?: "https://music.amazon.com/search/$encoded"
            else -> "https://kurozora.app/songs/${song.id}"
        }
    }

    private val EXPLICIT_SCHEME_REGEX = Regex("""^([A-Za-z][A-Za-z0-9+.\-]*):""")
    private val HOST_WITH_PORT_REGEX = Regex("""^[A-Za-z0-9.\-]+:\d+$""")

    /**
     * Pure-JVM URL sanitizer for outbound web intents.
     * - Rejects control characters, CR/LF, null bytes, and backslashes.
     * - Rejects any explicit non-`http`/`https` scheme (`javascript:`, `file:`, `content:`,
     *   `intent:`, `tel:`, `data:`, etc.) instead of prepending `https://`.
     * - Rejects URLs containing `userInfo` (`https://kurozora.app@evil.com`).
     */
    fun sanitizeExternalWebUrl(rawUrl: String): String? {
        if (rawUrl.any { it.code <= 0x1F || it.code == 0x7F }) return null
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("//") || trimmed.contains('\\')) return null

        val schemeMatch = EXPLICIT_SCHEME_REGEX.find(trimmed)
        val candidate = if (schemeMatch != null) {
            val scheme = schemeMatch.groupValues[1].lowercase()
            if (scheme != "http" && scheme != "https") return null
            if (!trimmed.startsWith("http://", ignoreCase = true) &&
                !trimmed.startsWith("https://", ignoreCase = true)
            ) {
                return null
            }
            trimmed
        } else {
            val authority = trimmed.substringBefore('/').substringBefore('?').substringBefore('#')
            if (authority.contains(':') && !HOST_WITH_PORT_REGEX.matches(authority)) {
                return null
            }
            "https://$trimmed"
        }

        val parsed = runCatching { URI(candidate) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (!parsed.rawUserInfo.isNullOrEmpty()) return null
        val host = parsed.host?.trim().orEmpty()
        if (host.isEmpty() || host.contains(' ')) return null
        return candidate
    }

    fun normalizeWebUrl(rawUrl: String): String = sanitizeExternalWebUrl(rawUrl).orEmpty()

    fun openExternalUrl(context: Context, rawUrl: String): Boolean {
        val sanitized = sanitizeExternalWebUrl(rawUrl) ?: return false
        return runCatching {
            val uri = Uri.parse(sanitized)
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val host = uri.host?.lowercase().orEmpty()
            if (host == "kurozora.app" || host == "www.kurozora.app") {
                val browserPackage = resolveExternalBrowserPackage(context, uri)
                if (browserPackage != null) {
                    intent.`package` = browserPackage
                }
            }
            AndroidAppIconManager.suppressNextBackgroundApply()
            context.startActivity(intent)
        }.isSuccess
    }

    private fun resolveExternalBrowserPackage(context: Context, targetUri: Uri): String? {
        val pm = context.packageManager
        val selfPkg = context.packageName

        // 1. Check default/installed handlers for a generic HTTPS browser URL excluding ourselves
        val browserProbe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val defaultBrowser = pm.resolveActivity(browserProbe, 0)?.activityInfo?.packageName
        if (!defaultBrowser.isNullOrBlank() && defaultBrowser != selfPkg && defaultBrowser != "android") {
            return defaultBrowser
        }

        // 2. Fallback to querying all activities that can view the target URI excluding our own package
        val directHandlers = pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, targetUri), 0)
            .mapNotNull { it.activityInfo?.packageName }
            .firstOrNull { it.isNotBlank() && it != selfPkg }
        if (directHandlers != null) return directHandlers

        // 3. Final fallback: any browsable HTTPS handler excluding our own package
        return pm.queryIntentActivities(browserProbe, 0)
            .mapNotNull { it.activityInfo?.packageName }
            .firstOrNull { it.isNotBlank() && it != selfPkg }
    }

    fun shareTextLink(context: Context, title: String, url: String): Boolean {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return false
        val shareText = if (title.isNotBlank()) "$title\n$cleanUrl" else cleanUrl
        return runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            val chooser = Intent.createChooser(sendIntent, "Share ${title.ifBlank { "Link" }}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            AndroidAppIconManager.suppressNextBackgroundApply()
            context.startActivity(chooser)
        }.isSuccess
    }

    fun shareText(context: Context, title: String, text: String): Boolean {
        val cleanText = text.trim()
        if (cleanText.isBlank()) return false
        return runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                if (title.isNotBlank()) {
                    putExtra(Intent.EXTRA_SUBJECT, title)
                }
                putExtra(Intent.EXTRA_TEXT, cleanText)
            }
            val chooser = Intent.createChooser(sendIntent, title.ifBlank { "Share" }).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            AndroidAppIconManager.suppressNextBackgroundApply()
            context.startActivity(chooser)
        }.isSuccess
    }

    fun copyToClipboard(context: Context, label: String, text: String): Boolean {
        val clean = text.trim()
        if (clean.isBlank()) return false
        return runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return false
            clipboard.setPrimaryClip(ClipData.newPlainText(label.ifBlank { "Kurozora" }, clean))
            true
        }.getOrDefault(false)
    }

    fun openEmailComposer(
        context: Context,
        recipient: String,
        subject: String = "",
        body: String = "",
    ): Boolean {
        val cleanRecipient = recipient
            .replace(Regex("""[\r\n?&\u0000-\u001F\u007F]"""), "")
            .trim()
        if (cleanRecipient.isBlank()) return false
        val encodedSubject = runCatching { URLEncoder.encode(subject.trim(), "UTF-8") }.getOrDefault(subject.trim())
        val encodedBody = runCatching { URLEncoder.encode(body.trim(), "UTF-8") }.getOrDefault(body.trim())
        val mailtoUri = Uri.parse("mailto:$cleanRecipient?subject=$encodedSubject&body=$encodedBody")
        return runCatching {
            val intent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            AndroidAppIconManager.suppressNextBackgroundApply()
            context.startActivity(intent)
        }.isSuccess
    }

    fun buildPlatformShareUrl(platform: String, title: String, url: String): String? {
        val encodedUrl = runCatching { URLEncoder.encode(url.trim(), "UTF-8") }.getOrDefault(url.trim())
        val encodedTitle = runCatching { URLEncoder.encode(title.trim(), "UTF-8") }.getOrDefault(title.trim())
        return when (platform.lowercase()) {
            "telegram" -> "https://t.me/share/url?url=$encodedUrl&text=$encodedTitle"
            "reddit" -> "https://www.reddit.com/submit?url=$encodedUrl&title=$encodedTitle"
            "twitter / x", "twitter", "x" -> "https://twitter.com/intent/tweet?text=$encodedTitle&url=$encodedUrl"
            "whatsapp" -> "https://api.whatsapp.com/send?text=$encodedTitle%20$encodedUrl"
            "linkedin" -> "https://www.linkedin.com/sharing/share-offsite/?url=$encodedUrl"
            "pinterest" -> "https://pinterest.com/pin/create/button/?url=$encodedUrl&description=$encodedTitle"
            "tumblr" -> "https://www.tumblr.com/widgets/share/tool?canonicalUrl=$encodedUrl&title=$encodedTitle"
            else -> null
        }
    }

    fun formatLyricTimestamp(ms: Int?): String {
        val safeMs = (ms ?: 0).coerceAtLeast(0)
        val totalSeconds = safeMs / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format("%02d:%02d", minutes, seconds)
    }

    fun formatExternalHostLabel(rawUrl: String): String {
        val normalized = normalizeWebUrl(rawUrl)
        val host = runCatching { Uri.parse(normalized).host.orEmpty() }
            .getOrDefault("")
            .lowercase()
            .removePrefix("www.")
        return when {
            host.isBlank() -> rawUrl.take(28)
            host.contains("twitter.com") || host == "x.com" -> "X / Twitter"
            host.contains("instagram.com") -> "Instagram"
            host.contains("youtube.com") || host == "youtu.be" -> "YouTube"
            host.contains("facebook.com") -> "Facebook"
            host.contains("tiktok.com") -> "TikTok"
            host.contains("wikipedia.org") -> "Wikipedia"
            host.contains("anilist.co") -> "AniList"
            host.contains("myanimelist.net") -> "MyAnimeList"
            else -> host
        }
    }

    fun languageDisplayName(code: String): String = when (code.lowercase().substringBefore("-").substringBefore("_")) {
        "" -> "Off"
        "en" -> "English"
        "ja", "jp" -> "Japanese"
        "tr" -> "Türkçe"
        "es" -> "Español"
        "fr" -> "Français"
        "de" -> "Deutsch"
        "it" -> "Italiano"
        "pt" -> "Português"
        "ko" -> "한국어"
        "zh" -> "中文"
        "ar" -> "العربية"
        "ru" -> "Русский"
        else -> code.uppercase()
    }
}
