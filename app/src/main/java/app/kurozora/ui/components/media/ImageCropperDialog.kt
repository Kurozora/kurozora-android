package app.kurozora.ui.components.media

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Gif
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kurozora.core.media.CropAspectPreset
import app.kurozora.core.media.CropMath
import app.kurozora.core.media.CropTransform
import app.kurozora.core.media.ProfileImageProcessor
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

/**
 * Fullscreen native Compose image cropper for user Avatars (1:1 circular) and Banners (3:1 wide).
 *
 * Supports multi-touch centroid-anchored pinch-to-zoom, 1-finger pan, double-tap animated zoom,
 * accessible zoom slider, 90° clockwise rotation, horizontal flip, instant reset, and optional
 * animated GIF passthrough when eligible.
 */
@Composable
fun ImageCropperDialog(
    sourceUri: Uri,
    preset: CropAspectPreset,
    allowAnimatedGif: Boolean = false,
    onDismiss: () -> Unit,
    onCropped: (ByteArray) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    var loadedSource by remember { mutableStateOf<ProfileImageProcessor.LoadedCropSource?>(null) }
    var workingBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadFailed by remember { mutableStateOf(false) }
    var reloadTrigger by remember { mutableIntStateOf(0) }

    var isExporting by remember { mutableStateOf(false) }
    var isTransforming by remember { mutableStateOf(false) }
    var exportErrorRes by remember { mutableStateOf<Int?>(null) }
    var isInteracting by remember { mutableStateOf(false) }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var doubleTapAnimJob by remember { mutableStateOf<Job?>(null) }

    val isBusy = isExporting || isTransforming
    val latestIsBusy by rememberUpdatedState(isBusy)

    LaunchedEffect(sourceUri, allowAnimatedGif, reloadTrigger) {
        isLoading = true
        loadFailed = false
        exportErrorRes = null
        val decoded = ProfileImageProcessor.decodeSourceFromUri(
            context = context,
            uri = sourceUri,
            allowAnimatedGif = allowAnimatedGif,
        )
        loadedSource = decoded
        workingBitmap = decoded?.bitmap
        loadFailed = decoded == null
        isLoading = false
    }

    val containerW = viewportSize.width.toFloat()
    val containerH = viewportSize.height.toFloat()
    val cropRect = remember(containerW, containerH, preset) {
        CropMath.computeCropRect(containerW, containerH, preset.aspectRatio)
    }
    val fitSize = remember(containerW, containerH, workingBitmap) {
        val bmp = workingBitmap
        if (bmp != null && containerW > 0f && containerH > 0f) {
            CropMath.computeFitSize(containerW, containerH, bmp.width, bmp.height)
        } else {
            0f to 0f
        }
    }
    val drawW = fitSize.first
    val drawH = fitSize.second
    val minZoom = remember(drawW, drawH, cropRect) {
        CropMath.computeMinZoom(drawW, drawH, cropRect)
    }
    val maxZoom = remember(minZoom) {
        minZoom * CropMath.MAX_ZOOM_MULTIPLIER
    }

    // Reset framing whenever a new bitmap is loaded or rotated/flipped.
    var lastResetBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(workingBitmap, viewportSize, preset) {
        val bmp = workingBitmap ?: return@LaunchedEffect
        if (containerW <= 0f || containerH <= 0f || drawW <= 0f || drawH <= 0f) return@LaunchedEffect
        doubleTapAnimJob?.cancel()
        if (bmp !== lastResetBitmap) {
            lastResetBitmap = bmp
            zoom = minZoom
            panX = 0f
            panY = 0f
        } else {
            val clampedZoom = zoom.coerceIn(minZoom, maxZoom)
            val (cx, cy) = CropMath.clampPan(
                panX = panX,
                panY = panY,
                containerW = containerW,
                containerH = containerH,
                drawW = drawW,
                drawH = drawH,
                zoom = clampedZoom,
                cropRect = cropRect,
            )
            zoom = clampedZoom
            panX = cx
            panY = cy
        }
    }

    val scrimAlpha by animateFloatAsState(
        targetValue = if (isInteracting) 0.52f else 0.68f,
        animationSpec = tween(durationMillis = 160),
        label = "cropScrimAlpha",
    )
    val gridAlpha by animateFloatAsState(
        targetValue = if (isInteracting) 0.55f else 0.24f,
        animationSpec = tween(durationMillis = 160),
        label = "cropGridAlpha",
    )

    val studioBg = Color(0xFF0A0C12)
    val chromeBg = Color(0xFF141824)
    val titleRes = if (preset == CropAspectPreset.AVATAR) {
        R.string.crop_avatar_title
    } else {
        R.string.crop_banner_title
    }

    Dialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = !isExporting,
            dismissOnClickOutside = false,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(studioBg)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top Chrome Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(chromeBg)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = { if (!isExporting) onDismiss() },
                    enabled = !isExporting,
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = Color.White.copy(alpha = if (isExporting) 0.45f else 0.85f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Text(
                    text = stringResource(titleRes),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    textAlign = TextAlign.Center,
                )

                val canApply = workingBitmap != null && !isBusy && containerW > 0f && containerH > 0f
                Button(
                    onClick = {
                        val bmp = workingBitmap ?: return@Button
                        if (isBusy) return@Button
                        doubleTapAnimJob?.cancel()
                        isExporting = true
                        exportErrorRes = null
                        val matteArgb = colors.bgPrimary.toArgb()
                        val pixelRect = CropMath.computeSourceCropPixelRect(
                            bitmapW = bmp.width,
                            bitmapH = bmp.height,
                            containerW = containerW,
                            containerH = containerH,
                            drawW = drawW,
                            drawH = drawH,
                            zoom = zoom,
                            panX = panX,
                            panY = panY,
                            cropRect = cropRect,
                        )
                        coroutineScope.launch {
                            val resultBytes = runCatching {
                                ProfileImageProcessor.cropAndCompressToJpeg(
                                    source = bmp,
                                    pixelRect = pixelRect,
                                    preset = preset,
                                    matteColor = matteArgb,
                                )
                            }.getOrNull()

                            isExporting = false
                            when {
                                resultBytes == null || resultBytes.isEmpty() -> {
                                    exportErrorRes = R.string.crop_export_error
                                }
                                resultBytes.size > CropMath.MAX_UPLOAD_BYTES -> {
                                    exportErrorRes = R.string.crop_file_too_large
                                }
                                else -> {
                                    onCropped(resultBytes)
                                }
                            }
                        }
                    },
                    enabled = canApply,
                    shape = RoundedCornerShape(50.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.tint,
                        contentColor = colors.btnTintedText,
                        disabledContainerColor = colors.tint.copy(alpha = 0.35f),
                        disabledContentColor = colors.btnTintedText.copy(alpha = 0.65f),
                    ),
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = colors.btnTintedText,
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.crop_exporting),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.crop_apply),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 1.dp)

            // Optional Animated GIF Banner (Kurozora+ / Pro passthrough)
            val gifBytes = loadedSource?.takeIf { it.isAnimatedGif }?.rawGifBytes
            if (gifBytes != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.tint.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Gif,
                        contentDescription = null,
                        tint = colors.tint,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(R.string.crop_gif_notice),
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50.dp))
                            .background(colors.tint)
                            .clickable(enabled = !isBusy) {
                                onCropped(gifBytes)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.crop_use_animated_gif),
                            color = colors.btnTintedText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
                HorizontalDivider(color = colors.tint.copy(alpha = 0.25f), thickness = 1.dp)
            }

            // Interactive Cropping Viewport — STRICT .clipToBounds() so zoomed image never bleeds over bars
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .onSizeChanged { viewportSize = it }
                    .pointerInput(workingBitmap, viewportSize, preset) {
                        if (workingBitmap == null || containerW <= 0f || containerH <= 0f || drawW <= 0f || drawH <= 0f) {
                            return@pointerInput
                        }
                        var lastTapTimeMs = 0L
                        var lastTapPos = Offset.Zero
                        val touchSlop = viewConfiguration.touchSlop
                        val doubleTapTimeoutMs = viewConfiguration.doubleTapTimeoutMillis
                        val doubleTapSlopPx = with(density) { 48.dp.toPx() }

                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            if (latestIsBusy) return@awaitEachGesture

                            doubleTapAnimJob?.cancel()
                            isInteracting = true

                            var totalMovement = 0f
                            var hadMultiTouch = false
                            var prevCentroid = firstDown.position
                            var prevSpan = 0f
                            var prevPointerCount = 1

                            try {
                                do {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break

                                    if (pressed.size >= 2) {
                                        hadMultiTouch = true
                                    }

                                    var centroidX = 0f
                                    var centroidY = 0f
                                    for (change in pressed) {
                                        centroidX += change.position.x
                                        centroidY += change.position.y
                                    }
                                    val centroid = Offset(
                                        centroidX / pressed.size.toFloat(),
                                        centroidY / pressed.size.toFloat(),
                                    )

                                    val span = if (pressed.size >= 2) {
                                        var distSum = 0f
                                        for (change in pressed) {
                                            distSum += (change.position - centroid).getDistance()
                                        }
                                        distSum / pressed.size.toFloat()
                                    } else {
                                        0f
                                    }

                                    if (pressed.size == prevPointerCount && !latestIsBusy) {
                                        val panDelta = centroid - prevCentroid
                                        val zoomChange = if (pressed.size >= 2 && prevSpan > 1f && span > 1f) {
                                            span / prevSpan
                                        } else {
                                            1f
                                        }
                                        totalMovement += panDelta.getDistance() + abs(span - prevSpan)

                                        val next = CropMath.applyCentroidTransform(
                                            oldZoom = zoom,
                                            oldPanX = panX,
                                            oldPanY = panY,
                                            zoomChange = zoomChange,
                                            panDeltaX = panDelta.x,
                                            panDeltaY = panDelta.y,
                                            centroidX = centroid.x,
                                            centroidY = centroid.y,
                                            containerW = containerW,
                                            containerH = containerH,
                                            drawW = drawW,
                                            drawH = drawH,
                                            cropRect = cropRect,
                                        )
                                        zoom = next.zoom
                                        panX = next.panX
                                        panY = next.panY
                                        pressed.forEach { it.consume() }
                                    }

                                    prevCentroid = centroid
                                    prevSpan = span
                                    prevPointerCount = pressed.size
                                } while (true)
                            } finally {
                                isInteracting = false
                            }

                            // Clean double-tap zoom toggle (only on single-pointer taps without drag/pinch)
                            if (!hadMultiTouch && totalMovement < touchSlop && !latestIsBusy) {
                                val now = System.currentTimeMillis()
                                val isDoubleTap = (now - lastTapTimeMs) <= doubleTapTimeoutMs &&
                                    (firstDown.position - lastTapPos).getDistance() <= doubleTapSlopPx
                                if (isDoubleTap) {
                                    lastTapTimeMs = 0L
                                    val startZoom = zoom
                                    val startPanX = panX
                                    val startPanY = panY
                                    val targetTransform = if (startZoom > minZoom * 1.15f) {
                                        val (cx, cy) = CropMath.clampPan(
                                            panX = 0f,
                                            panY = 0f,
                                            containerW = containerW,
                                            containerH = containerH,
                                            drawW = drawW,
                                            drawH = drawH,
                                            zoom = minZoom,
                                            cropRect = cropRect,
                                        )
                                        CropTransform(minZoom, cx, cy)
                                    } else {
                                        val desiredZoom = (minZoom * 2.5f).coerceAtMost(maxZoom)
                                        val factor = if (startZoom > 0f) desiredZoom / startZoom else 1f
                                        CropMath.applyCentroidTransform(
                                            oldZoom = startZoom,
                                            oldPanX = startPanX,
                                            oldPanY = startPanY,
                                            zoomChange = factor,
                                            panDeltaX = 0f,
                                            panDeltaY = 0f,
                                            centroidX = firstDown.position.x,
                                            centroidY = firstDown.position.y,
                                            containerW = containerW,
                                            containerH = containerH,
                                            drawW = drawW,
                                            drawH = drawH,
                                            cropRect = cropRect,
                                        )
                                    }
                                    doubleTapAnimJob?.cancel()
                                    doubleTapAnimJob = coroutineScope.launch {
                                        animate(
                                            initialValue = 0f,
                                            targetValue = 1f,
                                            animationSpec = tween(
                                                durationMillis = 240,
                                                easing = FastOutSlowInEasing,
                                            ),
                                        ) { fraction, _ ->
                                            zoom = startZoom + (targetTransform.zoom - startZoom) * fraction
                                            panX = startPanX + (targetTransform.panX - startPanX) * fraction
                                            panY = startPanY + (targetTransform.panY - startPanY) * fraction
                                        }
                                    }
                                } else {
                                    lastTapTimeMs = now
                                    lastTapPos = firstDown.position
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val currentBitmap = workingBitmap
                when {
                    isLoading -> {
                        CircularProgressIndicator(
                            color = colors.tint,
                            strokeWidth = 3.dp,
                        )
                    }

                    loadFailed || currentBitmap == null -> {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.BrokenImage,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = stringResource(R.string.crop_load_error),
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                TextButton(onClick = onDismiss) {
                                    Text(
                                        text = stringResource(R.string.action_cancel),
                                        color = Color.White.copy(alpha = 0.75f),
                                    )
                                }
                                Button(
                                    onClick = { reloadTrigger++ },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.tint,
                                        contentColor = colors.btnTintedText,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.action_retry),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        val imageBitmap = remember(currentBitmap) { currentBitmap.asImageBitmap() }

                        if (drawW > 0f && drawH > 0f) {
                            val drawWDp = with(density) { drawW.toDp() }
                            val drawHDp = with(density) { drawH.toDp() }

                            Image(
                                bitmap = imageBitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(width = drawWDp, height = drawHDp)
                                    .graphicsLayer {
                                        scaleX = zoom
                                        scaleY = zoom
                                        translationX = panX
                                        translationY = panY
                                    },
                            )
                        }

                        // Crisp Cutout Overlay (dimmed scrim + BlendMode.Clear hole + clipped rule-of-thirds + frame)
                        if (cropRect.width > 0f && cropRect.height > 0f) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
                            ) {
                                val topLeft = Offset(cropRect.left, cropRect.top)
                                val rectSize = Size(cropRect.width, cropRect.height)
                                val bannerCornerPx = 12.dp.toPx()

                                // 1. Dimmed backdrop scrim
                                drawRect(color = Color.Black.copy(alpha = scrimAlpha))

                                // 2. Transparent cutout
                                if (preset.isCircular) {
                                    drawOval(
                                        color = Color.Transparent,
                                        topLeft = topLeft,
                                        size = rectSize,
                                        blendMode = BlendMode.Clear,
                                    )
                                } else {
                                    drawRoundRect(
                                        color = Color.Transparent,
                                        topLeft = topLeft,
                                        size = rectSize,
                                        cornerRadius = CornerRadius(bannerCornerPx, bannerCornerPx),
                                        blendMode = BlendMode.Clear,
                                    )
                                }

                                // 3. Clipped rule-of-thirds guide lines (never escape circle or rounded corners)
                                val clipShapePath = Path().apply {
                                    val bounds = Rect(
                                        left = cropRect.left,
                                        top = cropRect.top,
                                        right = cropRect.right,
                                        bottom = cropRect.bottom,
                                    )
                                    if (preset.isCircular) {
                                        addOval(bounds)
                                    } else {
                                        addRoundRect(
                                            RoundRect(
                                                rect = bounds,
                                                cornerRadius = CornerRadius(bannerCornerPx, bannerCornerPx),
                                            ),
                                        )
                                    }
                                }
                                clipPath(clipShapePath) {
                                    val gridColor = Color.White.copy(alpha = gridAlpha)
                                    val gridStroke = 0.75.dp.toPx()
                                    val thirdW = cropRect.width / 3f
                                    val thirdH = cropRect.height / 3f

                                    for (i in 1..2) {
                                        val x = cropRect.left + thirdW * i
                                        drawLine(
                                            color = gridColor,
                                            start = Offset(x, cropRect.top),
                                            end = Offset(x, cropRect.bottom),
                                            strokeWidth = gridStroke,
                                        )
                                        val y = cropRect.top + thirdH * i
                                        drawLine(
                                            color = gridColor,
                                            start = Offset(cropRect.left, y),
                                            end = Offset(cropRect.right, y),
                                            strokeWidth = gridStroke,
                                        )
                                    }
                                }

                                // 4. Crisp 1.5dp white cutout border
                                val borderStroke = Stroke(width = 1.5.dp.toPx())
                                if (preset.isCircular) {
                                    drawOval(
                                        color = Color.White.copy(alpha = 0.92f),
                                        topLeft = topLeft,
                                        size = rectSize,
                                        style = borderStroke,
                                    )
                                } else {
                                    drawRoundRect(
                                        color = Color.White.copy(alpha = 0.92f),
                                        topLeft = topLeft,
                                        size = rectSize,
                                        cornerRadius = CornerRadius(bannerCornerPx, bannerCornerPx),
                                        style = borderStroke,
                                    )

                                    // 5. Subtle white corner brackets for Banner preset
                                    val bracketLen = 18.dp.toPx().coerceAtMost(cropRect.height * 0.35f)
                                    val bracketWidth = 2.5.dp.toPx()
                                    val bracketColor = Color.White
                                    val l = cropRect.left
                                    val t = cropRect.top
                                    val r = cropRect.right
                                    val b = cropRect.bottom

                                    // Top-left
                                    drawLine(bracketColor, Offset(l, t + bracketLen), Offset(l, t), bracketWidth, StrokeCap.Round)
                                    drawLine(bracketColor, Offset(l, t), Offset(l + bracketLen, t), bracketWidth, StrokeCap.Round)
                                    // Top-right
                                    drawLine(bracketColor, Offset(r - bracketLen, t), Offset(r, t), bracketWidth, StrokeCap.Round)
                                    drawLine(bracketColor, Offset(r, t), Offset(r, t + bracketLen), bracketWidth, StrokeCap.Round)
                                    // Bottom-left
                                    drawLine(bracketColor, Offset(l, b - bracketLen), Offset(l, b), bracketWidth, StrokeCap.Round)
                                    drawLine(bracketColor, Offset(l, b), Offset(l + bracketLen, b), bracketWidth, StrokeCap.Round)
                                    // Bottom-right
                                    drawLine(bracketColor, Offset(r - bracketLen, b), Offset(r, b), bracketWidth, StrokeCap.Round)
                                    drawLine(bracketColor, Offset(r, b - bracketLen), Offset(r, b), bracketWidth, StrokeCap.Round)
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Pro Control Bar
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 1.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(chromeBg)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                exportErrorRes?.let { errRes ->
                    Text(
                        text = stringResource(errRes),
                        color = colors.dangerRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                val controlsEnabled = workingBitmap != null && !isBusy && drawW > 0f && drawH > 0f
                val zoomAccessibilityLabel = stringResource(R.string.crop_zoom)

                // Zoom Slider Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.ZoomOut,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = if (controlsEnabled) 0.72f else 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                    val safeMaxZoom = maxZoom.coerceAtLeast(minZoom + 0.01f)
                    Slider(
                        value = zoom.coerceIn(minZoom, safeMaxZoom),
                        onValueChange = { targetZoom ->
                            if (!controlsEnabled) return@Slider
                            doubleTapAnimJob?.cancel()
                            val factor = if (zoom > 0f) targetZoom / zoom else 1f
                            val next = CropMath.applyCentroidTransform(
                                oldZoom = zoom,
                                oldPanX = panX,
                                oldPanY = panY,
                                zoomChange = factor,
                                panDeltaX = 0f,
                                panDeltaY = 0f,
                                centroidX = containerW / 2f,
                                centroidY = containerH / 2f,
                                containerW = containerW,
                                containerH = containerH,
                                drawW = drawW,
                                drawH = drawH,
                                cropRect = cropRect,
                            )
                            zoom = next.zoom
                            panX = next.panX
                            panY = next.panY
                        },
                        valueRange = minZoom..safeMaxZoom,
                        enabled = controlsEnabled,
                        colors = SliderDefaults.colors(
                            thumbColor = colors.tint,
                            activeTrackColor = colors.tint,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = zoomAccessibilityLabel },
                    )
                    Icon(
                        imageVector = Icons.Default.ZoomIn,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = if (controlsEnabled) 0.72f else 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                    val relativeZoom = if (minZoom > 0f) zoom / minZoom else 1f
                    Text(
                        text = String.format(Locale.US, "%.1f×", relativeZoom.coerceAtLeast(1f)),
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.width(38.dp),
                        textAlign = TextAlign.End,
                    )
                }

                // Pro Transform Actions Row: Rotate 90° · Flip · Reset
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CropToolPillButton(
                        icon = Icons.AutoMirrored.Filled.RotateRight,
                        label = stringResource(R.string.crop_rotate),
                        enabled = controlsEnabled,
                        onClick = {
                            val current = workingBitmap ?: return@CropToolPillButton
                            if (isBusy) return@CropToolPillButton
                            doubleTapAnimJob?.cancel()
                            isTransforming = true
                            exportErrorRes = null
                            coroutineScope.launch {
                                val rotated = withContext(Dispatchers.Default) {
                                    ProfileImageProcessor.rotateBitmap90(current)
                                }
                                workingBitmap = rotated
                                isTransforming = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )

                    CropToolPillButton(
                        icon = Icons.Default.Flip,
                        label = stringResource(R.string.crop_flip),
                        enabled = controlsEnabled,
                        onClick = {
                            val current = workingBitmap ?: return@CropToolPillButton
                            if (isBusy) return@CropToolPillButton
                            doubleTapAnimJob?.cancel()
                            isTransforming = true
                            exportErrorRes = null
                            coroutineScope.launch {
                                val flipped = withContext(Dispatchers.Default) {
                                    ProfileImageProcessor.flipBitmapHorizontal(current)
                                }
                                workingBitmap = flipped
                                isTransforming = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )

                    CropToolPillButton(
                        icon = Icons.Default.RestartAlt,
                        label = stringResource(R.string.crop_reset),
                        enabled = controlsEnabled,
                        onClick = {
                            val original = loadedSource?.bitmap ?: return@CropToolPillButton
                            if (isBusy) return@CropToolPillButton
                            doubleTapAnimJob?.cancel()
                            exportErrorRes = null
                            if (workingBitmap !== original) {
                                workingBitmap = original
                            } else {
                                zoom = minZoom
                                panX = 0f
                                panY = 0f
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                // Localized Gesture Hint
                Text(
                    text = stringResource(R.string.crop_gesture_hint),
                    color = Color.White.copy(alpha = 0.56f),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun CropToolPillButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    val contentAlpha = if (enabled) 0.92f else 0.38f
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = if (enabled) 0.09f else 0.04f))
            .border(1.dp, Color.White.copy(alpha = if (enabled) 0.14f else 0.06f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = contentAlpha),
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = Color.White.copy(alpha = contentAlpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
