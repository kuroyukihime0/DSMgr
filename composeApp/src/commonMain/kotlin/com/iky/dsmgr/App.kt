package com.iky.dsmgr

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.agent.AgentOverlayScreen
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.data.UpdateRepository
import com.iky.dsmgr.core.data.coreDataModule
import com.iky.dsmgr.core.data.currentPlatform
import com.iky.dsmgr.core.model.AppThemeMode
import com.iky.dsmgr.core.model.AppUpdateInfo
import com.iky.dsmgr.core.model.UpdateInstallState
import com.iky.dsmgr.core.ui.components.BindPagerTabSync
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrListRow
import com.iky.dsmgr.core.ui.components.FullScreenOverlay
import com.iky.dsmgr.core.ui.components.FullScreenOverlayState
import com.iky.dsmgr.core.ui.components.LocalFullScreenOverlay
import com.iky.dsmgr.core.ui.components.PlatformDarkSystemBarsEffect
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.LocalStrings
import com.iky.dsmgr.core.ui.i18n.resolveStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrBrandMark
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.DsmgrExtendedColors
import com.iky.dsmgr.core.ui.theme.DsmgrTheme
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.LocalGlobalRefreshTick
import com.iky.dsmgr.core.ui.theme.LocalIsCompactScreen
import com.iky.dsmgr.core.ui.theme.LocalPollingPaused
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import com.iky.dsmgr.feature.auth.AuthScreen
import com.iky.dsmgr.feature.controlpanel.ControlPanelScreen
import com.iky.dsmgr.feature.dashboard.DashboardQuickTool
import com.iky.dsmgr.feature.dashboard.DashboardScreen
import com.iky.dsmgr.feature.docker.DockerScreen
import com.iky.dsmgr.feature.docker.HostShellScreen
import com.iky.dsmgr.feature.downloadstation.DownloadStationScreen
import com.iky.dsmgr.feature.files.FilesScreen
import com.iky.dsmgr.feature.logs.LogsScreen
import com.iky.dsmgr.feature.packages.PackagesScreen
import com.iky.dsmgr.feature.photos.PhotosScreen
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

internal enum class MainTab(val icon: ImageVector) {
    Dashboard(DsmgrIcons.Dashboard),
    Files(DsmgrIcons.Folder),
    OpsHub(DsmgrIcons.Apps),
    Docker(DsmgrIcons.Container),
    Downloads(DsmgrIcons.Download),
    Storage(DsmgrIcons.Storage),
    Packages(DsmgrIcons.Apps),
    Vmm(DsmgrIcons.Memory),
    Logs(DsmgrIcons.Terminal),
    HostShell(DsmgrIcons.Terminal),
    ControlPanel(DsmgrIcons.Tune),
    Photos(DsmgrIcons.Image),
    Settings(DsmgrIcons.Settings);

    fun accentColor(palette: DsmgrExtendedColors): Color = when (this) {
        Dashboard -> palette.accentBlue
        Files -> palette.accentSky
        OpsHub -> palette.accentViolet
        Docker -> palette.accentSky
        Downloads -> palette.accentGreen
        Storage -> palette.accentAmber
        Packages -> palette.accentMagenta
        Vmm -> palette.accentViolet
        Logs -> palette.accentTeal
        HostShell -> palette.accentTeal
        ControlPanel -> palette.accentBlue
        Photos -> palette.accentPink
        Settings -> palette.accentSlate
    }

    fun label(s: DsmgrStrings): String = when (this) {
        Dashboard -> s.tabDashboard
        Files -> s.tabFiles
        OpsHub -> s.tabOps
        Docker -> s.tabDocker
        Downloads -> s.tabDownloads
        Storage -> s.tabStorage
        Packages -> s.tabPackages
        Vmm -> s.tabVmm
        Logs -> s.tabLogs
        HostShell -> s.tabHostShell
        ControlPanel -> s.tabControlPanel
        Photos -> s.tabPhotos
        Settings -> s.tabSettings
    }

