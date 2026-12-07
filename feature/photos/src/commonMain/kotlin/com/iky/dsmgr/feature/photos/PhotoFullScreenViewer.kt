package com.iky.dsmgr.feature.photos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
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
import com.iky.dsmgr.core.data.openLocalMediaWithSystemPlayer
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoDetailInfo
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoSpace
import com.iky.dsmgr.core.ui.components.DsmgrCopyIconButton
import com.iky.dsmgr.core.ui.components.FullScreenOverlay
import com.iky.dsmgr.core.ui.components.PlatformDarkSystemBarsEffect
import com.iky.dsmgr.core.ui.components.formatLocalEpochSeconds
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
        totalCount = items.size,
        hasMore = false,
        isLoadingMore = false,
        isDownloading = false,
        isDeleting = false,
        feedbackMessage = null,
        feedbackIsError = false,
        onClearFeedback = {},
        onLoadMore = {},
        onDownload = {},
        onDelete = {},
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
    totalCount: Int?,
    hasMore: Boolean,
    isLoadingMore: Boolean,
    autoPrefetchEnabled: Boolean = true,
    isDownloading: Boolean,
    isDeleting: Boolean,
    feedbackMessage: String?,
    feedbackIsError: Boolean,
    feedbackActionLabel: String? = null,
    onFeedbackAction: (() -> Unit)? = null,
    onClearFeedback: () -> Unit,
    onLoadMore: () -> Unit,
    onDownload: (PhotoItem) -> Unit,
    onDelete: (PhotoItem) -> Unit,
    onDismiss: () -> Unit,
) {
    if (items.isEmpty()) return
    val s = strings
    val scope = rememberCoroutineScope()
    val safeInitial = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { items.size })

    var showChrome by remember { mutableStateOf(true) }
    var currentPageZoomed by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var pendingDeleteItem by remember { mutableStateOf<PhotoItem?>(null) }
    var infoTargetItem by remember { mutableStateOf<PhotoItem?>(null) }
    var detailInfo by remember { mutableStateOf<PhotoDetailInfo?>(null) }
    var isLoadingDetail by remember { mutableStateOf(false) }

    // Always follow app light/dark theme (including immersive mode when chrome is hidden)
    val isAppDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val useDarkSurface = isAppDark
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
    var videoBufferingKey by remember { mutableStateOf<String?>(null) }
    val videoProgressFlow = remember { MutableStateFlow(0f) }
    val videoProgress by videoProgressFlow.collectAsState()
    var videoLoadJob by remember { mutableStateOf<Job?>(null) }
    var videoPlayError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            loadingOriginalJob?.cancel()
            videoLoadJob?.cancel()
            originalBytesMap.clear()
        }
    }

    val safeCurrentPage = pagerState.currentPage.coerceIn(0, items.lastIndex)
    val currentItem = items[safeCurrentPage]
    val currentKey = "${currentItem.space}_${currentItem.id}"

    LaunchedEffect(currentKey) {
        currentPageZoomed = false
        originalLoadError = null
        videoPlayError = null
        showMoreMenu = false
        // Cancel any in-flight original or video load from the previous item so swiping/deleting saves bandwidth.
        if (loadingOriginalKey != null && loadingOriginalKey != currentKey) {
            loadingOriginalJob?.cancel()
            loadingOriginalJob = null
            loadingOriginalKey = null
            loadingOriginalProgressFlow.value = 0f
        }
        if (videoBufferingKey != null && videoBufferingKey != currentKey) {
            videoLoadJob?.cancel()
            videoLoadJob = null
            videoBufferingKey = null
            videoProgressFlow.value = 0f
        }
        onClearFeedback()
    }

    LaunchedEffect(infoTargetItem?.id, infoTargetItem?.space) {
        val target = infoTargetItem ?: return@LaunchedEffect
        detailInfo = PhotoDetailInfo(
            id = target.id,
            filename = target.filename,
            type = target.type,
            space = target.space,
            fileSizeBytes = target.fileSizeBytes,
            timeEpochSec = target.timeEpochSec,
            width = target.width,
            height = target.height,
        )
        isLoadingDetail = true
        try {
            when (val res = photosRepository.getItemDetail(target)) {
                is DsmResult.Success -> detailInfo = res.data
                is DsmResult.Failure -> Unit
            }
        } finally {
            isLoadingDetail = false
        }
    }

    // Seamlessly prefetch next page when swiping within 15 items of the loaded end
    LaunchedEffect(safeCurrentPage, items.size, hasMore, isLoadingMore, autoPrefetchEnabled) {
        if (autoPrefetchEnabled && hasMore && !isLoadingMore && items.size - 1 - safeCurrentPage <= 15) {
            onLoadMore()
        }
    }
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

    val viewerFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { viewerFocusRequester.requestFocus() }
    }
    LaunchedEffect(infoTargetItem, pendingDeleteItem) {
        if (infoTargetItem == null && pendingDeleteItem == null) {
            runCatching { viewerFocusRequester.requestFocus() }
        }
    }

    FullScreenOverlay {
        PlatformDarkSystemBarsEffect(darkBackground = useDarkSurface)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasColor)
                .focusRequester(viewerFocusRequester)
                .focusable()
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (keyEvent.key) {
                        Key.Escape -> {
                            when {
                                infoTargetItem != null -> { infoTargetItem = null; true }
                                pendingDeleteItem != null -> { if (!isDeleting) pendingDeleteItem = null; true }
                                !isDownloading && !isDeleting -> { onDismiss(); true }
                                else -> false
                            }
                        }
                        Key.DirectionLeft -> {
                            if (pagerState.currentPage > 0) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                true
                            } else false
                        }
                        Key.DirectionRight -> {
                            if (pagerState.currentPage < items.lastIndex) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                true
                            } else false
                        }
                        else -> false
                    }
                },
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !currentPageZoomed,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val photo = items.getOrNull(page) ?: return@HorizontalPager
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

            // Lightweight multi-platform native video playback overlay
            if (currentItem.isVideo) {
                val isBufferingThisVideo = videoBufferingKey == currentKey
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        onClick = {
                            if (isBufferingThisVideo) {
                                videoLoadJob?.cancel()
                                videoLoadJob = null
                                videoBufferingKey = null
                                videoProgressFlow.value = 0f
                                return@Surface
                            }
                            videoLoadJob?.cancel()
                            videoBufferingKey = currentKey
                            videoProgressFlow.value = 0.04f
                            videoPlayError = null
                            val targetVideo = currentItem
                            val targetKey = currentKey
                            videoLoadJob = scope.launch {
                                try {
                                    when (
                                        val res = photosRepository.downloadVideoToCache(targetVideo) { loaded, total ->
                                            videoProgressFlow.value = if (total > 0L) {
                                                (loaded.toFloat() / total.toFloat()).coerceIn(0.04f, 0.99f)
                                            } else {
                                                ((loaded % 4_000_000L).toFloat() / 4_000_000f).coerceIn(0.08f, 0.92f)
                                            }
                                        }
                                    ) {
                                        is DsmResult.Success -> {
                                            val opened = openLocalMediaWithSystemPlayer(
                                                filePath = res.data,
                                                mimeType = guessVideoMimeType(targetVideo.filename),
                                            )
                                            if (!opened) {
                                                videoPlayError = s.photosVideoPlayFailed("No system player available")
                                            }
                                        }
                                        is DsmResult.Failure -> {
                                            videoPlayError = s.photosVideoPlayFailed(s.errorMessage(res.error))
                                        }
                                    }
                                } finally {
                                    if (videoBufferingKey == targetKey) {
                                        videoBufferingKey = null
                                        videoProgressFlow.value = 0f
                                    }
                                }
                            }
                        },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.62f),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.7f)),
                        modifier = Modifier.size(68.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isBufferingThisVideo) {
                                CircularProgressIndicator(
                                    progress = { videoProgress },
                                    color = Color.White,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(44.dp),
                                )
                                Icon(
                                    imageVector = DsmgrIcons.Close,
                                    contentDescription = s.commonCancel,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = DsmgrIcons.Play,
                                    contentDescription = s.photosPlayVideo,
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                    }
                    if (isBufferingThisVideo) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                        ) {
                            Text(
                                text = "${s.photosVideoDownloading} ${(videoProgress * 100).toInt()}%",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    } else if (videoPlayError != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                        ) {
                            Text(
                                text = videoPlayError.orEmpty(),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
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
                                colorStops = if (isAppDark) {
                                    arrayOf(
                                        0.00f to scrimColor.copy(alpha = 0.72f),
                                        0.50f to scrimColor.copy(alpha = 0.46f),
                                        0.80f to scrimColor.copy(alpha = 0.16f),
                                        1.00f to scrimColor.copy(alpha = 0.00f),
                                    )
                                } else {
                                    arrayOf(
                                        0.00f to scrimColor.copy(alpha = 0.92f),
                                        0.50f to scrimColor.copy(alpha = 0.72f),
                                        0.80f to scrimColor.copy(alpha = 0.26f),
                                        1.00f to scrimColor.copy(alpha = 0.00f),
                                    )
                                },
                            ),
                        )
                        .statusBarsPadding()
                        .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 22.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            onClick = { if (!isDownloading && !isDeleting) onDismiss() },
                            enabled = !isDownloading && !isDeleting,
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
                            val counterTotalText = when {
                                totalCount != null && totalCount >= items.size -> totalCount.toString()
                                hasMore -> "${items.size}+"
                                else -> items.size.toString()
                            }
                            Text(
                                text = "${safeCurrentPage + 1} / $counterTotalText",
                                style = MaterialTheme.typography.labelSmall,
                                color = chromeSubInk,
                            )
                        }

                        Surface(
                            onClick = { if (!isDownloading && !isDeleting) onDownload(currentItem) },
                            enabled = !isDownloading && !isDeleting,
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

                        Box {
                            Surface(
                                onClick = { if (!isDownloading && !isDeleting) showMoreMenu = true },
                                enabled = !isDownloading && !isDeleting,
                                shape = CircleShape,
                                color = buttonBg,
                                modifier = Modifier.size(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isDeleting) {
                                        CircularProgressIndicator(
                                            color = accentColor,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = DsmgrIcons.MoreVert,
                                            contentDescription = s.photosMoreActions,
                                            tint = chromeInk,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }

                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(s.photosActionInfo) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = DsmgrIcons.Info,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        infoTargetItem = currentItem
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = s.photosActionDelete,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = DsmgrIcons.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        pendingDeleteItem = currentItem
                                    },
                                )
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
                                colorStops = if (isAppDark) {
                                    arrayOf(
                                        0.00f to scrimColor.copy(alpha = 0.00f),
                                        0.24f to scrimColor.copy(alpha = 0.18f),
                                        0.58f to scrimColor.copy(alpha = 0.52f),
                                        1.00f to scrimColor.copy(alpha = 0.80f),
                                    )
                                } else {
                                    arrayOf(
                                        0.00f to scrimColor.copy(alpha = 0.00f),
                                        0.24f to scrimColor.copy(alpha = 0.28f),
                                        0.58f to scrimColor.copy(alpha = 0.76f),
                                        1.00f to scrimColor.copy(alpha = 0.94f),
                                    )
                                },
                            ),
                        )
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 12.dp),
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
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                    modifier = Modifier.weight(1f),
                                )
                                if (!activeBannerIsError && !feedbackActionLabel.isNullOrBlank() && onFeedbackAction != null) {
                                    TextButton(
                                        onClick = onFeedbackAction,
                                        colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                                    ) {
                                        Text(feedbackActionLabel, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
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

                            if (items.size > 1 || hasMore || isLoadingMore) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val canPrev = safeCurrentPage > 0
                                    val canNext = safeCurrentPage < items.lastIndex
                                    Surface(
                                        onClick = {
                                            if (canPrev) {
                                                val target = (safeCurrentPage - 1).coerceIn(0, items.lastIndex)
                                                scope.launch { pagerState.animateScrollToPage(target) }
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
                                                val target = (safeCurrentPage + 1).coerceIn(0, items.lastIndex)
                                                scope.launch { pagerState.animateScrollToPage(target) }
                                            } else if (hasMore && !isLoadingMore) {
                                                onLoadMore()
                                            }
                                        },
                                        enabled = canNext || (hasMore && !isLoadingMore),
                                        shape = CircleShape,
                                        color = buttonBg,
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (!canNext && isLoadingMore) {
                                                CircularProgressIndicator(
                                                    color = accentColor,
                                                    strokeWidth = 1.8.dp,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = DsmgrIcons.ChevronRight,
                                                    contentDescription = s.photosNext,
                                                    tint = if (canNext || hasMore) chromeInk else chromeInk.copy(alpha = 0.28f),
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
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

            pendingDeleteItem?.let { target ->
                AlertDialog(
                    onDismissRequest = { if (!isDeleting) pendingDeleteItem = null },
                    title = { Text(s.photosDeleteConfirmTitle) },
                    text = { Text(s.photosDeleteConfirmBody(target.filename)) },
                    confirmButton = {
                        TextButton(
                            enabled = !isDeleting,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            onClick = {
                                pendingDeleteItem = null
                                val targetKey = "${target.space}_${target.id}"
                                if (loadingOriginalKey == targetKey) {
                                    loadingOriginalJob?.cancel()
                                    loadingOriginalJob = null
                                    loadingOriginalKey = null
                                    loadingOriginalProgressFlow.value = 0f
                                }
                                if (videoBufferingKey == targetKey) {
                                    videoLoadJob?.cancel()
                                    videoLoadJob = null
                                    videoBufferingKey = null
                                    videoProgressFlow.value = 0f
                                }
                                originalLoadError = null
                                videoPlayError = null
                                originalBytesMap.remove(targetKey)
                                onDelete(target)
                            },
                        ) {
                            Text(s.photosActionDelete)
                        }
                    },
                    dismissButton = {
                        TextButton(
                            enabled = !isDeleting,
                            onClick = { pendingDeleteItem = null },
                        ) {
                            Text(s.commonCancel)
                        }
                    },
                )
            }

            infoTargetItem?.let {
                val info = detailInfo
                AlertDialog(
                    onDismissRequest = { infoTargetItem = null },
                    title = { Text(s.photosInfoTitle) },
                    text = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (isLoadingDetail) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            if (info != null) {
                                PhotoDetailInfoRow(s.photosInfoFilename, info.filename)
                                if (info.filePath.isNotBlank()) {
                                    PhotoDetailInfoRow(s.photosInfoPath, info.filePath, copyable = true)
                                }
                                PhotoDetailInfoRow(
                                    s.photosInfoSpace,
                                    if (info.space == PhotoSpace.SHARED) s.photosTabShared else s.photosTabPersonal,
                                )
                                if (info.timeEpochSec > 0L) {
                                    PhotoDetailInfoRow(s.photosInfoTakenTime, formatPhotoTimestamp(info.timeEpochSec))
                                }
                                if (info.width > 0 && info.height > 0) {
                                    PhotoDetailInfoRow(s.photosInfoResolution, "${info.width} × ${info.height}")
                                }
                                if (info.fileSizeBytes > 0L) {
                                    PhotoDetailInfoRow(s.photosInfoFileSize, formatPhotoFileSize(info.fileSizeBytes))
                                }

                                val durationMs = info.durationMs
                                val codecParts = listOf(info.videoCodec, info.audioCodec)
                                    .filter { it.isNotBlank() }
                                    .map { it.uppercase() }
                                if ((durationMs != null && durationMs > 0L) || codecParts.isNotEmpty()) {
                                    HorizontalDivider()
                                    if (durationMs != null && durationMs > 0L) {
                                        PhotoDetailInfoRow(s.photosInfoDuration, formatPhotoDuration(durationMs))
                                    }
                                    if (codecParts.isNotEmpty()) {
                                        PhotoDetailInfoRow(s.photosInfoCodec, codecParts.joinToString(" / "))
                                    }
                                }

                                val exposureParts = buildList {
                                    if (info.focalLength.isNotBlank()) add(info.focalLength)
                                    if (info.aperture.isNotBlank()) add(info.aperture)
                                    if (info.exposureTime.isNotBlank()) add(info.exposureTime)
                                    if (info.iso.isNotBlank()) {
                                        val isoText = if (info.iso.startsWith("ISO", ignoreCase = true)) info.iso else "ISO ${info.iso}"
                                        add(isoText)
                                    }
                                }
                                if (info.camera.isNotBlank() || info.lens.isNotBlank() || exposureParts.isNotEmpty()) {
                                    HorizontalDivider()
                                    if (info.camera.isNotBlank()) {
                                        PhotoDetailInfoRow(s.photosInfoCamera, info.camera)
                                    }
                                    if (info.lens.isNotBlank()) {
                                        PhotoDetailInfoRow(s.photosInfoLens, info.lens)
                                    }
                                    if (exposureParts.isNotEmpty()) {
                                        PhotoDetailInfoRow(s.photosInfoExposure, exposureParts.joinToString("  ·  "))
                                    }
                                }

                                val hasGps = info.latitude != null && info.longitude != null &&
                                    (info.latitude != 0.0 || info.longitude != 0.0)
                                if (info.address.isNotBlank() || hasGps) {
                                    HorizontalDivider()
                                    if (info.address.isNotBlank()) {
                                        PhotoDetailInfoRow(s.photosInfoLocation, info.address)
                                    }
                                    if (hasGps) {
                                        PhotoDetailInfoRow(
                                            s.photosInfoCoordinates,
                                            "${formatCoord(info.latitude!!)}, ${formatCoord(info.longitude!!)}",
                                        )
                                    }
                                }

                                if (info.tags.isNotEmpty() || info.description.isNotBlank()) {
                                    HorizontalDivider()
                                    if (info.tags.isNotEmpty()) {
                                        PhotoDetailInfoRow(s.photosInfoTags, info.tags.joinToString(", "))
                                    }
                                    if (info.description.isNotBlank()) {
                                        PhotoDetailInfoRow(s.photosInfoDescription, info.description)
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { infoTargetItem = null }) {
                            Text(s.commonClose)
                        }
                    },
                )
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
    val scope = rememberCoroutineScope()
    val scaleAnim = remember(item.space, item.id) { Animatable(1f) }
    val offsetAnim = remember(item.space, item.id) { Animatable(Offset.Zero, Offset.VectorConverter) }
    var zoomAnimJob by remember(item.space, item.id) { mutableStateOf<Job?>(null) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val scale = scaleAnim.value
    val offset = offsetAnim.value

    LaunchedEffect(isActivePage) {
        if (!isActivePage && scaleAnim.value != 1f) {
            zoomAnimJob?.cancel()
            scaleAnim.snapTo(1f)
            offsetAnim.snapTo(Offset.Zero)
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
        val cw = containerSize.width.toFloat()
        val ch = containerSize.height.toFloat()
        val (fittedW, fittedH) = if (item.width > 0 && item.height > 0) {
            val imgAspect = item.width.toFloat() / item.height.toFloat()
            val boxAspect = cw / ch
            if (imgAspect > boxAspect) {
                cw to (cw / imgAspect)
            } else {
                (ch * imgAspect) to ch
            }
        } else {
            cw to ch
        }
        val maxX = ((fittedW * currentScale - cw) / 2f).coerceAtLeast(0f)
        val maxY = ((fittedH * currentScale - ch) / 2f).coerceAtLeast(0f)
        return Offset(
            x = raw.x.coerceIn(-maxX, maxX),
            y = raw.y.coerceIn(-maxY, maxY),
        )
    }

    fun animateZoomTo(targetScale: Float, targetOffset: Offset) {
        zoomAnimJob?.cancel()
        val clamped = clampOffset(targetOffset, targetScale)
        zoomAnimJob = scope.launch {
            val specFloat = tween<Float>(durationMillis = 260, easing = FastOutSlowInEasing)
            val specOffset = tween<Offset>(durationMillis = 260, easing = FastOutSlowInEasing)
            val sJob = launch { scaleAnim.animateTo(targetScale, animationSpec = specFloat) }
            val oJob = launch { offsetAnim.animateTo(clamped, animationSpec = specOffset) }
            sJob.join()
            oJob.join()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(item.space, item.id) {
                var scrollSnapJob: Job? = null
                var targetScale = scaleAnim.value
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Scroll) {
                            var scrollX = 0f
                            var scrollY = 0f
                            event.changes.forEach { change ->
                                scrollX += change.scrollDelta.x
                                scrollY += change.scrollDelta.y
                            }
                            // Only zoom on predominantly vertical wheel/scroll gestures so horizontal trackpad swipes still page
                            val absY = kotlin.math.abs(scrollY)
                            val absX = kotlin.math.abs(scrollX)
                            if (absY > absX && absY > 0.05f) {
                                val base = if (scrollSnapJob?.isActive == true) targetScale else scaleAnim.value
                                val factor = if (scrollY < 0f) 1.18f else 1f / 1.18f
                                val nextScale = (base * factor).coerceIn(1f, 8f)
                                targetScale = if (nextScale <= 1.02f) 1f else nextScale
                                val nextOffset = if (targetScale <= 1f) Offset.Zero else clampOffset(offsetAnim.value, targetScale)
                                zoomAnimJob?.cancel()
                                scrollSnapJob?.cancel()
                                val snapScale = targetScale
                                scrollSnapJob = scope.launch {
                                    scaleAnim.snapTo(snapScale)
                                    offsetAnim.snapTo(nextOffset)
                                }
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
            }
            .pointerInput(item.space, item.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tapOffset ->
                        if (scaleAnim.value > 1.05f) {
                            animateZoomTo(1f, Offset.Zero)
                        } else {
                            val targetScale = 2.5f
                            val center = Offset(
                                x = containerSize.width / 2f,
                                y = containerSize.height / 2f,
                            )
                            // Keep the tapped point anchored under the finger while zooming in
                            val focalOffset = (center - tapOffset) * (targetScale - 1f)
                            animateZoomTo(targetScale, focalOffset)
                        }
                    },
                )
            }
            .pointerInput(item.space, item.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var gestureScale = scaleAnim.value
                    var gestureOffset = offsetAnim.value
                    var gestureActive = false
                    var snapJob: Job? = null
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        if (pointerCount >= 2 || gestureScale > 1.05f) {
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                if (!gestureActive) {
                                    zoomAnimJob?.cancel()
                                    gestureScale = scaleAnim.value
                                    gestureOffset = offsetAnim.value
                                    gestureActive = true
                                }
                                val nextScale = (gestureScale * zoomChange).coerceIn(1f, 8f)
                                val nextOffset = if (nextScale <= 1.05f) {
                                    Offset.Zero
                                } else {
                                    val centroid = event.calculateCentroid(useCurrent = false)
                                    val center = Offset(
                                        x = containerSize.width / 2f,
                                        y = containerSize.height / 2f,
                                    )
                                    val ratio = nextScale / gestureScale
                                    val anchored = if (centroid != Offset.Unspecified && ratio != 1f) {
                                        (gestureOffset - (centroid - center)) * ratio + (centroid - center) + panChange
                                    } else {
                                        gestureOffset + panChange
                                    }
                                    clampOffset(anchored, nextScale)
                                }
                                gestureScale = nextScale
                                gestureOffset = nextOffset
                                val targetScale = gestureScale
                                val targetOffset = gestureOffset
                                snapJob?.cancel()
                                snapJob = scope.launch {
                                    scaleAnim.snapTo(targetScale)
                                    offsetAnim.snapTo(targetOffset)
                                }
                            }
                            event.changes.forEach { change ->
                                if (change.positionChanged()) change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    if (gestureActive && gestureScale in 1.001f..1.05f) {
                        snapJob?.cancel()
                        animateZoomTo(1f, Offset.Zero)
                    }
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

@Composable
private fun PhotoDetailInfoRow(
    label: String,
    value: String,
    copyable: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SelectionContainer {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (copyable && value.isNotBlank()) {
            DsmgrCopyIconButton(textToCopy = value)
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

private fun formatPhotoDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val sec = totalSec % 60L
    fun pad2(v: Long) = v.toString().padStart(2, '0')
    return if (h > 0L) "${pad2(h)}:${pad2(m)}:${pad2(sec)}" else "${pad2(m)}:${pad2(sec)}"
}

private fun formatCoord(value: Double): String {
    val scaled = kotlin.math.round(value * 100_000.0) / 100_000.0
    return scaled.toString()
}

private fun guessVideoMimeType(filename: String): String = when (filename.substringAfterLast('.', "").lowercase()) {
    "mp4", "m4v" -> "video/mp4"
    "mov" -> "video/quicktime"
    "mkv" -> "video/x-matroska"
    "webm" -> "video/webm"
    "avi" -> "video/x-msvideo"
    "3gp" -> "video/3gpp"
    else -> "video/*"
}

private fun formatPhotoTimestamp(epochSec: Long): String =
    formatLocalEpochSeconds(epochSec)
