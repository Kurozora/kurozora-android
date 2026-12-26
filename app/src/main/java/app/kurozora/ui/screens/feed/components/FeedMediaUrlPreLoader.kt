package app.kurozora.ui.screens.feed.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import app.kurozora.core.feed.markdown.FeedMessageDocument
import app.kurozora.core.util.displayContent
import app.kurozora.core.util.usableImageUrl
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kurozorakit.data.models.feed.message.FeedMessage

internal object FeedMediaPrefetcher {
    const val INITIAL_PREFETCH_COUNT = 10
    const val SCROLL_AHEAD_COUNT = 5

    fun collectMediaUrls(messages: List<FeedMessage>): List<String> {
        val urls = LinkedHashSet<String>()
        messages.forEach { msg ->
            msg.relationships.users.data.firstOrNull()?.attributes?.profile.usableImageUrl()
                ?.takeIf { it.isNotBlank() }?.let(urls::add)
            val doc = FeedMessageDocument.parse(msg.displayContent())
            urls.addAll(doc.galleryUrls)
            urls.addAll(doc.singleMediaUrls)
        }
        return urls.toList()
    }

    fun sliceToPrefetch(
        messages: List<FeedMessage>,
        lastVisibleIndex: Int,
    ): List<FeedMessage> {
        if (messages.isEmpty()) return emptyList()
        val end = (lastVisibleIndex + 1 + SCROLL_AHEAD_COUNT).coerceAtLeast(INITIAL_PREFETCH_COUNT)
        return messages.take(end.coerceAtMost(messages.size))
    }
}

/**
 * Prefetches avatars and inline media for the first 10 posts and, debounced during scroll,
 * the next 5 posts ahead of the viewport so images decode before scrolling into view.
 */
@OptIn(FlowPreview::class)
@Composable
fun FeedMediaUrlPreLoader(
    listState: LazyListState,
    messages: List<FeedMessage>,
) {
    val context = LocalContext.current
    val enqueued = remember { HashSet<String>() }

    LaunchedEffect(messages) {
        val loader = SingletonImageLoader.get(context)
        FeedMediaPrefetcher.collectMediaUrls(
            FeedMediaPrefetcher.sliceToPrefetch(messages, lastVisibleIndex = 0)
        ).forEach { url ->
            if (enqueued.add(url)) {
                loader.enqueue(ImageRequest.Builder(context).data(url).build())
            }
        }
    }

    LaunchedEffect(listState, messages) {
        if (messages.isEmpty()) return@LaunchedEffect
        val loader = SingletonImageLoader.get(context)
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .debounce(150L)
            .collect { lastVisible ->
                val slice = FeedMediaPrefetcher.sliceToPrefetch(messages, lastVisible)
                FeedMediaPrefetcher.collectMediaUrls(slice).forEach { url ->
                    if (enqueued.add(url)) {
                        loader.enqueue(ImageRequest.Builder(context).data(url).build())
                    }
                }
            }
    }
}
