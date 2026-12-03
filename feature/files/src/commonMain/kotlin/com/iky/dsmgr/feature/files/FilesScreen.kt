package com.iky.dsmgr.feature.files

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.iky.dsmgr.core.model.toLocalizedMessage
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun FilesScreen(
    modifier: Modifier = Modifier,
    fileStationRepository: FileStationRepository = koinInject(),
    transferRepository: TransferRepository = koinInject(),
) {
    val scope = rememberCoroutineScope()
    val transferTasks by transferRepository.tasks.collectAsState()

    var currentPath by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showUploadTextDialog by remember { mutableStateOf(false) }
    var showTransfersDialog by remember { mutableStateOf(false) }
    var showSharingDialog by remember { mutableStateOf(false) }
    var sharingLinks by remember { mutableStateOf<List<SharedLink>>(emptyList()) }
    var isLoadingShares by remember { mutableStateOf(false) }

    var renamingEntry by remember { mutableStateOf<FileEntry?>(null) }
    var deletingEntry by remember { mutableStateOf<FileEntry?>(null) }
    var inspectingEntry by remember { mutableStateOf<FileEntry?>(null) }
    var previewTitle by remember { mutableStateOf<String?>(null) }
    var previewContent by remember { mutableStateOf<String?>(null) }
    var isLoadingPreview by remember { mutableStateOf(false) }
    var listRequestSeq by remember { mutableStateOf(0) }

    suspend fun reload(path: String? = currentPath) {
        val seq = ++listRequestSeq
        isLoading = true
        try {
            when (val result = fileStationRepository.listDirectory(path)) {
                is DsmResult.Success -> if (seq == listRequestSeq) {
                    entries = result.data
                    errorText = null
                }
                is DsmResult.Failure -> if (seq == listRequestSeq) {
                    errorText = "加载失败：${result.error.toLocalizedMessage()}"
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
                is DsmResult.Failure -> errorText = "加载共享链接失败：${res.error.toLocalizedMessage()}"
            }
        } finally {
            isLoadingShares = false
        }
    }

    fun openTextPreview(entry: FileEntry) {
        previewTitle = entry.name
        previewContent = null
        isLoadingPreview = true
        scope.launch {
            try {
                when (val res = fileStationRepository.readTextPreview(entry.path)) {
                    is DsmResult.Success -> previewContent = res.data
                    is DsmResult.Failure -> previewContent = "预览失败：${res.error.toLocalizedMessage()}"
                }
            } finally {
                isLoadingPreview = false
            }
        }
    }

    LaunchedEffect(currentPath) {
        searchQuery = ""
        reload(currentPath)
    }

    val filteredEntries = remember(entries, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) entries else entries.filter { it.name.contains(q, ignoreCase = true) }
    }

    val breadcrumbs = remember(currentPath) {
        buildBreadcrumbs(currentPath)
    }

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (currentPath != null) {
                    IconButton(onClick = { currentPath = parentPathOf(currentPath) }) {
                        Icon(DsmgrIcons.ArrowBack, contentDescription = "返回上一级")
                    }
                }
                Text("文件管理", style = MaterialTheme.typography.headlineSmall)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (currentPath != null) {
                    IconButton(onClick = { showCreateFolderDialog = true }) {
                        Icon(DsmgrIcons.CreateNewFolder, contentDescription = "新建文件夹")
                    }
                    IconButton(onClick = { showUploadTextDialog = true }) {
                        Icon(DsmgrIcons.Add, contentDescription = "新建并上传文本")
                    }
                }
                IconButton(
                    onClick = {
                        showSharingDialog = true
                        scope.launch { loadSharingLinks() }
                    },
                ) {
                    Icon(DsmgrIcons.People, contentDescription = "共享链接管理")
                }
                IconButton(onClick = { showTransfersDialog = true }) {
                    Icon(DsmgrIcons.Download, contentDescription = "传输队列 (${transferTasks.size})")
                }
                IconButton(
                    onClick = { scope.launch { reload() } },
                    enabled = !isLoading,
                ) {
                    Icon(DsmgrIcons.Refresh, contentDescription = "刷新")
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            breadcrumbs.forEach { (label, path) ->
                AssistChip(
                    onClick = { currentPath = path },
                    label = { Text(label) },
                )
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("在当前目录筛选文件名...") },
            leadingIcon = { Icon(DsmgrIcons.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        if (statusMessage != null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = statusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (errorText != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = errorText.orEmpty(),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                isLoading && entries.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                filteredEntries.isEmpty() -> {
                    Text(
                        text = if (searchQuery.isBlank()) "当前目录为空" else "未找到匹配的文件",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                else -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(filteredEntries, key = { it.path }) { entry ->
                            FileEntryRow(
                                entry = entry,
                                isShareRoot = currentPath == null,
                                onClick = {
                                    when {
                                        entry.isDirectory -> currentPath = entry.path
                                        isTextPreviewable(entry.name) -> openTextPreview(entry)
                                        else -> inspectingEntry = entry
                                    }
                                },
                                onPreviewText = { openTextPreview(entry) },
                                onDownload = {
                                    statusMessage = "开始下载「${entry.name}」..."
                                    scope.launch {
                                        val task = transferRepository.downloadFile(entry.path, entry.name)
                                        statusMessage = if (task.status == TransferStatus.COMPLETED) {
                                            "已下载至：${task.localPath}"
                                        } else {
                                            "下载失败：${task.errorMessage}"
                                        }
                                    }
                                },
                                onCreateShare = {
                                    scope.launch {
                                        when (val res = fileStationRepository.createSharingLink(entry.path)) {
                                            is DsmResult.Success -> statusMessage = "共享链接：${res.data.url}"
                                            is DsmResult.Failure -> errorText = "创建共享链接失败：${res.error.toLocalizedMessage()}"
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

    if (showCreateFolderDialog && currentPath != null) {
        TextInputDialog(
            title = "新建文件夹",
            label = "文件夹名称",
            initialValue = "",
            confirmText = "创建",
            onDismiss = { showCreateFolderDialog = false },
            onConfirm = { name ->
                val parent = currentPath ?: return@TextInputDialog
                showCreateFolderDialog = false
                scope.launch {
                    when (val result = fileStationRepository.createFolder(parent, name)) {
                        is DsmResult.Success -> reload(parent)
                        is DsmResult.Failure -> errorText = "创建失败：${result.error.toLocalizedMessage()}"
                    }
                }
            },
        )
    }

    if (showUploadTextDialog && currentPath != null) {
        UploadTextFileDialog(
            onDismiss = { showUploadTextDialog = false },
            onUpload = { fileName, content ->
                val parent = currentPath ?: return@UploadTextFileDialog
                showUploadTextDialog = false
                statusMessage = "正在上传「$fileName」..."
                scope.launch {
                    val task = transferRepository.uploadTextFile(parent, fileName, content)
                    if (task.status == TransferStatus.COMPLETED) {
                        statusMessage = "已上传「$fileName」"
                        reload(parent)
                    } else {
                        errorText = "上传失败：${task.errorMessage}"
                    }
                }
            },
        )
    }

    if (showSharingDialog) {
        AlertDialog(
            onDismissRequest = { showSharingDialog = false },
            title = { Text("共享链接管理 (${sharingLinks.size})") },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    when {
                        isLoadingShares -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        sharingLinks.isEmpty() -> Text("暂无共享链接", style = MaterialTheme.typography.bodySmall)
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
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                when (val res = fileStationRepository.deleteSharingLink(link.id)) {
                                                    is DsmResult.Success -> loadSharingLinks()
                                                    is DsmResult.Failure -> errorText = "删除共享链接失败：${res.error.toLocalizedMessage()}"
                                                }
                                            }
                                        },
                                    ) {
                                        Icon(DsmgrIcons.Delete, contentDescription = "删除链接")
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSharingDialog = false }) { Text("关闭") }
            },
        )
    }

    if (showTransfersDialog) {
        AlertDialog(
            onDismissRequest = { showTransfersDialog = false },
            title = { Text("传输队列 (${transferTasks.size})") },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 80.dp, max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (transferTasks.isEmpty()) {
                        Text("暂无传输记录", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            transferTasks.forEachIndexed { idx, task ->
                                if (idx > 0) HorizontalDivider()
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    val dirLabel = if (task.direction == TransferDirection.DOWNLOAD) "下载" else "上传"
                                    val stLabel = when (task.status) {
                                        TransferStatus.RUNNING -> "进行中"
                                        TransferStatus.COMPLETED -> "已完成"
                                        TransferStatus.FAILED -> "失败"
                                    }
                                    Text("[$dirLabel · $stLabel] ${task.fileName}", style = MaterialTheme.typography.bodyMedium)
                                    task.localPath?.let {
                                        Text("已保存：$it", style = MaterialTheme.typography.labelSmall)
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
                TextButton(onClick = { showTransfersDialog = false }) { Text("关闭") }
            },
            dismissButton = {
                if (transferTasks.isNotEmpty()) {
                    TextButton(onClick = { transferRepository.clearCompleted() }) { Text("清空已完成") }
                }
            },
        )
    }

    previewTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { previewTitle = null },
            title = { Text("预览：$title") },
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
                TextButton(onClick = { previewTitle = null }) { Text("关闭") }
            },
        )
    }

    renamingEntry?.let { target ->
        TextInputDialog(
            title = "重命名",
            label = "新名称",
            initialValue = target.name,
            confirmText = "确定",
            onDismiss = { renamingEntry = null },
            onConfirm = { newName ->
                renamingEntry = null
                scope.launch {
                    when (val result = fileStationRepository.rename(target.path, newName)) {
                        is DsmResult.Success -> reload()
                        is DsmResult.Failure -> errorText = "重命名失败：${result.error.toLocalizedMessage()}"
                    }
                }
            },
        )
    }

    deletingEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingEntry = null },
            title = { Text("确认删除") },
            text = { Text("确定要永久删除「${target.name}」吗？此操作无法撤销。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingEntry = null
                        scope.launch {
                            when (val result = fileStationRepository.delete(target.path)) {
                                is DsmResult.Success -> reload()
                                is DsmResult.Failure -> errorText = "删除失败：${result.error.toLocalizedMessage()}"
                            }
                        }
                    },
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingEntry = null }) { Text("取消") }
            },
        )
    }

    inspectingEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { inspectingEntry = null },
            title = { Text(target.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("路径：${target.path}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "类型：${if (target.isDirectory) "文件夹" else "文件"}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (!target.isDirectory) {
                        Text("大小：${formatFileSize(target.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (target.owner.isNotBlank()) {
                        Text("所有者：${target.owner}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (target.description.isNotBlank()) {
                        Text("描述：${target.description}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingEntry = null }) { Text("关闭") }
            },
        )
    }
}

@Composable
private fun FileEntryRow(
    entry: FileEntry,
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
                    Icon(DsmgrIcons.MoreVert, contentDescription = "更多操作")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("查看详情") },
                        onClick = {
                            menuExpanded = false
                            onInspect()
                        },
                    )
                    if (!entry.isDirectory) {
                        DropdownMenuItem(
                            text = { Text("下载到本地") },
                            onClick = {
                                menuExpanded = false
                                onDownload()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("文本预览") },
                            onClick = {
                                menuExpanded = false
                                onPreviewText()
                            },
                        )
                    }
                    if (!isShareRoot) {
                        DropdownMenuItem(
                            text = { Text("创建共享链接") },
                            onClick = {
                                menuExpanded = false
                                onCreateShare()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("重命名") },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("删除", color = MaterialTheme.colorScheme.error) },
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
                        "名称不能包含 / \\ 控制字符，也不能为 . 或 ..",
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
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun UploadTextFileDialog(
    onDismiss: () -> Unit,
    onUpload: (fileName: String, content: String) -> Unit,
) {
    var fileName by remember { mutableStateOf("note.txt") }
    var content by remember { mutableStateOf("") }
    val trimmedName = fileName.trim()
    val isValid = isValidFileName(trimmedName)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建并上传文本文件") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("文件名") },
                    singleLine = true,
                    isError = fileName.isNotEmpty() && !isValid,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("文件内容") },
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
                Text("上传")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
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

private fun buildBreadcrumbs(path: String?): List<Pair<String, String?>> {
    val result = mutableListOf<Pair<String, String?>>("共享文件夹" to null)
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
