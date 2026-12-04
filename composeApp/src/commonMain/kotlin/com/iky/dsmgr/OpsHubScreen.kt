package com.iky.dsmgr

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.ui.components.DsmgrBentoTile
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrListRow
import com.iky.dsmgr.core.ui.components.DsmgrPageShell
import com.iky.dsmgr.core.ui.components.DsmgrSectionLabel
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import org.koin.compose.koinInject

@Composable
internal fun OpsHubScreen(
    onOpenTool: (MainTab) -> Unit,
    onOpenAiAssistant: (() -> Unit)? = null,
    authRepository: AuthRepository = koinInject(),
) {
    val s = strings
    val palette = dsmgrColors
    val bottomDockPadding = LocalFloatingBarBottomPadding.current
    val session by authRepository.activeSession.collectAsState()

    DsmgrPageShell(
        title = s.tabOps,
        subtitle = session?.serverName ?: s.opsHubSubtitle,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // AI Ops Assistant hero card
            if (onOpenAiAssistant != null) {
                DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                    DsmgrListRow(
                        icon = DsmgrIcons.Bolt,
                        title = "AI 运维助手",
                        subtitle = "自然语言巡检 NAS、排查容器日志、部署 Compose 与受控执行 Shell",
                        iconTint = Color(0xFF7C3AED),
                        iconBg = Color(0xFF7C3AED).copy(alpha = 0.14f),
                        onClick = onOpenAiAssistant,
                    )
                }
            }

            // Top 3-column Bento Quick Launchers (matching modern soft-tonal layout)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DsmgrBentoTile(
                    icon = DsmgrIcons.Container,
                    title = s.tabDocker,
                    caption = "Container",
                    dotColor = palette.statusInfo,
                    iconTint = Color(0xFF0284C7),
                    iconBg = Color(0xFF0284C7).copy(alpha = 0.12f),
                    onClick = { onOpenTool(MainTab.Docker) },
                    modifier = Modifier.weight(1f),
                )
                DsmgrBentoTile(
                    icon = DsmgrIcons.Download,
                    title = s.tabDownloads,
                    caption = "BT / HTTP",
                    dotColor = palette.statusSuccess,
                    iconTint = Color(0xFF16A34A),
                    iconBg = Color(0xFF16A34A).copy(alpha = 0.12f),
                    onClick = { onOpenTool(MainTab.Downloads) },
                    modifier = Modifier.weight(1f),
                )
                DsmgrBentoTile(
                    icon = DsmgrIcons.Storage,
                    title = s.tabStorage,
                    caption = "RAID / Disk",
                    dotColor = palette.statusWarning,
                    iconTint = Color(0xFFD97706),
                    iconBg = Color(0xFFD97706).copy(alpha = 0.12f),
                    onClick = { onOpenTool(MainTab.Storage) },
                    modifier = Modifier.weight(1f),
                )
            }

            // Compute & Virtualization group
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DsmgrSectionLabel(s.opsGroupCompute)
                DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                    DsmgrListRow(
                        icon = DsmgrIcons.Container,
                        title = s.dockerTitle,
                        subtitle = s.opsToolDockerDesc,
                        iconTint = Color(0xFF0284C7),
                        iconBg = Color(0xFF0284C7).copy(alpha = 0.12f),
                        onClick = { onOpenTool(MainTab.Docker) },
                    )
                    DsmgrListRow(
                        icon = DsmgrIcons.Memory,
                        title = s.vmmTitle,
                        subtitle = s.settingsToolVmmDesc,
                        iconTint = Color(0xFF7C3AED),
                        iconBg = Color(0xFF7C3AED).copy(alpha = 0.12f),
                        showDivider = true,
                        onClick = { onOpenTool(MainTab.Vmm) },
                    )
                }
            }

            // Storage & Transfers group
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DsmgrSectionLabel(s.opsGroupStorage)
                DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                    DsmgrListRow(
                        icon = DsmgrIcons.Image,
                        title = s.photosTitle,
                        subtitle = s.photosSubtitle,
                        iconTint = Color(0xFFEC4899),
                        iconBg = Color(0xFFEC4899).copy(alpha = 0.12f),
                        onClick = { onOpenTool(MainTab.Photos) },
                    )
                    DsmgrListRow(
                        icon = DsmgrIcons.Storage,
                        title = s.storageTitle,
                        subtitle = s.settingsToolStorageDesc,
                        iconTint = Color(0xFFD97706),
                        iconBg = Color(0xFFD97706).copy(alpha = 0.12f),
                        showDivider = true,
                        onClick = { onOpenTool(MainTab.Storage) },
                    )
                    DsmgrListRow(
                        icon = DsmgrIcons.Download,
                        title = s.dlTitle,
                        subtitle = s.opsToolDownloadsDesc,
                        iconTint = Color(0xFF16A34A),
                        iconBg = Color(0xFF16A34A).copy(alpha = 0.12f),
                        showDivider = true,
                        onClick = { onOpenTool(MainTab.Downloads) },
                    )
                }
            }

            // System & Packages group
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DsmgrSectionLabel(s.opsGroupSystem)
                DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                    DsmgrListRow(
                        icon = DsmgrIcons.Apps,
                        title = s.pkgTitle,
                        subtitle = s.settingsToolPkgDesc,
                        iconTint = Color(0xFFDB2777),
                        iconBg = Color(0xFFDB2777).copy(alpha = 0.12f),
                        onClick = { onOpenTool(MainTab.Packages) },
                    )
                    DsmgrListRow(
                        icon = DsmgrIcons.Terminal,
                        title = s.logsTitle,
                        subtitle = s.settingsToolLogsDesc,
                        iconTint = palette.iconBadgeTint,
                        iconBg = palette.iconBadgeBg,
                        showDivider = true,
                        onClick = { onOpenTool(MainTab.Logs) },
                    )
                    DsmgrListRow(
                        icon = DsmgrIcons.Tune,
                        title = s.cpTitle,
                        subtitle = s.settingsToolCpDesc,
                        iconTint = Color(0xFF2563EB),
                        iconBg = Color(0xFF2563EB).copy(alpha = 0.12f),
                        showDivider = true,
                        onClick = { onOpenTool(MainTab.ControlPanel) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(bottomDockPadding))
        }
    }
}
