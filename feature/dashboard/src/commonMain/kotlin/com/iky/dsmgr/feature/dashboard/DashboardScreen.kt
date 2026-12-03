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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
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
import com.iky.dsmgr.core.model.ProcessInfo
import com.iky.dsmgr.core.model.StorageVolumeInfo
import com.iky.dsmgr.core.model.SystemUtilization
import com.iky.dsmgr.core.ui.components.ChartSeries
import com.iky.dsmgr.core.ui.components.RealtimeLineChart
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class DashboardTab {
    OVERVIEW,
    MONITOR,
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    modifier: Modifier = Modifier,
    authRepository: AuthRepository = koinInject(),
    dashboardRepository: DashboardRepository = koinInject(),
) {
    val s = strings
    val session by authRepository.activeSession.collectAsState()
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(DashboardTab.OVERVIEW) }
    var snapshot by remember { mutableStateOf<DashboardSnapshot?>(null) }
    var processes by remember { mutableStateOf<List<ProcessInfo>>(emptyList()) }
    var cpuHistory by remember { mutableStateOf<List<Float>>(emptyList()) }
    var memHistory by remember { mutableStateOf<List<Float>>(emptyList()) }
    var rxHistory by remember { mutableStateOf<List<Float>>(emptyList()) }
    var txHistory by remember { mutableStateOf<List<Float>>(emptyList()) }

    var isRefreshing by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    suspend fun loadDashboard(includeProcesses: Boolean) {
        isRefreshing = true
        try {
            when (val result = dashboardRepository.fetchDashboard()) {
                is DsmResult.Success -> {
                    snapshot = result.data
                    errorText = null
                    result.data.utilization?.let { u ->
                        cpuHistory = (cpuHistory + u.cpuTotalPercent.toFloat()).takeLast(30)
                        memHistory = (memHistory + u.memoryUsagePercent.toFloat()).takeLast(30)
                        rxHistory = (rxHistory + u.networkRxBytesPerSec.toFloat()).takeLast(30)
                        txHistory = (txHistory + u.networkTxBytesPerSec.toFloat()).takeLast(30)
                    }
                }
                is DsmResult.Failure -> {
                    errorText = s.dashRefreshFailed(s.errorMessage(result.error))
                }
            }
            if (includeProcesses) {
                when (val procResult = dashboardRepository.listProcesses()) {
                    is DsmResult.Success -> processes = procResult.data
                    is DsmResult.Failure -> Unit
                }
            }
        } finally {
            isRefreshing = false
        }
    }

    LaunchedEffect(session?.profile?.id, selectedTab) {
        while (isActive && session != null) {
            loadDashboard(includeProcesses = selectedTab == DashboardTab.MONITOR)
            delay(3_000L)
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
                Text(s.dashTitle, style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = s.dashPollingSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = { scope.launch { loadDashboard(includeProcesses = selectedTab == DashboardTab.MONITOR) } },
                enabled = !isRefreshing,
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(DsmgrIcons.Refresh, contentDescription = s.commonRefresh)
                }
            }
        }

        PrimaryTabRow(selectedTabIndex = selectedTab.ordinal) {
            DashboardTab.entries.forEach { tab ->
                val label = if (tab == DashboardTab.OVERVIEW) s.dashTabOverview else s.dashTabMonitor
                Tab(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    text = { Text(label) },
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

        when (selectedTab) {
            DashboardTab.OVERVIEW -> {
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
                                text = "${active.profile.displayEndpoint}  |  ${s.commonUser}: ${active.profile.username}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            activeSystem?.let { info ->
                                val tempText = info.temperature?.let { "${it}°C" } ?: s.commonUnknown
                                Text(
                                    text = s.dashSystemSummary(info.ramMb, tempText, formatUptime(info.uptimeSeconds, s)),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }

                snapshot?.utilization?.let { util ->
                    UtilizationCard(util, s)
                }

                val volumes = snapshot?.volumes.orEmpty()
                if (volumes.isNotEmpty()) {
                    StorageCard(volumes, s)
                }

                val connections = snapshot?.connections.orEmpty()
                if (connections.isNotEmpty()) {
                    ConnectionsCard(connections, s)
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
                        Text(s.dashDetectedCapabilities, style = MaterialTheme.typography.titleSmall)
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

            DashboardTab.MONITOR -> {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(s.dashCpuMemTrend, style = MaterialTheme.typography.titleMedium)
                            val cpuNow = snapshot?.utilization?.cpuTotalPercent ?: 0
                            val memNow = snapshot?.utilization?.memoryUsagePercent ?: 0
                            Text(
                                "CPU $cpuNow% · MEM $memNow%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        RealtimeLineChart(
                            series = listOf(
                                ChartSeries(cpuHistory, MaterialTheme.colorScheme.primary),
                                ChartSeries(memHistory, MaterialTheme.colorScheme.tertiary),
                            ),
                            maxValue = 100f,
                            height = 140.dp,
                        )
                    }
                }

                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(s.dashNetworkThroughput, style = MaterialTheme.typography.titleMedium)
                            val rxNow = snapshot?.utilization?.networkRxBytesPerSec ?: 0L
                            val txNow = snapshot?.utilization?.networkTxBytesPerSec ?: 0L
                            Text(
                                "↓ ${formatRate(rxNow)}  ↑ ${formatRate(txNow)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        RealtimeLineChart(
                            series = listOf(
                                ChartSeries(rxHistory, MaterialTheme.colorScheme.primary),
                                ChartSeries(txHistory, MaterialTheme.colorScheme.secondary),
                            ),
                            height = 120.dp,
                        )
                    }
                }

                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(s.dashTaskManagerTitle, style = MaterialTheme.typography.titleMedium)
                        if (processes.isEmpty()) {
                            Text(
                                s.dashLoadingProcesses,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            processes.take(15).forEachIndexed { index, proc ->
                                if (index > 0) HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(proc.command, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            s.dashProcessMeta(proc.pid, proc.status),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = "CPU ${proc.cpuPercent}% · ${formatBytes(proc.memoryKb * 1024L)}",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UtilizationCard(util: SystemUtilization, s: DsmgrStrings) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(DsmgrIcons.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(s.dashResourceMonitor, style = MaterialTheme.typography.titleMedium)
            }

            MetricProgressRow(
                label = s.dashCpuUsage,
                detail = s.dashCpuDetail(util.cpuTotalPercent, util.cpuUserPercent, util.cpuSystemPercent),
                progress = util.cpuTotalPercent / 100f,
            )

            MetricProgressRow(
                label = s.dashMemoryUsage,
                detail = "${util.memoryUsagePercent}%",
                progress = util.memoryUsagePercent / 100f,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${s.dashDownloadRate}: ${formatRate(util.networkRxBytesPerSec)}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "${s.dashUploadRate}: ${formatRate(util.networkTxBytesPerSec)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun StorageCard(volumes: List<StorageVolumeInfo>, s: DsmgrStrings) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(DsmgrIcons.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(s.dashStorageSpace, style = MaterialTheme.typography.titleMedium)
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
private fun ConnectionsCard(connections: List<ConnectedUser>, s: DsmgrStrings) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(DsmgrIcons.People, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(s.dashActiveConnections(connections.size), style = MaterialTheme.typography.titleMedium)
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

private fun formatUptime(seconds: Long, s: DsmgrStrings): String {
    if (seconds <= 0) return s.commonUnknown
    val days = seconds / 86_400
    val hours = (seconds % 86_400) / 3_600
    val minutes = (seconds % 3_600) / 60
    return when {
        days > 0 -> s.dashUptimeDaysHours(days, hours)
        hours > 0 -> s.dashUptimeHoursMins(hours, minutes)
        else -> s.dashUptimeMins(minutes)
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
