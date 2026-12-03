package com.iky.dsmgr.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.DashboardRepository
import com.iky.dsmgr.core.model.DsmResult
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class PowerAction(val title: String, val confirmMessage: String) {
    REBOOT("重启 NAS", "确定要立即重新启动当前群晖设备吗？服务将在重启期间暂时中断。"),
    SHUTDOWN("关闭 NAS", "确定要立即关闭当前群晖设备吗？关机后需通过物理按键或 WOL 唤醒。"),
}

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onOpenPackages: (() -> Unit)? = null,
    onOpenStorage: (() -> Unit)? = null,
    authRepository: AuthRepository = koinInject(),
    dashboardRepository: DashboardRepository = koinInject(),
) {
    val session by authRepository.activeSession.collectAsState()
    val scope = rememberCoroutineScope()

    var pendingPowerAction by remember { mutableStateOf<PowerAction?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("设置", style = MaterialTheme.typography.headlineSmall)

        session?.let { active ->
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("当前连接", style = MaterialTheme.typography.titleSmall)
                    Text(active.profile.baseUrl, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "账号：${active.profile.username}  |  SSL：${active.profile.sslPolicy.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (onOpenPackages != null) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("套件中心", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "查看并启停 NAS 已安装套件",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(onClick = onOpenPackages) {
                        Text("打开")
                    }
                }
            }
        }

        if (onOpenStorage != null) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("存储空间管理员", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "查看存储卷、存储池与硬盘 S.M.A.R.T. 状态",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(onClick = onOpenStorage) {
                        Text("打开")
                    }
                }
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("系统电源管理", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { pendingPowerAction = PowerAction.REBOOT }) {
                        Text("重启 NAS")
                    }
                    OutlinedButton(
                        onClick = { pendingPowerAction = PowerAction.SHUTDOWN },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text("关闭 NAS")
                    }
                }
                if (statusMessage != null) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = statusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = { scope.launch { authRepository.logout() } },
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error,
            ),
        ) {
            Text("断开连接并退出登录")
        }
    }

    pendingPowerAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingPowerAction = null },
            title = { Text(action.title) },
            text = { Text(action.confirmMessage) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingPowerAction = null
                        scope.launch {
                            val result = when (action) {
                                PowerAction.REBOOT -> dashboardRepository.rebootNas()
                                PowerAction.SHUTDOWN -> dashboardRepository.shutdownNas()
                            }
                            statusMessage = when (result) {
                                is DsmResult.Success -> "已发送「${action.title}」指令"
                                is DsmResult.Failure -> "操作失败：${result.error}"
                            }
                        }
                    },
                ) {
                    Text("确认执行")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPowerAction = null }) {
                    Text("取消")
                }
            },
        )
    }
}
