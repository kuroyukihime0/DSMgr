package com.iky.dsmgr.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Switch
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
import com.iky.dsmgr.core.data.UpdateRepository
import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.AppThemeMode
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.UpdateCheckResult
import com.iky.dsmgr.core.ui.i18n.strings
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class PowerAction {
    REBOOT,
    SHUTDOWN,
}

@OptIn(ExperimentalLayoutApi::class)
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
    updateRepository: UpdateRepository = koinInject(),
) {
    val s = strings
    val session by authRepository.activeSession.collectAsState()
    val themeMode by preferencesRepository.themeMode.collectAsState()
    val language by preferencesRepository.language.collectAsState()
    val autoCheckUpdates by preferencesRepository.autoCheckUpdates.collectAsState()
    val scope = rememberCoroutineScope()

    var pendingPowerAction by remember { mutableStateOf<PowerAction?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(s.settingsTitle, style = MaterialTheme.typography.headlineSmall)

        session?.let { active ->
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(s.settingsCurrentConnection, style = MaterialTheme.typography.titleSmall)
                    Text(active.profile.displayEndpoint, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        s.settingsAccountSsl(active.profile.username, active.profile.sslPolicy.name),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        val tools = buildList {
            if (onOpenControlPanel != null) add(Triple(s.cpTitle, s.settingsToolCpDesc, onOpenControlPanel))
            if (onOpenPackages != null) add(Triple(s.pkgTitle, s.settingsToolPkgDesc, onOpenPackages))
            if (onOpenStorage != null) add(Triple(s.storageTitle, s.settingsToolStorageDesc, onOpenStorage))
            if (onOpenVmm != null) add(Triple(s.vmmTitle, s.settingsToolVmmDesc, onOpenVmm))
            if (onOpenLogs != null) add(Triple(s.logsTitle, s.settingsToolLogsDesc, onOpenLogs))
        }

        if (tools.isNotEmpty()) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(s.settingsToolsTitle, style = MaterialTheme.typography.titleSmall)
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
                                Text(s.commonOpen)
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
                Text(s.settingsThemeTitle, style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { preferencesRepository.setThemeMode(mode) },
                            label = { Text(s.themeLabel(mode)) },
                        )
                    }
                }
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(s.settingsLanguageTitle, style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = language == lang,
                            onClick = { preferencesRepository.setLanguage(lang) },
                            label = { Text(s.languageLabel(lang)) },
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(s.updateSectionTitle, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = s.updateCurrentVersion(updateRepository.currentVersion),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(s.updateAutoCheckLabel, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            s.updateAutoCheckDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = autoCheckUpdates,
                        onCheckedChange = { preferencesRepository.setAutoCheckUpdates(it) },
                    )
                }
                OutlinedButton(
                    enabled = !isCheckingUpdate,
                    onClick = {
                        scope.launch {
                            isCheckingUpdate = true
                            updateStatusText = null
                            try {
                                when (val res = updateRepository.checkForUpdates(manual = true)) {
                                    is UpdateCheckResult.UpToDate -> {
                                        updateStatusText = s.updateUpToDate(res.currentVersion)
                                    }
                                    is UpdateCheckResult.UpdateAvailable -> {
                                        updateStatusText = s.updateDialogTitle(res.info.versionTag)
                                    }
                                    is UpdateCheckResult.Error -> {
                                        updateStatusText = s.updateCheckFailed(res.message)
                                    }
                                }
                            } finally {
                                isCheckingUpdate = false
                            }
                        }
                    },
                ) {
                    Text(if (isCheckingUpdate) s.updateChecking else s.updateCheckNow)
                }
                if (updateStatusText != null) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = updateStatusText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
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
                Text(s.settingsPowerTitle, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { pendingPowerAction = PowerAction.REBOOT }) {
                        Text(s.settingsReboot)
                    }
                    OutlinedButton(
                        onClick = { pendingPowerAction = PowerAction.SHUTDOWN },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(s.settingsShutdown)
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
            Text(s.settingsLogout)
        }
    }

    pendingPowerAction?.let { action ->
        val actionTitle = if (action == PowerAction.REBOOT) s.settingsReboot else s.settingsShutdown
        val confirmMsg = if (action == PowerAction.REBOOT) s.settingsRebootConfirm else s.settingsShutdownConfirm
        AlertDialog(
            onDismissRequest = { pendingPowerAction = null },
            title = { Text(actionTitle) },
            text = { Text(confirmMsg) },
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
                                is DsmResult.Success -> s.settingsPowerSent(actionTitle)
                                is DsmResult.Failure -> s.settingsPowerFailed(s.errorMessage(result.error))
                            }
                        }
                    },
                ) {
                    Text(s.settingsConfirmExecute)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPowerAction = null }) {
                    Text(s.commonCancel)
                }
            },
        )
    }
}
