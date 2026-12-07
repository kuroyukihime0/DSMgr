package com.iky.dsmgr.feature.storage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.StorageRepository
import com.iky.dsmgr.core.model.DiskDriveInfo
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.StorageOverviewSnapshot
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrCopyIconButton
import com.iky.dsmgr.core.ui.components.DsmgrGradientProgressBar
import com.iky.dsmgr.core.ui.components.DsmgrOpsScaffold
import com.iky.dsmgr.core.ui.components.DsmgrPullToRefreshBox
import com.iky.dsmgr.core.ui.components.DsmgrSectionLabel
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.LocalGlobalRefreshTick
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageScreen(
    modifier: Modifier = Modifier,
    onAskAi: ((String) -> Unit)? = null,
    storageRepository: StorageRepository = koinInject(),
) {
    val s = strings
    val palette = dsmgrColors
    val bottomDockPadding = LocalFloatingBarBottomPadding.current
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

    val globalRefreshTick = LocalGlobalRefreshTick.current
    LaunchedEffect(globalRefreshTick) {
        if (globalRefreshTick > 0) reload()
    }

    LaunchedEffect(Unit) {
        reload()
    }

    DsmgrOpsScaffold(
        title = s.storageTitle,
        subtitle = s.storageSubtitle,
        modifier = modifier,
        actions = {
            Surface(
                onClick = { scope.launch { reload() } },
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
        DsmgrPullToRefreshBox(
            isRefreshing = isLoading && overview != null,
            onRefresh = { scope.launch { reload() } },
            modifier = Modifier.fillMaxSize(),
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (errorText != null) {
                DsmgrBanner(
                    text = errorText.orEmpty(),
                    isError = true,
                    onDismiss = { errorText = null },
                )
            }

            if (isLoading && overview == null) {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            overview?.let { data ->
                if (data.volumes.isEmpty() && data.pools.isEmpty() && data.disks.isEmpty() && data.ssdCaches.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = s.commonUnknown,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (data.volumes.isNotEmpty()) {
                    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(s.storageVolumes(data.volumes.size), style = MaterialTheme.typography.titleMedium)
                            data.volumes.forEachIndexed { idx, vol ->
                                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                val pct = (vol.usageFraction * 100).toInt()
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${vol.displayName} · ${vol.fsType.uppercase()}",
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                                        )
                                        StatusBadge(vol.status, s)
                                    }
                                    DsmgrGradientProgressBar(progress = vol.usageFraction)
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
                    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(s.storagePools(data.pools.size), style = MaterialTheme.typography.titleMedium)
                            data.pools.forEachIndexed { idx, pool ->
                                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = pool.id,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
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
                                    if (onAskAi != null && !isHealthyStatus(pool.status)) {
                                        TextButton(
                                            onClick = {
                                                onAskAi(s.storageAskAiPrompt("Storage Pool ${pool.id} (${pool.raidType.uppercase()}): status=${pool.status}"))
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        ) {
                                            Icon(DsmgrIcons.Bolt, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Text(s.commonAskAi, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 4.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                if (data.ssdCaches.isNotEmpty()) {
                    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(s.storageSsdCaches(data.ssdCaches.size), style = MaterialTheme.typography.titleMedium)
                            data.ssdCaches.forEachIndexed { idx, cache ->
                                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(
                                                text = cache.id,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val meta = listOfNotNull(
                                                cache.mode.takeIf { it.isNotBlank() }?.let { s.storageSsdCacheMode(it.uppercase()) },
                                                cache.raidType.takeIf { it.isNotBlank() }?.uppercase(),
                                            ).joinToString(" · ")
                                            if (meta.isNotBlank()) {
                                                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        StatusBadge(cache.status, s)
                                    }
                                    if (cache.totalBytes > 0L) {
                                        val frac = (cache.usedBytes.toFloat() / cache.totalBytes.toFloat()).coerceIn(0f, 1f)
                                        DsmgrGradientProgressBar(progress = frac)
                                        Text(
                                            text = "${formatBytes(cache.usedBytes)} / ${formatBytes(cache.totalBytes)} (${(frac * 100).toInt()}%)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (data.disks.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        DsmgrSectionLabel(s.storageDisks(data.disks.size))
                        data.disks.forEach { disk ->
                            DiskCard(disk, s, onAskAi)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(bottomDockPadding))
        }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiskCard(
    disk: DiskDriveInfo,
    s: DsmgrStrings,
    onAskAi: ((String) -> Unit)? = null,
) {
    val palette = dsmgrColors
    val hasBadSectors = (disk.badSectorCount ?: 0) > 0 || disk.exceedBadSectorThr
    val lowSsdLife = (disk.remainLifePercent ?: Int.MAX_VALUE) <= 20
    val isAbnormal = !isHealthyStatus(disk.status) ||
        (disk.smartStatus.isNotBlank() && !isHealthyStatus(disk.smartStatus) && !disk.smartStatus.equals("unknown", ignoreCase = true)) ||
        hasBadSectors || lowSsdLife
    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${disk.name} (${disk.diskType.ifBlank { s.commonUnknown }})",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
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
            // Deep health telemetry badges (SSD/NVMe remaining life, bad sectors, power-on hours)
            if (disk.remainLifePercent != null || disk.badSectorCount != null || disk.powerOnHours != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    disk.remainLifePercent?.let { life ->
                        Surface(
                            shape = CircleShape,
                            color = if (life <= 20) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = s.storageDiskLifeRemaining(life),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (life <= 20) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    disk.badSectorCount?.let { bad ->
                        Surface(
                            shape = CircleShape,
                            color = if (bad > 0 || disk.exceedBadSectorThr) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                palette.statusSuccess.copy(alpha = 0.14f)
                            },
                        ) {
                            Text(
                                text = s.storageDiskBadSectors(bad),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (bad > 0 || disk.exceedBadSectorThr) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    palette.statusSuccess
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    disk.powerOnHours?.let { hours ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = s.storageDiskPowerOnHours(hours),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            if (disk.serial.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SelectionContainer(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${s.storageSerial}: ${disk.serial}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DsmgrCopyIconButton(
                        textToCopy = disk.serial,
                        contentDescription = s.commonCopy,
                    )
                }
            }
            if (onAskAi != null && isAbnormal) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = {
                            val detail = buildString {
                                append("Disk ${disk.name} (${disk.vendor} ${disk.model}): status=${disk.status}, SMART=${disk.smartStatus}")
                                disk.temperature?.let { append(", temp=${it}C") }
                                disk.remainLifePercent?.let { append(", remainLife=$it%") }
                                disk.badSectorCount?.let { append(", badSectors=$it") }
                            }
                            onAskAi(s.storageAskAiPrompt(detail))
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Icon(DsmgrIcons.Bolt, contentDescription = null, modifier = Modifier.size(14.dp))
                        Text(s.commonAskAi, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        }
    }
}

private fun isHealthyStatus(status: String): Boolean {
    val lower = status.lowercase()
    return lower == "normal" || lower == "healthy" || lower == "initialized" || lower == "ready"
}

@Composable
private fun StatusBadge(status: String, s: DsmgrStrings) {
    val palette = dsmgrColors
    val lower = status.lowercase()
    val isHealthy = lower == "normal" || lower == "healthy" || lower == "initialized" || lower == "ready"
    val isInProgress = lower.contains("background") || lower.contains("verify") ||
        lower.contains("rebuild") || lower.contains("expand") || lower.contains("scrub") ||
        lower.contains("migrat") || lower.contains("repair")
    val bgColor = when {
        isHealthy -> MaterialTheme.colorScheme.primaryContainer
        isInProgress -> palette.statusWarning.copy(alpha = 0.16f)
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val fgColor = when {
        isHealthy -> MaterialTheme.colorScheme.onPrimaryContainer
        isInProgress -> palette.statusWarning
        else -> MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        shape = CircleShape,
        color = bgColor,
    ) {
        Text(
            text = if (isHealthy) s.commonNormal else status,
            style = MaterialTheme.typography.labelSmall,
            color = fgColor,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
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
