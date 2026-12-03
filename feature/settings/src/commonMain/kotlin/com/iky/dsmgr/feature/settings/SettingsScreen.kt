package com.iky.dsmgr.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.DashboardRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.model.AppThemeMode
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.toLocalizedMessage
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
    onOpenVmm: (() -> Unit)? = null,
    onOpenLogs: (() -> Unit)? = null,
    onOpenControlPanel: (() -> Unit)? = null,
    authRepository: AuthRepository = koinInject(),
    dashboardRepository: DashboardRepository = koinInject(),
    preferencesRepository: PreferencesRepository = koinInject(),
) {
    val session by authRepository.activeSession.collectAsState()
    val themeMode by preferencesRepository.themeMode.collectAsState()
    val scope = rememberCoroutineScope()

    var pendingPowerAction by remember { mutableStateOf<PowerAction?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("更多与设置", style = MaterialTheme.typography.headlineSmall)

        session?.let { active ->
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("当前连接", style = MaterialTheme.typography.titleSmall)
                    Text(active.profile.displayEndpoint, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "账号：${active.profile.username}  |  SSL：${active.profile.sslPolicy.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        val tools = buildList {
            if (onOpenControlPanel != null) add(Triple("控制面板", "计划任务、共享文件夹、用户与 SSH 开关", onOpenControlPanel))
            if (onOpenPackages != null) add(Triple("套件中心", "查看并启停 NAS 已安装套件", onOpenPackages))
            if (onOpenStorage != null) add(Triple("存储空间管理员", "存储卷、存储池与硬盘 S.M.A.R.T.", onOpenStorage))
            if (onOpenVmm != null) add(Triple("虚拟机管理 (VMM)", "查看虚拟机状态与开关机", onOpenVmm))
            if (onOpenLogs != null) add(Triple("日志中心", "系统与连接日志筛选检索", onOpenLogs))
        }

        if (tools.isNotEmpty()) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("运维工具", style = MaterialTheme.typography.titleSmall)
                    tools.forEachIndexed { idx, (title, subtitle, onClick) ->
                        if (idx > 0) HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(title, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(onClick = onClick) {
                                Text("打开")
                            }
                        }
                    }
                }
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("外观主题", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { preferencesRepository.setThemeMode(mode) },
                            label = { Text(mode.label) },
                        )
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
                                is DsmResult.Failure -> "操作失败：${result.error.toLocalizedMessage()}"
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
