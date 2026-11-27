package app.kurozora.ui.screens.trailers

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color as AndroidColor
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import java.net.URI
import java.net.URLDecoder

private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
private val ALLOWED_YOUTUBE_HOSTS = setOf(
    "youtube.com",
    "youtube-nocookie.com",
    "youtu.be",
)

/**
 * Pure JVM-safe YouTube video ID extractor supporting:
 * - `https://www.youtube.com/watch?v=VIDEO_ID&...`
 * - `https://m.youtube.com/watch?v=VIDEO_ID`
 * - `https://youtu.be/VIDEO_ID?...`
 * - `https://www.youtube.com/embed/VIDEO_ID?...`
 * - `https://www.youtube-nocookie.com/embed/VIDEO_ID`
 * - `https://www.youtube.com/shorts/VIDEO_ID`
 * - Raw 11-character YouTube ID (`^[A-Za-z0-9_-]{11}$`)
 *
 * Returns `null` safely on blank, malformed, or non-YouTube inputs.
 */
fun extractYouTubeVideoId(urlOrCode: String?): String? {
    val trimmed = urlOrCode?.trim().orEmpty()
    if (trimmed.isEmpty()) return null

    if (YOUTUBE_ID_REGEX.matches(trimmed)) {
        return trimmed
    }

    val normalized = when {
        trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        trimmed.startsWith("//") -> "https:$trimmed"
        trimmed.startsWith("www.", ignoreCase = true) ||
            trimmed.startsWith("m.", ignoreCase = true) ||
            trimmed.startsWith("youtube.com", ignoreCase = true) ||
            trimmed.startsWith("youtube-nocookie.com", ignoreCase = true) ||
            trimmed.startsWith("youtu.be", ignoreCase = true) -> "https://$trimmed"
        else -> return null
    }

    val uri = runCatching { URI(normalized) }.getOrNull() ?: return null
    val rawHost = uri.host?.lowercase()?.trim() ?: return null
    val host = rawHost
        .removePrefix("www.")
        .removePrefix("m.")
        .removePrefix("music.")

    if (host !in ALLOWED_YOUTUBE_HOSTS) return null

    val pathSegments = uri.rawPath.orEmpty()
        .split('/')
        .filter { it.isNotBlank() }

    if (host == "youtu.be") {
        val candidate = pathSegments.firstOrNull()?.substringBefore('?')
        return candidate?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
    }

    // youtube.com / youtube-nocookie.com
    val queryVideoId = parseUriQueryParam(uri.rawQuery, "v")
    if (queryVideoId != null && YOUTUBE_ID_REGEX.matches(queryVideoId)) {
        return queryVideoId
    }

    val firstSegment = pathSegments.firstOrNull()?.lowercase()
    if (firstSegment in setOf("embed", "shorts", "live", "v")) {
        val candidate = pathSegments.getOrNull(1)
        if (candidate != null && YOUTUBE_ID_REGEX.matches(candidate)) {
            return candidate
        }
    }

    return null
}

private fun parseUriQueryParam(rawQuery: String?, key: String): String? {
    if (rawQuery.isNullOrBlank()) return null
    for (pair in rawQuery.split('&')) {
        if (pair.isBlank()) continue
        val eqIdx = pair.indexOf('=')
        if (eqIdx <= 0) continue
        val paramKey = pair.substring(0, eqIdx)
        if (paramKey == key) {
            val rawValue = pair.substring(eqIdx + 1)
            return runCatching { URLDecoder.decode(rawValue, "UTF-8") }.getOrDefault(rawValue)
        }
    }
    return null
}

fun buildYouTubeThumbnailUrl(videoId: String): String =
    "https://img.youtube.com/vi/$videoId/hqdefault.jpg"

fun buildYouTubeWatchUrl(videoId: String): String =
    "https://www.youtube.com/watch?v=$videoId"

