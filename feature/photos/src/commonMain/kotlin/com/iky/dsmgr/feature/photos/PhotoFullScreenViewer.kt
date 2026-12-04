package com.iky.dsmgr.feature.photos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import com.iky.dsmgr.core.data.PhotosRepository
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.ui.components.FullScreenOverlay
import com.iky.dsmgr.core.ui.components.PlatformDarkSystemBarsEffect
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun PhotoFullScreenViewer(
    items: List<PhotoItem>,
    initialIndex: Int,
    cacheNamespace: String,
    photosRepository: PhotosRepository,
    imageLoader: ImageLoader,
    isDownloading: Boolean,
    feedbackMessage: String?,
    feedbackIsError: Boolean,
    onClearFeedback: () -> Unit,
    onDownload: (PhotoItem) -> Unit,
    onDismiss: () -> Unit,
) {
    if (items.isEmpty()) return
    val s = strings
    val scope = rememberCoroutineScope()
    val safeInitial = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { items.size })

    var showChrome by remember { mutableStateOf(true) }
    var currentPageZoomed by remember { mutableStateOf(false) }

    // Per-photo loaded original image bytes (cleared when viewer closes)
    val originalBytesMap = remember { mutableStateMapOf<String, ByteArray>() }
    var loadingOriginalKey by remember { mutableStateOf<String?>(null) }
    var loadingOriginalProgress by remember { mutableFloatStateOf(0f) }
    var loadingOriginalJob by remember { mutableStateOf<Job?>(null) }
    var originalLoadError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            loadingOriginalJob?.cancel()
            originalBytesMap.clear()
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        currentPageZoomed = false
        originalLoadError = null
        onClearFeedback()
    }

    val currentItem = items.getOrNull(pagerState.currentPage) ?: items[safeInitial]
    val currentKey = "${currentItem.space}_${currentItem.id}"
    val isOriginalLoaded = originalBytesMap.containsKey(currentKey)
    val isLoadingOriginal = loadingOriginalKey == currentKey

    fun startLoadOriginal(target: PhotoItem) {
        val key = "${target.space}_${target.id}"
        if (originalBytesMap.containsKey(key) || loadingOriginalKey == key) return
        loadingOriginalJob?.cancel()
        loadingOriginalKey = key
        loadingOriginalProgress = 0.04f
        originalLoadError = null
        loadingOriginalJob = scope.launch {
            try {
                when (
                    val res = photosRepository.fetchOriginalBytes(target) { loaded, total ->
                        loadingOriginalProgress = if (total > 0L) {
                            (loaded.toFloat() / total.toFloat()).coerceIn(0.04f, 0.99f)
                        } else {
                            ((loaded % 2_000_000L).toFloat() / 2_000_000f).coerceIn(0.08f, 0.92f)
                        }
                    }
                ) {
                    is DsmResult.Success -> {
                        if (res.data.isNotEmpty()) {
                            // Keep at most 3 full-res originals in memory to avoid OOM on mobile
                            if (originalBytesMap.size >= 3) {
                                val oldest = originalBytesMap.keys.firstOrNull { it != key }
                                if (oldest != null) originalBytesMap.remove(oldest)
                            }
                            originalBytesMap[key] = res.data
                        } else {
                            originalLoadError = s.photosEmpty
                        }
                    }
                    is DsmResult.Failure -> {
                        originalLoadError = s.errorMessage(res.error)
                    }
                }
            } finally {
                if (loadingOriginalKey == key) {
                    loadingOriginalKey = null
                    loadingOriginalProgress = 0f
                }
            }
        }
    }

    FullScreenOverlay {
        PlatformDarkSystemBarsEffect()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !currentPageZoomed,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val photo = items[page]
                val pageKey = "${photo.space}_${photo.id}"
                ZoomablePhotoPage(
                    item = photo,
                    cacheNamespace = cacheNamespace,
                    imageLoader = imageLoader,
                    originalBytes = originalBytesMap[pageKey],
                    isActivePage = page == pagerState.currentPage,
                    onTap = { showChrome = !showChrome },
                    onZoomStateChanged = { zoomed ->
                        if (page == pagerState.currentPage) {
                            currentPageZoomed = zoomed
                        }
                    },
                )
            }

            // Top overlay bar (back, filename + counter, download original)
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.72f),
                                    Color.Black.copy(alpha = 0.25f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(
                            enabled = !isDownloading,
                            onClick = onDismiss,
                        ) {
                            Icon(
                                imageVector = DsmgrIcons.ArrowBack,
                                contentDescription = s.commonClose,
                                tint = Color.White,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentItem.filename,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${pagerState.currentPage + 1} / ${items.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.75f),
                            )
                        }
                        Surface(
                            onClick = { if (!isDownloading) onDownload(currentItem) },
                            enabled = !isDownloading,
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isDownloading) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = DsmgrIcons.Download,
                                        contentDescription = s.photosDownloadOriginal,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom overlay bar (View Original pie pill + metadata + prev/next + feedback)
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.35f),
                                    Color.Black.copy(alpha = 0.80f),
                                ),
                            ),
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val activeBannerText = originalLoadError ?: feedbackMessage
                    val activeBannerIsError = originalLoadError != null || feedbackIsError
                    if (!activeBannerText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (activeBannerIsError) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f)
                            } else {
                                Color(0xFF14532D).copy(alpha = 0.92f)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = activeBannerText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (activeBannerIsError) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    Color.White
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }

                    // Bottom-left "View Original" button -> Pie Progress Indicator -> Loaded badge
                    if (!currentItem.isVideo) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            when {
                                isOriginalLoaded -> {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFF14532D).copy(alpha = 0.78f),
                                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.25f)),
                                    ) {
                                        Text(
                                            text = "✓ ${s.photosOriginalLoaded}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        )
                                    }
                                }

                                isLoadingOriginal -> {
                                    Surface(
                                        onClick = {
                                            loadingOriginalJob?.cancel()
                                            loadingOriginalKey = null
                                            loadingOriginalProgress = 0f
                                        },
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.58f),
                                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.35f)),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            PieProgressIndicator(
                                                progress = loadingOriginalProgress,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = "${(loadingOriginalProgress * 100).toInt()}%",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White,
                                            )
                                        }
                                    }
                                }

                                else -> {
                                    val sizeLabel = if (currentItem.fileSizeBytes > 0L) {
                                        " (${formatPhotoFileSize(currentItem.fileSizeBytes)})"
                                    } else {
                                        ""
                                    }
                                    Surface(
                                        onClick = { startLoadOriginal(currentItem) },
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.52f),
                                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.35f)),
                                    ) {
                                        Text(
                                            text = "${s.photosViewOriginal}$sizeLabel",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val metaParts = buildList {
                        if (currentItem.width > 0 && currentItem.height > 0) {
                            add("${currentItem.width} × ${currentItem.height}")
                        }
                        if (currentItem.fileSizeBytes > 0) {
                            add(formatPhotoFileSize(currentItem.fileSizeBytes))
                        }
                        add(currentItem.type.uppercase())
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = metaParts.joinToString("  ·  "),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (items.size > 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    enabled = pagerState.currentPage > 0,
                                    onClick = {
                                        scope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                        }
                                    },
                                ) {
                                    Text(
                                        text = "← ${s.photosPrev}",
                                        color = if (pagerState.currentPage > 0) {
                                            Color.White
                                        } else {
                                            Color.White.copy(alpha = 0.35f)
                                        },
                                    )
                                }
                                TextButton(
                                    enabled = pagerState.currentPage < items.lastIndex,
                                    onClick = {
                                        scope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                        }
                                    },
                                ) {
                                    Text(
                                        text = "${s.photosNext} →",
                                        color = if (pagerState.currentPage < items.lastIndex) {
                                            Color.White
                                        } else {
                                            Color.White.copy(alpha = 0.35f)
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
private fun PieProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokePx = 1.6.dp.toPx()
        val radius = (size.minDimension - strokePx) / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            color = Color.White.copy(alpha = 0.90f),
            radius = radius,
            center = center,
            style = Stroke(width = strokePx),
        )
        val inset = strokePx + 1.8.dp.toPx()
        val pieDiameter = (size.minDimension - inset * 2f).coerceAtLeast(0f)
        drawArc(
            color = Color.White,
            startAngle = -90f,
            sweepAngle = 360f * progress.coerceIn(0.04f, 1f),
            useCenter = true,
            topLeft = Offset((size.width - pieDiameter) / 2f, (size.height - pieDiameter) / 2f),
            size = Size(pieDiameter, pieDiameter),
        )
    }
}

@Composable
private fun ZoomablePhotoPage(
    item: PhotoItem,
    cacheNamespace: String,
    imageLoader: ImageLoader,
    originalBytes: ByteArray?,
    isActivePage: Boolean,
    onTap: () -> Unit,
    onZoomStateChanged: (Boolean) -> Unit,
) {
    var scale by remember(item.space, item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.space, item.id) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(isActivePage) {
        if (!isActivePage && scale != 1f) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    LaunchedEffect(scale) {
        onZoomStateChanged(scale > 1.05f)
    }

    val previewRequest = remember(cacheNamespace, item.space, item.unitId, item.cacheKey) {
        PhotoThumbnailRequest(
            namespace = cacheNamespace,
            space = item.space,
            unitId = item.unitId,
            cacheKey = item.cacheKey,
            size = "xl",
        )
    }

    fun clampOffset(raw: Offset, currentScale: Float): Offset {
        if (currentScale <= 1f || containerSize.width == 0 || containerSize.height == 0) {
            return Offset.Zero
        }
        val maxX = (containerSize.width * (currentScale - 1f)) / 2f
        val maxY = (containerSize.height * (currentScale - 1f)) / 2f
        return Offset(
            x = raw.x.coerceIn(-maxX, maxX),
            y = raw.y.coerceIn(-maxY, maxY),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(item.space, item.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                            offset = Offset.Zero
                        }
                    },
                )
            }
            .pointerInput(item.space, item.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        if (pointerCount >= 2 || scale > 1.05f) {
                            val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                            scale = nextScale
                            offset = if (nextScale <= 1.05f) {
                                Offset.Zero
                            } else {
                                clampOffset(offset + panChange, nextScale)
                            }
                            event.changes.forEach { change ->
                                if (change.positionChanged()) change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val transformModifier = Modifier
            .fillMaxSize()
            .graphicsLayer(
                scaleX = scale,
                scaleY = scale,
                translationX = offset.x,
                translationY = offset.y,
            )

        SubcomposeAsyncImage(
            model = previewRequest,
            imageLoader = imageLoader,
            contentDescription = item.filename,
            contentScale = ContentScale.Fit,
            modifier = transformModifier,
            loading = {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = Color.White)
                }
            },
            error = {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (item.isVideo) DsmgrIcons.Video else DsmgrIcons.Image,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(56.dp),
                    )
                }
            },
        )

        // Seamless full-resolution original overlay once loaded
        if (originalBytes != null) {
            AsyncImage(
                model = originalBytes,
                imageLoader = imageLoader,
                contentDescription = item.filename,
                contentScale = ContentScale.Fit,
                modifier = transformModifier,
            )
        }
    }
}

private fun formatPhotoFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val mb = bytes / (1024.0 * 1024.0)
    if (mb >= 1.0) {
        val rounded = (mb * 10).toLong() / 10.0
        return "$rounded MB"
    }
    val kb = (bytes / 1024.0 * 10).toLong() / 10.0
    return "$kb KB"
}
