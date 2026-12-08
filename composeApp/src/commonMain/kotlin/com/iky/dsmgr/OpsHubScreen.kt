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
                        title = s.agentTitle,
                        subtitle = s.agentOpsCardSubtitle,
                        iconTint = palette.accentViolet,
                        iconBg = palette.accentViolet.copy(alpha = palette.accentBadgeAlpha + 0.02f),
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
                    caption = s.opsBentoDocker,
                    dotColor = palette.statusInfo,
                    iconTint = MainTab.Docker.accentColor(palette),
                    iconBg = MainTab.Docker.accentColor(palette).copy(alpha = palette.accentBadgeAlpha),
                    onClick = { onOpenTool(MainTab.Docker) },
                    modifier = Modifier.weight(1f),
                )
                DsmgrBentoTile(
                    icon = DsmgrIcons.Download,
                    title = s.tabDownloads,
                    caption = s.opsBentoDownloads,
                    dotColor = palette.statusSuccess,
                    iconTint = MainTab.Downloads.accentColor(palette),
                    iconBg = MainTab.Downloads.accentColor(palette).copy(alpha = palette.accentBadgeAlpha),
                    onClick = { onOpenTool(MainTab.Downloads) },
                    modifier = Modifier.weight(1f),
                )
                DsmgrBentoTile(
                    icon = DsmgrIcons.Storage,
                    title = s.tabStorage,
                    caption = s.opsBentoStorage,
                    dotColor = palette.statusWarning,
                    iconTint = MainTab.Storage.accentColor(palette),
                    iconBg = MainTab.Storage.accentColor(palette).copy(alpha = palette.accentBadgeAlpha),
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
                        iconTint = MainTab.Docker.accentColor(palette),
                        iconBg = MainTab.Docker.accentColor(palette).copy(alpha = palette.accentBadgeAlpha),
                        onClick = { onOpenTool(MainTab.Docker) },
                    )
                    DsmgrListRow(
                        icon = DsmgrIcons.Memory,
                        title = s.vmmTitle,
                        subtitle = s.settingsToolVmmDesc,
                        iconTint = MainTab.Vmm.accentColor(palette),
                        iconBg = MainTab.Vmm.accentColor(palette).copy(alpha = palette.accentBadgeAlpha),
                        showDivider = true,
                        onClick = { onOpenTool(MainTab.Vmm) },
                    )
                    DsmgrListRow(
                        icon = DsmgrIcons.Terminal,
                        title = s.hostShellTitle,
                        subtitle = s.hostShellSubtitle,
                        iconTint = MainTab.HostShell.accentColor(palette),
                        iconBg = MainTab.HostShell.accentColor(palette).copy(alpha = palette.accentBadgeAlpha),
                        showDivider = true,
                        onClick = { onOpenTool(MainTab.HostShell) },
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
                        iconTint = MainTab.Photos.accentColor(palette),
                        iconBg = MainTab.Photos.accentColor(palette).copy(alpha = palette.accentBadgeAlpha),
                        onClick = { onOpenTool(MainTab.Photos) },
                    )
                    DsmgrListRow(
                        icon = DsmgrIcons.Storage,
                        title = s.storageTitle,
                        subtitle = s.settingsToolStorageDesc,
                        iconTint = MainTab.Storage.accentColor(palette),
                        iconBg = MainTab.Storage.accentColor(palette).copy(alpha = palette.accentBadgeAlpha),
                        showDivider = true,
                        onClick = { onOpenTool(MainTab.Storage) },
                    )
                    DsmgrListRow(
                        icon = DsmgrIcons.Download,
                        title = s.dlTitle,
                        subtitle = s.opsToolDownloadsDesc,
                        iconTint = MainTab.Downloads.accentColor(palette),
                        iconBg = MainTab.Downloads.accentColor(palette).copy(alpha = palette.accentBadgeAlpha),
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
                        iconTint = MainTab.Packages.accentColor(palette),
                        iconBg = MainTab.Packages.accentColor(palette).copy(alpha = palette.accentBadgeAlpha),
                        onClick = { onOpenTool(MainTab.Packages) },
                    )
                    DsmgrListRow(
                        icon = DsmgrIcons.Terminal,
                        title = s.logsTitle,
                        subtitle = s.settingsToolLogsDesc,
                        iconTint = MainTab.Logs.accentColor(palette),
                        iconBg = MainTab.Logs.accentColor(palette).copy(alpha = palette.accentBadgeAlpha),
                        showDivider = true,
                        onClick = { onOpenTool(MainTab.Logs) },
                    )
                    DsmgrListRow(
                        icon = DsmgrIcons.Tune,
                        title = s.cpTitle,
                        subtitle = s.settingsToolCpDesc,
                        iconTint = MainTab.ControlPanel.accentColor(palette),
                        iconBg = MainTab.ControlPanel.accentColor(palette).copy(alpha = palette.accentBadgeAlpha),
                        showDivider = true,
                        onClick = { onOpenTool(MainTab.ControlPanel) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(bottomDockPadding))
        }
    }
}
