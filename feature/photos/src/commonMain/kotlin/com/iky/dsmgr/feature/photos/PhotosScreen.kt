package com.iky.dsmgr.feature.photos

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.PhotosRepository
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoAlbum
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoSpace
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrOpsScaffold
import com.iky.dsmgr.core.ui.components.DsmgrSegmentedControl
import com.iky.dsmgr.core.ui.components.decodeImageBitmap
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

private enum class PhotosTab {
    PERSONAL,
    SHARED,
    ALBUMS,
}

private const val PAGE_SIZE = 60

@Composable
fun PhotosScreen(
    modifier: Modifier = Modifier,
    photosRepository: PhotosRepository = koinInject(),
) {
    val s = strings
    val palette = dsmgrColors
    val bottomDockPadding = LocalFloatingBarBottomPadding.current
    val scope = rememberCoroutineScope()

    var activeTabName by rememberSaveable { mutableStateOf(PhotosTab.PERSONAL.name) }
    val activeTab = runCatching { PhotosTab.valueOf(activeTabName) }.getOrDefault(PhotosTab.PERSONAL)

    var selectedAlbum by remember { mutableStateOf<PhotoAlbum?>(null) }
    var items by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var albums by remember { mutableStateOf<List<PhotoAlbum>>(emptyList()) }
    var hasMore by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var reloadSeq by remember { mutableStateOf(0) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }

    var viewingItem by remember { mutableStateOf<PhotoItem?>(null) }
    var isDownloadingOriginal by remember { mutableStateOf(false) }

    suspend fun loadInitial() {
        val seq = ++reloadSeq
        isLoading = true
        try {
            when {
                activeTab == PhotosTab.ALBUMS && selectedAlbum == null -> {
                    when (val res = photosRepository.listAlbums()) {
                        is DsmResult.Success -> if (seq == reloadSeq) {
                            albums = res.data
                            errorText = null
                        }
                        is DsmResult.Failure -> if (seq == reloadSeq) {
                            errorText = if (res.error is DsmError.ApiUnsupported) {
                                s.photosUnsupported
                            } else {
                                s.errorMessage(res.error)
                            }
                        }
                    }
                }

                else -> {
                    val space = if (activeTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
                    val albumId = if (activeTab == PhotosTab.ALBUMS) selectedAlbum?.id else null
                    when (val res = photosRepository.listItems(space = space, albumId = albumId, offset = 0, limit = PAGE_SIZE)) {
                        is DsmResult.Success -> if (seq == reloadSeq) {
                            items = res.data
                            hasMore = res.data.size >= PAGE_SIZE
                            errorText = null
                        }
                        is DsmResult.Failure -> if (seq == reloadSeq) {
                            errorText = if (res.error is DsmError.ApiUnsupported) {
                                s.photosUnsupported
                            } else {
                                s.errorMessage(res.error)
                            }
                        }
                    }
                }
            }
        } finally {
            if (seq == reloadSeq) isLoading = false
        }
    }

    suspend fun loadMore() {
        if (isLoadingMore || !hasMore) return
        val seq = reloadSeq
        isLoadingMore = true
        try {
            val space = if (activeTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
            val albumId = if (activeTab == PhotosTab.ALBUMS) selectedAlbum?.id else null
            when (val res = photosRepository.listItems(space = space, albumId = albumId, offset = items.size, limit = PAGE_SIZE)) {
                is DsmResult.Success -> if (seq == reloadSeq) {
                    val existingIds = items.map { it.id }.toSet()
                    val appended = res.data.filter { it.id !in existingIds }
                    items = items + appended
                    hasMore = res.data.size >= PAGE_SIZE
                }
                is DsmResult.Failure -> if (seq == reloadSeq) {
                    errorText = s.errorMessage(res.error)
                }
            }
        } finally {
            isLoadingMore = false
        }
    }

    LaunchedEffect(activeTab, selectedAlbum?.id) {
        loadInitial()
    }

    val subtitle = when {
        activeTab == PhotosTab.ALBUMS && selectedAlbum != null -> selectedAlbum?.name ?: s.photosSubtitle
        activeTab == PhotosTab.ALBUMS -> s.photosItemCount(albums.size)
        else -> s.photosItemCount(items.size)
    }

    DsmgrOpsScaffold(
        title = s.photosTitle,
        subtitle = subtitle,
        modifier = modifier,
        actions = {
            Surface(
                onClick = { scope.launch { loadInitial() } },
                enabled = !isLoading,
                shape = CircleShape,
                color = palette.iconBadgeBg,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = DsmgrIcons.Refresh,
                            contentDescription = s.commonRefresh,
                            tint = palette.iconBadgeTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DsmgrSegmentedControl(
                options = PhotosTab.entries,
                selected = activeTab,
                onSelect = { tab ->
                    activeTabName = tab.name
                    if (tab != PhotosTab.ALBUMS) selectedAlbum = null
                },
                label = { tab ->
                    when (tab) {
                        PhotosTab.PERSONAL -> s.photosTabPersonal
                        PhotosTab.SHARED -> s.photosTabShared
                        PhotosTab.ALBUMS -> s.photosTabAlbums
                    }
                },
            )

            if (activeTab == PhotosTab.ALBUMS && selectedAlbum != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { selectedAlbum = null },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = DsmgrIcons.ArrowBack,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = " ${s.photosBackToAlbums}",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    Text(
                        text = selectedAlbum?.name.orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (errorText != null) {
                DsmgrBanner(
                    text = errorText.orEmpty(),
                    isError = true,
                    onDismiss = { errorText = null },
                )
            } else if (statusText != null) {
                DsmgrBanner(
                    text = statusText.orEmpty(),
                    isError = false,
                    onDismiss = { statusText = null },
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    isLoading && ((activeTab == PhotosTab.ALBUMS && selectedAlbum == null && albums.isEmpty()) || items.isEmpty()) -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }

                    activeTab == PhotosTab.ALBUMS && selectedAlbum == null -> {
                        if (albums.isEmpty()) {
                            Text(
                                text = s.photosAlbumsEmpty,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 156.dp),
                                contentPadding = PaddingValues(bottom = bottomDockPadding),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(albums, key = { it.id }) { album ->
                                    AlbumCard(
                                        album = album,
                                        countLabel = s.photosItemCount(album.itemCount),
                                        photosRepository = photosRepository,
                                        onClick = { selectedAlbum = album },
                                    )
                                }
                            }
                        }
                    }

                    items.isEmpty() -> {
                        Text(
                            text = s.photosEmpty,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }

                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 108.dp),
                            contentPadding = PaddingValues(bottom = bottomDockPadding),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(items, key = { "${it.space}_${it.id}" }) { photo ->
                                PhotoGridTile(
                                    item = photo,
                                    photosRepository = photosRepository,
                                    onClick = { viewingItem = photo },
                                )
                            }
                            if (hasMore) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        OutlinedButton(
                                            enabled = !isLoadingMore,
                                            shape = RoundedCornerShape(14.dp),
                                            onClick = { scope.launch { loadMore() } },
                                        ) {
                                            if (isLoadingMore) {
                                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            } else {
                                                Text(s.photosLoadMore)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Lightbox high-res preview & download dialog
    viewingItem?.let { item ->
        PhotoLightboxDialog(
            item = item,
            photosRepository = photosRepository,
            isDownloading = isDownloadingOriginal,
            onDownload = {
                if (isDownloadingOriginal) return@PhotoLightboxDialog
                scope.launch {
                    isDownloadingOriginal = true
                    try {
                        when (val res = photosRepository.downloadOriginal(item)) {
                            is DsmResult.Success -> {
                                errorText = null
                                statusText = s.photosSavedTo(res.data)
                                viewingItem = null
                            }
                            is DsmResult.Failure -> {
                                statusText = null
                                errorText = s.errorMessage(res.error)
                            }
                        }
                    } finally {
                        isDownloadingOriginal = false
                    }
                }
            },
            onDismiss = { if (!isDownloadingOriginal) viewingItem = null },
        )
    }
}

@Composable
private fun PhotoGridTile(
    item: PhotoItem,
    photosRepository: PhotosRepository,
    onClick: () -> Unit,
) {
    var bitmap by remember(item.space, item.unitId, item.cacheKey) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item.space, item.unitId, item.cacheKey) {
        val res = photosRepository.fetchThumbnailBytes(
            space = item.space,
            unitId = item.unitId,
            cacheKey = item.cacheKey,
            size = "sm",
        )
        if (res is DsmResult.Success) {
            bitmap = withContext(Dispatchers.Default) { decodeImageBitmap(res.data) }
        }
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = item.filename,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = if (item.isVideo) DsmgrIcons.Video else DsmgrIcons.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(28.dp),
            )
        }

        if (item.isVideo) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.58f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp),
            ) {
                Icon(
                    imageVector = DsmgrIcons.Play,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.padding(4.dp).size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun AlbumCard(
    album: PhotoAlbum,
    countLabel: String,
    photosRepository: PhotosRepository,
    onClick: () -> Unit,
) {
    var coverBitmap by remember(album.coverUnitId, album.coverCacheKey) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(album.coverUnitId, album.coverCacheKey) {
        val unitId = album.coverUnitId ?: return@LaunchedEffect
        val res = photosRepository.fetchThumbnailBytes(
            space = PhotoSpace.PERSONAL,
            unitId = unitId,
            cacheKey = album.coverCacheKey,
            size = "m",
        )
        if (res is DsmResult.Success) {
            coverBitmap = withContext(Dispatchers.Default) { decodeImageBitmap(res.data) }
        }
    }

    DsmgrCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.35f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                val loaded = coverBitmap
                if (loaded != null) {
                    Image(
                        bitmap = loaded,
                        contentDescription = album.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = DsmgrIcons.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = album.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = countLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PhotoLightboxDialog(
    item: PhotoItem,
    photosRepository: PhotosRepository,
    isDownloading: Boolean,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val s = strings
    var bitmap by remember(item.space, item.unitId, item.cacheKey) { mutableStateOf<ImageBitmap?>(null) }
    var isLoadingPreview by remember(item.space, item.unitId, item.cacheKey) { mutableStateOf(true) }

    LaunchedEffect(item.space, item.unitId, item.cacheKey) {
        isLoadingPreview = true
        try {
            val res = photosRepository.fetchThumbnailBytes(
                space = item.space,
                unitId = item.unitId,
                cacheKey = item.cacheKey,
                size = "xl",
            )
            val fallback = if (res is DsmResult.Success) {
                res
            } else {
                photosRepository.fetchThumbnailBytes(item.space, item.unitId, item.cacheKey, size = "m")
            }
            if (fallback is DsmResult.Success) {
                bitmap = withContext(Dispatchers.Default) { decodeImageBitmap(fallback.data) }
            }
        } finally {
            isLoadingPreview = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = item.filename,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 380.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.90f)),
                    contentAlignment = Alignment.Center,
                ) {
                    val loaded = bitmap
                    when {
                        loaded != null -> {
                            Image(
                                bitmap = loaded,
                                contentDescription = item.filename,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        isLoadingPreview -> {
                            CircularProgressIndicator(color = Color.White)
                        }
                        else -> {
                            Icon(
                                imageVector = if (item.isVideo) DsmgrIcons.Video else DsmgrIcons.Image,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.size(48.dp),
                            )
                        }
                    }
                }
                val metaParts = buildList {
                    if (item.width > 0 && item.height > 0) add("${item.width} × ${item.height}")
                    if (item.fileSizeBytes > 0) add(formatPhotoSize(item.fileSizeBytes))
                    add(item.type.uppercase())
                }
                Text(
                    text = metaParts.joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isDownloading,
                onClick = onDownload,
            ) {
                if (isDownloading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text(s.photosDownloadOriginal)
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isDownloading, onClick = onDismiss) {
                Text(s.commonClose)
            }
        },
    )
}

private fun formatPhotoSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val mb = bytes / (1024.0 * 1024.0)
    if (mb >= 1.0) {
        val rounded = (mb * 10).toLong() / 10.0
        return "$rounded MB"
    }
    val kb = (bytes / 1024.0 * 10).toLong() / 10.0
    return "$kb KB"
}
