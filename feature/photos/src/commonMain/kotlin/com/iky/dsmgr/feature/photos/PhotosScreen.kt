package com.iky.dsmgr.feature.photos

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import com.iky.dsmgr.core.data.PhotoCoverRef
import com.iky.dsmgr.core.data.PhotosRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.data.pickLocalFilesForUpload
import com.iky.dsmgr.core.data.shareOrOpenLocalFile
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoAlbum
import com.iky.dsmgr.core.model.PhotoCategoryItem
import com.iky.dsmgr.core.model.PhotoFolder
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoSpace
import com.iky.dsmgr.core.model.PhotoSystemAlbumKind
import com.iky.dsmgr.core.model.PhotoTimelineMonth
import com.iky.dsmgr.core.ui.components.BindPagerTabSync
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrEmptyState
import com.iky.dsmgr.core.ui.components.DsmgrPageShell
import com.iky.dsmgr.core.ui.components.DsmgrPullToRefreshBox
import com.iky.dsmgr.core.ui.components.DsmgrSearchField
import com.iky.dsmgr.core.ui.components.DsmgrSearchToggleButton
import com.iky.dsmgr.core.ui.components.DsmgrSectionLabel
import com.iky.dsmgr.core.ui.components.DsmgrSegmentedControl
import com.iky.dsmgr.core.ui.components.OnGlobalRefresh
import com.iky.dsmgr.core.ui.components.formatLocalYearMonth
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.LocalGlobalRefreshTick
import com.iky.dsmgr.core.ui.theme.LocalIsCompactScreen
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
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

private const val PAGE_SIZE = 200
private const val CATEGORY_PAGE_SIZE = 100