    fun subtitle(s: DsmgrStrings): String = when (this) {
        Docker -> s.opsToolDockerDesc
        Downloads -> s.opsToolDownloadsDesc
        Storage -> s.settingsToolStorageDesc
        Packages -> s.settingsToolPkgDesc
        Vmm -> s.settingsToolVmmDesc
        Logs -> s.settingsToolLogsDesc
        HostShell -> s.hostShellSubtitle
        ControlPanel -> s.settingsToolCpDesc
        Photos -> s.photosSubtitle
        else -> ""
    }
}

private val MobileRootTabs = listOf(
    MainTab.Dashboard,
    MainTab.Files,
    MainTab.OpsHub,
    MainTab.Settings,
)

private val DesktopRailTabs = listOf(
    MainTab.Dashboard,
    MainTab.Files,
    MainTab.Photos,
    MainTab.Docker,
    MainTab.Downloads,
    MainTab.Storage,
    MainTab.Packages,
    MainTab.Vmm,
    MainTab.HostShell,
    MainTab.Logs,
    MainTab.ControlPanel,
    MainTab.Settings,
)

private val OpsToolTabs = listOf(
    MainTab.Photos,
    MainTab.Docker,
    MainTab.Downloads,
    MainTab.Storage,
    MainTab.Packages,
    MainTab.Vmm,
    MainTab.HostShell,
    MainTab.Logs,
    MainTab.ControlPanel,
)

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

    val fullScreenOverlayState = remember { FullScreenOverlayState() }

    CompositionLocalProvider(
        LocalStrings provides resolvedStrings,
        LocalFullScreenOverlay provides fullScreenOverlayState,
    ) {
        DsmgrTheme(darkTheme = darkTheme) {
            if (fullScreenOverlayState.content == null && themeMode != AppThemeMode.SYSTEM) {
                PlatformDarkSystemBarsEffect(darkBackground = darkTheme)
            }
            Box(modifier = Modifier.fillMaxSize()) {
                RootRouter()
                fullScreenOverlayState.entries.forEach { entry ->
                    key(entry.token) {
                        entry.overlay()
                    }
                }
            }
            availableUpdate?.let { update ->
                val isSupportedInAppAsset = update.supportsInAppAssetFor(currentPlatform())
                UpdateAvailableDialog(
                    info = update,
                    installState = installState,
                    supportsInAppInstall = updateRepository.supportsInAppInstall && isSupportedInAppAsset,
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
                        val isIpa = info.assetName?.endsWith(".ipa", ignoreCase = true) == true
                        Text(
                            text = if (isIpa) s.updateExportPickerLaunched else s.updateInstallerLaunched,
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
            val isReady = installState is UpdateInstallState.ReadyToInstall
            TextButton(
                enabled = !isDownloading,
                onClick = {
                    if (isReady) {
                        onDismiss()
                    } else {
                        scope.launch { onInstallOrDownload() }
                    }
                },
            ) {
                val isIpa = info.assetName?.endsWith(".ipa", ignoreCase = true) == true
                Text(
                    when {
                        isReady -> s.commonClose
                        !supportsInAppInstall -> s.updateGoToDownload
                        isIpa -> s.updateDownloadAndExport
                        else -> s.updateDownloadAndInstall
                    },
                )
            }
        },
        dismissButton = {
            if (installState !is UpdateInstallState.ReadyToInstall) {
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
private fun RootRouter(
    authRepository: AuthRepository = koinInject(),
) {
    val activeSession by authRepository.activeSession.collectAsState()
    val sessionToken = activeSession?.let { "${it.profile.id}::${it.sid}" }
    var allowAutoConnect by rememberSaveable { mutableStateOf(true) }
    if (activeSession == null) {
        AuthScreen(
            autoConnectDefault = allowAutoConnect,
            onAutoConnectAttempted = { allowAutoConnect = false },
        )
    } else {
        LaunchedEffect(Unit) { allowAutoConnect = false }
        AdaptiveMainShell(sessionKey = sessionToken.orEmpty())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdaptiveMainShell(sessionKey: String) {
    val s = strings
    val palette = dsmgrColors
    var selectedTabName by rememberSaveable { mutableStateOf(MainTab.Dashboard.name) }
    var lastRootTabName by rememberSaveable { mutableStateOf(MainTab.OpsHub.name) }
    var showToolSwitcher by remember { mutableStateOf(false) }
    var showAgentOverlay by remember { mutableStateOf(false) }
    var agentInitialPrompt by remember { mutableStateOf<String?>(null) }
    var globalRefreshTick by remember { mutableStateOf(0) }

    val openAgent: (String?) -> Unit = { prompt ->
        agentInitialPrompt = prompt
        showAgentOverlay = true
    }

    val selectedTab = runCatching { MainTab.valueOf(selectedTabName) }.getOrDefault(MainTab.Dashboard)
    val lastRootTab = runCatching { MainTab.valueOf(lastRootTabName) }.getOrDefault(MainTab.OpsHub)
    val tabStateHolder = rememberSaveableStateHolder()

    var previousSessionKey by remember { mutableStateOf(sessionKey) }
    LaunchedEffect(sessionKey) {
        if (previousSessionKey != sessionKey) {
            MainTab.entries.filter { it != MainTab.Settings }.forEach { tab ->
                tabStateHolder.removeState("${previousSessionKey}_${tab.name}")
            }
            previousSessionKey = sessionKey
        }
    }

    fun tabStateKey(tab: MainTab): String =
        if (tab == MainTab.Settings) tab.name else "${sessionKey}_${tab.name}"

    val selectTab: (MainTab) -> Unit = { target ->
        if (target in MobileRootTabs) {
            lastRootTabName = target.name
        } else if (selectedTab in MobileRootTabs) {
            lastRootTabName = selectedTab.name
        }
        selectedTabName = target.name
    }

    CompositionLocalProvider(
        LocalPollingPaused provides showAgentOverlay,
        LocalGlobalRefreshTick provides globalRefreshTick,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.sheetCanvas)
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyDown &&
                        (keyEvent.isMetaPressed || keyEvent.isCtrlPressed)
                    ) {
                        when (keyEvent.key) {
                            Key.K -> {
                                showAgentOverlay = !showAgentOverlay
                                true
                            }
                            Key.R -> {
                                if (!showAgentOverlay) {
                                    globalRefreshTick++
                                    true
                                } else {
                                    false
                                }
                            }
                            else -> false
                        }
                    } else {
                        false
                    }
                },
        ) {
        val useRail = maxWidth >= 680.dp

        if (useRail) {
            val effectiveDesktopTab = if (selectedTab == MainTab.OpsHub) MainTab.Docker else selectedTab
            CompositionLocalProvider(
                LocalFloatingBarBottomPadding provides 0.dp,
                LocalIsCompactScreen provides false,
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = palette.cardSurface,
                        header = {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                            ) {
                                DsmgrBrandMark(size = 40.dp)
                            }
                        },
                        modifier = Modifier
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        DesktopRailTabs.forEach { tab ->
                            val tabLabel = tab.label(s)
                            val accent = tab.accentColor(palette)
                            NavigationRailItem(
                                selected = effectiveDesktopTab == tab,
                                onClick = { selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tabLabel,
                                        tint = accent,
                                    )
                                },
                                label = {
                                    Text(
                                        text = tabLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                        NavigationRailItem(
                            selected = showAgentOverlay,
                            onClick = { openAgent(null) },
                            icon = {
                                Icon(
                                    imageVector = DsmgrIcons.Bolt,
                                    contentDescription = s.agentShortLabel,
                                    tint = palette.accentViolet,
                                )
                            },
                            label = {
                                Text(
                                    text = s.agentShortLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                    VerticalDivider(thickness = 1.dp, color = palette.cardBorder)
                    Box(modifier = Modifier.weight(1f).fillMaxSize().navigationBarsPadding()) {
                        tabStateHolder.SaveableStateProvider(tabStateKey(effectiveDesktopTab)) {
                            TabContent(
                                tab = effectiveDesktopTab,
                                onSelectTab = selectTab,
                                onOpenAgent = openAgent,
                            )
                        }
                    }
                }
            }
        } else {
            val isOpsTool = selectedTab in OpsToolTabs
            PlatformBackHandler(enabled = isOpsTool && !showAgentOverlay) {
                selectTab(lastRootTab)
            }

            val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            CompositionLocalProvider(
                LocalFloatingBarBottomPadding provides if (isOpsTool) 20.dp else (96.dp + navBarBottomPadding),
                LocalIsCompactScreen provides true,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (isOpsTool) {
                            OpsToolTopBar(
                                title = selectedTab.label(s),
                                switchLabel = s.opsSwitchTool,
                                onBack = { selectTab(lastRootTab) },
                                onOpenSwitcher = { showToolSwitcher = true },
                            )
                            Surface(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                                color = palette.sheetCanvas,
                            ) {
                                Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                                    tabStateHolder.SaveableStateProvider(tabStateKey(selectedTab)) {
                                        TabContent(
                                            tab = selectedTab,
                                            onSelectTab = selectTab,
                                            onOpenAgent = openAgent,
                                        )
                                    }
                                }
                            }
                        } else {
                            val rootPagerState = rememberPagerState(
                                initialPage = MobileRootTabs.indexOf(selectedTab).coerceAtLeast(0),
                                pageCount = { MobileRootTabs.size },
                            )
                            BindPagerTabSync(
                                pagerState = rootPagerState,
                                selectedPage = MobileRootTabs.indexOf(selectedTab),
                                onPageSelected = { page ->
                                    val tab = MobileRootTabs.getOrNull(page) ?: return@BindPagerTabSync
                                    if (selectedTabName != tab.name) {
                                        lastRootTabName = tab.name
                                        selectedTabName = tab.name
                                    }
                                },
                            )
                            Box(modifier = Modifier.fillMaxSize()) {
                                HorizontalPager(
                                    state = rootPagerState,
                                    beyondViewportPageCount = 1,
                                    modifier = Modifier.fillMaxSize(),
                                ) { page ->
                                    val pageTab = MobileRootTabs[page]
                                    val isPageActive = rootPagerState.currentPage == page && !showAgentOverlay
                                    CompositionLocalProvider(
                                        LocalPollingPaused provides !isPageActive,
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            tabStateHolder.SaveableStateProvider(tabStateKey(pageTab)) {
                                                TabContent(
                                                    tab = pageTab,
                                                    isPageActive = isPageActive,
                                                    onSelectTab = selectTab,
                                                    onOpenAgent = openAgent,
                                                )
                                            }
                                        }
                                    }
                                }

                                // Floating Pill Bottom Dock on top-level tabs
                                FloatingBottomDock(
                                    tabs = MobileRootTabs,
                                    selectedTab = MobileRootTabs.getOrElse(rootPagerState.currentPage) { selectedTab },
                                    onSelect = selectTab,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .navigationBarsPadding()
                                        .padding(horizontal = 18.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (showToolSwitcher) {
                ModalBottomSheet(
                    onDismissRequest = { showToolSwitcher = false },
                    containerColor = palette.sheetCanvas,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = s.opsSwitchTool,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.headerTitle,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                            OpsToolTabs.forEachIndexed { idx, tool ->
                                val isCurrent = tool == selectedTab
                                val accent = tool.accentColor(palette)
                                DsmgrListRow(
                                    icon = tool.icon,
                                    title = tool.label(s),
                                    subtitle = tool.subtitle(s),
                                    iconTint = accent,
                                    iconBg = accent.copy(alpha = if (isCurrent) palette.accentBadgeAlpha + 0.10f else palette.accentBadgeAlpha),
                                    showDivider = idx > 0,
                                    trailing = if (isCurrent) {
                                        {
                                            Icon(
                                                imageVector = DsmgrIcons.CheckCircle,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        showToolSwitcher = false
                                        selectedTabName = tool.name
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
    if (showAgentOverlay) {
        PlatformBackHandler(enabled = true) {
            showAgentOverlay = false
        }
        FullScreenOverlay {
            AgentOverlayScreen(
                initialPrompt = agentInitialPrompt,
                onInitialPromptConsumed = { agentInitialPrompt = null },
                onDismiss = { showAgentOverlay = false },
            )
        }
    }
}

@Composable
private fun OpsToolTopBar(
    title: String,
    switchLabel: String,
    onBack: () -> Unit,
    onOpenSwitcher: () -> Unit,
) {
    val palette = dsmgrColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.headerTint)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            onClick = onBack,
            shape = CircleShape,
            color = palette.headerButtonBg,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = DsmgrIcons.ArrowBack,
                    contentDescription = null,
                    tint = palette.headerTitle,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = palette.headerTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Surface(
            onClick = onOpenSwitcher,
            shape = CircleShape,
            color = palette.headerButtonBg,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = DsmgrIcons.SwapHoriz,
                    contentDescription = switchLabel,
                    tint = palette.headerTitle,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = switchLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.headerTitle,
                )
            }
        }
    }
}

@Composable
private fun FloatingBottomDock(
    tabs: List<MainTab>,
    selectedTab: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = strings
    val palette = dsmgrColors

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(66.dp),
        shape = RoundedCornerShape(33.dp),
        color = palette.dockSurface,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, palette.dockBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            tabs.forEach { tab ->
                val isSelected = tab == selectedTab
                val pillBg by animateColorAsState(
                    if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                )
                val contentColor by animateColorAsState(
                    if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val tabLabel = tab.label(s)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(26.dp))
                        .background(pillBg)
                        .clickable { onSelect(tab) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tabLabel,
                            tint = contentColor,
                            modifier = Modifier.size(21.dp),
                        )
                        Text(
                            text = tabLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
    isPageActive: Boolean = true,
    onSelectTab: (MainTab) -> Unit,
    onOpenAgent: (String?) -> Unit,
) {
    when (tab) {
        MainTab.Dashboard -> DashboardScreen(
            onOpenQuickTool = { tool ->
                val target = when (tool) {
                    DashboardQuickTool.FILES -> MainTab.Files
                    DashboardQuickTool.DOCKER -> MainTab.Docker
                    DashboardQuickTool.DOWNLOADS -> MainTab.Downloads
                    DashboardQuickTool.STORAGE -> MainTab.Storage
                    DashboardQuickTool.PACKAGES -> MainTab.Packages
                    DashboardQuickTool.VMM -> MainTab.Vmm
                    DashboardQuickTool.LOGS -> MainTab.Logs
                    DashboardQuickTool.CONTROL_PANEL -> MainTab.ControlPanel
                    DashboardQuickTool.PHOTOS -> MainTab.Photos
                }
                onSelectTab(target)
            },
            onOpenAiAssistant = { onOpenAgent(null) },
            onAskAi = { prompt -> onOpenAgent(prompt) },
        )
        MainTab.Files -> FilesScreen(
            isPageActive = isPageActive,
            backHandler = { enabled, onBack ->
                PlatformBackHandler(enabled = enabled && isPageActive, onBack = onBack)
            },
        )
        MainTab.OpsHub -> OpsHubScreen(
            onOpenTool = onSelectTab,
            onOpenAiAssistant = { onOpenAgent(null) },
        )
        MainTab.Photos -> PhotosScreen(
            backHandler = { enabled, onBack ->
                PlatformBackHandler(enabled = enabled, onBack = onBack)
            },
        )
        MainTab.Docker -> DockerScreen(
            onAskAi = { prompt -> onOpenAgent(prompt) },
            backHandler = { enabled, onBack ->
                PlatformBackHandler(enabled = enabled, onBack = onBack)
            },
        )
        MainTab.Downloads -> DownloadStationScreen()
        MainTab.Storage -> StorageScreen(
            onAskAi = { prompt -> onOpenAgent(prompt) },
        )
        MainTab.Packages -> PackagesScreen()
        MainTab.Vmm -> VmmScreen()
        MainTab.Logs -> LogsScreen(
            onAskAi = { prompt -> onOpenAgent(prompt) },
        )
        MainTab.HostShell -> HostShellScreen(
            onOpenPackages = { onSelectTab(MainTab.Packages) },
            onAskAi = { prompt -> onOpenAgent(prompt) },
            backHandler = { enabled, onBack ->
                PlatformBackHandler(enabled = enabled && isPageActive, onBack = onBack)
            },
        )
        MainTab.ControlPanel -> ControlPanelScreen()
        MainTab.Settings -> SettingsScreen(isPageActive = isPageActive)
    }
}
