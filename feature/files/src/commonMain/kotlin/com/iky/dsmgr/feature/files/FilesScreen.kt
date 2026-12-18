package com.iky.dsmgr.feature.files

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.iky.dsmgr.core.data.FileStationRepository
import com.iky.dsmgr.core.data.TransferRepository
import com.iky.dsmgr.core.data.pickLocalFilesForUpload
import com.iky.dsmgr.core.data.shareOrOpenLocalFile
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.FileSortBy
import com.iky.dsmgr.core.model.SharedLink
import com.iky.dsmgr.core.model.SortDirection
import com.iky.dsmgr.core.model.TransferDirection
import com.iky.dsmgr.core.model.TransferStatus
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrCopyIconButton
import com.iky.dsmgr.core.ui.components.DsmgrPageShell
import com.iky.dsmgr.core.ui.components.DsmgrPullToRefreshBox
import com.iky.dsmgr.core.ui.components.DsmgrSearchField
import com.iky.dsmgr.core.ui.components.DsmgrSearchToggleButton
import com.iky.dsmgr.core.ui.components.FullScreenOverlay
import com.iky.dsmgr.core.ui.components.OnGlobalRefresh
import com.iky.dsmgr.core.ui.components.PlatformDarkSystemBarsEffect
import com.iky.dsmgr.core.ui.components.formatLocalEpochSeconds
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.LocalGlobalRefreshTick
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun FilesScreen(
    modifier: Modifier = Modifier,
    isPageActive: Boolean = true,
    backHandler: @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit = { _, _ -> },
    fileStationRepository: FileStationRepository = koinInject(),
    transferRepository: TransferRepository = koinInject(),
) {
    val s = strings
    val scope = rememberCoroutineScope()
    val transferTasks by transferRepository.tasks.collectAsState()

    var currentPath by rememberSaveable { mutableStateOf<String?>(null) }
    var entries by remember {
        mutableStateOf(fileStationRepository.getCachedDirectory(currentPath).orEmpty())
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sortByName by rememberSaveable { mutableStateOf(FileSortBy.NAME.name) }
    var sortAsc by rememberSaveable { mutableStateOf(true) }
    val sortBy = runCatching { FileSortBy.valueOf(sortByName) }.getOrDefault(FileSortBy.NAME)
    val sortDirection = if (sortAsc) SortDirection.ASC else SortDirection.DESC
    var showSortMenu by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusCopyText by remember { mutableStateOf<String?>(null) }
    var statusSharePath by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showUploadTextDialog by remember { mutableStateOf(false) }
    var showTransfersDialog by remember { mutableStateOf(false) }
    var showSharingDialog by remember { mutableStateOf(false) }
    var sharingLinks by remember { mutableStateOf<List<SharedLink>>(emptyList()) }
    var isLoadingShares by remember { mutableStateOf(false) }
    var deletingShareLink by remember { mutableStateOf<SharedLink?>(null) }
    var deletingShareLinkId by remember { mutableStateOf<String?>(null) }

    var renamingEntry by remember { mutableStateOf<FileEntry?>(null) }
    var deletingEntry by remember { mutableStateOf<FileEntry?>(null) }
    var inspectingEntry by remember { mutableStateOf<FileEntry?>(null) }
    var folderPickerAction by remember { mutableStateOf<Pair<String, FileEntry>?>(null) } // "move" / "copy" / "extract"
    var compressingEntry by remember { mutableStateOf<FileEntry?>(null) }
    var showEmptyRecycleConfirm by remember { mutableStateOf(false) }
    var isRunningFileTask by remember { mutableStateOf(false) }
    var isPickingUpload by remember { mutableStateOf(false) }
    var batchUploadProgress by remember { mutableStateOf<Triple<Int, Int, String>?>(null) } // done, total, currentName
    var recursiveSearchEnabled by rememberSaveable { mutableStateOf(false) }
    var recursiveResults by remember { mutableStateOf<List<FileEntry>?>(null) }
    var isSearchingRecursive by remember { mutableStateOf(false) }
    var recursiveSearchSeq by remember { mutableStateOf(0) }
    var previewEntry by remember { mutableStateOf<FileEntry?>(null) }
    var previewContent by remember { mutableStateOf<String?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var previewSaveError by remember { mutableStateOf<String?>(null) }
    var isEditingPreview by remember { mutableStateOf(false) }
    var editedPreviewContent by remember { mutableStateOf("") }
    var isSavingPreview by remember { mutableStateOf(false) }
    var isLoadingPreview by remember { mutableStateOf(false) }
    var imagePreviewEntry by remember { mutableStateOf<FileEntry?>(null) }
    var imagePreviewBytes by remember { mutableStateOf<ByteArray?>(null) }
    var isLoadingImagePreview by remember { mutableStateOf(false) }
    var imagePreviewError by remember { mutableStateOf<String?>(null) }
    var listRequestSeq by remember { mutableStateOf(0) }
    var previewRequestSeq by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()
    val scrollPositions = remember { mutableMapOf<String, Pair<Int, Int>>() }
    var loadedPathKey by remember { mutableStateOf<String?>(null) }
    var pendingScrollTarget by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    fun navigateTo(targetPath: String?, restoreScroll: Boolean) {
        if (targetPath == currentPath) return
        val currentKey = currentPath.orEmpty()
        if (pendingScrollTarget?.first != currentKey && loadedPathKey == currentKey) {
            scrollPositions[currentKey] =
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }
        pendingScrollTarget = targetPath.orEmpty() to restoreScroll
        currentPath = targetPath
    }

    suspend fun reload(path: String? = currentPath) {
        val seq = ++listRequestSeq
        isLoading = true
        try {
            when (val result = fileStationRepository.listDirectory(path)) {
                is DsmResult.Success -> if (seq == listRequestSeq && path == currentPath) {
                    entries = result.data
                    loadedPathKey = path.orEmpty()
                    errorText = null
                }
                is DsmResult.Failure -> if (seq == listRequestSeq && path == currentPath) {
                    errorText = s.filesLoadFailed(s.errorMessage(result.error))
                }
            }
        } finally {
            if (seq == listRequestSeq) {
                isLoading = false
            }
        }
    }

    suspend fun loadSharingLinks() {
        isLoadingShares = true
        try {
            when (val res = fileStationRepository.listSharingLinks()) {
                is DsmResult.Success -> sharingLinks = res.data
                is DsmResult.Failure -> errorText = s.filesShareLoadFailed(s.errorMessage(res.error))
            }
        } finally {
            isLoadingShares = false
        }
    }

    fun closeImagePreview() {
        previewRequestSeq++
        imagePreviewEntry = null
        imagePreviewBytes = null
        imagePreviewError = null
        isLoadingImagePreview = false
    }

    fun closeTextPreview() {
        previewRequestSeq++
        previewEntry = null
        previewContent = null
        previewError = null
        previewSaveError = null
        isEditingPreview = false
        isLoadingPreview = false
    }

    fun openTextPreview(entry: FileEntry) {
        val seq = ++previewRequestSeq
        previewEntry = entry
        previewContent = null
        previewError = null
        previewSaveError = null
        isEditingPreview = false
        editedPreviewContent = ""
        isLoadingPreview = true
        scope.launch {
            try {
                when (val res = fileStationRepository.readTextPreview(entry.path)) {
                    is DsmResult.Success -> if (seq == previewRequestSeq && previewEntry?.path == entry.path) {
                        previewContent = res.data
                        editedPreviewContent = res.data
                    }
                    is DsmResult.Failure -> if (seq == previewRequestSeq && previewEntry?.path == entry.path) {
                        previewError = s.filesPreviewFailed(s.errorMessage(res.error))
                    }
                }
            } finally {
                if (seq == previewRequestSeq) {
                    isLoadingPreview = false
                }
            }
        }
    }

    fun openImagePreview(entry: FileEntry) {
        val seq = ++previewRequestSeq
        imagePreviewEntry = entry
        imagePreviewBytes = null
        imagePreviewError = null
        isLoadingImagePreview = true
        scope.launch {
            try {
                when (val res = fileStationRepository.readImageBytes(entry.path)) {
                    is DsmResult.Success -> if (seq == previewRequestSeq && imagePreviewEntry?.path == entry.path) {
                        imagePreviewBytes = res.data
                    }
                    is DsmResult.Failure -> if (seq == previewRequestSeq && imagePreviewEntry?.path == entry.path) {
                        imagePreviewError = if (res.error is DsmError.Network && (res.error as DsmError.Network).message == "IMAGE_TOO_LARGE") {
                            s.filesImageTooLarge
                        } else {
                            s.filesPreviewFailed(s.errorMessage(res.error))
                        }
                    }
                }
            } finally {
                if (seq == previewRequestSeq) {
                    isLoadingImagePreview = false
                }
            }
        }
    }

    var hasBeenActive by rememberSaveable { mutableStateOf(isPageActive) }
    LaunchedEffect(isPageActive) {
        if (isPageActive) hasBeenActive = true
    }

    LaunchedEffect(currentPath, hasBeenActive) {
        if (!hasBeenActive) return@LaunchedEffect
        searchQuery = ""
        val cached = fileStationRepository.getCachedDirectory(currentPath)
        if (cached != null) {
            listRequestSeq++
            isLoading = false
            entries = cached
            loadedPathKey = currentPath.orEmpty()
            errorText = null
        } else {
            entries = emptyList()
            reload(currentPath)
        }
    }

    LaunchedEffect(currentPath, searchQuery, recursiveSearchEnabled) {
        val q = searchQuery.trim()
        val path = currentPath
        if (!recursiveSearchEnabled || path == null || q.isEmpty()) {
            recursiveSearchSeq++
            recursiveResults = null
            isSearchingRecursive = false
            return@LaunchedEffect
        }
        val seq = ++recursiveSearchSeq
        recursiveResults = null
        isSearchingRecursive = true
        try {
            delay(450L)
            if (seq != recursiveSearchSeq) return@LaunchedEffect
            when (val res = fileStationRepository.searchRecursive(path, q)) {
                is DsmResult.Success -> if (seq == recursiveSearchSeq) {
                    recursiveResults = res.data
                    errorText = null
                }
                is DsmResult.Failure -> if (seq == recursiveSearchSeq) {
                    recursiveResults = emptyList()
                    errorText = s.filesLoadFailed(s.errorMessage(res.error))
                }
            }
        } finally {
            if (seq == recursiveSearchSeq) {
                isSearchingRecursive = false
            }
        }
    }

    val uniqueEntries = remember(entries, recursiveResults, recursiveSearchEnabled, searchQuery) {
        val base = if (recursiveSearchEnabled && searchQuery.isNotBlank()) {
            recursiveResults.orEmpty()
        } else {
            entries
        }
        base.distinctBy { it.path }
    }

    val filteredEntries = remember(uniqueEntries, searchQuery, recursiveSearchEnabled, sortBy, sortDirection) {
        val q = searchQuery.trim()
        val matched = if (q.isEmpty() || recursiveSearchEnabled) {
            uniqueEntries
        } else {
            uniqueEntries.filter { it.name.contains(q, ignoreCase = true) }
        }
        val baseComparator: Comparator<FileEntry> = when (sortBy) {
            FileSortBy.NAME -> compareBy { it.name.lowercase() }
            FileSortBy.SIZE -> compareBy<FileEntry> { it.sizeBytes }.thenBy { it.name.lowercase() }
            FileSortBy.MTIME -> compareBy<FileEntry> { it.modifiedEpochSeconds }.thenBy { it.name.lowercase() }
        }
        val directional = if (sortDirection == SortDirection.ASC) baseComparator else baseComparator.reversed()
        matched.sortedWith(compareByDescending<FileEntry> { it.isDirectory }.then(directional))
    }

    LaunchedEffect(currentPath, loadedPathKey, filteredEntries.size, isLoading) {
        val targetKey = currentPath.orEmpty()
        val pending = pendingScrollTarget
        if (pending != null && pending.first == targetKey && loadedPathKey == targetKey && !isLoading) {
            val saved = if (pending.second) scrollPositions[targetKey] else null
            val maxIndex = (filteredEntries.size - 1).coerceAtLeast(0)
            val targetIndex = (saved?.first ?: 0).coerceIn(0, maxIndex)
            val targetOffset = if (saved != null && saved.first <= maxIndex) saved.second else 0
            listState.scrollToItem(targetIndex, targetOffset)
            pendingScrollTarget = null
        }
    }

    val breadcrumbs = remember(currentPath, s.filesRootBreadcrumb) {
        buildBreadcrumbs(currentPath, s.filesRootBreadcrumb)
    }

    val bottomDockPadding = LocalFloatingBarBottomPadding.current
    val palette = dsmgrColors
    var showHeaderMenu by remember { mutableStateOf(false) }
    var isSearchFocused by remember { mutableStateOf(false) }

    OnGlobalRefresh(enabled = isPageActive) {
        reload()
    }

    backHandler(imagePreviewEntry != null || currentPath != null) {
        if (imagePreviewEntry != null) {
            closeImagePreview()
        } else {
            navigateTo(parentPathOf(currentPath), restoreScroll = true)
        }
    }

    DsmgrPageShell(
        title = s.filesTitle,
        subtitle = currentPath ?: s.filesRootBreadcrumb,
        onBack = if (currentPath != null) {
            { navigateTo(parentPathOf(currentPath), restoreScroll = true) }
        } else {
            null
        },
        modifier = modifier.onPreviewKeyEvent { keyEvent ->
            if (keyEvent.type == KeyEventType.KeyDown &&
                keyEvent.key == Key.Backspace &&
                isPageActive &&
                !isSearchFocused &&
                currentPath != null &&
                searchQuery.isEmpty() &&
                imagePreviewEntry == null &&
                previewEntry == null &&
                !showCreateFolderDialog &&
                !showUploadTextDialog &&
                !showSharingDialog &&
                !showTransfersDialog &&
                !showEmptyRecycleConfirm &&
                folderPickerAction == null &&
                compressingEntry == null &&
                renamingEntry == null &&
                deletingEntry == null &&
                inspectingEntry == null &&
                deletingShareLink == null
            ) {
                navigateTo(parentPathOf(currentPath), restoreScroll = true)
                true
            } else {
                false
            }
        },
        actions = {
            Surface(
                onClick = { scope.launch { reload() } },
                enabled = !isLoading,
                shape = CircleShape,
                color = palette.headerButtonBg,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = palette.headerTitle,
                        )
                    } else {
                        Icon(
                            imageVector = DsmgrIcons.Refresh,
                            contentDescription = s.commonRefresh,
                            tint = palette.headerTitle,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Box {
                Surface(
                    onClick = { showHeaderMenu = true },
                    shape = CircleShape,
                    color = palette.headerButtonBg,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = DsmgrIcons.MoreVert,
                            contentDescription = null,
                            tint = palette.headerTitle,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                DropdownMenu(
                    expanded = showHeaderMenu,
                    onDismissRequest = { showHeaderMenu = false },
                ) {
                    if (currentPath != null) {
                        DropdownMenuItem(
                            text = { Text(s.filesUploadFile) },
                            leadingIcon = { Icon(DsmgrIcons.Upload, contentDescription = null) },
                            enabled = batchUploadProgress == null && !isPickingUpload,
                            onClick = {
                                showHeaderMenu = false
                                if (isPickingUpload || batchUploadProgress != null) return@DropdownMenuItem
                                val parent = currentPath ?: return@DropdownMenuItem
                                scope.launch {
                                    isPickingUpload = true
                                    val pickedList = try {
                                        pickLocalFilesForUpload()
                                    } finally {
                                        isPickingUpload = false
                                    }
                                    if (pickedList.isEmpty()) return@launch
                                    errorText = null
                                    statusCopyText = null
                                    statusSharePath = null
                                    var okCount = 0
                                    var lastErr: String? = null
                                    try {
                                        pickedList.forEachIndexed { idx, picked ->
                                            batchUploadProgress = Triple(idx, pickedList.size, picked.name)
                                            val task = transferRepository.uploadFile(parent, picked.name, picked.bytes)
                                            if (task.status == TransferStatus.COMPLETED) {
                                                okCount++
                                            } else {
                                                lastErr = task.error?.let { s.errorMessage(it) } ?: task.errorMessage.orEmpty()
                                            }
                                            batchUploadProgress = Triple(idx + 1, pickedList.size, picked.name)
                                        }
                                    } finally {
                                        batchUploadProgress = null
                                    }
                                    if (okCount > 0) {
                                        statusSharePath = null
                                        statusMessage = if (pickedList.size == 1) {
                                            s.filesUploaded(pickedList.first().name)
                                        } else {
                                            s.filesBatchUploaded(okCount, pickedList.size)
                                        }
                                        fileStationRepository.invalidateDirectory(parent)
                                        if (currentPath == parent) reload(parent)
                                    }
                                    val finalErr = lastErr
                                    if (finalErr != null && okCount < pickedList.size) {
                                        errorText = s.filesUploadFailed(finalErr)
                                    }
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(s.filesCreateFolder) },
                            leadingIcon = { Icon(DsmgrIcons.CreateNewFolder, contentDescription = null) },
                            onClick = {
                                showHeaderMenu = false
                                showCreateFolderDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(s.filesUploadText) },
                            leadingIcon = { Icon(DsmgrIcons.Add, contentDescription = null) },
                            onClick = {
                                showHeaderMenu = false
                                showUploadTextDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(s.filesEmptyRecycleBin, color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(DsmgrIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showHeaderMenu = false
                                showEmptyRecycleConfirm = true
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(s.filesSharingManage) },
                        leadingIcon = { Icon(DsmgrIcons.People, contentDescription = null) },
                        onClick = {
                            showHeaderMenu = false
                            showSharingDialog = true
                            scope.launch { loadSharingLinks() }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(s.filesTransferQueue(transferTasks.size)) },
                        leadingIcon = { Icon(DsmgrIcons.Download, contentDescription = null) },
                        onClick = {
                            showHeaderMenu = false
                            showTransfersDialog = true
                        },
                    )
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        val breadcrumbScroll = rememberScrollState()
        LaunchedEffect(breadcrumbs.size) {
            breadcrumbScroll.animateScrollTo(breadcrumbScroll.maxValue)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(breadcrumbScroll),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            breadcrumbs.forEach { (label, path) ->
                AssistChip(
                    onClick = { navigateTo(path, restoreScroll = true) },
                    label = { Text(label) },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DsmgrSearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = s.filesSearchPlaceholder,
                modifier = Modifier.weight(1f).onFocusChanged { isSearchFocused = it.hasFocus },
            )
            if (currentPath != null) {
                DsmgrSearchToggleButton(
                    label = s.filesRecursiveSearch,
                    selected = recursiveSearchEnabled,
                    onClick = { recursiveSearchEnabled = !recursiveSearchEnabled },
                )
            }
        }

        batchUploadProgress?.let { (done, total, currentName) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = s.filesUploadingProgress(done, total, currentName),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(
                    progress = { if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0.05f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (isSearchingRecursive) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = s.filesRecursiveSearching,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        if (errorText != null) {
            DsmgrBanner(
                text = errorText.orEmpty(),
                isError = true,
                onDismiss = { errorText = null },
            )
        } else if (statusMessage != null) {
            val openPath = statusSharePath
            DsmgrBanner(
                text = statusMessage.orEmpty(),
                isError = false,
                copyText = statusCopyText,
                actionLabel = if (!openPath.isNullOrBlank()) s.commonShareOrOpen else null,
                onAction = if (!openPath.isNullOrBlank()) {
                    { scope.launch { shareOrOpenLocalFile(openPath) } }
                } else {
                    null
                },
                onDismiss = {
                    statusMessage = null
                    statusCopyText = null
                    statusSharePath = null
                },
            )
        }

        DsmgrPullToRefreshBox(
            isRefreshing = isLoading && entries.isNotEmpty(),
            onRefresh = { scope.launch { reload() } },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            when {
                (isLoading || !hasBeenActive) && entries.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                recursiveSearchEnabled && searchQuery.isNotBlank() && isSearchingRecursive -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                filteredEntries.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (searchQuery.isBlank()) s.filesEmptyDir else s.filesNoMatch,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                else -> {
                    val countText = if (searchQuery.isBlank()) {
                        s.filesTotalItems(uniqueEntries.size)
                    } else {
                        "${filteredEntries.size} / ${uniqueEntries.size}"
                    }
                    val sortLabel = when (sortBy) {
                        FileSortBy.NAME -> s.filesSortName
                        FileSortBy.SIZE -> s.filesSortSize
                        FileSortBy.MTIME -> s.filesSortTime
                    } + if (sortAsc) " ↑" else " ↓"
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = countText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Box {
                                TextButton(
                                    onClick = { showSortMenu = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Icon(
                                        imageVector = DsmgrIcons.Sort,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = sortLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(start = 4.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false },
                                ) {
                                    listOf(
                                        FileSortBy.NAME to s.filesSortName,
                                        FileSortBy.SIZE to s.filesSortSize,
                                        FileSortBy.MTIME to s.filesSortTime,
                                    ).forEach { (option, label) ->
                                        val selected = sortBy == option
                                        val suffix = if (selected) (if (sortAsc) " ↑" else " ↓") else ""
                                        DropdownMenuItem(
                                            text = { Text("$label$suffix") },
                                            onClick = {
                                                if (selected) {
                                                    sortAsc = !sortAsc
                                                } else {
                                                    sortByName = option.name
                                                    sortAsc = option == FileSortBy.NAME
                                                }
                                                showSortMenu = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(bottom = bottomDockPadding),
                        ) {
                            items(filteredEntries, key = { it.path }) { entry ->
                            FileEntryRow(
                                entry = entry,
                                s = s,
                                isShareRoot = currentPath == null,
                                onClick = {
                                    when {
                                        entry.isDirectory -> navigateTo(entry.path, restoreScroll = false)
                                        isImagePreviewable(entry.name) -> openImagePreview(entry)
                                        isTextPreviewable(entry.name) -> openTextPreview(entry)
                                        else -> inspectingEntry = entry
                                    }
                                },
                                onPreviewText = {
                                    if (isImagePreviewable(entry.name)) openImagePreview(entry)
                                    else openTextPreview(entry)
                                },
                                onDownload = {
                                    errorText = null
                                    statusCopyText = null
                                    statusSharePath = null
                                    statusMessage = s.filesDownloading(entry.name)
                                    scope.launch {
                                        val task = transferRepository.downloadFile(entry.path, entry.name)
                                        if (task.status == TransferStatus.COMPLETED) {
                                            errorText = null
                                            statusCopyText = null
                                            statusSharePath = task.localPath
                                            statusMessage = s.filesDownloadedTo(task.localPath.orEmpty())
                                        } else {
                                            statusMessage = null
                                            statusSharePath = null
                                            val errMsg = task.error?.let { s.errorMessage(it) } ?: task.errorMessage.orEmpty()
                                            errorText = s.filesDownloadFailed(errMsg)
                                        }
                                    }
                                },
                                onCreateShare = {
                                    scope.launch {
                                        when (val res = fileStationRepository.createSharingLink(entry.path)) {
                                            is DsmResult.Success -> {
                                                errorText = null
                                                statusSharePath = null
                                                statusMessage = s.filesShareCreated(res.data.url)
                                                statusCopyText = res.data.url
                                            }
                                            is DsmResult.Failure -> {
                                                statusMessage = null
                                                statusCopyText = null
                                                statusSharePath = null
                                                errorText = s.filesShareCreateFailed(s.errorMessage(res.error))
                                            }
                                        }
                                    }
                                },
                                onRename = { renamingEntry = entry },
                                onDelete = { deletingEntry = entry },
                                onInspect = { inspectingEntry = entry },
                                onMove = { folderPickerAction = "move" to entry },
                                onCopy = { folderPickerAction = "copy" to entry },
                                onCompress = { compressingEntry = entry },
                                onExtract = { folderPickerAction = "extract" to entry },
                            )
                            HorizontalDivider()
                        }
                        }
                    }
                }
            }
        }
        }
    }

    if (showCreateFolderDialog && currentPath != null) {
        TextInputDialog(
            title = s.filesCreateFolder,
            label = s.filesFolderNameLabel,
            initialValue = "",
            confirmText = s.filesCreateAction,
            s = s,
            onDismiss = { showCreateFolderDialog = false },
            onConfirm = { name ->
                val parent = currentPath ?: return@TextInputDialog
                showCreateFolderDialog = false
                scope.launch {
                    when (val result = fileStationRepository.createFolder(parent, name)) {
                        is DsmResult.Success -> {
                            fileStationRepository.invalidateDirectory(parent)
                            if (currentPath == parent) reload(parent)
                        }
                        is DsmResult.Failure -> errorText = s.filesFolderCreateFailed(s.errorMessage(result.error))
                    }
                }
            },
        )
    }

    if (showUploadTextDialog && currentPath != null) {
        UploadTextFileDialog(
            s = s,
            onDismiss = { showUploadTextDialog = false },
            onUpload = { fileName, content ->
                val parent = currentPath ?: return@UploadTextFileDialog
                showUploadTextDialog = false
                statusCopyText = null
                statusSharePath = null
                statusMessage = s.filesUploading(fileName)
                scope.launch {
                    val task = transferRepository.uploadTextFile(parent, fileName, content)
                    if (task.status == TransferStatus.COMPLETED) {
                        statusSharePath = null
                        statusMessage = s.filesUploaded(fileName)
                        fileStationRepository.invalidateDirectory(parent)
                        if (currentPath == parent) {
                            reload(parent)
                        }
                    } else {
                        statusMessage = null
                        val errMsg = task.error?.let { s.errorMessage(it) } ?: task.errorMessage.orEmpty()
                        errorText = s.filesUploadFailed(errMsg)
                    }
                }
            },
        )
    }

    if (showSharingDialog) {
        AlertDialog(
            onDismissRequest = { showSharingDialog = false },
            title = { Text(s.filesSharingDialogTitle(sharingLinks.size)) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    when {
                        isLoadingShares -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        sharingLinks.isEmpty() -> Text(s.filesNoSharingLinks, style = MaterialTheme.typography.bodySmall)
                        else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            sharingLinks.forEachIndexed { idx, link ->
                                if (idx > 0) HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(link.name.ifBlank { link.path }, style = MaterialTheme.typography.bodyMedium)
                                        SelectionContainer {
                                            Text(link.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    DsmgrCopyIconButton(
                                        textToCopy = link.url,
                                        contentDescription = s.commonCopy,
                                    )
                                    if (deletingShareLinkId == link.id) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        IconButton(
                                            enabled = deletingShareLinkId == null,
                                            onClick = { deletingShareLink = link },
                                        ) {
                                            Icon(DsmgrIcons.Delete, contentDescription = s.commonDelete)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSharingDialog = false }) { Text(s.commonClose) }
            },
        )
    }

    deletingShareLink?.let { link ->
        AlertDialog(
            onDismissRequest = { deletingShareLink = null },
            title = { Text(s.commonDelete) },
            text = { Text(s.filesDeleteShareConfirm(link.name.ifBlank { link.path })) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingShareLink = null
                        scope.launch {
                            deletingShareLinkId = link.id
                            try {
                                when (val res = fileStationRepository.deleteSharingLink(link.id)) {
                                    is DsmResult.Success -> loadSharingLinks()
                                    is DsmResult.Failure -> errorText = s.filesShareDeleteFailed(s.errorMessage(res.error))
                                }
                            } finally {
                                deletingShareLinkId = null
                            }
                        }
                    },
                ) {
                    Text(s.commonDelete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingShareLink = null }) { Text(s.commonCancel) }
            },
        )
    }

    if (showTransfersDialog) {
        AlertDialog(
            onDismissRequest = { showTransfersDialog = false },
            title = { Text(s.filesTransferDialogTitle(transferTasks.size)) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 80.dp, max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (transferTasks.isEmpty()) {
                        Text(s.filesNoTransfers, style = MaterialTheme.typography.bodySmall)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            transferTasks.forEachIndexed { idx, task ->
                                if (idx > 0) HorizontalDivider()
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    val dirLabel = if (task.direction == TransferDirection.DOWNLOAD) s.filesDirDownload else s.filesDirUpload
                                    val stLabel = when (task.status) {
                                        TransferStatus.RUNNING -> s.filesStatusRunning
                                        TransferStatus.COMPLETED -> s.filesStatusCompleted
                                        TransferStatus.FAILED -> s.filesStatusFailed
                                    }
                                    Text("[$dirLabel · $stLabel] ${task.fileName}", style = MaterialTheme.typography.bodyMedium)
                                    task.localPath?.let { savedPath ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = s.filesSavedAt(savedPath),
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (task.status == TransferStatus.COMPLETED && task.direction == TransferDirection.DOWNLOAD) {
                                                TextButton(
                                                    onClick = { scope.launch { shareOrOpenLocalFile(savedPath) } },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                ) {
                                                    Text(s.commonShareOrOpen, style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    }
                                    val localizedTaskErr = task.error?.let { s.errorMessage(it) } ?: task.errorMessage
                                    localizedTaskErr?.let {
                                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTransfersDialog = false }) { Text(s.commonClose) }
            },
            dismissButton = {
                if (transferTasks.isNotEmpty()) {
                    TextButton(onClick = { transferRepository.clearCompleted() }) { Text(s.filesClearCompleted) }
                }
            },
        )
    }

    previewEntry?.let { targetEntry ->
        val canEdit = !isLoadingPreview && previewError == null && currentPath != null && previewContent != null &&
            !previewContent.orEmpty().contains("...（内容过长，已截断预览）")
        AlertDialog(
            onDismissRequest = { if (!isSavingPreview) closeTextPreview() },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = s.filesPreviewTitle(targetEntry.name),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (!isLoadingPreview && previewError == null && !previewContent.isNullOrEmpty()) {
                        DsmgrCopyIconButton(
                            textToCopy = if (isEditingPreview) editedPreviewContent else previewContent.orEmpty(),
                            contentDescription = s.commonCopy,
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (previewSaveError != null) {
                        DsmgrBanner(
                            text = previewSaveError.orEmpty(),
                            isError = true,
                            onDismiss = { previewSaveError = null },
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 400.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        when {
                            isLoadingPreview -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                            previewError != null -> Text(
                                text = previewError.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            isEditingPreview -> OutlinedTextField(
                                value = editedPreviewContent,
                                onValueChange = {
                                    editedPreviewContent = it
                                    previewSaveError = null
                                },
                                enabled = !isSavingPreview,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp),
                            )
                            else -> SelectionContainer {
                                Text(
                                    text = previewContent.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (isEditingPreview) {
                    TextButton(
                        enabled = !isSavingPreview,
                        onClick = {
                            val parent = parentPathOf(targetEntry.path) ?: currentPath ?: return@TextButton
                            scope.launch {
                                isSavingPreview = true
                                previewSaveError = null
                                try {
                                    val task = transferRepository.uploadTextFile(parent, targetEntry.name, editedPreviewContent)
                                    if (task.status == TransferStatus.COMPLETED) {
                                        previewContent = editedPreviewContent
                                        isEditingPreview = false
                                        statusCopyText = null
                                        statusSharePath = null
                                        statusMessage = s.filesTextSaved
                                        fileStationRepository.invalidateDirectory(parent)
                                        if (currentPath == parent) reload(parent)
                                    } else {
                                        val errMsg = task.error?.let { s.errorMessage(it) } ?: task.errorMessage.orEmpty()
                                        previewSaveError = s.filesUploadFailed(errMsg)
                                    }
                                } finally {
                                    isSavingPreview = false
                                }
                            }
                        },
                    ) {
                        Text(if (isSavingPreview) s.commonSaving else s.commonSave)
                    }
                } else {
                    TextButton(onClick = { closeTextPreview() }) { Text(s.commonClose) }
                }
            },
            dismissButton = {
                if (isEditingPreview) {
                    TextButton(
                        enabled = !isSavingPreview,
                        onClick = {
                            editedPreviewContent = previewContent.orEmpty()
                            previewSaveError = null
                            isEditingPreview = false
                        },
                    ) { Text(s.commonCancel) }
                } else if (canEdit) {
                    TextButton(onClick = { isEditingPreview = true }) { Text(s.commonEdit) }
                }
            },
        )
    }

    imagePreviewEntry?.let { targetImage ->
        FullScreenOverlay {
            PlatformDarkSystemBarsEffect(darkBackground = true)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                when {
                    isLoadingImagePreview -> CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    imagePreviewError != null -> Text(
                        text = imagePreviewError.orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                    imagePreviewBytes != null -> AsyncImage(
                        model = imagePreviewBytes,
                        contentDescription = targetImage.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(vertical = 56.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Color.Black.copy(alpha = 0.6f))
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    IconButton(onClick = { closeImagePreview() }) {
                        Icon(
                            imageVector = DsmgrIcons.Close,
                            contentDescription = s.commonClose,
                            tint = Color.White,
                        )
                    }
                    Text(
                        text = targetImage.name,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            val entry = targetImage
                            closeImagePreview()
                            errorText = null
                            statusCopyText = null
                            statusSharePath = null
                            statusMessage = s.filesDownloading(entry.name)
                            scope.launch {
                                val task = transferRepository.downloadFile(entry.path, entry.name)
                                if (task.status == TransferStatus.COMPLETED) {
                                    statusSharePath = task.localPath
                                    statusMessage = s.filesDownloadedTo(task.localPath.orEmpty())
                                } else {
                                    statusMessage = null
                                    statusSharePath = null
                                    val errMsg = task.error?.let { s.errorMessage(it) } ?: task.errorMessage.orEmpty()
                                    errorText = s.filesDownloadFailed(errMsg)
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = DsmgrIcons.Download,
                            contentDescription = s.filesMenuDownload,
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }

    renamingEntry?.let { target ->
        TextInputDialog(
            title = s.filesRenameTitle,
            label = s.filesNewNameLabel,
            initialValue = target.name,
            confirmText = s.commonConfirm,
            s = s,
            onDismiss = { renamingEntry = null },
            onConfirm = { newName ->
                renamingEntry = null
                val parent = currentPath
                scope.launch {
                    when (val result = fileStationRepository.rename(target.path, newName)) {
                        is DsmResult.Success -> {
                            val oldPrefix = "${target.path.trimEnd('/')}/"
                            val parentPrefix = parentPathOf(target.path)?.trimEnd('/').orEmpty()
                            val newPath = "$parentPrefix/$newName"
                            recursiveResults = recursiveResults?.mapNotNull { item ->
                                when {
                                    item.path == target.path -> item.copy(name = newName, path = newPath)
                                    item.path.startsWith(oldPrefix) -> item.copy(
                                        path = "$newPath/${item.path.removePrefix(oldPrefix)}",
                                    )
                                    else -> item
                                }
                            }
                            fileStationRepository.invalidateDirectory(parent)
                            if (currentPath == parent) reload(parent)
                        }
                        is DsmResult.Failure -> {
                            statusMessage = null
                            errorText = s.filesRenameFailed(s.errorMessage(result.error))
                        }
                    }
                }
            },
        )
    }

    deletingEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingEntry = null },
            title = { Text(s.filesDeleteTitle) },
            text = { Text(s.filesDeleteConfirm(target.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingEntry = null
                        val parent = currentPath
                        scope.launch {
                            when (val result = fileStationRepository.delete(target.path)) {
                                is DsmResult.Success -> {
                                    val prefix = "${target.path.trimEnd('/')}/"
                                    recursiveResults = recursiveResults?.filterNot {
                                        it.path == target.path || it.path.startsWith(prefix)
                                    }
                                    fileStationRepository.invalidateDirectory(parent)
                                    if (currentPath == parent) reload(parent)
                                }
                                is DsmResult.Failure -> {
                                    statusMessage = null
                                    errorText = s.filesDeleteFailed(s.errorMessage(result.error))
                                }
                            }
                        }
                    },
                ) {
                    Text(s.commonDelete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingEntry = null }) { Text(s.commonCancel) }
            },
        )
    }

    folderPickerAction?.let { (actionType, targetEntry) ->
        val actionTitle = when (actionType) {
            "move" -> s.filesMenuMove
            "copy" -> s.filesMenuCopy
            else -> s.filesMenuExtract
        }
        FolderPickerDialog(
            title = s.filesFolderPickerTitle(actionTitle),
            initialPath = currentPath,
            forbiddenPrefixPath = if (actionType == "move" || actionType == "copy") targetEntry.path else null,
            s = s,
            fileStationRepository = fileStationRepository,
            onDismiss = { folderPickerAction = null },
            onSelect = { destPath ->
                if (isRunningFileTask) return@FolderPickerDialog
                folderPickerAction = null
                val originPath = currentPath
                scope.launch {
                    isRunningFileTask = true
                    errorText = null
                    statusCopyText = null
                    statusSharePath = null
                    statusMessage = s.filesTaskRunning(actionTitle)
                    try {
                        val res = when (actionType) {
                            "move" -> fileStationRepository.copyOrMove(listOf(targetEntry.path), destPath, removeSrc = true)
                            "copy" -> fileStationRepository.copyOrMove(listOf(targetEntry.path), destPath, removeSrc = false)
                            else -> fileStationRepository.extractArchive(targetEntry.path, destPath)
                        }
                        when (res) {
                            is DsmResult.Success -> {
                                if (actionType == "move") {
                                    val prefix = "${targetEntry.path.trimEnd('/')}/"
                                    recursiveResults = recursiveResults?.filterNot {
                                        it.path == targetEntry.path || it.path.startsWith(prefix)
                                    }
                                }
                                statusMessage = s.actionSucceeded(actionTitle, targetEntry.name)
                                if (currentPath == originPath || currentPath == destPath) {
                                    reload(currentPath)
                                }
                            }
                            is DsmResult.Failure -> {
                                statusMessage = null
                                errorText = s.errorMessage(res.error)
                            }
                        }
                    } finally {
                        isRunningFileTask = false
                    }
                }
            },
        )
    }

    compressingEntry?.let { targetEntry ->
        val defaultZipName = if (targetEntry.isDirectory) {
            "${targetEntry.name}.zip"
        } else {
            "${targetEntry.name.substringBeforeLast('.').ifBlank { targetEntry.name }}.zip"
        }
        TextInputDialog(
            title = s.filesCompressTitle,
            label = s.filesCompressNameLabel,
            initialValue = defaultZipName,
            confirmText = s.commonConfirm,
            s = s,
            onDismiss = { compressingEntry = null },
            onConfirm = { rawName ->
                if (isRunningFileTask) return@TextInputDialog
                compressingEntry = null
                val parent = parentPathOf(targetEntry.path) ?: currentPath ?: return@TextInputDialog
                val zipName = if (rawName.endsWith(".zip", ignoreCase = true)) rawName else "$rawName.zip"
                val destFile = "${parent.trimEnd('/')}/$zipName"
                scope.launch {
                    isRunningFileTask = true
                    errorText = null
                    statusCopyText = null
                    statusSharePath = null
                    statusMessage = s.filesTaskRunning(s.filesMenuCompress)
                    try {
                        when (val res = fileStationRepository.compressToZip(listOf(targetEntry.path), destFile)) {
                            is DsmResult.Success -> {
                                statusMessage = s.actionSucceeded(s.filesMenuCompress, zipName)
                                if (currentPath == parent) reload(parent)
                            }
                            is DsmResult.Failure -> {
                                statusMessage = null
                                errorText = s.errorMessage(res.error)
                            }
                        }
                    } finally {
                        isRunningFileTask = false
                    }
                }
            },
        )
    }

    if (showEmptyRecycleConfirm && currentPath != null) {
        val shareRoot = "/" + currentPath!!.trimStart('/').substringBefore('/')
        AlertDialog(
            onDismissRequest = { showEmptyRecycleConfirm = false },
            title = { Text(s.filesEmptyRecycleBin) },
            text = { Text(s.filesEmptyRecycleBinConfirm(shareRoot)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (isRunningFileTask) return@TextButton
                        showEmptyRecycleConfirm = false
                        val origin = currentPath
                        scope.launch {
                            isRunningFileTask = true
                            errorText = null
                            statusCopyText = null
                            statusSharePath = null
                            try {
                                when (val res = fileStationRepository.emptyRecycleBin(shareRoot)) {
                                    is DsmResult.Success -> {
                                        statusMessage = s.filesRecycleBinEmptied
                                        val recycleRoot = "${shareRoot.trimEnd('/')}/#recycle"
                                        if (origin != null && (origin == recycleRoot || origin.startsWith("$recycleRoot/"))) {
                                            if (currentPath == origin) {
                                                navigateTo(shareRoot, restoreScroll = false)
                                            }
                                        }
                                    }
                                    is DsmResult.Failure -> {
                                        statusMessage = null
                                        errorText = s.errorMessage(res.error)
                                    }
                                }
                            } finally {
                                isRunningFileTask = false
                            }
                        }
                    },
                ) {
                    Text(s.commonConfirm, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyRecycleConfirm = false }) { Text(s.commonCancel) }
            },
        )
    }

    inspectingEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { inspectingEntry = null },
            title = { Text(target.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SelectionContainer(modifier = Modifier.weight(1f)) {
                            Text("${s.filesInspectPath}: ${target.path}", style = MaterialTheme.typography.bodySmall)
                        }
                        DsmgrCopyIconButton(
                            textToCopy = target.path,
                            contentDescription = s.commonCopy,
                        )
                    }
                    Text(
                        "${s.filesInspectType}: ${if (target.isDirectory) s.filesTypeFolder else s.filesTypeFile}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (!target.isDirectory) {
                        Text("${s.filesInspectSize}: ${formatFileSize(target.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (target.owner.isNotBlank()) {
                        Text("${s.filesInspectOwner}: ${target.owner}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (target.description.isNotBlank()) {
                        Text("${s.filesInspectDesc}: ${target.description}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingEntry = null }) { Text(s.commonClose) }
            },
        )
    }
}

@Composable
private fun FolderPickerDialog(
    title: String,
    initialPath: String?,
    forbiddenPrefixPath: String? = null,
    s: DsmgrStrings,
    fileStationRepository: FileStationRepository,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    var browsePath by remember { mutableStateOf(initialPath) }
    var folders by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(browsePath) {
        isLoading = true
        loadError = null
        try {
            when (val res = fileStationRepository.listDirectory(browsePath)) {
                is DsmResult.Success -> folders = res.data
                    .filter { it.isDirectory }
                    .distinctBy { it.path }
                    .sortedBy { it.name.lowercase() }
                is DsmResult.Failure -> {
                    folders = emptyList()
                    loadError = s.errorMessage(res.error)
                }
            }
        } finally {
            isLoading = false
        }
    }

    val normalizedForbidden = forbiddenPrefixPath?.trimEnd('/')
    val isForbiddenDestination = browsePath != null && normalizedForbidden != null && (
        browsePath!!.trimEnd('/') == normalizedForbidden ||
            browsePath!!.trimEnd('/').startsWith("$normalizedForbidden/")
        )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (browsePath != null) {
                        IconButton(
                            onClick = { browsePath = parentPathOf(browsePath) },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(DsmgrIcons.ArrowBack, contentDescription = s.filesBackParent, modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(
                        text = browsePath ?: s.filesRootBreadcrumb,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                HorizontalDivider()
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        loadError != null -> Text(
                            text = loadError.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        folders.isEmpty() -> Text(
                            text = s.filesEmptyDir,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(folders, key = { it.path }) { folder ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { browsePath = folder.path }
                                        .padding(vertical = 10.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = DsmgrIcons.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        imageVector = DsmgrIcons.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = browsePath != null && !isForbiddenDestination,
                onClick = { browsePath?.let(onSelect) },
            ) {
                Text(s.filesSelectThisFolder)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.commonCancel) }
        },
    )
}

@Composable
private fun FileEntryRow(
    entry: FileEntry,
    s: DsmgrStrings,
    isShareRoot: Boolean,
    onClick: () -> Unit,
    onPreviewText: () -> Unit,
    onDownload: () -> Unit,
    onCreateShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onInspect: () -> Unit,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onCompress: () -> Unit,
    onExtract: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            Icon(
                imageVector = iconForEntry(entry),
                contentDescription = null,
                tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(28.dp),
            )
        },
        headlineContent = {
            Text(
                text = entry.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            val modifiedText = if (entry.modifiedEpochSeconds > 0L) {
                formatLocalEpochSeconds(entry.modifiedEpochSeconds)
            } else {
                ""
            }
            val subtitle = when {
                entry.isDirectory && entry.description.isNotBlank() -> entry.description
                entry.isDirectory && modifiedText.isNotEmpty() -> modifiedText
                entry.isDirectory -> entry.path
                modifiedText.isNotEmpty() -> "${formatFileSize(entry.sizeBytes)} · $modifiedText"
                else -> formatFileSize(entry.sizeBytes)
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(DsmgrIcons.MoreVert, contentDescription = null)
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(s.filesMenuInspect) },
                        onClick = {
                            menuExpanded = false
                            onInspect()
                        },
                    )
                    if (!entry.isDirectory) {
                        DropdownMenuItem(
                            text = { Text(s.filesMenuDownload) },
                            onClick = {
                                menuExpanded = false
                                onDownload()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(s.filesMenuPreview) },
                            onClick = {
                                menuExpanded = false
                                onPreviewText()
                            },
                        )
                    }
                    if (!isShareRoot) {
                        DropdownMenuItem(
                            text = { Text(s.filesMenuMove) },
                            onClick = {
                                menuExpanded = false
                                onMove()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(s.filesMenuCopy) },
                            onClick = {
                                menuExpanded = false
                                onCopy()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(s.filesMenuCompress) },
                            onClick = {
                                menuExpanded = false
                                onCompress()
                            },
                        )
                        if (!entry.isDirectory && isExtractableArchive(entry.name)) {
                            DropdownMenuItem(
                                text = { Text(s.filesMenuExtract) },
                                onClick = {
                                    menuExpanded = false
                                    onExtract()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(s.filesMenuShare) },
                            onClick = {
                                menuExpanded = false
                                onCreateShare()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(s.filesMenuRename) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(s.filesMenuDelete, color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun TextInputDialog(
    title: String,
    label: String,
    initialValue: String,
    confirmText: String,
    s: DsmgrStrings,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    val trimmed = text.trim()
    val isValid = isValidFileName(trimmed)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(label) },
                    singleLine = true,
                    isError = text.isNotEmpty() && !isValid,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (text.isNotEmpty() && !isValid) {
                    Text(
                        s.filesInvalidNameHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(trimmed) },
                enabled = isValid,
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.commonCancel) }
        },
    )
}

@Composable
private fun UploadTextFileDialog(
    s: DsmgrStrings,
    onDismiss: () -> Unit,
    onUpload: (fileName: String, content: String) -> Unit,
) {
    var fileName by remember { mutableStateOf("note.txt") }
    var content by remember { mutableStateOf("") }
    val trimmedName = fileName.trim()
    val isValid = isValidFileName(trimmedName)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.filesUploadDialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text(s.filesFileNameLabel) },
                    singleLine = true,
                    isError = fileName.isNotEmpty() && !isValid,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (fileName.isNotEmpty() && !isValid) {
                    Text(
                        s.filesInvalidNameHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text(s.filesContentLabel) },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onUpload(trimmedName, content) },
                enabled = isValid,
            ) {
                Text(s.filesUploadAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.commonCancel) }
        },
    )
}

private fun isValidFileName(name: String): Boolean {
    if (name.isBlank() || name == "." || name == "..") return false
    return !name.any { it == '/' || it == '\\' || it == '"' || it.code < 0x20 || it == '\u007F' }
}

private fun isTextPreviewable(name: String): Boolean {
    val ext = name.substringAfterLast('.', "").lowercase()
    return ext in setOf("txt", "md", "yml", "yaml", "json", "log", "conf", "sh", "xml", "ini", "properties", "py", "kt", "env", "csv")
}

private fun iconForEntry(entry: FileEntry): ImageVector {
    if (entry.isDirectory) return DsmgrIcons.Folder
    val ext = entry.name.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "jpg", "jpeg", "png", "gif", "webp", "heic" -> DsmgrIcons.Image
        "mp4", "mkv", "mov", "avi", "webm" -> DsmgrIcons.Video
        "mp3", "flac", "wav", "aac", "m4a" -> DsmgrIcons.Audio
        "zip", "tar", "gz", "7z", "rar" -> DsmgrIcons.Archive
        else -> DsmgrIcons.File
    }
}

private fun buildBreadcrumbs(path: String?, rootLabel: String): List<Pair<String, String?>> {
    val result = mutableListOf<Pair<String, String?>>(rootLabel to null)
    if (path.isNullOrBlank()) return result
    val segments = path.split('/').filter { it.isNotBlank() }
    var acc = ""
    segments.forEach { segment ->
        acc = "$acc/$segment"
        result.add(segment to acc)
    }
    return result
}

private fun parentPathOf(path: String?): String? {
    if (path.isNullOrBlank()) return null
    val idx = path.lastIndexOf('/')
    return if (idx <= 0) null else path.substring(0, idx)
}

private fun isExtractableArchive(fileName: String): Boolean {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return ext in setOf("zip", "tar", "gz", "tgz", "7z", "rar")
}

private fun isImagePreviewable(fileName: String): Boolean {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var idx = 0
    while (value >= 1024.0 && idx < units.lastIndex) {
        value /= 1024.0
        idx++
    }
    val rounded = (value * 10).toLong() / 10.0
    return "$rounded ${units[idx]}"
}
