package com.iky.dsmgr

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.data.UpdateRepository
import com.iky.dsmgr.core.data.coreDataModule
import com.iky.dsmgr.core.model.AppThemeMode
import com.iky.dsmgr.core.model.AppUpdateInfo
import com.iky.dsmgr.core.model.UpdateInstallState
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.LocalStrings
import com.iky.dsmgr.core.ui.i18n.resolveStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.DsmgrTheme
import com.iky.dsmgr.feature.auth.AuthScreen
import com.iky.dsmgr.feature.controlpanel.ControlPanelScreen
import com.iky.dsmgr.feature.dashboard.DashboardScreen
import com.iky.dsmgr.feature.docker.DockerScreen
import com.iky.dsmgr.feature.downloadstation.DownloadStationScreen
import com.iky.dsmgr.feature.files.FilesScreen
import com.iky.dsmgr.feature.logs.LogsScreen
import com.iky.dsmgr.feature.packages.PackagesScreen
import com.iky.dsmgr.feature.settings.SettingsScreen
import com.iky.dsmgr.feature.storage.StorageScreen
import com.iky.dsmgr.feature.vmm.VmmScreen
import kotlinx.coroutines.launch
import org.koin.compose.KoinContext
import org.koin.compose.koinInject
import org.koin.core.context.startKoin
import org.koin.mp.KoinPlatformTools

fun initDsmgrKoin() {
    if (KoinPlatformTools.defaultContext().getOrNull() == null) {
        startKoin {
            modules(coreDataModule)
        }
    }
}

private enum class MainTab(val icon: ImageVector) {
    Dashboard(DsmgrIcons.Dashboard),
    Files(DsmgrIcons.Folder),
    Docker(DsmgrIcons.Container),
    Downloads(DsmgrIcons.Download),
    Storage(DsmgrIcons.Storage),
    Packages(DsmgrIcons.Apps),
    Vmm(DsmgrIcons.Memory),
    Logs(DsmgrIcons.Terminal),
    ControlPanel(DsmgrIcons.Tune),
    Settings(DsmgrIcons.Settings);

    fun label(s: DsmgrStrings): String = when (this) {
        Dashboard -> s.tabDashboard
        Files -> s.tabFiles
        Docker -> s.tabDocker
        Downloads -> s.tabDownloads
        Storage -> s.tabStorage
        Packages -> s.tabPackages
        Vmm -> s.tabVmm
        Logs -> s.tabLogs
        ControlPanel -> s.tabControlPanel
        Settings -> s.tabSettings
    }
}

@Composable
fun DsmgrApp() {
    remember { initDsmgrKoin() }
    KoinContext {
        ThemedRoot()
    }
}

@Composable
private fun ThemedRoot(
    preferencesRepository: PreferencesRepository = koinInject(),
    updateRepository: UpdateRepository = koinInject(),
) {
    val themeMode by preferencesRepository.themeMode.collectAsState()
    val language by preferencesRepository.language.collectAsState()
    val availableUpdate by updateRepository.availableUpdate.collectAsState()
    val installState by updateRepository.installState.collectAsState()
    val resolvedStrings = remember(language) { resolveStrings(language) }
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    LaunchedEffect(Unit) {
        updateRepository.checkForUpdates(manual = false)
    }

    CompositionLocalProvider(LocalStrings provides resolvedStrings) {
        DsmgrTheme(darkTheme = darkTheme) {
            RootRouter()
            availableUpdate?.let { update ->
                UpdateAvailableDialog(
                    info = update,
                    installState = installState,
                    supportsInAppInstall = updateRepository.supportsInAppInstall &&
                        update.assetName?.endsWith(".apk", ignoreCase = true) == true,
                    onInstallOrDownload = { updateRepository.installOrOpenUpdate(update) },
                    onIgnore = { updateRepository.ignoreVersion(update.versionTag) },
                    onDismiss = { updateRepository.dismissUpdatePrompt() },
                )
            }
        }
    }
}

