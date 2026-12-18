package app.kurozora.ui.components.media

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kurozora.core.media.MediaImageActions
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.isolateLtr
import app.kurozora.ui.R
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size as CoilSize
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Fullscreen edge-to-edge image lightbox modeled after Mihon/Tachiyomi's `MangaCoverDialog`:
 * - Floating bottom pill bars (left: Close, right: Share actual image, Save to Gallery, More)
 * - In-dialog `SnackbarHost` feedback
 * - Smooth animated double-tap zoom, centroid-aware pinch-to-zoom (1x–5x), fitted-bounds pan
 * - Vertical swipe-to-dismiss with dynamic scrim dimming & spring snap-back
 * - Horizontal paging when multiple images (e.g. Poster & Banner) are provided
 */
@Composable
fun KurozoraMediaLightbox(
    state: MediaLightboxState,
    onDismiss: () -> Unit,
) {
    val items = state.items
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val safeInitial = state.initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial) { items.size }

    var showChrome by remember { mutableStateOf(true) }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }
    var dismissDragOffsetY by remember { mutableFloatStateOf(0f) }
    var isMoreMenuExpanded by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var isSharing by remember { mutableStateOf(false) }

    val currentItem = items[pagerState.currentPage.coerceIn(0, items.lastIndex)]
    val dismissThresholdPx = with(density) { 140.dp.toPx() }
    val backdropAlpha = (0.94f - (abs(dismissDragOffsetY) / (dismissThresholdPx * 2.4f)).coerceIn(0f, 0.72f))
    val animatedDismissOffsetY by animateFloatAsState(
        targetValue = dismissDragOffsetY,
        animationSpec = if (dismissDragOffsetY == 0f) {
            spring(stiffness = Spring.StiffnessMediumLow)
        } else {
            tween(durationMillis = 0)
        },
        label = "lightboxDismissY",
    )

    LaunchedEffect(pagerState.currentPage) {
        isCurrentPageZoomed = false
        dismissDragOffsetY = 0f
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = backdropAlpha)),
        ) {
            // Fullscreen zoomable pager behind chrome
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !isCurrentPageZoomed && abs(dismissDragOffsetY) < 1f,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val item = items[page]
                ZoomableLightboxPage(
                    item = item,
                    isActivePage = page == pagerState.currentPage,
                    dismissOffsetY = if (page == pagerState.currentPage) animatedDismissOffsetY else 0f,
                    dismissThresholdPx = dismissThresholdPx,
                    onZoomStateChanged = { zoomed ->
                        if (page == pagerState.currentPage) {
                            isCurrentPageZoomed = zoomed
                        }
                    },
                    onDismissDragDelta = { deltaY ->
                        dismissDragOffsetY += deltaY
                    },
                    onDismissDragFinished = {
                        if (abs(dismissDragOffsetY) >= dismissThresholdPx) {
                            onDismiss()
                        } else {
                            dismissDragOffsetY = 0f
                        }
                    },
                    onSingleTap = { showChrome = !showChrome },
                )
            }

            // Top subtle chrome (title, subtitle & page counter)
            val hasHeaderText = !currentItem.title.isNullOrBlank() ||
                !currentItem.subtitle.isNullOrBlank() ||
                items.size > 1
            AnimatedVisibility(
                visible = hasHeaderText && showChrome && abs(dismissDragOffsetY) < 12f,
                enter = fadeIn(tween(180)) + slideInVertically { -it / 2 },
                exit = fadeOut(tween(150)) + slideOutVertically { -it / 2 },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.72f),
                                    Color.Black.copy(alpha = 0.28f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (!currentItem.title.isNullOrBlank()) {
                                Text(
                                    text = currentItem.title,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (!currentItem.subtitle.isNullOrBlank()) {
                                Text(
                                    text = currentItem.subtitle,
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (items.size > 1) {
                            Spacer(modifier = Modifier.width(10.dp))
                            Box(
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeFull)
                                    .background(Color.Black.copy(alpha = 0.56f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.24f), KurozoraDimens.ShapeFull)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = isolateLtr("${pagerState.currentPage + 1} / ${items.size}"),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            }

            // Bottom area: in-dialog SnackbarHost + Mihon/Tachiyomi-style floating action pills
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )

                AnimatedVisibility(
                    visible = showChrome && abs(dismissDragOffsetY) < 12f,
                    enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                    exit = fadeOut(tween(150)) + slideOutVertically { it / 2 },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Left floating pill: Close (Tachiyomi / Mihon style)
                        LightboxActionsPill {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.lightbox_close),
                                    tint = colors.textPrimary,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // Right floating pill: Share image, Save to Gallery, More
                        LightboxActionsPill {
                            IconButton(
                                enabled = !isSharing,
                                onClick = {
                                    if (isSharing) return@IconButton
                                    isSharing = true
                                    coroutineScope.launch {
                                        val result = MediaImageActions.shareImage(
                                            context = context,
                                            imageUrl = currentItem.url,
                                            title = currentItem.title,
                                        )
                                        isSharing = false
                                        if (result.isFailure) {
                                            snackbarHostState.showSnackbar(
                                                message = resources.getString(R.string.lightbox_share_failed),
                                                withDismissAction = true,
                                            )
                                        }
                                    }
                                },
                            ) {
                                if (isSharing) {
                                    CircularProgressIndicator(
                                        color = colors.tint,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = stringResource(R.string.lightbox_share),
                                        tint = colors.textPrimary,
                                    )
                                }
                            }

                            IconButton(
                                enabled = !isSaving,
                                onClick = {
                                    if (isSaving) return@IconButton
                                    isSaving = true
                                    coroutineScope.launch {
                                        val result = MediaImageActions.saveImageToGallery(
                                            context = context,
                                            imageUrl = currentItem.url,
                                            suggestedTitle = currentItem.title,
                                        )
                                        isSaving = false
                                        val message = result.fold(
                                            onSuccess = { location ->
                                                resources.getString(R.string.lightbox_saved_to, location)
                                            },
                                            onFailure = {
                                                resources.getString(R.string.lightbox_save_failed)
                                            },
                                        )
                                        snackbarHostState.showSnackbar(
                                            message = message,
                                            withDismissAction = true,
                                        )
                                    }
                                },
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(
                                        color = colors.tint,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = stringResource(R.string.lightbox_save),
                                        tint = colors.textPrimary,
                                    )
                                }
                            }

                            Box {
                                IconButton(onClick = { isMoreMenuExpanded = true }) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = stringResource(R.string.cd_more_options),
                                        tint = colors.textPrimary,
                                    )
                                }
                                DropdownMenu(
                                    expanded = isMoreMenuExpanded,
                                    onDismissRequest = { isMoreMenuExpanded = false },
                                    modifier = Modifier
                                        .background(colors.bgSecondary)
                                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl),
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.lightbox_copy_link),
                                                color = colors.textPrimary,
                                                fontSize = 13.sp,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Link,
                                                contentDescription = null,
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            isMoreMenuExpanded = false
                                            val copied = ExternalLinkUtils.copyToClipboard(
                                                context = context,
                                                label = currentItem.title ?: "Kurozora",
                                                text = currentItem.url,
                                            )
                                            if (copied) {
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        message = resources.getString(R.string.lightbox_link_copied),
                                                        withDismissAction = true,
                                                    )
                                                }
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.lightbox_open_in_browser),
                                                color = colors.textPrimary,
                                                fontSize = 13.sp,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = null,
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            isMoreMenuExpanded = false
                                            ExternalLinkUtils.openExternalUrl(context, currentItem.url)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LightboxActionsPill(
    content: @Composable () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .clip(KurozoraDimens.ShapeFull)
            .background(colors.bgSecondary.copy(alpha = 0.92f))
            .border(0.75.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

@Composable
private fun ZoomableLightboxPage(
    item: MediaLightboxItem,
    isActivePage: Boolean,
    dismissOffsetY: Float,
    dismissThresholdPx: Float,
    onZoomStateChanged: (Boolean) -> Unit,
    onDismissDragDelta: (Float) -> Unit,
    onDismissDragFinished: () -> Unit,
    onSingleTap: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var scale by remember(item.url) { mutableFloatStateOf(1f) }
    var offset by remember(item.url) { mutableStateOf(Offset.Zero) }
    var activeAnimationJob by remember(item.url) { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    var containerSize by remember { mutableStateOf(Size.Zero) }
    var imageIntrinsicSize by remember(item.url) { mutableStateOf(Size.Zero) }
    var isLoading by remember(item.url) { mutableStateOf(true) }
    var hasLoadError by remember(item.url) { mutableStateOf(false) }
    var retryCounter by remember(item.url) { mutableIntStateOf(0) }

    val fittedImageSize = remember(containerSize, imageIntrinsicSize) {
        MediaLightboxHelpers.computeFittedImageSize(
            containerWidth = containerSize.width,
            containerHeight = containerSize.height,
            imageWidth = imageIntrinsicSize.width,
            imageHeight = imageIntrinsicSize.height,
        )
    }

    val latestContainerSize by rememberUpdatedState(containerSize)
    val latestFittedImageSize by rememberUpdatedState(fittedImageSize)
    val latestOnSingleTap by rememberUpdatedState(onSingleTap)
    val latestOnDismissDragDelta by rememberUpdatedState(onDismissDragDelta)
    val latestOnDismissDragFinished by rememberUpdatedState(onDismissDragFinished)

    fun animateTransformTo(targetScale: Float, targetOffset: Offset) {
        activeAnimationJob?.cancel()
        val startScale = scale
        val startOffset = offset
        activeAnimationJob = scope.launch {
            val scaleAnim = Animatable(startScale)
            val offsetAnim = Animatable(startOffset, Offset.VectorConverter)
            launch {
                scaleAnim.animateTo(targetScale, spring(stiffness = Spring.StiffnessMediumLow)) {
                    scale = value
                }
            }
            launch {
                offsetAnim.animateTo(targetOffset, spring(stiffness = Spring.StiffnessMediumLow)) {
                    offset = value
                }
            }
        }
    }

    LaunchedEffect(isActivePage) {
        if (!isActivePage) {
            activeAnimationJob?.cancel()
            scale = 1f
            offset = Offset.Zero
        }
    }

    LaunchedEffect(scale) {
        onZoomStateChanged(scale > 1.05f)
    }

    val dragScaleFactor = (1f - (abs(dismissOffsetY) / (dismissThresholdPx * 6f)).coerceIn(0f, 0.14f))

    val imageRequest = remember(item.url, retryCounter) {
        ImageRequest.Builder(context)
            .data(item.url)
            .size(CoilSize.ORIGINAL)
            .build()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { intSize ->
                containerSize = Size(intSize.width.toFloat(), intSize.height.toFloat())
            }
            .pointerInput(item.url) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    activeAnimationJob?.cancel()
                    var verticalDismissLocked = false
                    var horizontalPagerPassThrough = false
                    var accumulatedX = 0f
                    var accumulatedY = 0f
                    val touchSlop = viewConfiguration.touchSlop

                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val currentContainer = latestContainerSize
                        val currentFitted = latestFittedImageSize

                        if (pressedCount >= 2) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = false)

                            val oldScale = scale
                            val nextScale = (oldScale * zoomChange).coerceIn(0.85f, 5f)
                            val scaleFactor = if (oldScale > 0f) nextScale / oldScale else 1f
                            val center = Offset(currentContainer.width / 2f, currentContainer.height / 2f)
                            val centroidFromCenter = if (centroid != Offset.Unspecified) {
                                centroid - center
                            } else {
                                Offset.Zero
                            }
                            val nextOffset = if (nextScale <= 1.01f) {
                                Offset.Zero
                            } else {
                                val raw = (offset - centroidFromCenter) * scaleFactor +
                                    centroidFromCenter + panChange
                                MediaLightboxHelpers.clampPanOffset(
                                    rawOffset = raw,
                                    scale = nextScale,
                                    containerSize = currentContainer,
                                    fittedImageSize = currentFitted,
                                )
                            }
                            scale = nextScale
                            offset = nextOffset
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (pressedCount == 1) {
                            val panChange = event.calculatePan()
                            if (scale > 1.05f) {
                                offset = MediaLightboxHelpers.clampPanOffset(
                                    rawOffset = offset + panChange,
                                    scale = scale,
                                    containerSize = currentContainer,
                                    fittedImageSize = currentFitted,
                                )
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (!horizontalPagerPassThrough) {
                                accumulatedX += panChange.x
                                accumulatedY += panChange.y
                                if (!verticalDismissLocked) {
                                    val absX = abs(accumulatedX)
                                    val absY = abs(accumulatedY)
                                    if (absY > touchSlop && absY > absX * 1.25f) {
                                        verticalDismissLocked = true
                                    } else if (absX > touchSlop && absX >= absY) {
                                        horizontalPagerPassThrough = true
                                    }
                                }
                                if (verticalDismissLocked) {
                                    latestOnDismissDragDelta(panChange.y)
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (verticalDismissLocked) {
                        latestOnDismissDragFinished()
                    }
                    if (scale < 1.03f && (scale != 1f || offset != Offset.Zero)) {
                        animateTransformTo(1f, Offset.Zero)
                    }
                }
            }
            .pointerInput(item.url) {
                detectTapGestures(
                    onTap = { latestOnSingleTap() },
                    onDoubleTap = { tapOffset ->
                        val currentContainer = latestContainerSize
                        val currentFitted = latestFittedImageSize
                        if (scale > 1.05f) {
                            animateTransformTo(1f, Offset.Zero)
                        } else {
                            val targetScale = 2.5f
                            val center = Offset(currentContainer.width / 2f, currentContainer.height / 2f)
                            val rawOffset = (center - tapOffset) * (targetScale - 1f)
                            val clamped = MediaLightboxHelpers.clampPanOffset(
                                rawOffset = rawOffset,
                                scale = targetScale,
                                containerSize = currentContainer,
                                fittedImageSize = currentFitted,
                            )
                            animateTransformTo(targetScale, clamped)
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = item.title ?: stringResource(R.string.lightbox_artwork),
            contentScale = ContentScale.Fit,
            onLoading = {
                isLoading = true
                hasLoadError = false
            },
            onSuccess = { success ->
                isLoading = false
                hasLoadError = false
                val image = success.result.image
                if (image.width > 0 && image.height > 0) {
                    imageIntrinsicSize = Size(image.width.toFloat(), image.height.toFloat())
                }
            },
            onError = {
                isLoading = false
                hasLoadError = true
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val effectiveScale = scale * dragScaleFactor
                    scaleX = effectiveScale
                    scaleY = effectiveScale
                    translationX = offset.x
                    translationY = offset.y + dismissOffsetY
                },
        )

        if (isLoading) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(32.dp),
            )
        } else if (hasLoadError) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(24.dp),
            ) {
                Text(
                    text = stringResource(R.string.lightbox_load_error),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                        .clickable {
                            hasLoadError = false
                            isLoading = true
                            retryCounter++
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.action_retry),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
