package com.iky.dsmgr.feature.storage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.iky.dsmgr.core.data.StorageRepository
import com.iky.dsmgr.core.model.DiskDriveInfo
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.StorageOverviewSnapshot
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun StorageScreen(
    modifier: Modifier = Modifier,
    storageRepository: StorageRepository = koinInject(),
) {
    val s = strings
    val scope = rememberCoroutineScope()

    var overview by remember { mutableStateOf<StorageOverviewSnapshot?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        isLoading = true
        try {
            when (val result = storageRepository.loadOverview()) {
                is DsmResult.Success -> {
                    overview = result.data
                    errorText = null
                }
                is DsmResult.Failure -> errorText = s.storageLoadFailed(s.errorMessage(result.error))
            }
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        reload()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(s.storageTitle, style = MaterialTheme.typography.headlineSmall)
                Text(
                    s.storageSubtitle,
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
                    Icon(DsmgrIcons.Refresh, contentDescription = s.commonRefresh)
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

        if (isLoading && overview == null) {
            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        overview?.let { data ->
            if (data.volumes.isNotEmpty()) {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(s.storageVolumes(data.volumes.size), style = MaterialTheme.typography.titleMedium)
                        data.volumes.forEachIndexed { idx, vol ->
                            if (idx > 0) HorizontalDivider()
                            val pct = (vol.usageFraction * 100).toInt()
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("${vol.displayName} · ${vol.fsType.uppercase()}", style = MaterialTheme.typography.bodyMedium)
                                    StatusBadge(vol.status, s)
                                }
                                LinearProgressIndicator(
                                    progress = { vol.usageFraction },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    "${formatBytes(vol.usedBytes)} / ${formatBytes(vol.totalBytes)} ($pct%)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (data.pools.isNotEmpty()) {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(s.storagePools(data.pools.size), style = MaterialTheme.typography.titleMedium)
                        data.pools.forEachIndexed { idx, pool ->
                            if (idx > 0) HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(pool.id, style = MaterialTheme.typography.bodyMedium)
                                    if (pool.raidType.isNotBlank()) {
                                        Text(
                                            "${s.storageRaidType}: ${pool.raidType.uppercase()}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                StatusBadge(pool.status, s)
                            }
                        }
                    }
                }
            }

            if (data.disks.isNotEmpty()) {
                Text(s.storageDisks(data.disks.size), style = MaterialTheme.typography.titleMedium)
                data.disks.forEach { disk ->
                    DiskCard(disk, s)
                }
            }
        }
    }
}

@Composable
private fun DiskCard(disk: DiskDriveInfo, s: DsmgrStrings) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${disk.name} (${disk.diskType.ifBlank { "Disk" }})", style = MaterialTheme.typography.titleSmall)
                StatusBadge(disk.status, s)
            }
            val modelLine = listOf(disk.vendor, disk.model).filter { it.isNotBlank() }.joinToString(" ")
            if (modelLine.isNotBlank()) {
                Text(modelLine, style = MaterialTheme.typography.bodyMedium)
            }
            val tempStr = disk.temperature?.let { "${it}°C" } ?: s.commonUnknown
            Text(
                text = s.storageDiskMeta(formatBytes(disk.sizeBytes), tempStr, disk.smartStatus),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (disk.serial.isNotBlank()) {
                Text(
                    text = "${s.storageSerial}: ${disk.serial}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StatusBadge(status: String, s: DsmgrStrings) {
    val isHealthy = status.equals("normal", ignoreCase = true) || status.equals("healthy", ignoreCase = true)
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (isHealthy) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
    ) {
        Text(
            text = if (isHealthy) s.commonNormal else status,
            style = MaterialTheme.typography.labelSmall,
            color = if (isHealthy) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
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