internal fun buildYouTubeEmbedHtml(videoId: String, autoPlay: Boolean = true): String {
    val safeId = extractYouTubeVideoId(videoId)?.takeIf { YOUTUBE_ID_REGEX.matches(it) } ?: return ""
    val autoPlayFlag = if (autoPlay) 1 else 0
    val embedUrl = "https://www.youtube-nocookie.com/embed/$safeId" +
        "?autoplay=$autoPlayFlag&playsinline=1&rel=0&modestbranding=1"
    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="utf-8" />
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
                iframe {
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
            <iframe
                src="$embedUrl"
                frameborder="0"
                allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; fullscreen; web-share"
                referrerpolicy="strict-origin-when-cross-origin"
                allowfullscreen>
            </iframe>
        </body>
        </html>
    """.trimIndent()
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun isInlineAllowedHost(host: String?): Boolean {
    val normalized = host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return false
    return normalized == "youtube-nocookie.com" ||
        normalized == "youtube.com" ||
        normalized.endsWith(".youtube.com") ||
        normalized.endsWith(".youtube-nocookie.com") ||
        normalized.endsWith(".googlevideo.com") ||
        normalized.endsWith(".ytimg.com") ||
        normalized == "kurozora.app"
}

/**
 * Embedded 16:9 dark-themed Android WebView YouTube IFrame Player with:
 * - Pre-play thumbnail & cellular metered-network guard (`"Cellular data · Tap to play"`),
 * - `https://kurozora.app` baseUrl (`Referer`) to avoid YouTube Error 153 embed blocks on Android,
 * - Native Activity decor-view fullscreen (`onShowCustomView` / `onHideCustomView`),
 * - Strict lifecycle & dispose cleanup (`onPause`, `loadUrl("about:blank")`, `destroy`) preventing audio leaks.
 */
@Composable
fun InAppTrailerPlayer(
    videoId: String?,
    thumbnailUrl: String?,
    title: String,
    autoPlay: Boolean,
    warnOnCellular: Boolean,
    isMetered: Boolean,
    modifier: Modifier = Modifier,
    onOpenExternalFallback: (() -> Unit)? = null,
) {
    val colors = LocalKurozoraColors.current
    var userInitiatedPlay by remember(videoId) { mutableStateOf(false) }
    val cellularGuardActive = warnOnCellular && isMetered
    val isPlayRequested = userInitiatedPlay || (autoPlay && !cellularGuardActive)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (isPlayRequested && videoId != null) {
            key(videoId) {
                ActiveYouTubeWebViewPlayer(
                    videoId = videoId,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            TrailerPrePlayOverlay(
                thumbnailUrl = thumbnailUrl ?: videoId?.let { buildYouTubeThumbnailUrl(it) },
                title = title,
                hasPlayableVideo = videoId != null,
                showCellularWarning = videoId != null && cellularGuardActive,
                hasExternalFallback = onOpenExternalFallback != null,
                tintColor = colors.tint,
                onPlayClick = {
                    if (videoId != null) {
                        userInitiatedPlay = true
                    } else {
                        onOpenExternalFallback?.invoke()
                    }
                }
            )
        }
    }
}

@Composable
private fun TrailerPrePlayOverlay(
    thumbnailUrl: String?,
    title: String,
    hasPlayableVideo: Boolean,
    showCellularWarning: Boolean,
    hasExternalFallback: Boolean,
    tintColor: Color,
    onPlayClick: () -> Unit,
) {
    var thumbFailed by remember(thumbnailUrl) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF090D16))))
            .clickable(enabled = hasPlayableVideo || hasExternalFallback, onClick = onPlayClick),
        contentAlignment = Alignment.Center
    ) {
        if (!thumbnailUrl.isNullOrBlank() && !thumbFailed) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                onError = { thumbFailed = true },
                onSuccess = { thumbFailed = false },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Subtle dark scrim for Play button & caption legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.24f),
                        0.5f to Color.Black.copy(alpha = 0.36f),
                        1.0f to Color.Black.copy(alpha = 0.62f)
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.68f))
                    .border(1.5.dp, tintColor.copy(alpha = 0.92f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.detail_play_trailer),
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }

            if (showCellularWarning) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = stringResource(R.string.trailer_cellular_tap),
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else if (!hasPlayableVideo) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (hasExternalFallback) {
                            stringResource(R.string.trailer_open_external)
                        } else {
                            stringResource(R.string.trailer_unavailable)
                        },
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ActiveYouTubeWebViewPlayer(
    videoId: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = remember(context) { context.findActivity() }

    val webViewHolder = remember(videoId) { arrayOfNulls<WebView>(1) }
    val fullscreenContainerHolder = remember(videoId) { arrayOfNulls<ViewGroup>(1) }
    val fullscreenCallbackHolder = remember(videoId) { arrayOfNulls<WebChromeClient.CustomViewCallback>(1) }
    var isFullscreen by remember(videoId) { mutableStateOf(false) }

    fun detachFullscreenView() {
        val decor = activity?.window?.decorView as? ViewGroup
        fullscreenContainerHolder[0]?.let { container ->
            runCatching { decor?.removeView(container) }
        }
        fullscreenContainerHolder[0] = null
        runCatching { fullscreenCallbackHolder[0]?.onCustomViewHidden() }
        fullscreenCallbackHolder[0] = null
        isFullscreen = false
    }

    BackHandler(enabled = isFullscreen) {
        detachFullscreenView()
    }

    DisposableEffect(lifecycleOwner, videoId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> runCatching { webViewHolder[0]?.onPause() }
                Lifecycle.Event.ON_RESUME -> runCatching { webViewHolder[0]?.onResume() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            detachFullscreenView()
            webViewHolder[0]?.let { webView ->
                runCatching {
                    webView.onPause()
                    webView.stopLoading()
                    webView.loadUrl("about:blank")
                    webView.clearHistory()
                    webView.removeAllViews()
                    webView.destroy()
                }
            }
            webViewHolder[0] = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            WebView(viewContext).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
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
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val uri = request?.url ?: return false
                        if (uri.scheme.equals("https", ignoreCase = true) && isInlineAllowedHost(uri.host)) return false
                        ExternalLinkUtils.openExternalUrl(viewContext, uri.toString())
                        return true
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                        if (view == null) {
                            callback?.onCustomViewHidden()
                            return
                        }
                        if (fullscreenContainerHolder[0] != null) {
                            detachFullscreenView()
                        }
                        val decor = activity?.window?.decorView as? ViewGroup
                        if (decor == null) {
                            callback?.onCustomViewHidden()
                            return
                        }
                        val container = FrameLayout(viewContext).apply {
                            setBackgroundColor(AndroidColor.BLACK)
                            addView(
                                view,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                        decor.addView(
                            container,
                            ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                        fullscreenContainerHolder[0] = container
                        fullscreenCallbackHolder[0] = callback
                        isFullscreen = true
                    }

                    override fun onHideCustomView() {
                        detachFullscreenView()
                    }
                }
                tag = videoId
                webViewHolder[0] = this
                loadDataWithBaseURL(
                    "https://kurozora.app",
                    buildYouTubeEmbedHtml(videoId = videoId, autoPlay = true),
                    "text/html",
                    "utf-8",
                    null
                )
            }
        },
        update = { webView ->
            webViewHolder[0] = webView
            if (webView.tag != videoId) {
                webView.tag = videoId
                webView.loadDataWithBaseURL(
                    "https://kurozora.app",
                    buildYouTubeEmbedHtml(videoId = videoId, autoPlay = true),
                    "text/html",
                    "utf-8",
                    null
                )
            }
        }
    )
}
