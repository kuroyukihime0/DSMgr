package com.iky.dsmgr.feature.docker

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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.ContainerRepository
import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.toLocalizedMessage
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class ContainerFilter(val label: String) {
    ALL("全部"),
    RUNNING("运行中"),
    STOPPED("已停止"),
}

@Composable
fun DockerScreen(
    modifier: Modifier = Modifier,
    containerRepository: ContainerRepository = koinInject(),
) {
    val scope = rememberCoroutineScope()

    var containers by remember { mutableStateOf<List<DockerContainer>>(emptyList()) }
    var filter by remember { mutableStateOf(ContainerFilter.ALL) }
    var isLoading by remember { mutableStateOf(false) }
    var busyContainers by remember { mutableStateOf<Set<String>>(emptySet()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var logTarget by remember { mutableStateOf<String?>(null) }
    var logs by remember { mutableStateOf<List<DockerLogEntry>>(emptyList()) }
    var isLoadingLogs by remember { mutableStateOf(false) }

    suspend fun reload() {
        isLoading = true
        try {
            when (val result = containerRepository.listContainers()) {
                is DsmResult.Success -> {
                    containers = result.data
                    errorText = null
                }
                is DsmResult.Failure -> {
                    errorText = when (result.error) {
                        is DsmError.ApiUnsupported -> "目标 NAS 未安装或未启用 Container Manager (Docker) 套件"
                        else -> "加载容器失败：${result.error.toLocalizedMessage()}"
                    }
                }
            }
        } finally {
            isLoading = false
        }
    }

    suspend fun loadLogs(name: String) {
        logTarget = name
        isLoadingLogs = true
        try {
            when (val result = containerRepository.fetchLogs(name)) {
                is DsmResult.Success -> logs = result.data
                is DsmResult.Failure -> logs = listOf(
                    DockerLogEntry("", "stderr", "获取日志失败：${result.error.toLocalizedMessage()}"),
                )
            }
        } finally {
            isLoadingLogs = false
        }
    }

    fun runContainerAction(name: String, actionLabel: String, action: suspend () -> DsmResult<Unit>) {
        if (name in busyContainers) return
        scope.launch {
            busyContainers = busyContainers + name
            try {
                when (val res = action()) {
                    is DsmResult.Success -> reload()
                    is DsmResult.Failure -> errorText = "${actionLabel}容器「$name」失败：${res.error.toLocalizedMessage()}"
                }
            } finally {
                busyContainers = busyContainers - name
            }
        }
    }

    LaunchedEffect(Unit) {
        reload()
    }

    val filtered = remember(containers, filter) {
        when (filter) {
            ContainerFilter.ALL -> containers
            ContainerFilter.RUNNING -> containers.filter { it.isRunning }
            ContainerFilter.STOPPED -> containers.filter { !it.isRunning }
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
                Text("容器管理", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Container Manager (${containers.count { it.isRunning }}/${containers.size} 运行中)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = { scope.launch { reload() } },
                enabled = !isLoading,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(DsmgrIcons.Refresh, contentDescription = "刷新容器")
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ContainerFilter.entries.forEach { option ->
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
                isLoading && containers.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                filtered.isEmpty() -> {
                    Text(
                        text = "暂无容器",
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
                        items(filtered, key = { it.name }) { container ->
                            ContainerCard(
                                container = container,
                                isBusy = container.name in busyContainers,
                                onStart = { runContainerAction(container.name, "启动") { containerRepository.start(container.name) } },
                                onStop = { runContainerAction(container.name, "停止") { containerRepository.stop(container.name) } },
                                onRestart = { runContainerAction(container.name, "重启") { containerRepository.restart(container.name) } },
                                onViewLogs = { scope.launch { loadLogs(container.name) } },
                            )
                        }
                    }
                }
            }
        }
    }

    logTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { logTarget = null },
            title = { Text("日志：$target") },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (isLoadingLogs) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else if (logs.isEmpty()) {
                        Text("暂无日志输出", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            logs.forEach { entry ->
                                Text(
                                    text = "${entry.timestamp} ${entry.message}".trim(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { scope.launch { loadLogs(target) } }) {
                    Text("刷新日志")
                }
            },
            dismissButton = {
                TextButton(onClick = { logTarget = null }) {
                    Text("关闭")
                }
            },
        )
    }
}

@Composable
private fun ContainerCard(
    container: DockerContainer,
    isBusy: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit,
    onViewLogs: () -> Unit,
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(container.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        container.image,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (container.isRunning) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Text(
                        text = if (container.isRunning) "运行中" else "已停止",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (container.isRunning) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            if (container.isRunning) {
                val memMb = container.memoryBytes / (1024 * 1024)
                val cpuRounded = (container.cpuPercent * 10).toInt() / 10.0
                Text(
                    text = "CPU：$cpuRounded%  |  内存：$memMb MB",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    if (container.isRunning) {
                        IconButton(onClick = onStop) {
                            Icon(DsmgrIcons.Stop, contentDescription = "停止")
                        }
                        IconButton(onClick = onRestart) {
                            Icon(DsmgrIcons.Refresh, contentDescription = "重启")
                        }
                    } else {
                        IconButton(onClick = onStart) {
                            Icon(DsmgrIcons.Play, contentDescription = "启动")
                        }
                    }
                    IconButton(onClick = onViewLogs) {
                        Icon(DsmgrIcons.Terminal, contentDescription = "查看日志")
                    }
                }
            }
        }
    }
}
