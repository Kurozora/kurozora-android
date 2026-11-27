package app.kurozora.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.Keep
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.ui.screens.trailers.extractYouTubeVideoId

private const val YOUTUBE_MUSIC_BASE_URL = "https://kurozora.app"
private const val YOUTUBE_BRIDGE_NAME = "KurozoraYtBridge"
private val YOUTUBE_MUSIC_VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

private fun isAllowedMusicIframeHost(host: String?): Boolean {
    val normalized = host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return false
    return normalized == "youtube.com" ||
        normalized == "youtube-nocookie.com" ||
        normalized.endsWith(".youtube.com") ||
        normalized.endsWith(".youtube-nocookie.com") ||
        normalized.endsWith(".googlevideo.com") ||
        normalized.endsWith(".ytimg.com") ||
        normalized == "kurozora.app"
}

/**
 * Pure JVM-testable sanitizer for raw YouTube video IDs / URLs before injecting into HTML.
 * Enforces the strict 11-character YouTube ID regex (`^[A-Za-z0-9_-]{11}$`).
 */
internal fun sanitizeYouTubeMusicVideoId(rawVideoId: String): String {
    extractYouTubeVideoId(rawVideoId)
        ?.takeIf { YOUTUBE_MUSIC_VIDEO_ID_REGEX.matches(it) }
        ?.let { return it }
    val trimmed = rawVideoId.trim()
    return if (YOUTUBE_MUSIC_VIDEO_ID_REGEX.matches(trimmed)) trimmed else ""
}

/**
 * Pure JVM-testable official YouTube IFrame API HTML builder.
 *
 * Strictly complies with YouTube API Services ToS & Google Play Policy:
 * - Official `https://www.youtube.com/iframe_api` (`YT.Player`), unobstructed visible controls.
 * - `origin: 'https://kurozora.app'` + `referrerpolicy="strict-origin-when-cross-origin"` to
 *   prevent Android WebView Error 153 embed rejections.
 * - Polls `getCurrentTime()` / `getDuration()` every 250ms ONLY while actively playing so
 *   synced karaoke lyrics highlight in real time across the full song.
 */
