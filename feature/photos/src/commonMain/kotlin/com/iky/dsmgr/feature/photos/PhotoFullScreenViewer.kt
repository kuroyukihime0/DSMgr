package com.iky.dsmgr.feature.photos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

@Composable
fun PhotoFullScreenPreview(
    items: List<PhotoItem>,
    initialIndex: Int = 0,
    photosRepository: PhotosRepository,
    onDismiss: () -> Unit = {},
) {
    val imageLoader = rememberPhotosImageLoader(photosRepository)
    PhotoFullScreenViewer(
        items = items,
        initialIndex = initialIndex,
        cacheNamespace = photosRepository.activeCacheNamespace(),
        photosRepository = photosRepository,
        imageLoader = imageLoader,
        isDownloading = false,
        feedbackMessage = null,
        feedbackIsError = false,
        onClearFeedback = {},
        onDownload = {},
        onDismiss = onDismiss,
    )
}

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

    // Follow app light/dark theme when chrome is visible; fade to pure black when immersive chrome is hidden
    val isAppDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val useDarkSurface = isAppDark || !showChrome
    val canvasColor by animateColorAsState(
        targetValue = if (useDarkSurface) Color.Black else Color.White,
        label = "viewerCanvas",
    )

    val chromeInk = if (isAppDark) Color.White else Color(0xFF0F172A)
    val chromeSubInk = if (isAppDark) Color.White.copy(alpha = 0.72f) else Color(0xFF475569)
    val buttonBg = if (isAppDark) Color.White.copy(alpha = 0.14f) else Color(0xFF0F172A).copy(alpha = 0.08f)
    val pillBg = if (isAppDark) Color.Black.copy(alpha = 0.54f) else Color.White.copy(alpha = 0.88f)
    val pillBorder = if (isAppDark) Color.White.copy(alpha = 0.28f) else Color(0xFF0F172A).copy(alpha = 0.14f)
    val scrimColor = if (isAppDark) Color.Black else Color.White
    val accentColor = if (isAppDark) Color.White else MaterialTheme.colorScheme.primary

    // Per-photo loaded original image bytes (bounded to 2 items and cleared when viewer closes)
    val originalBytesMap = remember { mutableStateMapOf<String, ByteArray>() }
    var loadingOriginalKey by remember { mutableStateOf<String?>(null) }
    val loadingOriginalProgressFlow = remember { MutableStateFlow(0f) }
    val loadingOriginalProgress by loadingOriginalProgressFlow.collectAsState()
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
        // Cancel any in-flight original load from the previous page so swiping away saves bandwidth.
        val activeKey = items.getOrNull(pagerState.currentPage)?.let { "${it.space}_${it.id}" }
        if (loadingOriginalKey != null && loadingOriginalKey != activeKey) {
            loadingOriginalJob?.cancel()
            loadingOriginalJob = null
            loadingOriginalKey = null
            loadingOriginalProgressFlow.value = 0f
        }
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
        loadingOriginalProgressFlow.value = 0.04f
        originalLoadError = null
        loadingOriginalJob = scope.launch {
            try {
                when (
                    val res = photosRepository.fetchOriginalBytes(target) { loaded, total ->
                        loadingOriginalProgressFlow.value = if (total > 0L) {
                            (loaded.toFloat() / total.toFloat()).coerceIn(0.04f, 0.99f)
                        } else {
                            ((loaded % 2_000_000L).toFloat() / 2_000_000f).coerceIn(0.08f, 0.92f)
                        }
                    }
                ) {
                    is DsmResult.Success -> {
                        if (res.data.isNotEmpty()) {
                            // Keep at most 2 full-res originals in memory to avoid OOM on mobile
                            while (originalBytesMap.size >= 2) {
                                val oldest = originalBytesMap.keys.firstOrNull { it != key } ?: break
                                originalBytesMap.remove(oldest)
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
                    loadingOriginalProgressFlow.value = 0f
                }
            }
        }
    }

    FullScreenOverlay {
        PlatformDarkSystemBarsEffect(darkBackground = useDarkSurface)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasColor),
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
                    spinnerColor = if (useDarkSurface) Color.White else MaterialTheme.colorScheme.primary,
                    placeholderTint = if (useDarkSurface) Color.White.copy(alpha = 0.55f) else Color(0xFF64748B),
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
                                    scrimColor.copy(alpha = if (isAppDark) 0.78f else 0.94f),
                                    scrimColor.copy(alpha = if (isAppDark) 0.36f else 0.72f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            onClick = { if (!isDownloading) onDismiss() },
                            enabled = !isDownloading,
                            shape = CircleShape,
                            color = buttonBg,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = DsmgrIcons.ArrowBack,
                                    contentDescription = s.commonClose,
                                    tint = chromeInk,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = currentItem.filename,
                                style = MaterialTheme.typography.titleSmall,
                                color = chromeInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${pagerState.currentPage + 1} / ${items.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = chromeSubInk,
                            )
                        }

                        Surface(
                            onClick = { if (!isDownloading) onDownload(currentItem) },
                            enabled = !isDownloading,
                            shape = CircleShape,
                            color = buttonBg,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isDownloading) {
                                    CircularProgressIndicator(
                                        color = accentColor,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = DsmgrIcons.Download,
                                        contentDescription = s.photosDownloadOriginal,
                                        tint = chromeInk,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom overlay bar (action row: View Original pie pill + prev/next icons, plus metadata caption)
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
                                    scrimColor.copy(alpha = if (isAppDark) 0.42f else 0.78f),
                                    scrimColor.copy(alpha = if (isAppDark) 0.84f else 0.96f),
                                ),
                            ),
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val activeBannerText = originalLoadError ?: feedbackMessage
                    val activeBannerIsError = originalLoadError != null || feedbackIsError
                    if (!activeBannerText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (activeBannerIsError) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f)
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

                    // Action row: bottom-left View Original pill + bottom-right prev/next circular buttons
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (!currentItem.isVideo) {
                                    when {
                                        isOriginalLoaded -> {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (isAppDark) {
                                                    Color(0xFF14532D).copy(alpha = 0.82f)
                                                } else {
                                                    Color(0xFFDCFCE7)
                                                },
                                                border = BorderStroke(
                                                    0.8.dp,
                                                    if (isAppDark) Color.White.copy(alpha = 0.22f) else Color(0xFF16A34A).copy(alpha = 0.30f),
                                                ),
                                                modifier = Modifier.height(34.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(horizontal = 13.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = "✓ ${s.photosOriginalLoaded}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = if (isAppDark) Color.White else Color(0xFF166534),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }

                                        isLoadingOriginal -> {
                                            Surface(
                                                onClick = {
                                                    loadingOriginalJob?.cancel()
                                                    loadingOriginalKey = null
                                                    loadingOriginalProgressFlow.value = 0f
                                                },
                                                shape = CircleShape,
                                                color = pillBg,
                                                border = BorderStroke(0.8.dp, pillBorder),
                                                modifier = Modifier.height(34.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    PieProgressIndicator(
                                                        progress = loadingOriginalProgress,
                                                        color = accentColor,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    Text(
                                                        text = "${(loadingOriginalProgress * 100).toInt()}%",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = chromeInk,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }

                                        else -> {
                                            val sizeLabel = if (currentItem.fileSizeBytes > 0L) {
                                                " · ${formatPhotoFileSize(currentItem.fileSizeBytes)}"
                                            } else {
                                                ""
                                            }
                                            Surface(
                                                onClick = { startLoadOriginal(currentItem) },
                                                shape = CircleShape,
                                                color = pillBg,
                                                border = BorderStroke(0.8.dp, pillBorder),
                                                modifier = Modifier.height(34.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(horizontal = 13.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = "${s.photosViewOriginal}$sizeLabel",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = chromeInk,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (items.size > 1) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val canPrev = pagerState.currentPage > 0
                                    val canNext = pagerState.currentPage < items.lastIndex
                                    Surface(
                                        onClick = {
                                            if (canPrev) {
                                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                            }
                                        },
                                        enabled = canPrev,
                                        shape = CircleShape,
                                        color = buttonBg,
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = DsmgrIcons.ArrowBack,
                                                contentDescription = s.photosPrev,
                                                tint = if (canPrev) chromeInk else chromeInk.copy(alpha = 0.28f),
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = {
                                            if (canNext) {
                                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                            }
                                        },
                                        enabled = canNext,
                                        shape = CircleShape,
                                        color = buttonBg,
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = DsmgrIcons.ChevronRight,
                                                contentDescription = s.photosNext,
                                                tint = if (canNext) chromeInk else chromeInk.copy(alpha = 0.28f),
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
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
                    Text(
                        text = metaParts.joinToString("  ·  "),
                        style = MaterialTheme.typography.labelSmall,
                        color = chromeSubInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PieProgressIndicator(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokePx = 1.6.dp.toPx()
        val radius = (size.minDimension - strokePx) / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            color = color.copy(alpha = 0.88f),
            radius = radius,
            center = center,
            style = Stroke(width = strokePx),
        )
        val inset = strokePx + 1.8.dp.toPx()
        val pieDiameter = (size.minDimension - inset * 2f).coerceAtLeast(0f)
        drawArc(
            color = color,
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
    spinnerColor: Color,
    placeholderTint: Color,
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
                    CircularProgressIndicator(color = spinnerColor)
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
                        tint = placeholderTint,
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
