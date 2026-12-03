package com.iky.dsmgr.feature.vmm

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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.iky.dsmgr.core.data.VmmRepository
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.VmmGuest
import com.iky.dsmgr.core.model.toLocalizedMessage
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun VmmScreen(
    modifier: Modifier = Modifier,
    vmmRepository: VmmRepository = koinInject(),
) {
    val scope = rememberCoroutineScope()

    var guests by remember { mutableStateOf<List<VmmGuest>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var busyGuestIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var forceOffTarget by remember { mutableStateOf<VmmGuest?>(null) }

    suspend fun reload() {
        isLoading = true
        try {
            when (val result = vmmRepository.listGuests()) {
                is DsmResult.Success -> {
                    guests = result.data
                    errorText = null
                }
                is DsmResult.Failure -> {
                    errorText = when (result.error) {
                        is DsmError.ApiUnsupported -> "目标 NAS 未安装或未启用 Virtual Machine Manager 套件"
                        else -> "加载虚拟机列表失败：${result.error.toLocalizedMessage()}"
                    }
                }
            }
        } finally {
            isLoading = false
        }
    }

    fun runGuestAction(guest: VmmGuest, label: String, action: suspend () -> DsmResult<Unit>) {
        if (guest.id in busyGuestIds) return
        scope.launch {
            busyGuestIds = busyGuestIds + guest.id
            try {
                when (val res = action()) {
                    is DsmResult.Success -> reload()
                    is DsmResult.Failure -> errorText = "${label}「${guest.name}」失败：${res.error.toLocalizedMessage()}"
                }
            } finally {
                busyGuestIds = busyGuestIds - guest.id
            }
        }
    }

    LaunchedEffect(Unit) {
        reload()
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
                Text("虚拟机管理 (VMM)", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "${guests.count { it.isRunning }}/${guests.size} 运行中",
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
                    Icon(DsmgrIcons.Refresh, contentDescription = "刷新")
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

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                isLoading && guests.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                guests.isEmpty() -> {
                    Text(
                        text = "暂无虚拟机",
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
                        items(guests, key = { it.id }) { guest ->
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
                                        Text(guest.name, style = MaterialTheme.typography.titleMedium)
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = if (guest.isRunning) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                        ) {
                                            Text(
                                                text = if (guest.isRunning) "运行中" else guest.status,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }

                                    Text(
                                        text = "配置：${guest.vcpuCount} vCPU  |  ${guest.vramMb} MB 内存",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                    ) {
                                        if (guest.id in busyGuestIds) {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        } else if (guest.isRunning) {
                                            OutlinedButton(
                                                onClick = { runGuestAction(guest, "关机") { vmmRepository.shutdown(guest.id) } },
                                            ) { Text("关机") }
                                            OutlinedButton(
                                                onClick = { forceOffTarget = guest },
                                            ) { Text("强制断电") }
                                        } else {
                                            OutlinedButton(
                                                onClick = { runGuestAction(guest, "开机") { vmmRepository.powerOn(guest.id) } },
                                            ) { Text("开机") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    forceOffTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { forceOffTarget = null },
            title = { Text("确认强制断电") },
            text = { Text("确定要对虚拟机「${target.name}」执行强制断电吗？未保存的数据可能丢失。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        forceOffTarget = null
                        runGuestAction(target, "强制断电") { vmmRepository.forcePowerOff(target.id) }
                    },
                ) {
                    Text("确认断电", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { forceOffTarget = null }) { Text("取消") }
            },
        )
    }
}
