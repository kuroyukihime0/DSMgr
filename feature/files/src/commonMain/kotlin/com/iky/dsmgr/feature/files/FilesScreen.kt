package com.iky.dsmgr.feature.files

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.FileStationRepository
import com.iky.dsmgr.core.data.TransferRepository
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.SharedLink
import com.iky.dsmgr.core.model.TransferDirection
import com.iky.dsmgr.core.model.TransferStatus
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrPageShell
import com.iky.dsmgr.core.ui.components.DsmgrSearchField
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.dsmgrColors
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
    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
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
    var previewTitle by remember { mutableStateOf<String?>(null) }
    var previewContent by remember { mutableStateOf<String?>(null) }
    var isLoadingPreview by remember { mutableStateOf(false) }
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

    fun openTextPreview(entry: FileEntry) {
        val seq = ++previewRequestSeq
        previewTitle = entry.name
        previewContent = null
        isLoadingPreview = true
        scope.launch {
            try {
                when (val res = fileStationRepository.readTextPreview(entry.path)) {
                    is DsmResult.Success -> if (seq == previewRequestSeq && previewTitle == entry.name) {
                        previewContent = res.data
                    }
                    is DsmResult.Failure -> if (seq == previewRequestSeq && previewTitle == entry.name) {
                        previewContent = s.filesPreviewFailed(s.errorMessage(res.error))
                    }
                }
            } finally {
                if (seq == previewRequestSeq) {
                    isLoadingPreview = false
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

    val uniqueEntries = remember(entries) {
        entries.distinctBy { it.path }
    }

    val filteredEntries = remember(uniqueEntries, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) uniqueEntries else uniqueEntries.filter { it.name.contains(q, ignoreCase = true) }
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

    backHandler(currentPath != null) {
        navigateTo(parentPathOf(currentPath), restoreScroll = true)
    }

    DsmgrPageShell(
        title = s.filesTitle,
        subtitle = currentPath ?: s.filesRootBreadcrumb,
        onBack = if (currentPath != null) {
            { navigateTo(parentPathOf(currentPath), restoreScroll = true) }
        } else {
            null
        },
        modifier = modifier,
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

        DsmgrSearchField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = s.filesSearchPlaceholder,
        )

        if (errorText != null) {
            DsmgrBanner(
                text = errorText.orEmpty(),
                isError = true,
                onDismiss = { errorText = null },
            )
        } else if (statusMessage != null) {
            DsmgrBanner(
                text = statusMessage.orEmpty(),
                isError = false,
                onDismiss = { statusMessage = null },
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                (isLoading || !hasBeenActive) && entries.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                filteredEntries.isEmpty() -> {
                    Text(
                        text = if (searchQuery.isBlank()) s.filesEmptyDir else s.filesNoMatch,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                else -> {
                    val countText = if (searchQuery.isBlank()) {
                        s.photosTotalItems(uniqueEntries.size)
                    } else {
                        "${filteredEntries.size} / ${uniqueEntries.size}"
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        Text(
                            text = countText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, bottom = 6.dp),
                        )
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
                                        isTextPreviewable(entry.name) -> openTextPreview(entry)
                                        else -> inspectingEntry = entry
                                    }
                                },
                                onPreviewText = { openTextPreview(entry) },
                                onDownload = {
                                    errorText = null
                                    statusMessage = s.filesDownloading(entry.name)
                                    scope.launch {
                                        val task = transferRepository.downloadFile(entry.path, entry.name)
                                        if (task.status == TransferStatus.COMPLETED) {
                                            errorText = null
                                            statusMessage = s.filesDownloadedTo(task.localPath.orEmpty())
                                        } else {
                                            statusMessage = null
                                            errorText = s.filesDownloadFailed(task.errorMessage.orEmpty())
                                        }
                                    }
                                },
                                onCreateShare = {
                                    scope.launch {
                                        when (val res = fileStationRepository.createSharingLink(entry.path)) {
                                            is DsmResult.Success -> {
                                                errorText = null
                                                statusMessage = s.filesShareCreated(res.data.url)
                                            }
                                            is DsmResult.Failure -> {
                                                statusMessage = null
                                                errorText = s.filesShareCreateFailed(s.errorMessage(res.error))
                                            }
                                        }
                                    }
                                },
                                onRename = { renamingEntry = entry },
                                onDelete = { deletingEntry = entry },
                                onInspect = { inspectingEntry = entry },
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
                statusMessage = s.filesUploading(fileName)
                scope.launch {
                    val task = transferRepository.uploadTextFile(parent, fileName, content)
                    if (task.status == TransferStatus.COMPLETED) {
                        statusMessage = s.filesUploaded(fileName)
                        fileStationRepository.invalidateDirectory(parent)
                        if (currentPath == parent) {
                            reload(parent)
                        }
                    } else {
                        errorText = s.filesUploadFailed(task.errorMessage.orEmpty())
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
                                        Text(link.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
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
            text = { Text(s.dockerDeleteConfirm(link.name.ifBlank { link.path })) },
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
                                    task.localPath?.let {
                                        Text(s.filesSavedAt(it), style = MaterialTheme.typography.labelSmall)
                                    }
                                    task.errorMessage?.let {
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

    previewTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { previewTitle = null },
            title = { Text(s.filesPreviewTitle(title)) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (isLoadingPreview) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else {
                        Text(
                            text = previewContent.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { previewTitle = null }) { Text(s.commonClose) }
            },
        )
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

    inspectingEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { inspectingEntry = null },
            title = { Text(target.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${s.filesInspectPath}: ${target.path}", style = MaterialTheme.typography.bodySmall)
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
        headlineContent = { Text(entry.name) },
        supportingContent = {
            val subtitle = when {
                entry.isDirectory && entry.description.isNotBlank() -> entry.description
                entry.isDirectory -> entry.path
                else -> formatFileSize(entry.sizeBytes)
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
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
    return !name.any { it == '/' || it == '\\' || it.code < 0x20 }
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