internal fun buildYouTubeMusicIframeHtml(
    videoId: String,
    autoPlay: Boolean = true,
): String {
    val safeId = sanitizeYouTubeMusicVideoId(videoId)
    if (!YOUTUBE_MUSIC_VIDEO_ID_REGEX.matches(safeId)) return ""
    val autoPlayFlag = if (autoPlay) 1 else 0
    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="utf-8" />
            <meta name="referrer" content="strict-origin-when-cross-origin" />
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
            <style>
                html, body {
                    margin: 0;
                    padding: 0;
                    width: 100%;
                    height: 100%;
                    background-color: #000000;
                    overflow: hidden;
                }
                #player, iframe {
                    position: fixed;
                    top: 0;
                    left: 0;
                    width: 100%;
                    height: 100%;
                    border: 0;
                    background-color: #000000;
                }
            </style>
        </head>
        <body>
            <div id="player"></div>
            <script src="https://www.youtube.com/iframe_api"></script>
            <script>
                var ytPlayer = null;
                var pollTimer = null;
                var lastDurationMs = 0;

                function emitUpdate(isPlaying) {
                    if (!ytPlayer || !window.$YOUTUBE_BRIDGE_NAME) return;
                    try {
                        var pos = typeof ytPlayer.getCurrentTime === 'function' ? ytPlayer.getCurrentTime() : 0;
                        var dur = typeof ytPlayer.getDuration === 'function' ? ytPlayer.getDuration() : 0;
                        var posMs = Math.max(0, Math.round((pos || 0) * 1000));
                        var durMs = Math.max(0, Math.round((dur || 0) * 1000));
                        if (durMs > 0) lastDurationMs = durMs;
                        window.$YOUTUBE_BRIDGE_NAME.onTimeUpdate(posMs, lastDurationMs, !!isPlaying);
                    } catch (e) {}
                }

                function startPolling() {
                    stopPolling();
                    emitUpdate(true);
                    pollTimer = window.setInterval(function() {
                        emitUpdate(true);
                    }, 250);
                }

                function stopPolling() {
                    if (pollTimer !== null) {
                        window.clearInterval(pollTimer);
                        pollTimer = null;
                    }
                }

                window.kurozoraSeekTo = function(seconds) {
                    if (!ytPlayer || typeof ytPlayer.seekTo !== 'function') return;
                    try {
                        ytPlayer.seekTo(Math.max(0, Number(seconds) || 0), true);
                        var playing = typeof ytPlayer.getPlayerState === 'function' && ytPlayer.getPlayerState() === YT.PlayerState.PLAYING;
                        emitUpdate(playing);
                    } catch (e) {}
                };

                window.kurozoraPause = function() {
                    stopPolling();
                    if (!ytPlayer || typeof ytPlayer.pauseVideo !== 'function') return;
                    try {
                        ytPlayer.pauseVideo();
                        emitUpdate(false);
                    } catch (e) {}
                };

                window.onYouTubeIframeAPIReady = function() {
                    ytPlayer = new YT.Player('player', {
                        width: '100%',
                        height: '100%',
                        videoId: '$safeId',
                        host: 'https://www.youtube.com',
                        playerVars: {
                            autoplay: $autoPlayFlag,
                            playsinline: 1,
                            enablejsapi: 1,
                            origin: '$YOUTUBE_MUSIC_BASE_URL',
                            rel: 0,
                            modestbranding: 1
                        },
                        events: {
                            onReady: function(event) {
                                try {
                                    var iframe = event.target.getIframe();
                                    if (iframe) {
                                        iframe.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
                                        iframe.setAttribute('allow', 'accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; fullscreen; web-share');
                                    }
                                } catch (e) {}
                                emitUpdate(false);
                            },
                            onStateChange: function(event) {
                                if (event.data === YT.PlayerState.PLAYING) {
                                    startPolling();
                                } else {
                                    stopPolling();
                                    emitUpdate(false);
                                }
                            },
                            onError: function(event) {
                                stopPolling();
                                if (window.$YOUTUBE_BRIDGE_NAME && typeof window.$YOUTUBE_BRIDGE_NAME.onPlayerError === 'function') {
                                    window.$YOUTUBE_BRIDGE_NAME.onPlayerError(Number(event.data) || -1);
                                }
                            }
                        }
                    });
                };

                window.addEventListener('pagehide', function() {
                    window.kurozoraPause();
                });
            </script>
        </body>
        </html>
    """.trimIndent()
}

/**
 * R8-safe `@JavascriptInterface` bridge forwarding official `YT.Player` progress updates to the
 * Android main thread so synced karaoke lyrics stay locked to the playing YouTube video.
 */
@Keep
class KurozoraYtBridge(
    private val onUpdate: (positionMs: Long, durationMs: Long, isPlaying: Boolean) -> Unit,
    private val onError: (code: Int) -> Unit = {},
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @Keep
    @JavascriptInterface
    fun onTimeUpdate(positionMs: Long, durationMs: Long, isPlaying: Boolean) {
        mainHandler.post {
            onUpdate(positionMs.coerceAtLeast(0L), durationMs.coerceAtLeast(0L), isPlaying)
        }
    }

    @Keep
    @JavascriptInterface
    fun onPlayerError(code: Int) {
        mainHandler.post {
            onError(code)
        }
    }
}

private fun attachYouTubeBridge(webView: WebView, bridge: KurozoraYtBridge) {
    webView.addJavascriptInterface(bridge, YOUTUBE_BRIDGE_NAME)
}

/**
 * Google Play Store & YouTube API Services ToS-compliant visible 16:9 in-app YouTube video player.
 *
 * Compliance invariants:
 * - Always visible at 16:9 with `heightIn(min = 200.dp)` (strictly above YouTube's 200x200px rule).
 * - Unobstructed official YouTube IFrame player controls (no hidden/minimized WebView).
 * - Strictly foreground-only: pauses immediately on `Lifecycle.Event.ON_PAUSE` and completely
 *   tears down (`pauseVideo`, `onPause`, `stopLoading`, `loadUrl("about:blank")`, `destroy`) on dispose.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppYouTubeMusicPlayer(
    videoId: String,
    modifier: Modifier = Modifier,
    autoPlay: Boolean = true,
    seekRequest: Pair<Long, Long>? = null,
    onPlaybackUpdate: (positionMs: Long, durationMs: Long, isPlaying: Boolean) -> Unit,
    onPlayerError: (Int) -> Unit = {},
) {
    val safeVideoId = remember(videoId) { sanitizeYouTubeMusicVideoId(videoId) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val webViewHolder = remember(safeVideoId) { arrayOfNulls<WebView>(1) }
    val lastKnownPositionMs = remember(safeVideoId) { longArrayOf(0L) }
    val lastKnownDurationMs = remember(safeVideoId) { longArrayOf(0L) }
    val latestOnUpdate = rememberUpdatedState(onPlaybackUpdate)
    val latestOnError = rememberUpdatedState(onPlayerError)

    val bridge: KurozoraYtBridge = remember(safeVideoId) {
        KurozoraYtBridge(
            onUpdate = { pos, dur, playing ->
                lastKnownPositionMs[0] = pos
                if (dur > 0L) lastKnownDurationMs[0] = dur
                latestOnUpdate.value(pos, lastKnownDurationMs[0], playing)
            },
            onError = { code -> latestOnError.value(code) },
        )
    }

    LaunchedEffect(seekRequest) {
        val targetMs = seekRequest?.first ?: return@LaunchedEffect
        val seconds = targetMs.coerceAtLeast(0L) / 1000.0
        webViewHolder[0]?.let { webView ->
            runCatching {
                webView.evaluateJavascript("window.kurozoraSeekTo && window.kurozoraSeekTo($seconds);", null)
            }
        }
    }

    DisposableEffect(lifecycleOwner, safeVideoId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    webViewHolder[0]?.let { webView ->
                        runCatching {
                            webView.evaluateJavascript("window.kurozoraPause && window.kurozoraPause();", null)
                            webView.onPause()
                        }
                    }
                    latestOnUpdate.value(lastKnownPositionMs[0], lastKnownDurationMs[0], false)
                }
                Lifecycle.Event.ON_RESUME -> {
                    runCatching { webViewHolder[0]?.onResume() }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            webViewHolder[0]?.let { webView ->
                runCatching {
                    webView.evaluateJavascript("window.kurozoraPause && window.kurozoraPause();", null)
                    webView.onPause()
                    webView.stopLoading()
                    webView.removeJavascriptInterface(YOUTUBE_BRIDGE_NAME)
                    webView.loadUrl("about:blank")
                    webView.clearHistory()
                    webView.removeAllViews()
                    webView.destroy()
                }
            }
            webViewHolder[0] = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .heightIn(min = 200.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (safeVideoId.isNotBlank()) {
            key(safeVideoId) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        WebView(viewContext).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(AndroidColor.BLACK)
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                allowFileAccess = false
                                allowContentAccess = false
                                mediaPlaybackRequiresUserGesture = false
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            }
                            attachYouTubeBridge(this, bridge)
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val uri = request?.url ?: return false
                                    if (uri.scheme.equals("https", ignoreCase = true) && isAllowedMusicIframeHost(uri.host)) {
                                        return false
                                    }
                                    ExternalLinkUtils.openExternalUrl(viewContext, uri.toString())
                                    return true
                                }
                            }
                            tag = safeVideoId
                            webViewHolder[0] = this
                            loadDataWithBaseURL("https://kurozora.app", buildYouTubeMusicIframeHtml(videoId = safeVideoId, autoPlay = autoPlay), "text/html", "utf-8", null)
                        }
                    },
                    update = { webView ->
                        webViewHolder[0] = webView
                    },
                )
            }
        }
    }
}