@Composable
fun PhotosScreen(
    modifier: Modifier = Modifier,
    photosRepository: PhotosRepository = koinInject(),
    preferencesRepository: PreferencesRepository = koinInject(),
    backHandler: @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit = { _, _ -> },
) {
    val s = strings
    val palette = dsmgrColors
    val isCompact = LocalIsCompactScreen.current
    val bottomDockPadding = LocalFloatingBarBottomPadding.current
    val scope = rememberCoroutineScope()
    val imageLoader = rememberPhotosImageLoader(photosRepository)
    val cacheNamespace = photosRepository.activeCacheNamespace()

    var activeTabName by rememberSaveable { mutableStateOf(PhotosTab.PERSONAL.name) }
    val activeTab = runCatching { PhotosTab.valueOf(activeTabName) }.getOrDefault(PhotosTab.PERSONAL)

    val viewModeName by preferencesRepository.photosViewMode.collectAsState()
    val viewMode = runCatching { PhotosViewMode.valueOf(viewModeName) }.getOrDefault(PhotosViewMode.ALL)

    var selectedAlbum by remember { mutableStateOf<PhotoAlbum?>(null) }
    var selectedSystemAlbum by remember { mutableStateOf<PhotoSystemAlbumKind?>(null) }
    var selectedCategory by remember { mutableStateOf<PhotoCategoryItem?>(null) }
    var categories by remember { mutableStateOf<List<PhotoCategoryItem>>(emptyList()) }
    var folderStack by remember { mutableStateOf<List<PhotoFolder>>(emptyList()) }
    val currentFolder = folderStack.lastOrNull()
    var resolvedRootFolderIds by remember { mutableStateOf<Map<PhotoSpace, Long>>(emptyMap()) }

    var items by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var timelineMonths by remember { mutableStateOf<List<PhotoTimelineMonth>>(emptyList()) }
    var activeTimelineEndTime by remember { mutableStateOf<Long?>(null) }
    var activeTimelineLabel by remember { mutableStateOf<String?>(null) }
    // Pinch-to-zoom grid columns: 1..9 (default 3)
    var rawGridColumns by rememberSaveable(key = "photos_grid_columns_v2") { mutableStateOf(3) }
    val gridColumns = rawGridColumns.coerceIn(1, 9)
    val gridSpacing = when {
        gridColumns >= 7 -> 1.5.dp
        gridColumns >= 5 -> 2.dp
        gridColumns >= 3 -> 3.dp
        else -> 6.dp
    }
    var folders by remember { mutableStateOf<List<PhotoFolder>>(emptyList()) }
    var albums by remember { mutableStateOf<List<PhotoAlbum>>(emptyList()) }
    var totalItemCount by remember { mutableStateOf<Int?>(null) }
    var totalFolderCount by remember { mutableStateOf<Int?>(null) }
    var totalCategoryCount by remember { mutableStateOf<Int?>(null) }
    var hasMore by remember { mutableStateOf(false) }
    var nextOffset by remember { mutableStateOf(0) }
    var hasMoreCategories by remember { mutableStateOf(false) }
    var nextCategoryOffset by remember { mutableStateOf(0) }

    var isLoading by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var isLoadingMoreCategories by remember { mutableStateOf(false) }
    var loadMoreFailed by remember { mutableStateOf(false) }
    var loadMoreCategoriesFailed by remember { mutableStateOf(false) }
    var reloadSeq by remember { mutableStateOf(0) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusSharePath by remember { mutableStateOf<String?>(null) }

    var viewingItemIndex by remember { mutableStateOf<Int?>(null) }
    var isDownloadingOriginal by remember { mutableStateOf(false) }
    var isDeletingPhoto by remember { mutableStateOf(false) }
    var viewerFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var serverSearchEnabled by remember { mutableStateOf(false) }
    var serverSearchResults by remember { mutableStateOf<List<PhotoItem>?>(null) }
    var isSearchingServer by remember { mutableStateOf(false) }
    var serverSearchSeq by remember { mutableStateOf(0) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isBatchBusy by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var showAddToAlbumDialog by remember { mutableStateOf(false) }
    var createAlbumAndAddSelected by remember { mutableStateOf(false) }
    var isPickingUpload by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    LaunchedEffect(searchQuery, serverSearchEnabled, activeTab) {
        val q = searchQuery.trim()
        if (!serverSearchEnabled || q.isEmpty()) {
            serverSearchSeq++
            serverSearchResults = null
            isSearchingServer = false
            return@LaunchedEffect
        }
        val seq = ++serverSearchSeq
        val searchSpace = if (activeTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
        serverSearchResults = null
        isSearchingServer = true
        try {
            delay(450L)
            if (seq != serverSearchSeq) return@LaunchedEffect
            when (val res = photosRepository.searchItems(q, space = searchSpace)) {
                is DsmResult.Success -> if (seq == serverSearchSeq) {
                    serverSearchResults = res.data.distinctBy { "${it.space}_${it.id}" }
                    errorText = null
                }
                is DsmResult.Failure -> if (seq == serverSearchSeq) {
                    serverSearchResults = emptyList()
                    errorText = s.errorMessage(res.error)
                }
            }
        } finally {
            if (seq == serverSearchSeq) {
                isSearchingServer = false
            }
        }
    }

    val displayedItems = remember(items, searchQuery, serverSearchEnabled, serverSearchResults) {
        val q = searchQuery.trim()
        when {
            q.isEmpty() -> items
            serverSearchEnabled -> serverSearchResults.orEmpty()
            else -> items.filter { it.filename.contains(q, ignoreCase = true) }
        }
    }

    val timelineGroups = remember(displayedItems, s.photosUnknownDate) {
        val grouped = LinkedHashMap<String, MutableList<PhotoItem>>()
        displayedItems.forEach { photo ->
            val ym = formatLocalYearMonth(photo.timeEpochSec).ifBlank { s.photosUnknownDate }
            grouped.getOrPut(ym) { mutableListOf() }.add(photo)
        }
        var cursor = 0
        grouped.entries.map { (label, groupItems) ->
            val startIdx = cursor
            cursor += 1 + groupItems.size
            Triple(label, startIdx, groupItems.toList())
        }
    }

    val orderedViewerItems = remember(timelineGroups, displayedItems, activeTab, viewMode) {
        if (activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS) {
            displayedItems
        } else {
            timelineGroups.flatMap { it.third }
        }
    }

    LaunchedEffect(displayedItems.size) {
        if (displayedItems.isEmpty() && viewingItemIndex != null) {
            viewingItemIndex = null
            viewerFeedback = null
        }
    }

    val activeFolderKey = if (activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS) {
        currentFolder?.id
    } else {
        null
    }

    LaunchedEffect(activeTab, viewMode, selectedAlbum?.id, selectedSystemAlbum, selectedCategory?.id, activeFolderKey) {
        selectionMode = false
        selectedKeys = emptySet()
        searchQuery = ""
        showSearchBar = false
        serverSearchEnabled = false
        serverSearchResults = null
        activeTimelineEndTime = null
        activeTimelineLabel = null
        viewingItemIndex = null
        viewerFeedback = null
    }

    // Dedicated LazyGridState per PhotosTab so a LazyGridState is never transferred
    // between live sibling pages of HorizontalPager during tab swipes.
    val personalAllGridState = rememberLazyGridState()
    val sharedAllGridState = rememberLazyGridState()
    val albumAllGridState = rememberLazyGridState()
    val personalFoldersGridState = rememberLazyGridState()
    val sharedFoldersGridState = rememberLazyGridState()
    val allPhotosGridState = when (activeTab) {
        PhotosTab.PERSONAL -> personalAllGridState
        PhotosTab.SHARED -> sharedAllGridState
        PhotosTab.ALBUMS -> albumAllGridState
    }
    val foldersGridState = when (activeTab) {
        PhotosTab.SHARED -> sharedFoldersGridState
        else -> personalFoldersGridState
    }
    val albumsGridState = rememberLazyGridState()
    val categoriesGridState = rememberLazyGridState()
    val folderScrollPositions = remember { mutableMapOf<String, Pair<Int, Int>>() }
    var savedAlbumsScroll by remember { mutableStateOf(0 to 0) }
    var loadedFolderKey by remember { mutableStateOf<String?>(null) }
    var loadedAlbums by remember { mutableStateOf(false) }
    var pendingFolderScrollTarget by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var pendingAlbumGridRestore by remember { mutableStateOf(false) }

    fun currentFolderScrollKey(): String = "${activeTab.name}_${currentFolder?.id ?: 0L}"

    fun openFolder(folder: PhotoFolder) {
        val currentKey = currentFolderScrollKey()
        if (pendingFolderScrollTarget?.first != currentKey && loadedFolderKey == currentKey) {
            folderScrollPositions[currentKey] =
                foldersGridState.firstVisibleItemIndex to foldersGridState.firstVisibleItemScrollOffset
        }
        pendingFolderScrollTarget = "${activeTab.name}_${folder.id}" to false
        folderStack = folderStack + folder
    }

    fun popFolder() {
        if (folderStack.isEmpty()) return
        val currentKey = currentFolderScrollKey()
        if (pendingFolderScrollTarget?.first != currentKey && loadedFolderKey == currentKey) {
            folderScrollPositions[currentKey] =
                foldersGridState.firstVisibleItemIndex to foldersGridState.firstVisibleItemScrollOffset
        }
        val parent = folderStack.dropLast(1)
        pendingFolderScrollTarget = "${activeTab.name}_${parent.lastOrNull()?.id ?: 0L}" to true
        folderStack = parent
    }

    fun openAlbum(album: PhotoAlbum) {
        savedAlbumsScroll = albumsGridState.firstVisibleItemIndex to albumsGridState.firstVisibleItemScrollOffset
        selectedSystemAlbum = null
        selectedCategory = null
        selectedAlbum = album
    }

    fun openSystemAlbum(kind: PhotoSystemAlbumKind) {
        savedAlbumsScroll = albumsGridState.firstVisibleItemIndex to albumsGridState.firstVisibleItemScrollOffset
        selectedAlbum = null
        selectedCategory = null
        categories = emptyList()
        selectedSystemAlbum = kind
    }

    fun closeAlbum() {
        when {
            selectedCategory != null -> {
                selectedCategory = null
                items = emptyList()
            }
            selectedSystemAlbum != null -> {
                pendingAlbumGridRestore = true
                selectedSystemAlbum = null
                categories = emptyList()
            }
            selectedAlbum != null -> {
                pendingAlbumGridRestore = true
                selectedAlbum = null
            }
        }
    }

    backHandler(
        viewingItemIndex != null || folderStack.isNotEmpty() || selectedAlbum != null || selectedSystemAlbum != null,
    ) {
        when {
            viewingItemIndex != null -> {
                if (!isDownloadingOriginal && !isDeletingPhoto) {
                    viewingItemIndex = null
                    viewerFeedback = null
                }
            }
            folderStack.isNotEmpty() -> popFolder()
            selectedAlbum != null || selectedSystemAlbum != null -> closeAlbum()
        }
    }

    fun mapError(error: DsmError): String = if (error is DsmError.ApiUnsupported) {
        s.photosUnsupported
    } else {
        s.errorMessage(error)
    }

    fun computeHasMore(loadedCount: Int, pageCount: Int, pageSize: Int, totalCount: Int?): Boolean =
        if (totalCount != null) loadedCount < totalCount else pageCount >= pageSize

    suspend fun loadInitial(clearExisting: Boolean = false) {
        val seq = ++reloadSeq
        activeTimelineEndTime = null
        activeTimelineLabel = null
        isLoading = true
        isLoadingMore = false
        isLoadingMoreCategories = false
        loadMoreFailed = false
        loadMoreCategoriesFailed = false
        if (clearExisting) {
            items = emptyList()
            folders = emptyList()
            totalItemCount = null
            totalFolderCount = null
            if (selectedCategory == null) {
                categories = emptyList()
                totalCategoryCount = null
                hasMoreCategories = false
                nextCategoryOffset = 0
            }
            hasMore = false
            nextOffset = 0
            errorText = null
        }
        try {
            when {
                activeTab == PhotosTab.ALBUMS && selectedAlbum == null && selectedSystemAlbum == null -> {
                    when (val res = photosRepository.listAlbums()) {
                        is DsmResult.Success -> if (seq == reloadSeq) {
                            albums = res.data.distinctBy { it.id }
                            loadedAlbums = true
                            errorText = null
                        }
                        is DsmResult.Failure -> if (seq == reloadSeq) {
                            errorText = mapError(res.error)
                        }
                    }
                }

                activeTab == PhotosTab.ALBUMS && selectedSystemAlbum != null -> {
                    val sysKind = selectedSystemAlbum!!
                    val cat = selectedCategory
                    if (sysKind.isCategoryList && cat == null) {
                        when (val res = photosRepository.listSystemCategoriesPage(sysKind, offset = 0, limit = CATEGORY_PAGE_SIZE)) {
                            is DsmResult.Success -> if (seq == reloadSeq) {
                                val page = res.data
                                val deduped = page.items.distinctBy { it.id }
                                categories = deduped
                                totalCategoryCount = page.totalCount
                                nextCategoryOffset = page.items.size
                                hasMoreCategories = computeHasMore(deduped.size, page.items.size, CATEGORY_PAGE_SIZE, page.totalCount)
                                items = emptyList()
                                totalItemCount = null
                                hasMore = false
                                nextOffset = 0
                                errorText = null
                            }
                            is DsmResult.Failure -> if (seq == reloadSeq) {
                                categories = emptyList()
                                totalCategoryCount = null
                                hasMoreCategories = false
                                nextCategoryOffset = 0
                                errorText = mapError(res.error)
                            }
                        }
                    } else {
                        when (
                            val res = photosRepository.listSystemAlbumItemsPage(
                                kind = sysKind,
                                categoryId = cat?.id,
                                offset = 0,
                                limit = PAGE_SIZE,
                                space = cat?.space ?: PhotoSpace.PERSONAL,
                                memberItemIds = cat?.memberItemIds.orEmpty(),
                            )
                        ) {
                            is DsmResult.Success -> if (seq == reloadSeq) {
                                val page = res.data
                                val deduped = page.items.distinctBy { it.id }
                                val resolvedTotal = page.totalCount ?: cat?.itemCount?.takeIf { it > 0 }
                                items = deduped
                                totalItemCount = resolvedTotal
                                nextOffset = page.items.size
                                hasMore = computeHasMore(deduped.size, page.items.size, PAGE_SIZE, resolvedTotal)
                                errorText = null
                            }
                            is DsmResult.Failure -> if (seq == reloadSeq) {
                                items = emptyList()
                                totalItemCount = null
                                nextOffset = 0
                                hasMore = false
                                errorText = mapError(res.error)
                            }
                        }
                    }
                }

                activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS -> {
                    val space = if (activeTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
                    val parentId = currentFolder?.id
                    val resolvedRootId = if (parentId == null) {
                        resolvedRootFolderIds[space] ?: photosRepository.resolveRootFolderId(space)?.also { rid ->
                            resolvedRootFolderIds = resolvedRootFolderIds + (space to rid)
                        }
                    } else {
                        null
                    }
                    val folderParamForList = parentId ?: resolvedRootId
                    val folderIdForItems = parentId ?: resolvedRootId ?: if (space == PhotoSpace.SHARED) 1L else 0L
                    coroutineScope {
                        val foldersDeferred = async {
                            photosRepository.listFoldersPage(space = space, parentId = folderParamForList)
                        }
                        val itemsDeferred = async {
                            photosRepository.listItemsPage(
                                space = space,
                                folderId = folderIdForItems,
                                offset = 0,
                                limit = PAGE_SIZE,
                            )
                        }
                        val foldersRes = foldersDeferred.await()
                        val itemsRes = itemsDeferred.await()
                        if (seq == reloadSeq) {
                            when (foldersRes) {
                                is DsmResult.Success -> {
                                    folders = foldersRes.data.items.distinctBy { it.id }
                                    totalFolderCount = foldersRes.data.totalCount ?: folders.size
                                    errorText = null
                                }
                                is DsmResult.Failure -> {
                                    folders = emptyList()
                                    totalFolderCount = null
                                    errorText = mapError(foldersRes.error)
                                }
                            }
                            when (itemsRes) {
                                is DsmResult.Success -> {
                                    val page = itemsRes.data
                                    val deduped = page.items.distinctBy { it.id }
                                    items = deduped
                                    totalItemCount = page.totalCount
                                    nextOffset = page.items.size
                                    hasMore = computeHasMore(deduped.size, page.items.size, PAGE_SIZE, page.totalCount)
                                }
                                is DsmResult.Failure -> {
                                    items = emptyList()
                                    totalItemCount = null
                                    nextOffset = 0
                                    hasMore = false
                                    if (parentId != null && errorText == null) {
                                        errorText = mapError(itemsRes.error)
                                    }
                                }
                            }
                            if (foldersRes is DsmResult.Success || itemsRes is DsmResult.Success) {
                                loadedFolderKey = "${activeTab.name}_${parentId ?: 0L}"
                            }
                        }
                    }
                }

                else -> {
                    val space = if (activeTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
                    val albumId = if (activeTab == PhotosTab.ALBUMS) selectedAlbum?.id else null
                    when (val res = photosRepository.listItemsPage(space = space, albumId = albumId, offset = 0, limit = PAGE_SIZE)) {
                        is DsmResult.Success -> if (seq == reloadSeq) {
                            val page = res.data
                            val deduped = page.items.distinctBy { it.id }
                            val resolvedTotal = page.totalCount ?: selectedAlbum?.itemCount?.takeIf { it > 0 }
                            folders = emptyList()
                            totalFolderCount = null
                            items = deduped
                            totalItemCount = resolvedTotal
                            nextOffset = page.items.size
                            hasMore = computeHasMore(deduped.size, page.items.size, PAGE_SIZE, resolvedTotal)
                            errorText = null
                            if (activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.ALL) {
                                scope.launch {
                                    when (val tl = photosRepository.listTimelineMonths(space, forceRefresh = !clearExisting)) {
                                        is DsmResult.Success -> if (seq == reloadSeq) timelineMonths = tl.data
                                        is DsmResult.Failure -> Unit
                                    }
                                }
                            }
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

    suspend fun loadMoreCategories() {
        val sysKind = selectedSystemAlbum ?: return
        if (!sysKind.isCategoryList || selectedCategory != null) return
        if (isLoadingMoreCategories || !hasMoreCategories) return
        val seq = reloadSeq
        isLoadingMoreCategories = true
        loadMoreCategoriesFailed = false
        try {
            when (val res = photosRepository.listSystemCategoriesPage(sysKind, offset = nextCategoryOffset, limit = CATEGORY_PAGE_SIZE)) {
                is DsmResult.Success -> if (seq == reloadSeq) {
                    val page = res.data
                    val existingIds = categories.map { it.id }.toSet()
                    val appended = page.items.distinctBy { it.id }.filter { it.id !in existingIds }
                    val merged = categories + appended
                    categories = merged
                    val resolvedTotal = page.totalCount ?: totalCategoryCount
                    if (page.totalCount != null) totalCategoryCount = page.totalCount
                    nextCategoryOffset += page.items.size
                    hasMoreCategories = appended.isNotEmpty() && computeHasMore(merged.size, page.items.size, CATEGORY_PAGE_SIZE, resolvedTotal)
                }
                is DsmResult.Failure -> if (seq == reloadSeq) {
                    loadMoreCategoriesFailed = true
                    errorText = s.errorMessage(res.error)
                }
            }
        } finally {
            if (seq == reloadSeq) isLoadingMoreCategories = false
        }
    }

    suspend fun loadMore() {
        if (isLoadingMore || !hasMore) return
        val seq = reloadSeq
        isLoadingMore = true
        loadMoreFailed = false
        try {
            val space = if (activeTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
            val res = if (activeTab == PhotosTab.ALBUMS && selectedSystemAlbum != null) {
                photosRepository.listSystemAlbumItemsPage(
                    kind = selectedSystemAlbum!!,
                    categoryId = selectedCategory?.id,
                    offset = nextOffset,
                    limit = PAGE_SIZE,
                    space = selectedCategory?.space ?: PhotoSpace.PERSONAL,
                    memberItemIds = selectedCategory?.memberItemIds.orEmpty(),
                )
            } else {
                val albumId = if (activeTab == PhotosTab.ALBUMS) selectedAlbum?.id else null
                val folderId = if (activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS) {
                    currentFolder?.id
                        ?: resolvedRootFolderIds[space]
                        ?: photosRepository.resolveRootFolderId(space)
                        ?: if (space == PhotoSpace.SHARED) 1L else 0L
                } else {
                    null
                }
                photosRepository.listItemsPage(
                    space = space,
                    albumId = albumId,
                    folderId = folderId,
                    offset = nextOffset,
                    limit = PAGE_SIZE,
                    endTimeSec = if (albumId == null && folderId == null) activeTimelineEndTime else null,
                )
            }
            when (res) {
                is DsmResult.Success -> if (seq == reloadSeq) {
                    val page = res.data
                    val existingIds = items.map { it.id }.toSet()
                    val appended = page.items.distinctBy { it.id }.filter { it.id !in existingIds }
                    val merged = items + appended
                    items = merged
                    val resolvedTotal = page.totalCount ?: totalItemCount
                    if (page.totalCount != null) totalItemCount = page.totalCount
                    nextOffset += page.items.size
                    hasMore = appended.isNotEmpty() && computeHasMore(nextOffset, page.items.size, PAGE_SIZE, resolvedTotal)
                }
                is DsmResult.Failure -> if (seq == reloadSeq) {
                    loadMoreFailed = true
                    errorText = s.errorMessage(res.error)
                }
            }
        } finally {
            if (seq == reloadSeq) isLoadingMore = false
        }
    }

    suspend fun jumpToTimelineMonth(month: PhotoTimelineMonth) {
        if (timelineMonths.firstOrNull()?.label == month.label) {
            loadInitial(clearExisting = false)
            allPhotosGridState.scrollToItem(0)
            return
        }
        val space = if (activeTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
        val endSec = endOfMonthEpochSec(month.year, month.month)
        val seq = ++reloadSeq
        isLoading = true
        isLoadingMore = false
        loadMoreFailed = false
        errorText = null
        try {
            when (
                val res = photosRepository.listItemsPage(
                    space = space,
                    albumId = null,
                    folderId = null,
                    offset = 0,
                    limit = PAGE_SIZE,
                    endTimeSec = endSec,
                )
            ) {
                is DsmResult.Success -> if (seq == reloadSeq) {
                    val page = res.data
                    val deduped = page.items.distinctBy { it.id }
                    if (deduped.isNotEmpty()) {
                        activeTimelineEndTime = endSec
                        activeTimelineLabel = month.label
                        items = deduped
                        nextOffset = page.items.size
                        hasMore = page.items.size >= PAGE_SIZE
                        allPhotosGridState.scrollToItem(0)
                    }
                }
                is DsmResult.Failure -> if (seq == reloadSeq) {
                    errorText = mapError(res.error)
                }
            }
        } finally {
            if (seq == reloadSeq) isLoading = false
        }
    }

    LaunchedEffect(activeTab, viewMode) {
        if (activeTab == PhotosTab.ALBUMS || viewMode != PhotosViewMode.ALL) {
            timelineMonths = emptyList()
            return@LaunchedEffect
        }
        val space = if (activeTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
        val cached = photosRepository.getCachedTimelineMonths(space)
        if (cached != null) {
            timelineMonths = cached
        } else {
            timelineMonths = emptyList()
            when (val res = photosRepository.listTimelineMonths(space)) {
                is DsmResult.Success -> timelineMonths = res.data
                is DsmResult.Failure -> Unit
            }
        }
    }

    LaunchedEffect(activeTab, viewMode, selectedAlbum?.id, selectedSystemAlbum, selectedCategory?.id, activeFolderKey) {
        val space = if (activeTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
        when {
            activeTab == PhotosTab.ALBUMS && selectedAlbum == null && selectedSystemAlbum == null -> {
                val cached = photosRepository.getCachedAlbums()
                if (cached != null) {
                    reloadSeq++
                    isLoading = false
                    isLoadingMore = false
                    isLoadingMoreCategories = false
                    loadMoreFailed = false
                    loadMoreCategoriesFailed = false
                    albums = cached.distinctBy { it.id }
                    loadedAlbums = true
                    errorText = null
                } else {
                    loadedAlbums = false
                    loadInitial(clearExisting = true)
                }
            }
            activeTab == PhotosTab.ALBUMS && selectedSystemAlbum != null -> {
                val sysKind = selectedSystemAlbum!!
                if (sysKind.isCategoryList && selectedCategory == null && categories.isNotEmpty() && categories.first().kind == sysKind) {
                    reloadSeq++
                    isLoading = false
                    isLoadingMore = false
                    isLoadingMoreCategories = false
                    loadMoreFailed = false
                    loadMoreCategoriesFailed = false
                    items = emptyList()
                    totalItemCount = null
                    hasMore = false
                    nextOffset = 0
                    errorText = null
                } else {
                    allPhotosGridState.requestScrollToItem(0)
                    loadInitial(clearExisting = true)
                }
            }
            activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS -> {
                val parentId = currentFolder?.id
                val rootId = resolvedRootFolderIds[space]
                val effectiveId = parentId ?: rootId
                val cachedFolders = effectiveId?.let { photosRepository.getCachedFolders(space, it) }
                val cachedItems = effectiveId?.let { photosRepository.getCachedItems(space, albumId = null, folderId = it) }
                if (cachedFolders != null && cachedItems != null) {
                    reloadSeq++
                    isLoading = false
                    isLoadingMore = false
                    isLoadingMoreCategories = false
                    loadMoreFailed = false
                    loadMoreCategoriesFailed = false
                    val dedupedFolders = cachedFolders.distinctBy { it.id }
                    val dedupedItems = cachedItems.distinctBy { it.id }
                    val cachedTotal = photosRepository.getCachedItemsTotal(space, albumId = null, folderId = effectiveId)
                    folders = dedupedFolders
                    items = dedupedItems
                    totalFolderCount = photosRepository.getCachedFoldersTotal(space, effectiveId) ?: dedupedFolders.size
                    totalItemCount = cachedTotal
                    nextOffset = cachedItems.size
                    hasMore = computeHasMore(dedupedItems.size, cachedItems.size, PAGE_SIZE, cachedTotal)
                    loadedFolderKey = "${activeTab.name}_${parentId ?: 0L}"
                    errorText = null
                } else {
                    loadInitial(clearExisting = true)
                }
            }
            else -> {
                val albumId = if (activeTab == PhotosTab.ALBUMS) selectedAlbum?.id else null
                val cachedItems = photosRepository.getCachedItems(space, albumId = albumId, folderId = null)
                if (cachedItems != null) {
                    reloadSeq++
                    isLoading = false
                    isLoadingMore = false
                    isLoadingMoreCategories = false
                    loadMoreFailed = false
                    loadMoreCategoriesFailed = false
                    val dedupedItems = cachedItems.distinctBy { it.id }
                    val cachedTotal = photosRepository.getCachedItemsTotal(space, albumId = albumId, folderId = null)
                        ?: selectedAlbum?.itemCount?.takeIf { it > 0 }
                    folders = emptyList()
                    totalFolderCount = null
                    items = dedupedItems
                    totalItemCount = cachedTotal
                    nextOffset = cachedItems.size
                    hasMore = computeHasMore(dedupedItems.size, cachedItems.size, PAGE_SIZE, cachedTotal)
                    errorText = null
                    if (activeTab == PhotosTab.ALBUMS) {
                        allPhotosGridState.requestScrollToItem(0)
                    }
                } else {
                    allPhotosGridState.requestScrollToItem(0)
                    loadInitial(clearExisting = true)
                }
            }
        }
    }

    OnGlobalRefresh(enabled = viewingItemIndex == null) {
        loadInitial(clearExisting = false)
    }

    LaunchedEffect(activeTab, viewMode, currentFolder?.id, loadedFolderKey, folders.size, items.size, isLoading) {
        if (activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS) {
            val key = currentFolderScrollKey()
            val pending = pendingFolderScrollTarget
            if (pending != null && pending.first == key && loadedFolderKey == key && !isLoading) {
                val saved = if (pending.second) folderScrollPositions[key] else null
                val totalCount = folders.size + items.size
                val maxIndex = (totalCount - 1).coerceAtLeast(0)
                val targetIndex = (saved?.first ?: 0).coerceIn(0, maxIndex)
                val targetOffset = if (saved != null && saved.first <= maxIndex) saved.second else 0
                foldersGridState.scrollToItem(targetIndex, targetOffset)
                pendingFolderScrollTarget = null
            }
        }
    }

    LaunchedEffect(activeTab, selectedAlbum?.id, selectedSystemAlbum, loadedAlbums, albums.size, isLoading) {
        if (activeTab == PhotosTab.ALBUMS && selectedAlbum == null && selectedSystemAlbum == null && pendingAlbumGridRestore && loadedAlbums && !isLoading) {
            val totalItems = 1 + PhotoSystemAlbumKind.entries.size + 1 + albums.size.coerceAtLeast(1)
            val maxIndex = (totalItems - 1).coerceAtLeast(0)
            val targetIndex = savedAlbumsScroll.first.coerceIn(0, maxIndex)
            val targetOffset = if (savedAlbumsScroll.first <= maxIndex) savedAlbumsScroll.second else 0
            albumsGridState.scrollToItem(targetIndex, targetOffset)
            pendingAlbumGridRestore = false
        }
    }

    val effectiveFolderTotal = totalFolderCount?.takeIf { it >= folders.size } ?: folders.size
    val effectiveItemTotal = totalItemCount?.takeIf { it >= items.size } ?: items.size
    val subtitle = when {
        activeTab == PhotosTab.ALBUMS && selectedCategory != null -> selectedCategory?.name ?: s.photosSubtitle
        activeTab == PhotosTab.ALBUMS && selectedSystemAlbum != null -> systemAlbumLabel(selectedSystemAlbum!!, s)
        activeTab == PhotosTab.ALBUMS && selectedAlbum != null -> selectedAlbum?.name ?: s.photosSubtitle
        activeTab == PhotosTab.ALBUMS -> s.photosItemCount(albums.size + PhotoSystemAlbumKind.entries.size)
        viewMode == PhotosViewMode.FOLDERS && currentFolder != null ->
            folderStack.joinToString(" / ") { it.name }
        viewMode == PhotosViewMode.FOLDERS -> s.photosItemCount(effectiveFolderTotal + effectiveItemTotal)
        else -> s.photosItemCount(effectiveItemTotal)
    }

    val toggleViewMode: () -> Unit = {
        pendingAlbumGridRestore = false
        isLoading = false
        if (viewMode == PhotosViewMode.ALL) {
            preferencesRepository.setPhotosViewMode(PhotosViewMode.FOLDERS.name)
            pendingFolderScrollTarget = "${activeTab.name}_0" to false
        } else {
            folderStack = emptyList()
            pendingFolderScrollTarget = null
            preferencesRepository.setPhotosViewMode(PhotosViewMode.ALL.name)
        }
    }

    val bodyContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isCompact) 12.dp else 16.dp, vertical = if (isCompact) 4.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            fun switchTab(tab: PhotosTab) {
                if (isBatchBusy) return
                if (activeTabName != tab.name) {
                    activeTabName = tab.name
                    if (tab != PhotosTab.ALBUMS) {
                        selectedAlbum = null
                        selectedSystemAlbum = null
                        selectedCategory = null
                    }
                    folderStack = emptyList()
                    pendingAlbumGridRestore = false
                    pendingFolderScrollTarget = if (tab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS) {
                        "${tab.name}_0" to false
                    } else {
                        null
                    }
                }
            }

            val currentSwitchTab by rememberUpdatedState(::switchTab)

            val photosPagerState = rememberPagerState(
                initialPage = activeTab.ordinal,
                pageCount = { PhotosTab.entries.size },
            )
            BindPagerTabSync(
                pagerState = photosPagerState,
                selectedPage = activeTab.ordinal,
                onPageSelected = { page ->
                    val tab = PhotosTab.entries.getOrNull(page) ?: return@BindPagerTabSync
                    currentSwitchTab(tab)
                },
            )

            val displayTab = PhotosTab.entries.getOrElse(photosPagerState.currentPage) { activeTab }

            val photosActionButtons: @Composable () -> Unit = {
                if (activeTab != PhotosTab.ALBUMS) {
                    val inFolders = viewMode == PhotosViewMode.FOLDERS
                    Surface(
                        onClick = toggleViewMode,
                        shape = CircleShape,
                        color = if (inFolders) MaterialTheme.colorScheme.primaryContainer else palette.iconBadgeBg,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (inFolders) DsmgrIcons.Image else DsmgrIcons.Folder,
                                contentDescription = if (inFolders) s.photosViewAll else s.photosViewFolders,
                                tint = if (inFolders) MaterialTheme.colorScheme.onPrimaryContainer else palette.iconBadgeTint,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                if (activeTab == PhotosTab.ALBUMS && selectedAlbum == null && selectedSystemAlbum == null) {
                    Surface(
                        onClick = {
                            createAlbumAndAddSelected = false
                            showCreateAlbumDialog = true
                        },
                        shape = CircleShape,
                        color = palette.iconBadgeBg,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = DsmgrIcons.Add,
                                contentDescription = s.photosCreateAlbum,
                                tint = palette.iconBadgeTint,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else if (activeTab != PhotosTab.ALBUMS) {
                    Surface(
                        onClick = {
                            if (uploadProgress != null || isPickingUpload) return@Surface
                            val targetSpace = if (activeTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
                            val targetFolderId = if (viewMode == PhotosViewMode.FOLDERS) currentFolder?.id else null
                            scope.launch {
                                isPickingUpload = true
                                val picked = try {
                                    pickLocalFilesForUpload()
                                } finally {
                                    isPickingUpload = false
                                }
                                if (picked.isEmpty()) return@launch
                                errorText = null
                                statusSharePath = null
                                var ok = 0
                                var lastErr: String? = null
                                try {
                                    picked.forEachIndexed { idx, file ->
                                        uploadProgress = idx to picked.size
                                        when (val res = photosRepository.uploadPhoto(targetSpace, file.name, file.bytes, targetFolderId)) {
                                            is DsmResult.Success -> ok++
                                            is DsmResult.Failure -> lastErr = s.errorMessage(res.error)
                                        }
                                        uploadProgress = (idx + 1) to picked.size
                                    }
                                } finally {
                                    uploadProgress = null
                                }
                                if (ok > 0) {
                                    statusText = s.photosUploadedSummary(ok, picked.size)
                                    loadInitial(clearExisting = false)
                                }
                                val finalErr = lastErr
                                if (finalErr != null && ok < picked.size) {
                                    errorText = finalErr
                                }
                            }
                        },
                        enabled = uploadProgress == null && !isPickingUpload,
                        shape = CircleShape,
                        color = palette.iconBadgeBg,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (uploadProgress != null) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = DsmgrIcons.Upload,
                                    contentDescription = s.photosUploadAction,
                                    tint = palette.iconBadgeTint,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                val canSearchOrSelect = items.isNotEmpty()
                if (canSearchOrSelect) {
                    Surface(
                        onClick = {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) searchQuery = ""
                        },
                        shape = CircleShape,
                        color = if (showSearchBar) MaterialTheme.colorScheme.primaryContainer else palette.iconBadgeBg,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = DsmgrIcons.Search,
                                contentDescription = s.photosSearchPlaceholder,
                                tint = if (showSearchBar) MaterialTheme.colorScheme.onPrimaryContainer else palette.iconBadgeTint,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedKeys = emptySet()
                        },
                        shape = CircleShape,
                        color = if (selectionMode) MaterialTheme.colorScheme.primaryContainer else palette.iconBadgeBg,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = DsmgrIcons.CheckCircle,
                                contentDescription = s.commonSelect,
                                tint = if (selectionMode) MaterialTheme.colorScheme.onPrimaryContainer else palette.iconBadgeTint,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Top control row: on wide screens keep inline; on compact phones avoid squeezing tab labels
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DsmgrSegmentedControl(
                    options = PhotosTab.entries,
                    selected = displayTab,
                    onSelect = { switchTab(it) },
                    label = { tab ->
                        when (tab) {
                            PhotosTab.PERSONAL -> s.photosTabPersonal
                            PhotosTab.SHARED -> s.photosTabShared
                            PhotosTab.ALBUMS -> s.photosTabAlbums
                        }
                    },
                    modifier = Modifier.weight(1f),
                )

                if (!isCompact) {
                    photosActionButtons()
                } else {
                    Surface(
                        onClick = { scope.launch { loadInitial(clearExisting = false) } },
                        enabled = !isLoading,
                        shape = CircleShape,
                        color = palette.iconBadgeBg,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = DsmgrIcons.Refresh,
                                    contentDescription = s.commonRefresh,
                                    tint = palette.iconBadgeTint,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (isCompact) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                    photosActionButtons()
                }
            }

            // Slim inline breadcrumb strip only when inside a subfolder or album
            if (activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS && folderStack.isNotEmpty()) {
                SlimBreadcrumbStrip(
                    backLabel = s.photosBackToParent,
                    trail = folderStack.joinToString(" / ") { it.name },
                    onBack = { popFolder() },
                )
            } else if (activeTab == PhotosTab.ALBUMS && selectedAlbum != null) {
                SlimBreadcrumbStrip(
                    backLabel = s.photosBackToAlbums,
                    trail = selectedAlbum?.name.orEmpty(),
                    onBack = { closeAlbum() },
                )
            } else if (activeTab == PhotosTab.ALBUMS && selectedSystemAlbum != null) {
                val sysName = systemAlbumLabel(selectedSystemAlbum!!, s)
                val trail = selectedCategory?.let { "$sysName / ${it.name}" } ?: sysName
                SlimBreadcrumbStrip(
                    backLabel = if (selectedCategory != null) s.photosBackToParent else s.photosBackToAlbums,
                    trail = trail,
                    onBack = { closeAlbum() },
                )
            }

            if (showSearchBar) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DsmgrSearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = if (serverSearchEnabled) s.photosServerSearchHint else s.photosSearchPlaceholder,
                        modifier = Modifier.weight(1f),
                    )
                    DsmgrSearchToggleButton(
                        label = s.photosServerSearchToggle,
                        selected = serverSearchEnabled,
                        onClick = { serverSearchEnabled = !serverSearchEnabled },
                    )
                }
            }

            uploadProgress?.let { (done, total) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = s.photosUploading(done, total),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    LinearProgressIndicator(
                        progress = { if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0.05f, 1f) else 0f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (isSearchingServer) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (errorText != null) {
                DsmgrBanner(
                    text = errorText.orEmpty(),
                    isError = true,
                    onDismiss = { errorText = null },
                )
            } else if (statusText != null) {
                val openPath = statusSharePath
                DsmgrBanner(
                    text = statusText.orEmpty(),
                    isError = false,
                    actionLabel = if (!openPath.isNullOrBlank()) s.commonShareOrOpen else null,
                    onAction = if (!openPath.isNullOrBlank()) {
                        { scope.launch { shareOrOpenLocalFile(openPath) } }
                    } else {
                        null
                    },
                    onDismiss = {
                        statusText = null
                        statusSharePath = null
                    },
                )
            }

            val canSwipeTabs = !isBatchBusy && !selectionMode && selectedAlbum == null && selectedSystemAlbum == null && folderStack.isEmpty()
            HorizontalPager(
                state = photosPagerState,
                beyondViewportPageCount = 1,
                userScrollEnabled = canSwipeTabs,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { page ->
                val pageTab = PhotosTab.entries[page]
                if (pageTab != activeTab) {
                    PhotosTabPeekPlaceholder(
                        pageTab = pageTab,
                        viewMode = viewMode,
                        reloadSeq = reloadSeq,
                        resolvedRootFolderIds = resolvedRootFolderIds,
                        photosRepository = photosRepository,
                        cacheNamespace = cacheNamespace,
                        imageLoader = imageLoader,
                        bottomDockPadding = bottomDockPadding,
                        gridColumns = gridColumns,
                        gridSpacing = gridSpacing,
                        s = s,
                    )
                } else {
                DsmgrPullToRefreshBox(
                    isRefreshing = isLoading && (items.isNotEmpty() || albums.isNotEmpty() || folders.isNotEmpty() || categories.isNotEmpty()),
                    onRefresh = { scope.launch { loadInitial(clearExisting = false) } },
                    modifier = Modifier.fillMaxSize(),
                ) {
                when {
                    isLoading && (
                        (activeTab == PhotosTab.ALBUMS && selectedAlbum == null && selectedSystemAlbum == null && albums.isEmpty() && !loadedAlbums) ||
                            (activeTab == PhotosTab.ALBUMS && selectedSystemAlbum != null && selectedSystemAlbum!!.isCategoryList && selectedCategory == null && categories.isEmpty()) ||
                            (activeTab == PhotosTab.ALBUMS && selectedSystemAlbum != null && (!selectedSystemAlbum!!.isCategoryList || selectedCategory != null) && items.isEmpty()) ||
                            (activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS && folders.isEmpty() && items.isEmpty()) ||
                            (activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.ALL && items.isEmpty()) ||
                            (activeTab == PhotosTab.ALBUMS && selectedAlbum != null && items.isEmpty())
                        ) -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }

                    activeTab == PhotosTab.ALBUMS && selectedAlbum == null && selectedSystemAlbum == null -> {
                        LazyVerticalGrid(
                            state = albumsGridState,
                            columns = GridCells.Adaptive(minSize = 156.dp),
                            contentPadding = PaddingValues(bottom = bottomDockPadding),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            item(key = "sys_header", span = { GridItemSpan(maxLineSpan) }) {
                                DsmgrSectionLabel(s.photosSystemAlbumsTitle)
                            }
                            items(PhotoSystemAlbumKind.entries, key = { "sys_${it.name}" }) { kind ->
                                SystemAlbumCard(
                                    kind = kind,
                                    label = systemAlbumLabel(kind, s),
                                    onClick = { openSystemAlbum(kind) },
                                )
                            }
                            item(key = "my_albums_header", span = { GridItemSpan(maxLineSpan) }) {
                                Box(modifier = Modifier.padding(top = 6.dp)) {
                                    DsmgrSectionLabel(s.photosMyAlbumsTitle)
                                }
                            }
                            if (albums.isEmpty()) {
                                item(key = "my_albums_empty", span = { GridItemSpan(maxLineSpan) }) {
                                    Text(
                                        text = s.photosAlbumsEmpty,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                                    )
                                }
                            } else {
                                items(albums, key = { "album_${it.id}" }) { album ->
                                    AlbumCard(
                                        album = album,
                                        countLabel = s.photosItemCount(album.itemCount),
                                        cacheNamespace = cacheNamespace,
                                        imageLoader = imageLoader,
                                        onClick = { openAlbum(album) },
                                    )
                                }
                            }
                        }
                    }

                    activeTab == PhotosTab.ALBUMS && selectedSystemAlbum != null && selectedSystemAlbum!!.isCategoryList && selectedCategory == null -> {
                        if (categories.isEmpty()) {
                            DsmgrEmptyState(text = s.photosEmpty)
                        } else {
                            AutoLoadMoreEffect(
                                gridState = categoriesGridState,
                                enabled = hasMoreCategories && !isLoading && !isLoadingMoreCategories && !loadMoreCategoriesFailed,
                                onLoadMore = { scope.launch { loadMoreCategories() } },
                            )
                            val knownCatTotal = totalCategoryCount?.takeIf { it >= categories.size }
                            val catTotal = knownCatTotal ?: categories.size
                            val rawCatLabel = if (selectedSystemAlbum == PhotoSystemAlbumKind.SIMILAR) {
                                s.photosSimilarGroups(catTotal)
                            } else {
                                s.photosTotalItems(catTotal)
                            }
                            val catHeaderLabel = formatCountWithPlus(
                                base = rawCatLabel,
                                count = catTotal,
                                showPlus = knownCatTotal == null && hasMoreCategories,
                            )
                            Column(modifier = Modifier.fillMaxSize()) {
                                PhotoTotalCountStrip(label = catHeaderLabel)
                                LazyVerticalGrid(
                                    state = categoriesGridState,
                                    columns = GridCells.Adaptive(minSize = 140.dp),
                                    contentPadding = PaddingValues(bottom = bottomDockPadding),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                ) {
                                    items(categories, key = { "cat_${it.kind}_${it.id}" }) { cat ->
                                        CategoryAlbumCard(
                                            category = cat,
                                            countLabel = if (cat.itemCount > 0) s.photosItemCount(cat.itemCount) else "",
                                            cacheNamespace = cacheNamespace,
                                            imageLoader = imageLoader,
                                            onClick = { selectedCategory = cat },
                                        )
                                    }
                                    if (isLoadingMoreCategories) {
                                        item(key = "cat_loading_more", span = { GridItemSpan(maxLineSpan) }) {
                                            AutoLoadMoreFooter()
                                        }
                                    }
                                }
                            }
                        }
                    }

                    activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.FOLDERS -> {
                        val isServerSearchInFolders = serverSearchEnabled && searchQuery.isNotBlank()
                        if (isServerSearchInFolders && isSearchingServer) {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        } else if (isServerSearchInFolders && displayedItems.isEmpty()) {
                            DsmgrEmptyState(text = s.filesNoMatch)
                        } else if (!isServerSearchInFolders && folders.isEmpty() && items.isEmpty()) {
                            DsmgrEmptyState(text = if (currentFolder == null) s.photosFoldersEmpty else s.photosEmpty)
                        } else {
                            AutoLoadMoreEffect(
                                gridState = foldersGridState,
                                enabled = !isServerSearchInFolders && hasMore && !isLoading && !isLoadingMore && !loadMoreFailed,
                                onLoadMore = { scope.launch { loadMore() } },
                            )
                            val summaryLabel = if (isServerSearchInFolders) {
                                s.photosTotalItems(displayedItems.size)
                            } else {
                                val folderCount = totalFolderCount?.takeIf { it >= folders.size } ?: folders.size
                                val knownFolderItemsTotal = totalItemCount?.takeIf { it >= items.size }
                                val itemCount = knownFolderItemsTotal ?: items.size
                                buildList {
                                    if (folderCount > 0) add(s.photosTotalFolders(folderCount))
                                    if (itemCount > 0) {
                                        add(
                                            formatCountWithPlus(
                                                base = s.photosTotalItems(itemCount),
                                                count = itemCount,
                                                showPlus = knownFolderItemsTotal == null && hasMore,
                                            ),
                                        )
                                    }
                                }.joinToString("  ·  ")
                            }
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (summaryLabel.isNotBlank()) {
                                    PhotoTotalCountStrip(label = summaryLabel)
                                }
                                LazyVerticalGrid(
                                    state = foldersGridState,
                                    columns = GridCells.Adaptive(minSize = 124.dp),
                                    contentPadding = PaddingValues(bottom = bottomDockPadding),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                ) {
                                    if (!isServerSearchInFolders) {
                                        items(folders, key = { "folder_${it.space}_${it.id}" }) { folder ->
                                            FolderCard(
                                                folder = folder,
                                                cacheNamespace = cacheNamespace,
                                                photosRepository = photosRepository,
                                                imageLoader = imageLoader,
                                                onClick = { openFolder(folder) },
                                            )
                                        }
                                    }
                                    items(displayedItems, key = { "item_${it.space}_${it.id}" }) { photo ->
                                        val itemKey = "${photo.space}_${photo.id}"
                                        val isSelected = itemKey in selectedKeys
                                        PhotoGridTile(
                                            item = photo,
                                            cacheNamespace = cacheNamespace,
                                            imageLoader = imageLoader,
                                            selectionMode = selectionMode,
                                            isSelected = isSelected,
                                            onClick = {
                                                if (selectionMode) {
                                                    selectedKeys = if (isSelected) selectedKeys - itemKey else selectedKeys + itemKey
                                                } else {
                                                    val idx = displayedItems.indexOfFirst { it.id == photo.id && it.space == photo.space }
                                                    if (idx >= 0) viewingItemIndex = idx
                                                }
                                            },
                                        )
                                    }
                                    if (isLoadingMore) {
                                        item(key = "folder_loading_more", span = { GridItemSpan(maxLineSpan) }) {
                                            AutoLoadMoreFooter()
                                        }
                                    }
                                }
                            }
                        }
                    }

                    serverSearchEnabled && searchQuery.isNotBlank() && isSearchingServer -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }

                    items.isEmpty() || displayedItems.isEmpty() -> {
                        DsmgrEmptyState(
                            text = if (searchQuery.isNotBlank() && (items.isNotEmpty() || serverSearchEnabled)) s.filesNoMatch else s.photosEmpty,
                        )
                    }

                    else -> {
                        val isServerSearchActive = serverSearchEnabled && searchQuery.isNotBlank()
                        AutoLoadMoreEffect(
                            gridState = allPhotosGridState,
                            enabled = !isServerSearchActive && hasMore && !isLoading && !isLoadingMore && !loadMoreFailed,
                            onLoadMore = { scope.launch { loadMore() } },
                        )
                        val countLabel = if (isServerSearchActive) {
                            s.photosTotalItems(displayedItems.size)
                        } else {
                            val knownItemsTotal = totalItemCount?.takeIf { it >= items.size }
                            val countValue = knownItemsTotal ?: items.size
                            formatCountWithPlus(
                                base = s.photosTotalItems(countValue),
                                count = countValue,
                                showPlus = knownItemsTotal == null && hasMore,
                            )
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            val jumpedLabel = activeTimelineLabel
                            if (jumpedLabel != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = countLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Surface(
                                        onClick = { scope.launch { loadInitial(clearExisting = false) } },
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = jumpedLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                            Icon(
                                                imageVector = DsmgrIcons.Close,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(13.dp),
                                            )
                                        }
                                    }
                                }
                            } else if (!isCompact || isServerSearchActive || selectedAlbum != null || selectedCategory != null) {
                                PhotoTotalCountStrip(label = countLabel)
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                                LazyVerticalGrid(
                                    state = allPhotosGridState,
                                    columns = GridCells.Fixed(gridColumns),
                                    contentPadding = PaddingValues(bottom = bottomDockPadding),
                                    horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                                    verticalArrangement = Arrangement.spacedBy(gridSpacing),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(Unit) {
                                            awaitEachGesture {
                                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                                var gesturePinched = false
                                                var accumulatedZoom = 1f
                                                do {
                                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                                    val pressedCount = event.changes.count { it.pressed }
                                                    if (pressedCount >= 2) {
                                                        val zoom = event.calculateZoom()
                                                        gesturePinched = true
                                                        event.changes.forEach { it.consume() }
                                                        if (zoom.isFinite() && zoom > 0f && zoom != 1f) {
                                                            accumulatedZoom *= zoom
                                                            var cols = rawGridColumns.coerceIn(1, 9)
                                                            while (accumulatedZoom >= 1.14f && cols > 1) {
                                                                cols--
                                                                accumulatedZoom /= 1.14f
                                                            }
                                                            while (accumulatedZoom <= 0.88f && cols < 9) {
                                                                cols++
                                                                accumulatedZoom /= 0.88f
                                                            }
                                                            if (cols != rawGridColumns) {
                                                                rawGridColumns = cols
                                                            }
                                                            accumulatedZoom = accumulatedZoom.coerceIn(0.88f, 1.14f)
                                                        }
                                                    } else if (gesturePinched) {
                                                        // Consume remaining release events so lifting the last finger never clicks a tile
                                                        event.changes.forEach { it.consume() }
                                                    }
                                                } while (event.changes.any { it.pressed })
                                            }
                                        },
                                ) {
                                    timelineGroups.forEach { (monthLabel, _, groupItems) ->
                                        item(
                                            key = "ym_header_$monthLabel",
                                            span = { GridItemSpan(maxLineSpan) },
                                        ) {
                                            Text(
                                                text = monthLabel,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier
                                                    .animateItem()
                                                    .fillMaxWidth()
                                                    .padding(top = 8.dp, bottom = 4.dp, start = 4.dp),
                                            )
                                        }
                                        items(groupItems, key = { "${it.space}_${it.id}" }) { photo ->
                                            val itemKey = "${photo.space}_${photo.id}"
                                            val isSelected = itemKey in selectedKeys
                                            Box(modifier = Modifier.animateItem()) {
                                                PhotoGridTile(
                                                    item = photo,
                                                    cacheNamespace = cacheNamespace,
                                                    imageLoader = imageLoader,
                                                    gridColumns = gridColumns,
                                                    selectionMode = selectionMode,
                                                    isSelected = isSelected,
                                                    onClick = {
                                                        if (selectionMode) {
                                                            selectedKeys = if (isSelected) selectedKeys - itemKey else selectedKeys + itemKey
                                                        } else {
                                                            val idx = orderedViewerItems.indexOfFirst { it.id == photo.id && it.space == photo.space }
                                                            if (idx >= 0) viewingItemIndex = idx
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                    if (isLoadingMore) {
                                        item(key = "items_loading_more", span = { GridItemSpan(maxLineSpan) }) {
                                            AutoLoadMoreFooter()
                                        }
                                    }
                                }

                                // iOS / Synology Photos style auto-hiding edge fast-scrubber (zero occlusion when idle)
                                val useFullTimelineScrubber = activeTab != PhotosTab.ALBUMS &&
                                    viewMode == PhotosViewMode.ALL &&
                                    !isServerSearchActive &&
                                    searchQuery.isBlank() &&
                                    timelineMonths.size >= 2
                                val scrubberLabels = remember(timelineMonths, timelineGroups, useFullTimelineScrubber, s.photosUnknownDate) {
                                    if (useFullTimelineScrubber) {
                                        timelineMonths.map { it.label }
                                    } else if (timelineGroups.size >= 2) {
                                        timelineGroups.map { (label, _, _) ->
                                            if (label == s.photosUnknownDate) "—" else label
                                        }
                                    } else {
                                        emptyList()
                                    }
                                }
                                if (scrubberLabels.size >= 2) {
                                    val loadedMonthStartIdx = remember(timelineGroups) {
                                        timelineGroups.associate { it.first to it.second }
                                    }
                                    val currentFraction by remember(allPhotosGridState, timelineGroups, scrubberLabels, useFullTimelineScrubber) {
                                        derivedStateOf {
                                            val firstVisible = allPhotosGridState.firstVisibleItemIndex
                                            val visibleMonth = timelineGroups.lastOrNull { it.second <= firstVisible }?.first
                                                ?: timelineGroups.firstOrNull()?.first
                                                ?: ""
                                            val idx = if (useFullTimelineScrubber) {
                                                scrubberLabels.indexOfFirst { it == visibleMonth }.takeIf { it >= 0 }
                                                    ?: scrubberLabels.indexOfFirst { it <= visibleMonth }.takeIf { it >= 0 }
                                                    ?: if (visibleMonth == s.photosUnknownDate) scrubberLabels.lastIndex else 0
                                            } else {
                                                timelineGroups.indexOfLast { it.second <= firstVisible }.coerceAtLeast(0)
                                            }
                                            (idx.toFloat() / (scrubberLabels.size - 1).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                                        }
                                    }
                                    TimelineEdgeScrubber(
                                        labels = scrubberLabels,
                                        isGridScrolling = allPhotosGridState.isScrollInProgress,
                                        scrollFraction = currentFraction,
                                        bottomPadding = bottomDockPadding,
                                        onCommitIndex = { targetIdx ->
                                            if (useFullTimelineScrubber) {
                                                val targetMonth = timelineMonths.getOrNull(targetIdx) ?: return@TimelineEdgeScrubber
                                                val loadedIdx = if (activeTimelineEndTime == null) loadedMonthStartIdx[targetMonth.label] else null
                                                scope.launch {
                                                    if (loadedIdx != null) {
                                                        allPhotosGridState.animateScrollToItem(loadedIdx)
                                                    } else {
                                                        jumpToTimelineMonth(targetMonth)
                                                    }
                                                }
                                            } else {
                                                val targetGroup = timelineGroups.getOrNull(targetIdx) ?: return@TimelineEdgeScrubber
                                                scope.launch {
                                                    allPhotosGridState.animateScrollToItem(targetGroup.second)
                                                }
                                            }
                                        },
                                        modifier = Modifier.align(Alignment.CenterEnd),
                                    )
                                }
                            }
                        }
                    }
                }
                }
                }
            }

            // Multi-select batch action bar
            if (selectionMode) {
                val selectedItems = remember(displayedItems, selectedKeys) {
                    displayedItems.filter { "${it.space}_${it.id}" in selectedKeys }
                }
                val onToggleSelectAll: () -> Unit = {
                    val allKeys = displayedItems.map { "${it.space}_${it.id}" }.toSet()
                    val allSelected = allKeys.isNotEmpty() && allKeys.all { it in selectedKeys }
                    selectedKeys = if (allSelected) selectedKeys - allKeys else selectedKeys + allKeys
                }
                val onBatchDownload: () -> Unit = {
                    val targets = selectedItems.toList()
                    scope.launch {
                        isBatchBusy = true
                        try {
                            var ok = 0
                            targets.forEach { target ->
                                if (photosRepository.downloadOriginal(target) is DsmResult.Success) {
                                    ok++
                                }
                            }
                            errorText = null
                            statusSharePath = null
                            statusText = s.photosBatchDownloaded(ok, targets.size)
                            selectionMode = false
                            selectedKeys = emptySet()
                        } finally {
                            isBatchBusy = false
                        }
                    }
                }
                val onOpenAddToAlbum: () -> Unit = {
                    showAddToAlbumDialog = true
                    scope.launch {
                        when (val res = photosRepository.listAlbums()) {
                            is DsmResult.Success -> albums = res.data.distinctBy { it.id }
                            is DsmResult.Failure -> Unit
                        }
                    }
                }
                val compactButtonPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                ) {
                    if (isCompact) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = s.commonSelectedCount(selectedItems.size),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    enabled = !isBatchBusy && displayedItems.isNotEmpty(),
                                    contentPadding = compactButtonPadding,
                                    onClick = onToggleSelectAll,
                                ) {
                                    Text(s.commonSelectAll, maxLines = 1, softWrap = false)
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                TextButton(
                                    enabled = !isBatchBusy && selectedItems.isNotEmpty(),
                                    contentPadding = compactButtonPadding,
                                    modifier = Modifier.weight(1f, fill = false),
                                    onClick = onBatchDownload,
                                ) {
                                    if (isBatchBusy) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text(
                                            text = s.photosBatchDownload,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (activeTab != PhotosTab.SHARED) {
                                    TextButton(
                                        enabled = !isBatchBusy && selectedItems.isNotEmpty(),
                                        contentPadding = compactButtonPadding,
                                        modifier = Modifier.weight(1f, fill = false),
                                        onClick = onOpenAddToAlbum,
                                    ) {
                                        Text(
                                            text = s.photosAddToAlbum,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                TextButton(
                                    enabled = !isBatchBusy && selectedItems.isNotEmpty(),
                                    contentPadding = compactButtonPadding,
                                    modifier = Modifier.weight(1f, fill = false),
                                    onClick = { showBatchDeleteConfirm = true },
                                ) {
                                    Text(
                                        text = s.photosBatchDelete,
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = s.commonSelectedCount(selectedItems.size),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                enabled = !isBatchBusy && displayedItems.isNotEmpty(),
                                onClick = onToggleSelectAll,
                            ) {
                                Text(s.commonSelectAll, maxLines = 1, softWrap = false)
                            }
                            TextButton(
                                enabled = !isBatchBusy && selectedItems.isNotEmpty(),
                                onClick = onBatchDownload,
                            ) {
                                if (isBatchBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text(s.photosBatchDownload, maxLines = 1, softWrap = false)
                                }
                            }
                            if (activeTab != PhotosTab.SHARED) {
                                TextButton(
                                    enabled = !isBatchBusy && selectedItems.isNotEmpty(),
                                    onClick = onOpenAddToAlbum,
                                ) {
                                    Text(s.photosAddToAlbum, maxLines = 1, softWrap = false)
                                }
                            }
                            TextButton(
                                enabled = !isBatchBusy && selectedItems.isNotEmpty(),
                                onClick = { showBatchDeleteConfirm = true },
                            ) {
                                Text(
                                    text = s.photosBatchDelete,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateAlbumDialog) {
        var newAlbumName by remember { mutableStateOf("") }
        val selectedTargets = if (createAlbumAndAddSelected) {
            displayedItems.filter { "${it.space}_${it.id}" in selectedKeys }
        } else {
            emptyList()
        }
        AlertDialog(
            onDismissRequest = {
                if (!isBatchBusy) {
                    showCreateAlbumDialog = false
                    createAlbumAndAddSelected = false
                }
            },
            title = { Text(s.photosCreateAlbum) },
            text = {
                OutlinedTextField(
                    value = newAlbumName,
                    onValueChange = { newAlbumName = it },
                    label = { Text(s.photosAlbumNameLabel) },
                    singleLine = true,
                    enabled = !isBatchBusy,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !isBatchBusy && newAlbumName.trim().isNotEmpty(),
                    onClick = {
                        val trimmed = newAlbumName.trim()
                        val itemIds = selectedTargets.map { it.id }
                        showCreateAlbumDialog = false
                        scope.launch {
                            isBatchBusy = true
                            try {
                                when (val res = photosRepository.createAlbum(trimmed, itemIds)) {
                                    is DsmResult.Success -> {
                                        errorText = null
                                        statusSharePath = null
                                        statusText = if (itemIds.isNotEmpty()) {
                                            s.photosAddedToAlbum(itemIds.size, res.data.name)
                                        } else {
                                            s.photosAlbumCreated(res.data.name)
                                        }
                                        selectionMode = false
                                        selectedKeys = emptySet()
                                        when (val refreshed = photosRepository.listAlbums()) {
                                            is DsmResult.Success -> albums = refreshed.data.distinctBy { it.id }
                                            is DsmResult.Failure -> Unit
                                        }
                                        if (activeTab == PhotosTab.ALBUMS && selectedAlbum == null && selectedSystemAlbum == null) {
                                            loadInitial(clearExisting = false)
                                        }
                                    }
                                    is DsmResult.Failure -> {
                                        statusText = null
                                        errorText = s.errorMessage(res.error)
                                    }
                                }
                            } finally {
                                isBatchBusy = false
                                createAlbumAndAddSelected = false
                            }
                        }
                    },
                ) {
                    Text(s.commonConfirm)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isBatchBusy,
                    onClick = {
                        showCreateAlbumDialog = false
                        createAlbumAndAddSelected = false
                    },
                ) { Text(s.commonCancel) }
            },
        )
    }

    if (showAddToAlbumDialog) {
        val targets = displayedItems.filter { "${it.space}_${it.id}" in selectedKeys }
        AlertDialog(
            onDismissRequest = { if (!isBatchBusy) showAddToAlbumDialog = false },
            title = { Text(s.photosAddToAlbumTitle) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(
                        enabled = !isBatchBusy,
                        onClick = {
                            showAddToAlbumDialog = false
                            createAlbumAndAddSelected = true
                            showCreateAlbumDialog = true
                        },
                    ) {
                        Icon(DsmgrIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(s.photosCreateAlbum, modifier = Modifier.padding(start = 6.dp))
                    }
                    HorizontalDivider()
                    if (albums.isEmpty()) {
                        Text(
                            text = s.photosAlbumsEmpty,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else {
                        albums.forEach { album ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isBatchBusy && targets.isNotEmpty()) {
                                        showAddToAlbumDialog = false
                                        scope.launch {
                                            isBatchBusy = true
                                            try {
                                                when (val res = photosRepository.addItemsToAlbum(album.id, targets.map { it.id })) {
                                                    is DsmResult.Success -> {
                                                        errorText = null
                                                        statusSharePath = null
                                                        statusText = s.photosAddedToAlbum(targets.size, album.name)
                                                        selectionMode = false
                                                        selectedKeys = emptySet()
                                                        when (val refreshed = photosRepository.listAlbums()) {
                                                            is DsmResult.Success -> albums = refreshed.data.distinctBy { it.id }
                                                            is DsmResult.Failure -> Unit
                                                        }
                                                    }
                                                    is DsmResult.Failure -> {
                                                        statusText = null
                                                        errorText = s.errorMessage(res.error)
                                                    }
                                                }
                                            } finally {
                                                isBatchBusy = false
                                            }
                                        }
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = album.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                )
                                Text(
                                    text = s.photosItemCount(album.itemCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddToAlbumDialog = false }) { Text(s.commonClose) }
            },
        )
    }

    if (showBatchDeleteConfirm) {
        val targets = displayedItems.filter { "${it.space}_${it.id}" in selectedKeys }
        AlertDialog(
            onDismissRequest = { if (!isBatchBusy) showBatchDeleteConfirm = false },
            title = { Text(s.photosDeleteConfirmTitle) },
            text = { Text(s.photosBatchDeleteConfirm(targets.size)) },
            confirmButton = {
                TextButton(
                    enabled = !isBatchBusy && targets.isNotEmpty(),
                    onClick = {
                        showBatchDeleteConfirm = false
                        val batchSeq = reloadSeq
                        val batchTab = activeTab
                        val batchViewMode = viewMode
                        scope.launch {
                            isBatchBusy = true
                            try {
                                val deletedKeys = mutableSetOf<String>()
                                val deletedIds = mutableSetOf<Long>()
                                var lastFailureMsg: String? = null
                                targets.forEach { target ->
                                    when (val res = photosRepository.deleteItem(target)) {
                                        is DsmResult.Success -> {
                                            deletedKeys.add("${target.space}_${target.id}")
                                            deletedIds.add(target.id)
                                        }
                                        is DsmResult.Failure -> {
                                            lastFailureMsg = s.errorMessage(res.error)
                                        }
                                    }
                                }
                                if (deletedKeys.isNotEmpty()) {
                                    if (batchSeq == reloadSeq) {
                                        val updated = items.filterNot { "${it.space}_${it.id}" in deletedKeys }
                                        val removedFromItems = (items.size - updated.size).coerceAtLeast(0)
                                        items = updated
                                        serverSearchResults = serverSearchResults?.filterNot { "${it.space}_${it.id}" in deletedKeys }
                                        nextOffset = (nextOffset - removedFromItems).coerceAtLeast(0)
                                        totalItemCount = totalItemCount?.let { (it - deletedKeys.size).coerceAtLeast(0) }
                                        if (batchTab != PhotosTab.ALBUMS && batchViewMode == PhotosViewMode.ALL) {
                                            val space = if (batchTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
                                            scope.launch {
                                                when (val tl = photosRepository.listTimelineMonths(space, forceRefresh = true)) {
                                                    is DsmResult.Success -> if (batchSeq == reloadSeq) timelineMonths = tl.data
                                                    is DsmResult.Failure -> Unit
                                                }
                                            }
                                        }
                                        selectedCategory?.let { activeCat ->
                                            val updatedCount = (activeCat.itemCount - deletedKeys.size).coerceAtLeast(0)
                                            val updatedMemberIds = activeCat.memberItemIds.filterNot { it in deletedIds }
                                            if (activeCat.kind == PhotoSystemAlbumKind.SIMILAR && updatedCount == 0 && updated.isEmpty()) {
                                                categories = categories.filterNot { it.id == activeCat.id && it.kind == activeCat.kind }
                                                totalCategoryCount = totalCategoryCount?.let { (it - 1).coerceAtLeast(0) }
                                            } else {
                                                val updatedCat = activeCat.copy(
                                                    itemCount = updatedCount,
                                                    memberItemIds = updatedMemberIds,
                                                )
                                                selectedCategory = updatedCat
                                                categories = categories.map {
                                                    if (it.id == activeCat.id && it.kind == activeCat.kind) updatedCat else it
                                                }
                                            }
                                        }
                                    }
                                    errorText = null
                                    statusSharePath = null
                                    statusText = s.photosBatchDeleted(deletedKeys.size)
                                } else if (lastFailureMsg != null) {
                                    statusText = null
                                    statusSharePath = null
                                    errorText = lastFailureMsg
                                }
                                selectionMode = false
                                selectedKeys = emptySet()
                            } finally {
                                isBatchBusy = false
                            }
                        }
                    },
                ) {
                    Text(s.photosBatchDelete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isBatchBusy,
                    onClick = { showBatchDeleteConfirm = false },
                ) {
                    Text(s.commonCancel)
                }
            },
        )
    }

    if (isCompact) {
        // On mobile, outer OpsToolTopBar already shows the page title; render content directly for max gallery height.
        Box(modifier = modifier.fillMaxSize()) {
            bodyContent()
        }
    } else {
        DsmgrPageShell(
            title = s.photosTitle,
            subtitle = subtitle,
            modifier = modifier,
            actions = {
                Surface(
                    onClick = { scope.launch { loadInitial(clearExisting = false) } },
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
            bodyContent()
        }
    }

    // Full-screen swipeable & zoomable photo viewer
    viewingItemIndex?.let { startIndex ->
        if (orderedViewerItems.isNotEmpty()) {
        val isSearchFiltered = searchQuery.isNotBlank()
        PhotoFullScreenViewer(
            items = orderedViewerItems,
            initialIndex = startIndex.coerceIn(0, (orderedViewerItems.size - 1).coerceAtLeast(0)),
            cacheNamespace = cacheNamespace,
            photosRepository = photosRepository,
            imageLoader = imageLoader,
            totalCount = if (isSearchFiltered) orderedViewerItems.size else totalItemCount,
            hasMore = if (isSearchFiltered) false else hasMore,
            isLoadingMore = isLoadingMore,
            autoPrefetchEnabled = !isSearchFiltered && !loadMoreFailed,
            isDownloading = isDownloadingOriginal,
            isDeleting = isDeletingPhoto,
            feedbackMessage = viewerFeedback?.first,
            feedbackIsError = viewerFeedback?.second ?: false,
            feedbackActionLabel = if (viewerFeedback?.second == false && !statusSharePath.isNullOrBlank()) s.commonShareOrOpen else null,
            onFeedbackAction = statusSharePath?.takeIf { it.isNotBlank() }?.let { path ->
                { scope.launch { shareOrOpenLocalFile(path) } }
            },
            onClearFeedback = { viewerFeedback = null },
            onLoadMore = { scope.launch { loadMore() } },
            onDownload = { targetItem ->
                if (isDownloadingOriginal || isDeletingPhoto) return@PhotoFullScreenViewer
                scope.launch {
                    isDownloadingOriginal = true
                    try {
                        when (val res = photosRepository.downloadOriginal(targetItem)) {
                            is DsmResult.Success -> {
                                val msg = s.photosSavedTo(res.data)
                                errorText = null
                                statusText = msg
                                statusSharePath = res.data
                                viewerFeedback = msg to false
                            }
                            is DsmResult.Failure -> {
                                val msg = s.errorMessage(res.error)
                                statusText = null
                                statusSharePath = null
                                errorText = msg
                                viewerFeedback = msg to true
                            }
                        }
                    } finally {
                        isDownloadingOriginal = false
                    }
                }
            },
            onDelete = { targetItem ->
                if (isDeletingPhoto || isDownloadingOriginal) return@PhotoFullScreenViewer
                scope.launch {
                    isDeletingPhoto = true
                    try {
                        when (val res = photosRepository.deleteItem(targetItem)) {
                            is DsmResult.Success -> {
                                val updated = items.filterNot {
                                    it.id == targetItem.id && it.space == targetItem.space
                                }
                                val removedFromItems = (items.size - updated.size).coerceAtLeast(0)
                                items = updated
                                val updatedServerSearch = serverSearchResults?.filterNot {
                                    it.id == targetItem.id && it.space == targetItem.space
                                }
                                serverSearchResults = updatedServerSearch
                                nextOffset = (nextOffset - removedFromItems).coerceAtLeast(0)
                                totalItemCount = totalItemCount?.let { (it - 1).coerceAtLeast(0) }
                                if (activeTab != PhotosTab.ALBUMS && viewMode == PhotosViewMode.ALL) {
                                    val space = if (activeTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
                                    scope.launch {
                                        when (val tl = photosRepository.listTimelineMonths(space, forceRefresh = true)) {
                                            is DsmResult.Success -> timelineMonths = tl.data
                                            is DsmResult.Failure -> Unit
                                        }
                                    }
                                }
                                selectedCategory?.let { activeCat ->
                                    val updatedCount = (activeCat.itemCount - 1).coerceAtLeast(0)
                                    val updatedMemberIds = activeCat.memberItemIds.filterNot { it == targetItem.id }
                                    if (activeCat.kind == PhotoSystemAlbumKind.SIMILAR && updatedCount == 0 && updated.isEmpty()) {
                                        categories = categories.filterNot { it.id == activeCat.id && it.kind == activeCat.kind }
                                        totalCategoryCount = totalCategoryCount?.let { (it - 1).coerceAtLeast(0) }
                                    } else {
                                        val updatedCat = activeCat.copy(
                                            itemCount = updatedCount,
                                            memberItemIds = updatedMemberIds,
                                        )
                                        selectedCategory = updatedCat
                                        categories = categories.map {
                                            if (it.id == activeCat.id && it.kind == activeCat.kind) updatedCat else it
                                        }
                                    }
                                }
                                errorText = null
                                statusSharePath = null
                                statusText = s.photosDeleted
                                val q = searchQuery.trim()
                                val remainingDisplayed = when {
                                    q.isEmpty() -> updated
                                    serverSearchEnabled && updatedServerSearch != null -> updatedServerSearch
                                    else -> updated.filter { it.filename.contains(q, ignoreCase = true) }
                                }
                                if (remainingDisplayed.isEmpty()) {
                                    viewingItemIndex = null
                                    viewerFeedback = null
                                } else {
                                    viewerFeedback = s.photosDeleted to false
                                }
                            }
                            is DsmResult.Failure -> {
                                val msg = s.errorMessage(res.error)
                                statusText = null
                                errorText = msg
                                viewerFeedback = msg to true
                            }
                        }
                    } finally {
                        isDeletingPhoto = false
                    }
                }
            },
            onDismiss = {
                if (!isDownloadingOriginal && !isDeletingPhoto) {
                    viewingItemIndex = null
                    viewerFeedback = null
                }
            },
        )
        }
    }
}

@Composable
private fun SlimBreadcrumbStrip(
    backLabel: String,
    trail: String,
    onBack: () -> Unit,
) {
    Surface(
        onClick = onBack,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = DsmgrIcons.ArrowBack,
                contentDescription = backLabel,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = trail.ifBlank { backLabel },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PhotoTotalCountStrip(
    label: String,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 2.dp, top = 2.dp, bottom = 4.dp),
    )
}

@Composable
private fun AutoLoadMoreEffect(
    gridState: LazyGridState,
    enabled: Boolean,
    prefetchThreshold: Int = 24,
    onLoadMore: () -> Unit,
) {
    val latestOnLoadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(gridState, enabled) {
        if (!enabled) return@LaunchedEffect
        snapshotFlow {
            val info = gridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = info.totalItemsCount
            total > 0 && lastVisible >= total - prefetchThreshold
        }.collect { nearEnd ->
            if (nearEnd) latestOnLoadMore()
        }
    }
}

private fun formatCountWithPlus(base: String, count: Int, showPlus: Boolean): String {
    if (!showPlus) return base
    val token = count.toString()
    val idx = base.indexOf(token)
    return if (idx >= 0) {
        base.substring(0, idx + token.length) + "+" + base.substring(idx + token.length)
    } else {
        "$base+"
    }
}

@Composable
private fun AutoLoadMoreFooter() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp,
        )
    }
}

@Composable
private fun PhotoGridTile(
    item: PhotoItem,
    cacheNamespace: String,
    imageLoader: ImageLoader,
    gridColumns: Int = 3,
    preferHighRes: Boolean = true,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
) {
    val cornerRadius = when {
        gridColumns >= 7 -> 2.dp
        gridColumns >= 5 -> 4.dp
        gridColumns >= 3 -> 8.dp
        else -> 12.dp
    }
    val tileShape = RoundedCornerShape(cornerRadius)
    val platformContext = LocalPlatformContext.current
    val thumbnailSize = when {
        !preferHighRes -> "sm"
        gridColumns <= 1 -> "xl"
        gridColumns == 2 -> "m"
        else -> "sm"
    }
    val request = remember(platformContext, imageLoader, cacheNamespace, item.space, item.unitId, item.cacheKey, thumbnailSize) {
        val primary = PhotoThumbnailRequest(
            namespace = cacheNamespace,
            space = item.space,
            unitId = item.unitId,
            cacheKey = item.cacheKey,
            size = thumbnailSize,
        )
        val fallbackCandidates = when (thumbnailSize) {
            "xl" -> listOf("m", "sm")
            "m" -> listOf("xl", "sm")
            else -> listOf("m", "xl")
        }
        val placeholderKey = fallbackCandidates.firstNotNullOfOrNull { candidateSize ->
            val key = primary.copy(size = candidateSize).stableKey
            if (imageLoader.memoryCache?.get(MemoryCache.Key(key)) != null) key else null
        }
        if (placeholderKey == null) {
            primary
        } else {
            ImageRequest.Builder(platformContext)
                .data(primary)
                .memoryCacheKey(primary.stableKey)
                .placeholderMemoryCacheKey(placeholderKey)
                .build()
        }
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(tileShape)
            .then(
                if (isSelected) {
                    Modifier.border(
                        BorderStroke(if (gridColumns >= 6) 1.5.dp else 2.5.dp, MaterialTheme.colorScheme.primary),
                        tileShape,
                    )
                } else {
                    Modifier
                },
            )
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (item.isVideo) DsmgrIcons.Video else DsmgrIcons.Image,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.size(if (gridColumns >= 7) 14.dp else 24.dp),
        )

        AsyncImage(
            model = request,
            imageLoader = imageLoader,
            contentDescription = item.filename,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        if (selectionMode) {
            val badgePadding = if (gridColumns >= 6) 2.dp else 6.dp
            val badgeSize = if (gridColumns >= 7) 14.dp else if (gridColumns >= 5) 18.dp else 22.dp
            Surface(
                shape = CircleShape,
                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f),
                border = BorderStroke(if (gridColumns >= 7) 1.dp else 1.5.dp, Color.White),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(badgePadding)
                    .size(badgeSize),
            ) {
                if (isSelected) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = DsmgrIcons.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(badgeSize - 4.dp),
                        )
                    }
                }
            }
        }

        if (item.isVideo) {
            val playPadding = if (gridColumns >= 7) 2.dp else if (gridColumns >= 5) 3.dp else 6.dp
            val playIconPadding = if (gridColumns >= 7) 2.dp else if (gridColumns >= 5) 3.dp else 4.dp
            val playIconSize = if (gridColumns >= 7) 9.dp else if (gridColumns >= 5) 11.dp else 14.dp
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.58f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(playPadding),
            ) {
                Icon(
                    imageVector = DsmgrIcons.Play,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.padding(playIconPadding).size(playIconSize),
                )
            }
        }
    }
}

@Composable
private fun FolderCard(
    folder: PhotoFolder,
    cacheNamespace: String,
    photosRepository: PhotosRepository,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
) {
    var coverRef by remember(cacheNamespace, folder.space, folder.id, folder.coverUnitId, folder.coverCacheKey) {
        mutableStateOf(
            folder.coverUnitId?.let { PhotoCoverRef(it, folder.coverCacheKey) },
        )
    }
    LaunchedEffect(cacheNamespace, folder.space, folder.id, folder.coverUnitId) {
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
                Icon(
                    imageVector = DsmgrIcons.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                    modifier = Modifier.size(36.dp),
                )

                val resolved = coverRef
                if (resolved != null) {
                    val request = remember(cacheNamespace, folder.space, resolved.unitId, resolved.cacheKey) {
                        PhotoThumbnailRequest(
                            namespace = cacheNamespace,
                            space = folder.space,
                            unitId = resolved.unitId,
                            cacheKey = resolved.cacheKey,
                            size = "m",
                        )
                    }
                    AsyncImage(
                        model = request,
                        imageLoader = imageLoader,
                        contentDescription = folder.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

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
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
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
    cacheNamespace: String,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
) {
    val request = remember(cacheNamespace, album.coverUnitId, album.coverCacheKey) {
        album.coverUnitId?.let { unitId ->
            PhotoThumbnailRequest(
                namespace = cacheNamespace,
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
                Icon(
                    imageVector = DsmgrIcons.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(32.dp),
                )

                if (request != null) {
                    AsyncImage(
                        model = request,
                        imageLoader = imageLoader,
                        contentDescription = album.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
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

private fun systemAlbumLabel(kind: PhotoSystemAlbumKind, s: DsmgrStrings): String = when (kind) {
    PhotoSystemAlbumKind.RECENTLY_ADDED -> s.photosSysRecentlyAdded
    PhotoSystemAlbumKind.FAVORITES -> s.photosSysFavorites
    PhotoSystemAlbumKind.PEOPLE -> s.photosSysPeople
    PhotoSystemAlbumKind.CONCEPTS -> s.photosSysConcepts
    PhotoSystemAlbumKind.SIMILAR -> s.photosSysSimilar
    PhotoSystemAlbumKind.PLACES -> s.photosSysPlaces
    PhotoSystemAlbumKind.TAGS -> s.photosSysTags
    PhotoSystemAlbumKind.VIDEOS -> s.photosSysVideos
}

@Composable
private fun SystemAlbumCard(
    kind: PhotoSystemAlbumKind,
    label: String,
    onClick: () -> Unit,
) {
    val palette = dsmgrColors
    val (icon, tint) = when (kind) {
        PhotoSystemAlbumKind.RECENTLY_ADDED -> DsmgrIcons.Bolt to palette.accentBlue
        PhotoSystemAlbumKind.FAVORITES -> DsmgrIcons.Star to palette.accentAmber
        PhotoSystemAlbumKind.PEOPLE -> DsmgrIcons.People to palette.accentViolet
        PhotoSystemAlbumKind.CONCEPTS -> DsmgrIcons.Apps to palette.accentTeal
        PhotoSystemAlbumKind.SIMILAR -> DsmgrIcons.Image to palette.accentMagenta
        PhotoSystemAlbumKind.PLACES -> DsmgrIcons.Dashboard to palette.accentGreen
        PhotoSystemAlbumKind.TAGS -> DsmgrIcons.Tune to palette.accentSky
        PhotoSystemAlbumKind.VIDEOS -> DsmgrIcons.Video to palette.accentPink
    }
    DsmgrCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = palette.accentBadgeAlpha + 0.02f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(19.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = DsmgrIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun CategoryAlbumCard(
    category: PhotoCategoryItem,
    countLabel: String,
    cacheNamespace: String,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
) {
    val request = remember(cacheNamespace, category.id, category.space, category.coverUnitId, category.coverCacheKey, category.coverThumbnailType) {
        category.coverUnitId?.let { unitId ->
            PhotoThumbnailRequest(
                namespace = cacheNamespace,
                space = category.space,
                unitId = unitId,
                cacheKey = category.coverCacheKey,
                size = "m",
                thumbnailType = category.coverThumbnailType,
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
                    .aspectRatio(1.25f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when (category.kind) {
                        PhotoSystemAlbumKind.PEOPLE -> DsmgrIcons.People
                        PhotoSystemAlbumKind.PLACES -> DsmgrIcons.Dashboard
                        PhotoSystemAlbumKind.TAGS -> DsmgrIcons.Tune
                        else -> DsmgrIcons.Apps
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(30.dp),
                )
                if (request != null) {
                    AsyncImage(
                        model = request,
                        imageLoader = imageLoader,
                        contentDescription = category.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (countLabel.isNotBlank()) {
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotosTabPeekPlaceholder(
    pageTab: PhotosTab,
    viewMode: PhotosViewMode,
    reloadSeq: Int,
    resolvedRootFolderIds: Map<PhotoSpace, Long>,
    photosRepository: PhotosRepository,
    cacheNamespace: String,
    imageLoader: ImageLoader,
    bottomDockPadding: Dp,
    gridColumns: Int,
    gridSpacing: Dp,
    s: DsmgrStrings,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        when (pageTab) {
            PhotosTab.ALBUMS -> {
                val cachedAlbums = remember(cacheNamespace, reloadSeq) { photosRepository.getCachedAlbums().orEmpty() }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    contentPadding = PaddingValues(bottom = bottomDockPadding),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    userScrollEnabled = false,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(key = "peek_sys_header", span = { GridItemSpan(maxLineSpan) }) {
                        DsmgrSectionLabel(s.photosSystemAlbumsTitle)
                    }
                    items(PhotoSystemAlbumKind.entries, key = { "peek_sys_${it.name}" }) { kind ->
                        SystemAlbumCard(
                            kind = kind,
                            label = systemAlbumLabel(kind, s),
                            onClick = {},
                        )
                    }
                    if (cachedAlbums.isNotEmpty()) {
                        item(key = "peek_my_albums_header", span = { GridItemSpan(maxLineSpan) }) {
                            Box(modifier = Modifier.padding(top = 6.dp)) {
                                DsmgrSectionLabel(s.photosMyAlbumsTitle)
                            }
                        }
                        items(cachedAlbums.take(12), key = { "peek_album_${it.id}" }) { album ->
                            AlbumCard(
                                album = album,
                                countLabel = s.photosItemCount(album.itemCount),
                                cacheNamespace = cacheNamespace,
                                imageLoader = imageLoader,
                                onClick = {},
                            )
                        }
                    }
                }
            }

            PhotosTab.PERSONAL, PhotosTab.SHARED -> {
                val space = if (pageTab == PhotosTab.SHARED) PhotoSpace.SHARED else PhotoSpace.PERSONAL
                if (viewMode == PhotosViewMode.FOLDERS) {
                    val rootId = resolvedRootFolderIds[space]
                    val cachedFolders = remember(cacheNamespace, reloadSeq, space, rootId) {
                        rootId?.let { photosRepository.getCachedFolders(space, it) }
                    }
                    val cachedItems = remember(cacheNamespace, reloadSeq, space, rootId) {
                        rootId?.let { photosRepository.getCachedItems(space, albumId = null, folderId = it) }
                    }
                    if (cachedFolders != null || cachedItems != null) {
                        val previewFolders = remember(cachedFolders) { cachedFolders.orEmpty().distinctBy { it.id }.take(24) }
                        val previewItems = remember(cachedItems) { cachedItems.orEmpty().distinctBy { it.id }.take(24) }
                        val folderTotal = remember(cacheNamespace, reloadSeq, space, rootId, previewFolders.size) {
                            rootId?.let { photosRepository.getCachedFoldersTotal(space, it) } ?: previewFolders.size
                        }
                        val itemTotal = remember(cacheNamespace, reloadSeq, space, rootId, previewItems.size) {
                            rootId?.let { photosRepository.getCachedItemsTotal(space, albumId = null, folderId = it) } ?: previewItems.size
                        }
                        val summaryLabel = buildList {
                            if (folderTotal > 0) add(s.photosTotalFolders(folderTotal))
                            if (itemTotal > 0) add(s.photosTotalItems(itemTotal))
                        }.joinToString("  ·  ")
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (summaryLabel.isNotBlank()) {
                                PhotoTotalCountStrip(label = summaryLabel)
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 124.dp),
                                contentPadding = PaddingValues(bottom = bottomDockPadding),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                userScrollEnabled = false,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            ) {
                                items(previewFolders, key = { "peek_folder_${it.space}_${it.id}" }) { folder ->
                                    FolderCard(
                                        folder = folder,
                                        cacheNamespace = cacheNamespace,
                                        photosRepository = photosRepository,
                                        imageLoader = imageLoader,
                                        onClick = {},
                                    )
                                }
                                items(previewItems, key = { "peek_fitem_${it.space}_${it.id}" }) { photo ->
                                    PhotoGridTile(
                                        item = photo,
                                        cacheNamespace = cacheNamespace,
                                        imageLoader = imageLoader,
                                        onClick = {},
                                    )
                                }
                            }
                        }
                    } else {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                } else {
                    val cachedItems = remember(cacheNamespace, reloadSeq, space) {
                        photosRepository.getCachedItems(space, albumId = null, folderId = null)
                    }
                    val cachedTotal = remember(cacheNamespace, reloadSeq, space) {
                        photosRepository.getCachedItemsTotal(space, albumId = null, folderId = null)
                    }
                    if (cachedItems != null && cachedItems.isNotEmpty()) {
                        val safeCols = gridColumns.coerceIn(1, 9)
                        val previewItems = remember(cachedItems, safeCols) {
                            cachedItems.distinctBy { it.id }.take((safeCols * 12).coerceAtLeast(40))
                        }
                        val countVal = cachedTotal?.takeIf { it >= cachedItems.size } ?: cachedItems.size
                        val isCompactPeek = LocalIsCompactScreen.current
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (!isCompactPeek) {
                                PhotoTotalCountStrip(label = s.photosTotalItems(countVal))
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(safeCols),
                                contentPadding = PaddingValues(bottom = bottomDockPadding),
                                horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                                verticalArrangement = Arrangement.spacedBy(gridSpacing),
                                userScrollEnabled = false,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            ) {
                                items(previewItems, key = { "peek_${it.space}_${it.id}" }) { photo ->
                                    PhotoGridTile(
                                        item = photo,
                                        cacheNamespace = cacheNamespace,
                                        imageLoader = imageLoader,
                                        gridColumns = safeCols,
                                        preferHighRes = false,
                                        onClick = {},
                                    )
                                }
                            }
                        }
                    } else {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                }
            }
        }
    }
}

/**
 * iOS Photos / Synology Photos style auto-hiding edge fast-scrubber:
 * - Invisible when idle so photos are 100% unobstructed;
 * - Slim edge handle appears during scrolling and fades out after 1.5s;
 * - Dragging or tapping along the right edge displays a floating date bubble
 *   and commits the jump on release.
 */
@Composable
private fun TimelineEdgeScrubber(
    labels: List<String>,
    isGridScrolling: Boolean,
    scrollFraction: Float,
    bottomPadding: Dp,
    onCommitIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (labels.size < 2) return
    val density = LocalDensity.current
    var trackHeightPx by remember { mutableStateOf(0) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf(scrollFraction) }
    var visible by remember { mutableStateOf(false) }

    val latestLabels by rememberUpdatedState(labels)
    val latestOnCommit by rememberUpdatedState(onCommitIndex)

    LaunchedEffect(isGridScrolling, isDragging) {
        if (isGridScrolling || isDragging) {
            visible = true
        } else if (visible) {
            delay(1_500L)
            visible = false
        }
    }

    val handleAlpha by animateFloatAsState(
        targetValue = if (isDragging) 1f else if (visible) 0.78f else 0.22f,
        label = "scrubber_alpha",
    )

    val effectiveFraction = if (isDragging) dragFraction else scrollFraction
    val activeIdx = (effectiveFraction * (labels.size - 1)).roundToInt().coerceIn(0, labels.lastIndex)
    val activeLabel = labels[activeIdx]

    val thumbHeightDp = if (isDragging) 48.dp else 40.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
    val usableHeightPx = (trackHeightPx.toFloat() - thumbHeightPx).coerceAtLeast(1f)
    val thumbOffsetY = (effectiveFraction * usableHeightPx).roundToInt()
    val latestThumbHeightPx by rememberUpdatedState(thumbHeightPx)
    val latestUsableHeightPx by rememberUpdatedState(usableHeightPx)

    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(top = 8.dp, bottom = bottomPadding + 8.dp, end = 2.dp)
            .width(if (isDragging) 128.dp else 26.dp)
            .onSizeChanged { trackHeightPx = it.height },
        contentAlignment = Alignment.TopEnd,
    ) {
        // Right-edge touch rail: drag is always available; tap-to-jump is only active while
        // the scrubber is visible so idle 7-9 column right-edge thumbnails stay freely clickable.
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(26.dp)
                .then(
                    if (visible || isDragging) {
                        Modifier.pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val frac = ((offset.y - latestThumbHeightPx / 2f) / latestUsableHeightPx).coerceIn(0f, 1f)
                                dragFraction = frac
                                visible = true
                                val idx = (frac * (latestLabels.size - 1)).roundToInt().coerceIn(0, latestLabels.lastIndex)
                                latestOnCommit(idx)
                            }
                        }
                    } else {
                        Modifier
                    },
                )
                .pointerInput(Unit) {
                    try {
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                dragFraction = ((offset.y - latestThumbHeightPx / 2f) / latestUsableHeightPx).coerceIn(0f, 1f)
                            },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                dragFraction = ((change.position.y - latestThumbHeightPx / 2f) / latestUsableHeightPx).coerceIn(0f, 1f)
                            },
                            onDragEnd = {
                                val idx = (dragFraction * (latestLabels.size - 1)).roundToInt().coerceIn(0, latestLabels.lastIndex)
                                isDragging = false
                                latestOnCommit(idx)
                            },
                            onDragCancel = {
                                isDragging = false
                            },
                        )
                    } finally {
                        isDragging = false
                    }
                },
        )

        // Floating date bubble (ONLY shown while actively dragging)
        if (isDragging && trackHeightPx > 0) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(x = -with(density) { 22.dp.roundToPx() }, y = thumbOffsetY) },
            ) {
                Text(
                    text = activeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // Slim pill handle on the far right edge (6dp wide — zero photo occlusion)
        if (trackHeightPx > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(x = 0, y = thumbOffsetY) }
                    .padding(end = 2.dp)
                    .width(if (isDragging) 8.dp else 5.dp)
                    .height(thumbHeightDp)
                    .alpha(handleAlpha)
                    .clip(CircleShape)
                    .background(
                        if (isDragging) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    ),
            )
        }
    }
}

/**
 * Computes the end-of-month Unix epoch seconds for [year]-[month] with a +1 day timezone buffer
 * so Synology Photos' `end_time` filter never excludes photos taken on the last day of the month.
 */
private fun endOfMonthEpochSec(year: Int, month: Int): Long {
    val nextYear = if (month >= 12) year + 1 else year
    val nextMonth = if (month >= 12) 1 else month + 1
    // Howard Hinnant's civil-from-days inverse algorithm (days since 1970-01-01)
    val y = nextYear - if (nextMonth <= 2) 1 else 0
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val m = nextMonth
    val doy = (153 * (m + if (m > 2) -3 else 9) + 2) / 5
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    val daysSinceEpoch = era * 146097L + doe - 719468L
    // Subtract 1 second from 1st of next month, plus 14h UTC+14 buffer
    return daysSinceEpoch * 86_400L + 14L * 3_600L - 1L
}
