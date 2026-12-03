package com.iky.dsmgr.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.AuthRepository
import org.koin.compose.koinInject

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    modifier: Modifier = Modifier,
    authRepository: AuthRepository = koinInject(),
) {
    val session by authRepository.activeSession.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("控制台", style = MaterialTheme.typography.headlineSmall)

        session?.let { active ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = active.systemInfo?.model ?: active.profile.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = active.systemInfo?.versionString?.ifBlank { "DSM 7.x" } ?: "DSM 7.x",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "节点地址：${active.profile.baseUrl}  |  用户：${active.profile.username}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    active.systemInfo?.let { info ->
                        val tempText = info.temperature?.let { "${it}°C" } ?: "未知"
                        Text(
                            text = "内存：${info.ramMb} MB  |  温度：$tempText",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            val caps = active.capabilities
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
