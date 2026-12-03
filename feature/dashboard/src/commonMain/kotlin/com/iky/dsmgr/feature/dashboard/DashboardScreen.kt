package com.iky.dsmgr.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.DashboardRepository
import com.iky.dsmgr.core.model.ConnectedUser
import com.iky.dsmgr.core.model.DashboardSnapshot
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.StorageVolumeInfo
import com.iky.dsmgr.core.model.SystemUtilization
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    modifier: Modifier = Modifier,
    authRepository: AuthRepository = koinInject(),
    dashboardRepository: DashboardRepository = koinInject(),
) {
    val session by authRepository.activeSession.collectAsState()
    val scope = rememberCoroutineScope()

    var snapshot by remember { mutableStateOf<DashboardSnapshot?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    suspend fun loadDashboard() {
        isRefreshing = true
        when (val result = dashboardRepository.fetchDashboard()) {
            is DsmResult.Success -> {
                snapshot = result.data
                errorText = null
            }
            is DsmResult.Failure -> {
                errorText = "刷新失败：${result.error}"
            }
        }
        isRefreshing = false
    }

    LaunchedEffect(session?.profile?.id) {
        while (isActive && session != null) {
            loadDashboard()
            delay(5_000L)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("控制台", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "每 5 秒自动刷新",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = { scope.launch { loadDashboard() } },
                enabled = !isRefreshing,
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = "立即刷新")
                }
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

        val activeSystem = snapshot?.systemInfo ?: session?.systemInfo
        session?.let { active ->
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = activeSystem?.model ?: active.profile.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = activeSystem?.versionString?.ifBlank { "DSM 7.x" } ?: "DSM 7.x",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "${active.profile.baseUrl}  |  用户：${active.profile.username}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    activeSystem?.let { info ->
                        val tempText = info.temperature?.let { "${it}°C" } ?: "未知"
                        Text(
                            text = "内存：${info.ramMb} MB  |  温度：$tempText  |  运行时间：${formatUptime(info.uptimeSeconds)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        snapshot?.utilization?.let { util ->
            UtilizationCard(util)
        }

        val volumes = snapshot?.volumes.orEmpty()
        if (volumes.isNotEmpty()) {
            StorageCard(volumes)
        }

        val connections = snapshot?.connections.orEmpty()
        if (connections.isNotEmpty()) {
            ConnectionsCard(connections)
        }

        session?.capabilities?.let { caps ->
            val detectedFeatures = buildList {
                if (caps.hasFileStation) add("File Station")
                if (caps.hasContainerManager) add("Container Manager")
                if (caps.hasContainerProjects) add("Compose Projects")
                if (caps.hasDownloadStation) add("Download Station")
                if (caps.hasVirtualMachineManager) add("VMM")
                if (caps.hasStorageTiering) add("Storage Tiering")
                if (caps.hasPhotos) add("Synology Photos")
            }
            if (detectedFeatures.isNotEmpty()) {
                Text("已探测到的套件能力", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    detectedFeatures.forEach { feature ->
                        AssistChip(onClick = {}, label = { Text(feature) })
                    }
                }
            }
        }
    }
}

@Composable
private fun UtilizationCard(util: SystemUtilization) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("资源监控", style = MaterialTheme.typography.titleMedium)
            }

            MetricProgressRow(
                label = "CPU 占用",
                detail = "${util.cpuTotalPercent}%（用户 ${util.cpuUserPercent}% / 系统 ${util.cpuSystemPercent}%）",
                progress = util.cpuTotalPercent / 100f,
            )

            MetricProgressRow(
                label = "内存占用",
                detail = "${util.memoryUsagePercent}%",
                progress = util.memoryUsagePercent / 100f,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "下载速率：${formatRate(util.networkRxBytesPerSec)}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "上传速率：${formatRate(util.networkTxBytesPerSec)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun StorageCard(volumes: List<StorageVolumeInfo>) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("存储空间", style = MaterialTheme.typography.titleMedium)
            }

            volumes.forEachIndexed { index, volume ->
                if (index > 0) HorizontalDivider()
                val percent = (volume.usageFraction * 100).toInt()
                MetricProgressRow(
                    label = "${volume.displayName} (${volume.status})",
                    detail = "${formatBytes(volume.usedBytes)} / ${formatBytes(volume.totalBytes)} ($percent%)",
                    progress = volume.usageFraction,
                )
            }
        }
    }
}

@Composable
private fun ConnectionsCard(connections: List<ConnectedUser>) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.People, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("当前连接用户 (${connections.size})", style = MaterialTheme.typography.titleMedium)
            }

            connections.take(8).forEachIndexed { index, user ->
                if (index > 0) HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("${user.username} (${user.protocol})", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        user.ipAddress,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricProgressRow(
    label: String,
    detail: String,
    progress: Float,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun formatUptime(seconds: Long): String {
    if (seconds <= 0) return "未知"
    val days = seconds / 86_400
    val hours = (seconds % 86_400) / 3_600
    val minutes = (seconds % 3_600) / 60
    return when {
        days > 0 -> "${days}天 ${hours}小时"
        hours > 0 -> "${hours}小时 ${minutes}分钟"
        else -> "${minutes}分钟"
    }
}

private fun formatBytes(bytes: Long): String {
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

private fun formatRate(bytesPerSec: Long): String = "${formatBytes(bytesPerSec)}/s"