@Composable
private fun UpdateAvailableDialog(
    info: AppUpdateInfo,
    installState: UpdateInstallState,
    supportsInAppInstall: Boolean,
    onInstallOrDownload: suspend () -> Unit,
    onIgnore: () -> Unit,
    onDismiss: () -> Unit,
) {
    val s = strings
    val scope = rememberCoroutineScope()
    val isDownloading = installState is UpdateInstallState.Downloading

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        title = { Text(s.updateDialogTitle(info.versionTag)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    ReleaseNotesContent(
                        rawMarkdown = info.releaseNotes.ifBlank { s.updateNoReleaseNotes },
                    )
                }

                when (installState) {
                    is UpdateInstallState.Downloading -> {
                        val frac = installState.progressFraction
                        val pct = frac?.let { (it * 100).toInt() }
                        Text(
                            text = s.updateDownloading(pct),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (frac != null) {
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }

                    is UpdateInstallState.ReadyToInstall -> {
                        Text(
                            text = s.updateInstallerLaunched,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    is UpdateInstallState.Error -> {
                        Text(
                            text = s.updateInstallFailed(installState.message),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    UpdateInstallState.Idle -> Unit
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isDownloading,
                onClick = { scope.launch { onInstallOrDownload() } },
            ) {
                Text(if (supportsInAppInstall) s.updateDownloadAndInstall else s.updateGoToDownload)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    enabled = !isDownloading,
                    onClick = onIgnore,
                ) {
                    Text(s.updateIgnoreVersion)
                }
                TextButton(
                    enabled = !isDownloading,
                    onClick = onDismiss,
                ) {
                    Text(s.updateLater)
                }
            }
        },
    )
}

@Composable
private fun ReleaseNotesContent(rawMarkdown: String) {
    val lines = remember(rawMarkdown) {
        rawMarkdown.lines()
            .map { it.trimEnd() }
            .filter { it.isNotBlank() && it.trim() != "---" }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEach { rawLine ->
            val trimmed = rawLine.trim()
            when {
                trimmed.startsWith("### ") || trimmed.startsWith("## ") -> {
                    val heading = trimmed.removePrefix("### ").removePrefix("## ").replace("**", "")
                    Text(
                        text = heading,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    val bullet = trimmed.drop(2).replace("**", "")
                    Text(
                        text = "• $bullet",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                else -> {
                    Text(
                        text = trimmed.replace("**", ""),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun RootRouter(authRepository: AuthRepository = koinInject()) {
    val activeSession by authRepository.activeSession.collectAsState()
    if (activeSession == null) {
        AuthScreen()
    } else {
        AdaptiveMainShell()
    }
}

@Composable
private fun AdaptiveMainShell() {
    val s = strings
    var selectedTabName by rememberSaveable { mutableStateOf(MainTab.Dashboard.name) }
    val selectedTab = runCatching { MainTab.valueOf(selectedTabName) }.getOrDefault(MainTab.Dashboard)
    val selectTab: (MainTab) -> Unit = { selectedTabName = it.name }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                ) {
                    MainTab.entries.forEach { tab ->
                        val tabLabel = tab.label(s)
                        NavigationRailItem(
                            selected = selectedTab == tab,
                            onClick = { selectTab(tab) },
                            icon = { Icon(tab.icon, contentDescription = tabLabel) },
                            label = { Text(tabLabel) },
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    TabContent(
                        tab = selectedTab,
                        onSelectTab = selectTab,
                    )
                }
            }
        } else {
            val mobileTabs = listOf(
                MainTab.Dashboard,
                MainTab.Files,
                MainTab.Docker,
                MainTab.Downloads,
                MainTab.Settings,
            )
            val isSecondaryTool = selectedTab !in mobileTabs
            PlatformBackHandler(enabled = isSecondaryTool) {
                selectTab(MainTab.Settings)
            }
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        mobileTabs.forEach { tab ->
                            val tabLabel = tab.label(s)
                            NavigationBarItem(
                                selected = selectedTab == tab || (isSecondaryTool && tab == MainTab.Settings),
                                onClick = { selectTab(tab) },
                                icon = { Icon(tab.icon, contentDescription = tabLabel) },
                                label = { Text(tabLabel) },
                            )
                        }
                    }
                },
            ) { innerPadding ->
                Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    if (isSecondaryTool) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(onClick = { selectTab(MainTab.Settings) }) {
                                Icon(DsmgrIcons.ArrowBack, contentDescription = s.commonBackToMore)
                            }
                            Text(
                                text = "${s.commonBackToMore} · ${selectedTab.label(s)}",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        HorizontalDivider()
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        TabContent(
                            tab = selectedTab,
                            onSelectTab = selectTab,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabContent(
    tab: MainTab,
    onSelectTab: (MainTab) -> Unit,
) {
    when (tab) {
        MainTab.Dashboard -> DashboardScreen()
        MainTab.Files -> FilesScreen()
        MainTab.Docker -> DockerScreen()
        MainTab.Downloads -> DownloadStationScreen()
        MainTab.Storage -> StorageScreen()
        MainTab.Packages -> PackagesScreen()
        MainTab.Vmm -> VmmScreen()
        MainTab.Logs -> LogsScreen()
        MainTab.ControlPanel -> ControlPanelScreen()
        MainTab.Settings -> SettingsScreen(
            onOpenPackages = { onSelectTab(MainTab.Packages) },
            onOpenStorage = { onSelectTab(MainTab.Storage) },
            onOpenVmm = { onSelectTab(MainTab.Vmm) },
            onOpenLogs = { onSelectTab(MainTab.Logs) },
            onOpenControlPanel = { onSelectTab(MainTab.ControlPanel) },
        )
    }
}
