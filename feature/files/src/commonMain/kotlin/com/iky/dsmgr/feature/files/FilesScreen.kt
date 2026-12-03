package com.iky.dsmgr.feature.files

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoFile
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.FileStationRepository
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.FileEntry
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun FilesScreen(
    modifier: Modifier = Modifier,
    fileStationRepository: FileStationRepository = koinInject(),
) {
    val scope = rememberCoroutineScope()

    var currentPath by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renamingEntry by remember { mutableStateOf<FileEntry?>(null) }
    var deletingEntry by remember { mutableStateOf<FileEntry?>(null) }
    var inspectingEntry by remember { mutableStateOf<FileEntry?>(null) }

    suspend fun reload(path: String? = currentPath) {
        isLoading = true
        errorText = null
        when (val result = fileStationRepository.listDirectory(path)) {
            is DsmResult.Success -> entries = result.data
            is DsmResult.Failure -> errorText = "加载失败：${result.error}"
        }
        isLoading = false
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
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回上一级")
                    }
                }
                Text("文件管理", style = MaterialTheme.typography.headlineSmall)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (currentPath != null) {
                    IconButton(onClick = { showCreateFolderDialog = true }) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = "新建文件夹")
                    }
                }
                IconButton(
                    onClick = { scope.launch { reload() } },
                    enabled = !isLoading,
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "刷新")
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
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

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
                                    if (entry.isDirectory) {
                                        currentPath = entry.path
                                    } else {
                                        inspectingEntry = entry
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
                        is DsmResult.Failure -> errorText = "创建失败：${result.error}"
                    }
                }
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
                        is DsmResult.Failure -> errorText = "重命名失败：${result.error}"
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
                                is DsmResult.Failure -> errorText = "删除失败：${result.error}"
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
                    Icon(Icons.Default.MoreVert, contentDescription = "更多操作")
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
                    if (!isShareRoot) {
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank(),
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun iconForEntry(entry: FileEntry): ImageVector {
    if (entry.isDirectory) return Icons.Default.Folder
    val ext = entry.name.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "jpg", "jpeg", "png", "gif", "webp", "heic" -> Icons.Default.Image
        "mp4", "mkv", "mov", "avi", "webm" -> Icons.Default.VideoFile
        "mp3", "flac", "wav", "aac", "m4a" -> Icons.Default.AudioFile
        "zip", "tar", "gz", "7z", "rar" -> Icons.Default.FolderZip
        else -> Icons.AutoMirrored.Filled.InsertDriveFile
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
