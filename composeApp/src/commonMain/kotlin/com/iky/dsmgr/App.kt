package com.iky.dsmgr

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.data.coreDataModule
import com.iky.dsmgr.core.model.AppThemeMode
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
import org.koin.compose.KoinContext
import org.koin.compose.koinInject
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin

fun initDsmgrKoin() {
    if (GlobalContext.getOrNull() == null) {
        startKoin {
            modules(coreDataModule)
        }
    }
}

private enum class MainTab(val label: String, val icon: ImageVector) {
    Dashboard("控制台", DsmgrIcons.Dashboard),
    Files("文件", DsmgrIcons.Folder),
    Docker("容器", DsmgrIcons.Container),
    Downloads("下载", DsmgrIcons.Download),
    Storage("存储", DsmgrIcons.Storage),
    Packages("套件", DsmgrIcons.Apps),
    Vmm("虚拟机", DsmgrIcons.Memory),
    Logs("日志", DsmgrIcons.Terminal),
    ControlPanel("控制面板", DsmgrIcons.Tune),
    Settings("更多", DsmgrIcons.Settings),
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
) {
    val themeMode by preferencesRepository.themeMode.collectAsState()
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    DsmgrTheme(darkTheme = darkTheme) {
        RootRouter()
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
                        NavigationRailItem(
                            selected = selectedTab == tab,
                            onClick = { selectTab(tab) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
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
                            NavigationBarItem(
                                selected = selectedTab == tab || (isSecondaryTool && tab == MainTab.Settings),
                                onClick = { selectTab(tab) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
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
                                Icon(DsmgrIcons.ArrowBack, contentDescription = "返回更多")
                            }
                            Text(
                                text = "返回更多 · ${selectedTab.label}",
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
