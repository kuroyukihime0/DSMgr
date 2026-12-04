package com.iky.dsmgr.feature.photos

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
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.SubcomposeAsyncImage
import com.iky.dsmgr.core.data.PhotoCoverRef
import com.iky.dsmgr.core.data.PhotosRepository
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoAlbum
import com.iky.dsmgr.core.model.PhotoFolder
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoSpace
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrOpsScaffold
import com.iky.dsmgr.core.ui.components.DsmgrSegmentedControl
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class PhotosTab {
    PERSONAL,
    SHARED,
    ALBUMS,
}

private enum class PhotosViewMode {
    ALL,
    FOLDERS,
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
    val imageLoader = rememberPhotosImageLoader(photosRepository)

    var activeTabName by rememberSaveable { mutableStateOf(PhotosTab.PERSONAL.name) }
    val activeTab = runCatching { PhotosTab.valueOf(activeTabName) }.getOrDefault(PhotosTab.PERSONAL)

    var viewModeName by rememberSaveable { mutableStateOf(PhotosViewMode.ALL.name) }
    val viewMode = runCatching { PhotosViewMode.valueOf(viewModeName) }.getOrDefault(PhotosViewMode.ALL)

    var selectedAlbum by remember { mutableStateOf<PhotoAlbum?>(null) }
    var folderStack by remember { mutableStateOf<List<PhotoFolder>>(emptyList()) }
    val currentFolder = folderStack.lastOrNull()

    var items by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var folders by remember { mutableStateOf<List<PhotoFolder>>(emptyList()) }
    var albums by remember { mutableStateOf<List<PhotoAlbum>>(emptyList()) }
    var hasMore by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var reloadSeq by remember { mutableStateOf(0) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }

    var viewingItem by remember { mutableStateOf<PhotoItem?>(null) }
    var isDownloadingOriginal by remember { mutableStateOf(false) }

