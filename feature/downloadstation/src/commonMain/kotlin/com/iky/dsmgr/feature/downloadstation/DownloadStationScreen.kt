package com.iky.dsmgr.feature.downloadstation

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.DownloadStationRepository
import com.iky.dsmgr.core.model.DownloadTask
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.toLocalizedMessage
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class DownloadFilter(val label: String) {
    ALL("全部"),
    ACTIVE("下载中"),
    PAUSED("已暂停"),
    FINISHED("已完成"),
}

@Composable
fun DownloadStationScreen(
    modifier: Modifier = Modifier,
    repository: DownloadStationRepository = koinInject(),
) {
    val scope = rememberCoroutineScope()

    var tasks by remember { mutableStateOf<List<DownloadTask>>(emptyList()) }
    var filter by remember { mutableStateOf(DownloadFilter.ALL) }
    var isLoading by remember { mutableStateOf(false) }
    var busyTaskIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var deletingTask by remember { mutableStateOf<DownloadTask?>(null) }

    suspend fun reload() {
        isLoading = true
        try {
            when (val result = repository.listTasks()) {
                is DsmResult.Success -> {
                    tasks = result.data
                    errorText = null
                }
                is DsmResult.Failure -> {
                    errorText = when (result.error) {
                        is DsmError.ApiUnsupported -> "目标 NAS 未安装或未启用 Download Station 套件"
                        else -> "加载下载任务失败：${result.error.toLocalizedMessage()}"
                    }
                }
            }
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            reload()
            delay(5_000L)
        }
    }

    val filtered = remember(tasks, filter) {
        when (filter) {
            DownloadFilter.ALL -> tasks
            DownloadFilter.ACTIVE -> tasks.filter { it.isDownloading }
            DownloadFilter.PAUSED -> tasks.filter { it.isPaused }
            DownloadFilter.FINISHED -> tasks.filter { it.isFinished }
        }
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
            Column {
                Text("下载中心", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Download Station (${tasks.size} 个任务)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showCreateDialog = true }) {
                    Icon(DsmgrIcons.Add, contentDescription = "新增下载任务")
                }
                IconButton(
                    onClick = { scope.launch { reload() } },
                    enabled = !isLoading,
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(DsmgrIcons.Refresh, contentDescription = "刷新任务")
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DownloadFilter.entries.forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = { filter = option },
                    label = { Text(option.label) },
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
                isLoading && tasks.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                filtered.isEmpty() -> {
                    Text(
                        text = "暂无下载任务",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(filtered, key = { it.id }) { task ->
                            DownloadTaskCard(
                                task = task,
                                isBusy = task.id in busyTaskIds,
                                onPauseResume = {
                                    if (task.id in busyTaskIds) return@DownloadTaskCard
                                    scope.launch {
                                        busyTaskIds = busyTaskIds + task.id
                                        try {
                                            val res = if (task.isPaused) {
                                                repository.resume(task.id)
                                            } else {
                                                repository.pause(task.id)
                                            }
                                            when (res) {
                                                is DsmResult.Success -> reload()
                                                is DsmResult.Failure -> errorText = "操作失败：${res.error.toLocalizedMessage()}"
                                            }
                                        } finally {
                                            busyTaskIds = busyTaskIds - task.id
                                        }
                                    }
                                },
                                onDelete = { deletingTask = task },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateDownloadDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { uri, dest ->
                showCreateDialog = false
                scope.launch {
                    when (val res = repository.createTask(uri, dest)) {
                        is DsmResult.Success -> reload()
                        is DsmResult.Failure -> errorText = "创建任务失败：${res.error.toLocalizedMessage()}"
                    }
                }
            },
        )
    }

    deletingTask?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingTask = null },
            title = { Text("删除下载任务") },
            text = { Text("确定要从 Download Station 删除「${target.title}」吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingTask = null
                        scope.launch {
                            when (val res = repository.delete(target.id)) {
                                is DsmResult.Success -> reload()
                                is DsmResult.Failure -> errorText = "删除失败：${res.error.toLocalizedMessage()}"
                            }
                        }
                    },
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTask = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    isBusy: Boolean,
    onPauseResume: () -> Unit,
    onDelete: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = task.status.ifBlank { "unknown" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            LinearProgressIndicator(
                progress = { task.progressFraction },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val pct = (task.progressFraction * 100).toInt()
                Column {
                    Text(
                        text = "${formatSize(task.downloadedBytes)} / ${formatSize(task.totalBytes)} ($pct%)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (task.downloadSpeedBytesPerSec > 0 || task.uploadSpeedBytesPerSec > 0) {
                        Text(
                            text = "↓ ${formatSize(task.downloadSpeedBytesPerSec)}/s  ↑ ${formatSize(task.uploadSpeedBytesPerSec)}/s",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        if (!task.isFinished) {
                            IconButton(onClick = onPauseResume) {
                                Icon(
                                    imageVector = if (task.isPaused) DsmgrIcons.Play else DsmgrIcons.Pause,
                                    contentDescription = if (task.isPaused) "恢复" else "暂停",
                                )
                            }
                        }
                        IconButton(onClick = onDelete) {
                            Icon(DsmgrIcons.Delete, contentDescription = "删除")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateDownloadDialog(
    onDismiss: () -> Unit,
    onCreate: (uri: String, destination: String?) -> Unit,
) {
    var uri by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新增下载任务") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = uri,
                    onValueChange = { uri = it },
                    label = { Text("下载链接") },
                    placeholder = { Text("magnet:? / http:// / https://") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = destination,
                    onValueChange = { destination = it },
                    label = { Text("保存目录（可选）") },
                    placeholder = { Text("留空使用默认下载目录") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(uri.trim(), destination.trim().ifBlank { null }) },
                enabled = uri.isNotBlank(),
            ) {
                Text("添加")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun formatSize(bytes: Long): String {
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