    fun mapError(error: DsmError): String = if (error is DsmError.ApiUnsupported) {
        s.photosUnsupported
    } else {
        s.errorMessage(error)
    }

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
                            errorText = mapError(res.error)
                        }
                    }
                }

                activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS -> {
                    val space = if (activeTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
                    val parentId = currentFolder?.id
                    coroutineScope {
                        val foldersDeferred = async {
                            photosRepository.listFolders(space = space, parentId = parentId)
                        }
                        val itemsDeferred = async {
                            if (parentId != null) {
                                photosRepository.listItems(
                                    space = space,
                                    folderId = parentId,
                                    offset = 0,
                                    limit = PAGE_SIZE,
                                )
                            } else {
                                DsmResult.Success(emptyList())
                            }
                        }
                        val foldersRes = foldersDeferred.await()
                        val itemsRes = itemsDeferred.await()
                        if (seq == reloadSeq) {
                            when (foldersRes) {
                                is DsmResult.Success -> {
                                    folders = foldersRes.data
                                    errorText = null
                                }
                                is DsmResult.Failure -> {
                                    folders = emptyList()
                                    errorText = mapError(foldersRes.error)
                                }
                            }
                            when (itemsRes) {
                                is DsmResult.Success -> {
                                    items = itemsRes.data
                                    hasMore = itemsRes.data.size >= PAGE_SIZE
                                }
                                is DsmResult.Failure -> {
                                    items = emptyList()
                                    hasMore = false
                                    if (errorText == null) errorText = mapError(itemsRes.error)
                                }
                            }
                        }
                    }
                }

                else -> {
                    val space = if (activeTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
                    val albumId = if (activeTab == PhotosTab.ALBUMS) selectedAlbum?.id else null
                    when (val res = photosRepository.listItems(space = space, albumId = albumId, offset = 0, limit = PAGE_SIZE)) {
                        is DsmResult.Success -> if (seq == reloadSeq) {
                            folders = emptyList()
                            items = res.data
                            hasMore = res.data.size >= PAGE_SIZE
                            errorText = null
                        }
                        is DsmResult.Failure -> if (seq == reloadSeq) {
                            errorText = mapError(res.error)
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
            val folderId = if (activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS) currentFolder?.id else null
            when (
                val res = photosRepository.listItems(
                    space = space,
                    albumId = albumId,
                    folderId = folderId,
                    offset = items.size,
                    limit = PAGE_SIZE,
                )
            ) {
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

    LaunchedEffect(activeTab, viewMode, selectedAlbum?.id, currentFolder?.id) {
        loadInitial()
    }

    val subtitle = when {
        activeTab == PhotosTab.ALBUMS && selectedAlbum != null -> selectedAlbum?.name ?: s.photosSubtitle
        activeTab == PhotosTab.ALBUMS -> s.photosItemCount(albums.size)
        viewMode == PhotosViewMode.FOLDERS && currentFolder != null ->
            folderStack.joinToString(" / ") { it.name }
        viewMode == PhotosViewMode.FOLDERS -> s.photosItemCount(folders.size)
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DsmgrSegmentedControl(
                options = PhotosTab.entries,
                selected = activeTab,
                onSelect = { tab ->
                    activeTabName = tab.name
                    if (tab != PhotosTab.ALBUMS) selectedAlbum = null
                    folderStack = emptyList()
                },
                label = { tab ->
                    when (tab) {
                        PhotosTab.PERSONAL -> s.photosTabPersonal
                        PhotosTab.SHARED -> s.photosTabShared
                        PhotosTab.ALBUMS -> s.photosTabAlbums
                    }
                },
            )

            // View mode switch (All Photos vs Folders) for Personal & Shared spaces
            if (activeTab != PhotosTab.ALBUMS) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = viewMode == PhotosViewMode.ALL,
                        onClick = {
                            viewModeName = PhotosViewMode.ALL.name
                            folderStack = emptyList()
                        },
                        label = { Text(s.photosViewAll) },
                        leadingIcon = {
                            Icon(
                                imageVector = DsmgrIcons.Image,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                    FilterChip(
                        selected = viewMode == PhotosViewMode.FOLDERS,
                        onClick = { viewModeName = PhotosViewMode.FOLDERS.name },
                        label = { Text(s.photosViewFolders) },
                        leadingIcon = {
                            Icon(
                                imageVector = DsmgrIcons.Folder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
            }

            // Folder breadcrumb bar
            if (activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS && folderStack.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { folderStack = folderStack.dropLast(1) },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = DsmgrIcons.ArrowBack,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = " ${s.photosBackToParent}",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    Text(
                        text = folderStack.joinToString(" / ") { it.name },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Album back bar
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
                    isLoading && (
                        (activeTab == PhotosTab.ALBUMS && selectedAlbum == null && albums.isEmpty()) ||
                            (activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS && folders.isEmpty() && items.isEmpty()) ||
                            (activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.ALL && items.isEmpty()) ||
                            (activeTab == PhotosTab.ALBUMS && selectedAlbum != null && items.isEmpty())
                        ) -> {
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
                                        imageLoader = imageLoader,
                                        onClick = { selectedAlbum = album },
                                    )
                                }
                            }
                        }
                    }

                    activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS -> {
                        if (folders.isEmpty() && items.isEmpty()) {
                            Text(
                                text = if (currentFolder == null) s.photosFoldersEmpty else s.photosEmpty,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 132.dp),
                                contentPadding = PaddingValues(bottom = bottomDockPadding),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(folders, key = { "folder_${it.space}_${it.id}" }) { folder ->
                                    FolderCard(
                                        folder = folder,
                                        photosRepository = photosRepository,
                                        imageLoader = imageLoader,
                                        onClick = { folderStack = folderStack + folder },
                                    )
                                }
                                items(items, key = { "item_${it.space}_${it.id}" }) { photo ->
                                    PhotoGridTile(
                                        item = photo,
                                        imageLoader = imageLoader,
                                        onClick = { viewingItem = photo },
                                    )
                                }
                                if (hasMore) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        LoadMoreFooter(
                                            isLoadingMore = isLoadingMore,
                                            label = s.photosLoadMore,
                                            onLoadMore = { scope.launch { loadMore() } },
                                        )
                                    }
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
                                    imageLoader = imageLoader,
                                    onClick = { viewingItem = photo },
                                )
                            }
                            if (hasMore) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    LoadMoreFooter(
                                        isLoadingMore = isLoadingMore,
                                        label = s.photosLoadMore,
                                        onLoadMore = { scope.launch { loadMore() } },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Lightbox high-res preview & download dialog with prev/next navigation
    viewingItem?.let { item ->
        val currentIdx = items.indexOfFirst { it.id == item.id && it.space == item.space }
        PhotoLightboxDialog(
            item = item,
            imageLoader = imageLoader,
            canGoPrev = currentIdx > 0,
            canGoNext = currentIdx in 0 until (items.size - 1),
            onPrev = { if (currentIdx > 0) viewingItem = items[currentIdx - 1] },
            onNext = { if (currentIdx in 0 until (items.size - 1)) viewingItem = items[currentIdx + 1] },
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
private fun LoadMoreFooter(
    isLoadingMore: Boolean,
    label: String,
    onLoadMore: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        OutlinedButton(
            enabled = !isLoadingMore,
            shape = RoundedCornerShape(14.dp),
            onClick = onLoadMore,
        ) {
            if (isLoadingMore) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Text(label)
            }
        }
    }
}

@Composable
private fun PhotoGridTile(
    item: PhotoItem,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
) {
    val request = remember(item.space, item.unitId, item.cacheKey) {
        PhotoThumbnailRequest(
            space = item.space,
            unitId = item.unitId,
            cacheKey = item.cacheKey,
            size = "sm",
        )
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        SubcomposeAsyncImage(
            model = request,
            imageLoader = imageLoader,
            contentDescription = item.filename,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = if (item.isVideo) DsmgrIcons.Video else DsmgrIcons.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(26.dp),
                    )
                }
            },
            error = {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = if (item.isVideo) DsmgrIcons.Video else DsmgrIcons.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.size(26.dp),
                    )
                }
            },
        )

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
private fun FolderCard(
    folder: PhotoFolder,
    photosRepository: PhotosRepository,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
) {
    var coverRef by remember(folder.space, folder.id, folder.coverUnitId, folder.coverCacheKey) {
        mutableStateOf(
            folder.coverUnitId?.let { PhotoCoverRef(it, folder.coverCacheKey) },
        )
    }
    LaunchedEffect(folder.space, folder.id, folder.coverUnitId) {
        if (coverRef == null) {
            coverRef = photosRepository.resolveFolderCover(folder.space, folder.id)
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
                    .aspectRatio(1.25f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                val resolved = coverRef
                if (resolved != null) {
                    val request = remember(folder.space, resolved.unitId, resolved.cacheKey) {
                        PhotoThumbnailRequest(
                            space = folder.space,
                            unitId = resolved.unitId,
                            cacheKey = resolved.cacheKey,
                            size = "m",
                        )
                    }
                    SubcomposeAsyncImage(
                        model = request,
                        imageLoader = imageLoader,
                        contentDescription = folder.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = DsmgrIcons.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        },
                        error = {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = DsmgrIcons.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        },
                    )
                } else {
                    Icon(
                        imageVector = DsmgrIcons.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                        modifier = Modifier.size(36.dp),
                    )
                }

                // Subtle folder badge in top-start corner
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.45f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                ) {
                    Icon(
                        imageVector = DsmgrIcons.Folder,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.padding(4.dp).size(13.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AlbumCard(
    album: PhotoAlbum,
    countLabel: String,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
) {
    val request = remember(album.coverUnitId, album.coverCacheKey) {
        album.coverUnitId?.let { unitId ->
            PhotoThumbnailRequest(
                space = PhotoSpace.PERSONAL,
                unitId = unitId,
                cacheKey = album.coverCacheKey,
                size = "m",
            )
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
                if (request != null) {
                    SubcomposeAsyncImage(
                        model = request,
                        imageLoader = imageLoader,
                        contentDescription = album.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = DsmgrIcons.Image,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        },
                        error = {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = DsmgrIcons.Image,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        },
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
    imageLoader: ImageLoader,
    canGoPrev: Boolean,
    canGoNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    isDownloading: Boolean,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val s = strings
    val request = remember(item.space, item.unitId, item.cacheKey) {
        PhotoThumbnailRequest(
            space = item.space,
            unitId = item.unitId,
            cacheKey = item.cacheKey,
            size = "xl",
        )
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
                        .heightIn(min = 200.dp, max = 380.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.90f)),
                    contentAlignment = Alignment.Center,
                ) {
                    SubcomposeAsyncImage(
                        model = request,
                        imageLoader = imageLoader,
                        contentDescription = item.filename,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth(),
                        loading = {
                            Box(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = Color.White)
                            }
                        },
                        error = {
                            Box(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (item.isVideo) DsmgrIcons.Video else DsmgrIcons.Image,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.6f),
                                    modifier = Modifier.size(48.dp),
                                )
                            }
                        },
                    )
                }

                if (canGoPrev || canGoNext) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(enabled = canGoPrev && !isDownloading, onClick = onPrev) {
                            Text("← ${s.photosPrev}")
                        }
                        TextButton(enabled = canGoNext && !isDownloading, onClick = onNext) {
                            Text("${s.photosNext} →")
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
