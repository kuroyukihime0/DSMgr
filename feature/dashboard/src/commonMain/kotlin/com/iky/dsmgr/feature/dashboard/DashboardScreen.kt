package com.iky.dsmgr.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.time.Duration.Companion.seconds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.ControlPanelRepository
import com.iky.dsmgr.core.data.DashboardRepository
import com.iky.dsmgr.core.model.ConnectedUser
import com.iky.dsmgr.core.model.DashboardSnapshot
import com.iky.dsmgr.core.model.DsmNotification
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.ProcessInfo
import com.iky.dsmgr.core.model.StorageVolumeInfo
import com.iky.dsmgr.core.model.SystemUtilization
import com.iky.dsmgr.core.ui.components.ChartSeries
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrGradientProgressBar
import com.iky.dsmgr.core.ui.components.DsmgrPageShell
import com.iky.dsmgr.core.ui.components.DsmgrPullToRefreshBox
import com.iky.dsmgr.core.ui.components.DsmgrSectionLabel
import com.iky.dsmgr.core.ui.components.DsmgrSegmentedControl
import com.iky.dsmgr.core.ui.components.DsmgrShimmerBlock
import com.iky.dsmgr.core.ui.components.OnGlobalRefresh
import com.iky.dsmgr.core.ui.components.RealtimeLineChart
import com.iky.dsmgr.core.ui.components.formatLocalEpochSeconds
import com.iky.dsmgr.core.ui.components.rememberDsmgrShimmerBrush
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.LocalGlobalRefreshTick
import com.iky.dsmgr.core.ui.theme.LocalIsCompactScreen
import com.iky.dsmgr.core.ui.theme.LocalPollingPaused
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

enum class DashboardQuickTool {
    FILES,
    PHOTOS,
    DOCKER,
    DOWNLOADS,
    STORAGE,
    PACKAGES,
    VMM,
    LOGS,
    CONTROL_PANEL,
}

private enum class DashboardTab {
    OVERVIEW,
    MONITOR,
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    modifier: Modifier = Modifier,
    onOpenQuickTool: ((DashboardQuickTool) -> Unit)? = null,
    onOpenAiAssistant: (() -> Unit)? = null,
    onAskAi: ((String) -> Unit)? = null,
    authRepository: AuthRepository = koinInject(),
    dashboardRepository: DashboardRepository = koinInject(),
    controlPanelRepository: ControlPanelRepository = koinInject(),
) {
    val s = strings
    val session by authRepository.activeSession.collectAsState()
    val cachedState by dashboardRepository.cachedState.collectAsState()
    val scope = rememberCoroutineScope()

    val currentProfileId = session?.profile?.id
    val activeCache = cachedState?.takeIf { it.profileId == currentProfileId }

    var selectedTabName by rememberSaveable { mutableStateOf(DashboardTab.OVERVIEW.name) }
    val selectedTab = runCatching { DashboardTab.valueOf(selectedTabName) }.getOrDefault(DashboardTab.OVERVIEW)

    var localSnapshot by remember(currentProfileId) { mutableStateOf<DashboardSnapshot?>(null) }
    var localHasFullSnapshot by remember(currentProfileId) { mutableStateOf(false) }
    var localProcesses by remember(currentProfileId) { mutableStateOf<List<ProcessInfo>>(emptyList()) }
    var localCpuHistory by remember(currentProfileId) { mutableStateOf<List<Float>>(emptyList()) }
    var localMemHistory by remember(currentProfileId) { mutableStateOf<List<Float>>(emptyList()) }
    var localRxHistory by remember(currentProfileId) { mutableStateOf<List<Float>>(emptyList()) }
    var localTxHistory by remember(currentProfileId) { mutableStateOf<List<Float>>(emptyList()) }

    val snapshot = activeCache?.snapshot ?: localSnapshot
    val hasFullSnapshot = (activeCache?.hasFullSnapshot == true) || localHasFullSnapshot
    val processes = activeCache?.processes?.takeIf { it.isNotEmpty() } ?: localProcesses
    val cpuHistory = activeCache?.cpuHistory?.takeIf { it.isNotEmpty() } ?: localCpuHistory
    val memHistory = activeCache?.memHistory?.takeIf { it.isNotEmpty() } ?: localMemHistory
    val rxHistory = activeCache?.rxHistory?.takeIf { it.isNotEmpty() } ?: localRxHistory
    val txHistory = activeCache?.txHistory?.takeIf { it.isNotEmpty() } ?: localTxHistory

    var isManualRefreshing by remember(currentProfileId) { mutableStateOf(false) }
    var inFlightCount by remember(currentProfileId) { mutableStateOf(0) }
    var loadSeq by remember(currentProfileId) { mutableStateOf(0) }
    var errorText by remember(currentProfileId) { mutableStateOf<String?>(null) }
    var processErrorText by remember(currentProfileId) { mutableStateOf<String?>(null) }
    var notifications by remember(currentProfileId) { mutableStateOf<List<DsmNotification>>(emptyList()) }
    var notificationsError by remember(currentProfileId) { mutableStateOf<String?>(null) }
    var notifyRequestSeq by remember(currentProfileId) { mutableStateOf(0) }
    var showNotificationsSheet by remember(currentProfileId) { mutableStateOf(false) }
    var isLoadingNotifications by remember(currentProfileId) { mutableStateOf(false) }
    var isClearingNotifications by remember(currentProfileId) { mutableStateOf(false) }
    var showClearNotificationsConfirm by remember(currentProfileId) { mutableStateOf(false) }

    suspend fun loadNotifications() {
        val seq = ++notifyRequestSeq
        isLoadingNotifications = true
        try {
            when (val res = controlPanelRepository.listNotifications()) {
                is DsmResult.Success -> if (seq == notifyRequestSeq) {
                    notifications = res.data
                    notificationsError = null
                }
                is DsmResult.Failure -> if (seq == notifyRequestSeq) {
                    notificationsError = s.errorMessage(res.error)
                }
            }
        } finally {
            if (seq == notifyRequestSeq) {
                isLoadingNotifications = false
            }
        }
    }

    suspend fun loadDashboard(
        fullRefresh: Boolean,
        includeProcesses: Boolean,
        showSpinner: Boolean,
    ) {
        val seq = ++loadSeq
        if (showSpinner) isManualRefreshing = true
        inFlightCount++
        try {
            val result = if (fullRefresh) {
                dashboardRepository.fetchDashboard()
            } else {
                dashboardRepository.fetchDashboardLiveMetrics()
            }
            if (seq == loadSeq) {
                when (result) {
                    is DsmResult.Success -> {
                        val incoming = result.data
                        val prevLocal = localSnapshot
                        localSnapshot = if (!fullRefresh && prevLocal != null) {
                            incoming.copy(
                                systemInfo = incoming.systemInfo ?: prevLocal.systemInfo,
                                utilization = incoming.utilization ?: prevLocal.utilization,
                                volumes = prevLocal.volumes,
                                pools = prevLocal.pools,
                                connections = prevLocal.connections,
                            )
                        } else {
                            incoming
                        }
                        if (fullRefresh) {
                            localHasFullSnapshot = true
                        }
                        errorText = null
                        result.data.utilization?.let { u ->
                            localCpuHistory = (localCpuHistory + u.cpuTotalPercent.toFloat()).takeLast(30)
                            localMemHistory = (localMemHistory + u.memoryUsagePercent.toFloat()).takeLast(30)
                            localRxHistory = (localRxHistory + u.networkRxBytesPerSec.toFloat()).takeLast(30)
                            localTxHistory = (localTxHistory + u.networkTxBytesPerSec.toFloat()).takeLast(30)
                        }
                    }
                    is DsmResult.Failure -> {
                        errorText = s.dashRefreshFailed(s.errorMessage(result.error))
                    }
                }
            }
            if (includeProcesses) {
                when (val procResult = dashboardRepository.listProcesses()) {
                    is DsmResult.Success -> if (seq == loadSeq) localProcesses = procResult.data
                    is DsmResult.Failure -> Unit
                }
            }
        } finally {
            inFlightCount = (inFlightCount - 1).coerceAtLeast(0)
            if (showSpinner && seq == loadSeq) isManualRefreshing = false
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val isPollingPaused = LocalPollingPaused.current
    val isCompactScreen = LocalIsCompactScreen.current
    val currentHasFullSnapshot by rememberUpdatedState(hasFullSnapshot)

    OnGlobalRefresh(enabled = session != null && !isPollingPaused) {
        scope.launch { loadNotifications() }
        loadDashboard(
            fullRefresh = true,
            includeProcesses = selectedTab == DashboardTab.MONITOR,
            showSpinner = true,
        )
    }

    // Initial full load
    LaunchedEffect(currentProfileId, session != null) {
        if (session == null) return@LaunchedEffect
        launch { loadNotifications() }
        if (!currentHasFullSnapshot && inFlightCount == 0) {
            loadDashboard(
                fullRefresh = true,
                includeProcesses = selectedTab == DashboardTab.MONITOR && processes.isEmpty(),
                showSpinner = snapshot == null,
            )
        }
    }

    // Independent process list fetch + 4s foreground refresh when viewing MONITOR tab
    LaunchedEffect(lifecycleOwner, currentProfileId, selectedTab, isPollingPaused, session != null) {
        if (session == null || selectedTab != DashboardTab.MONITOR || isPollingPaused) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive && session != null) {
                when (val procResult = dashboardRepository.listProcesses()) {
                    is DsmResult.Success -> {
                        localProcesses = procResult.data
                        processErrorText = null
                    }
                    is DsmResult.Failure -> {
                        if (processes.isEmpty()) {
                            processErrorText = s.errorMessage(procResult.error)
                        }
                    }
                }
                delay(4_000L)
            }
        }
    }

    // Foreground-only lightweight 2s polling (SYNO.DSM.Info + SYNO.Core.System + SYNO.Core.System.Utilization).
    // Automatically upgrades to fullRefresh if initial full snapshot hasn't succeeded yet.
    // Automatically pauses when app enters background or a full-screen overlay covers the dashboard.
    LaunchedEffect(lifecycleOwner, currentProfileId, isPollingPaused, session != null) {
        if (session == null || isPollingPaused) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            delay(2_000L)
            while (isActive && session != null) {
                if (inFlightCount == 0 && !isManualRefreshing) {
                    loadDashboard(
                        fullRefresh = !currentHasFullSnapshot,
                        includeProcesses = false,
                        showSpinner = false,
                    )
                }
                delay(2_000L)
            }
        }
    }

    val palette = dsmgrColors
    val bottomDockPadding = LocalFloatingBarBottomPadding.current
    var revealEndpoint by remember(currentProfileId) { mutableStateOf(false) }

    DsmgrPageShell(
        title = s.dashTitle,
        subtitle = session?.serverName ?: s.dashPollingSubtitle,
        modifier = modifier,
        actions = {
            // DSM Notification Center bell with unread badge
            Box {
                Surface(
                    onClick = {
                        showNotificationsSheet = true
                        scope.launch { loadNotifications() }
                    },
                    shape = CircleShape,
                    color = palette.headerButtonBg,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = DsmgrIcons.Notifications,
                            contentDescription = s.dashNotificationsTitle,
                            tint = palette.headerTitle,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (notifications.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 2.dp),
                    ) {
                        Text(
                            text = if (notifications.size > 99) "99+" else notifications.size.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.dp),
                        )
                    }
                }
            }
            if (onOpenAiAssistant != null) {
                Surface(
                    onClick = onOpenAiAssistant,
                    shape = CircleShape,
                    color = palette.headerButtonBg,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = DsmgrIcons.Bolt,
                            contentDescription = s.agentTitle,
                            tint = palette.headerTitle,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Surface(
                onClick = {
                    scope.launch {
                        launch { loadNotifications() }
                        loadDashboard(
                            fullRefresh = true,
                            includeProcesses = selectedTab == DashboardTab.MONITOR,
                            showSpinner = true,
                        )
                    }
                },
                enabled = !isManualRefreshing,
                shape = CircleShape,
                color = palette.headerButtonBg,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isManualRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = palette.headerTitle,
                        )
                    } else {
                        Icon(
                            imageVector = DsmgrIcons.Refresh,
                            contentDescription = s.commonRefresh,
                            tint = palette.headerTitle,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        },
    ) {
        DsmgrPullToRefreshBox(
            isRefreshing = isManualRefreshing && snapshot != null,
            onRefresh = {
                scope.launch {
                    launch { loadNotifications() }
                    loadDashboard(
                        fullRefresh = true,
                        includeProcesses = selectedTab == DashboardTab.MONITOR,
                        showSpinner = true,
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DsmgrSegmentedControl(
                options = DashboardTab.entries,
                selected = selectedTab,
                onSelect = { selectedTabName = it.name },
                label = { tab ->
                    if (tab == DashboardTab.OVERVIEW) s.dashTabOverview else s.dashTabMonitor
                },
            )

            if (errorText != null && snapshot != null) {
                DsmgrBanner(
                    text = errorText.orEmpty(),
                    isError = true,
                    onDismiss = { errorText = null },
                )
            }

            when (selectedTab) {
                DashboardTab.OVERVIEW -> {
                    val activeSystem = snapshot?.systemInfo ?: session?.systemInfo
                    session?.let { active ->
                        DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(palette.statusSuccess),
                                    )
                                    Text(
                                        text = activeSystem?.model ?: active.profile.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                    ) {
                                        Text(
                                            text = activeSystem?.versionString?.ifBlank { "DSM 7.x" } ?: "DSM 7.x",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    val endpointDisplay = if (revealEndpoint) {
                                        active.profile.displayEndpoint
                                    } else {
                                        "********"
                                    }
                                    Text(
                                        text = "$endpointDisplay  ·  ${s.commonUser}: ${active.profile.username}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Surface(
                                        onClick = { revealEndpoint = !revealEndpoint },
                                        shape = CircleShape,
                                        color = Color.Transparent,
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (revealEndpoint) {
                                                    DsmgrIcons.VisibilityOff
                                                } else {
                                                    DsmgrIcons.Visibility
                                                },
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                                activeSystem?.let { info ->
                                    val tempText = info.temperature?.let { "${it}°C" } ?: s.commonUnknown
                                    Text(
                                        text = s.dashSystemSummary(info.ramMb, tempText, formatUptime(info.uptimeSeconds, s)),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }

                    // Quick Ops Tools horizontal strip — compact screens only (desktop already has NavigationRail)
                    if (onOpenQuickTool != null && isCompactScreen) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DsmgrSectionLabel(s.opsQuickLaunch)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                QuickToolPill(
                                    icon = DsmgrIcons.Image,
                                    label = s.tabPhotos,
                                    tint = palette.accentPink,
                                    onClick = { onOpenQuickTool(DashboardQuickTool.PHOTOS) },
                                )
                                QuickToolPill(
                                    icon = DsmgrIcons.Container,
                                    label = s.tabDocker,
                                    tint = palette.accentSky,
                                    onClick = { onOpenQuickTool(DashboardQuickTool.DOCKER) },
                                )
                                QuickToolPill(
                                    icon = DsmgrIcons.Download,
                                    label = s.tabDownloads,
                                    tint = palette.accentGreen,
                                    onClick = { onOpenQuickTool(DashboardQuickTool.DOWNLOADS) },
                                )
                                QuickToolPill(
                                    icon = DsmgrIcons.Storage,
                                    label = s.tabStorage,
                                    tint = palette.accentAmber,
                                    onClick = { onOpenQuickTool(DashboardQuickTool.STORAGE) },
                                )
                                QuickToolPill(
                                    icon = DsmgrIcons.Apps,
                                    label = s.tabPackages,
                                    tint = palette.accentMagenta,
                                    onClick = { onOpenQuickTool(DashboardQuickTool.PACKAGES) },
                                )
                                QuickToolPill(
                                    icon = DsmgrIcons.Memory,
                                    label = s.tabVmm,
                                    tint = palette.accentViolet,
                                    onClick = { onOpenQuickTool(DashboardQuickTool.VMM) },
                                )
                                QuickToolPill(
                                    icon = DsmgrIcons.Terminal,
                                    label = s.tabLogs,
                                    tint = palette.accentTeal,
                                    onClick = { onOpenQuickTool(DashboardQuickTool.LOGS) },
                                )
                                QuickToolPill(
                                    icon = DsmgrIcons.Tune,
                                    label = s.tabControlPanel,
                                    tint = palette.accentBlue,
                                    onClick = { onOpenQuickTool(DashboardQuickTool.CONTROL_PANEL) },
                                )
                            }
                        }
                    }

                if (snapshot == null) {
                    if (errorText != null && !isManualRefreshing) {
                        DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = DsmgrIcons.Refresh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = errorText.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    enabled = !isManualRefreshing,
                                    onClick = {
                                        scope.launch {
                                            loadDashboard(
                                                fullRefresh = true,
                                                includeProcesses = selectedTab == DashboardTab.MONITOR,
                                                showSpinner = true,
                                            )
                                        }
                                    },
                                ) {
                                    Text(s.commonRefresh)
                                }
                            }
                        }
                    } else {
                        val shimmerBrush = rememberDsmgrShimmerBrush()
                        UtilizationSkeletonCard(shimmerBrush)
                        StorageSkeletonCard(shimmerBrush)
                    }
                } else {
                    snapshot.utilization?.let { util ->
                        UtilizationCard(util, s)
                    }

                    val volumes = snapshot.volumes
                    if (volumes.isNotEmpty()) {
                        StorageCard(volumes, s)
                    }

                    val connections = snapshot.connections
                    if (connections.isNotEmpty()) {
                        ConnectionsCard(connections, s)
                    }
                }

                session?.capabilities?.let { caps ->
                    val detectedFeatures = buildList<Pair<String, DashboardQuickTool?>> {
                        if (caps.hasFileStation) add("File Station" to DashboardQuickTool.FILES)
                        if (caps.hasContainerManager) add("Container Manager" to DashboardQuickTool.DOCKER)
                        if (caps.hasContainerProjects) add("Compose Projects" to DashboardQuickTool.DOCKER)
                        if (caps.hasDownloadStation) add("Download Station" to DashboardQuickTool.DOWNLOADS)
                        if (caps.hasVirtualMachineManager) add("VMM" to DashboardQuickTool.VMM)
                        if (caps.hasStorageTiering) add("Storage Tiering" to DashboardQuickTool.STORAGE)
                        if (caps.hasPhotos) add("Synology Photos" to DashboardQuickTool.PHOTOS)
                    }
                    if (detectedFeatures.isNotEmpty()) {
                        DsmgrSectionLabel(s.dashDetectedCapabilities)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            detectedFeatures.forEach { (feature, targetTool) ->
                                val clickable = targetTool != null && onOpenQuickTool != null
                                Surface(
                                    onClick = {
                                        if (targetTool != null) {
                                            onOpenQuickTool?.invoke(targetTool)
                                        }
                                    },
                                    enabled = clickable,
                                    shape = RoundedCornerShape(14.dp),
                                    color = palette.cardSurface,
                                    border = BorderStroke(1.dp, palette.cardBorder),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(palette.statusSuccess),
                                        )
                                        Text(
                                            text = feature,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            DashboardTab.MONITOR -> {
                DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = s.dashCpuMemTrend,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            val cpuNow = snapshot?.utilization?.cpuTotalPercent ?: 0
                            val memNow = snapshot?.utilization?.memoryUsagePercent ?: 0
                            Text(
                                "CPU $cpuNow% · MEM $memNow%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        RealtimeLineChart(
                            series = listOf(
                                ChartSeries(cpuHistory, MaterialTheme.colorScheme.primary),
                                ChartSeries(memHistory, MaterialTheme.colorScheme.tertiary),
                            ),
                            maxValue = 100f,
                            height = 140.dp,
                        )
                    }
                }

                DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = s.dashNetworkThroughput,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            val rxNow = snapshot?.utilization?.networkRxBytesPerSec ?: 0L
                            val txNow = snapshot?.utilization?.networkTxBytesPerSec ?: 0L
                            Text(
                                "↓ ${formatRate(rxNow)}  ↑ ${formatRate(txNow)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        RealtimeLineChart(
                            series = listOf(
                                ChartSeries(rxHistory, MaterialTheme.colorScheme.primary),
                                ChartSeries(txHistory, MaterialTheme.colorScheme.secondary),
                            ),
                            height = 120.dp,
                        )
                    }
                }

                DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(s.dashTaskManagerTitle, style = MaterialTheme.typography.titleMedium)
                        if (processes.isEmpty()) {
                            Text(
                                text = processErrorText?.let { s.dashProcessLoadFailed(it) } ?: s.dashLoadingProcesses,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (processErrorText != null) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        } else {
                            processes.take(15).forEachIndexed { index, proc ->
                                if (index > 0) HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = proc.command,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            s.dashProcessMeta(proc.pid, proc.status),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        val memLabel = formatBytes(proc.memoryKb * 1024L)
                                        Text(
                                            text = "CPU ${proc.cpuPercent}% · $memLabel",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        if (onAskAi != null && proc.cpuPercent >= 20.0) {
                                            IconButton(
                                                onClick = {
                                                    onAskAi(s.dashAskAiProcessPrompt(proc.command, proc.cpuPercent.toInt(), memLabel))
                                                },
                                                modifier = Modifier.size(28.dp),
                                            ) {
                                                Icon(
                                                    imageVector = DsmgrIcons.Bolt,
                                                    contentDescription = s.commonAskAi,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp),
                                                )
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
            Spacer(modifier = Modifier.height(bottomDockPadding))
        }
        }
    }

    if (showNotificationsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showNotificationsSheet = false },
            containerColor = palette.sheetCanvas,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = s.dashNotificationsTitle,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (notifications.isNotEmpty()) {
                        TextButton(
                            enabled = !isClearingNotifications,
                            onClick = { showClearNotificationsConfirm = true },
                        ) {
                            Text(s.commonClearAll, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                if (notificationsError != null) {
                    DsmgrBanner(
                        text = notificationsError.orEmpty(),
                        isError = true,
                        onDismiss = { notificationsError = null },
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    when {
                        isLoadingNotifications && notifications.isEmpty() -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }
                        notifications.isEmpty() -> {
                            Text(
                                text = s.dashNotificationsEmpty,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        else -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                notifications.forEach { notify ->
                                    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = notify.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                                )
                                                if (notify.timeEpochSec > 0L) {
                                                    Text(
                                                        text = formatLocalEpochSeconds(notify.timeEpochSec),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                            SelectionContainer {
                                                Text(
                                                    text = notify.message,
                                                    style = MaterialTheme.typography.bodySmall,
                                                )
                                            }
                                            if (onAskAi != null) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.End,
                                                ) {
                                                    TextButton(
                                                        onClick = {
                                                            showNotificationsSheet = false
                                                            onAskAi(s.dashAskAiNotifyPrompt("${notify.title}: ${notify.message}"))
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                    ) {
                                                        Icon(DsmgrIcons.Bolt, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Text(s.commonAskAi, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 4.dp))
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
            }
        }
    }

    if (showClearNotificationsConfirm) {
        AlertDialog(
            onDismissRequest = { showClearNotificationsConfirm = false },
            title = { Text(s.commonClearAll) },
            text = { Text(s.dashNotificationsClearConfirm) },
            confirmButton = {
                TextButton(
                    enabled = !isClearingNotifications,
                    onClick = {
                        showClearNotificationsConfirm = false
                        scope.launch {
                            isClearingNotifications = true
                            try {
                                when (val res = controlPanelRepository.clearNotifications()) {
                                    is DsmResult.Success -> {
                                        notifications = emptyList()
                                        notificationsError = null
                                    }
                                    is DsmResult.Failure -> {
                                        notificationsError = s.errorMessage(res.error)
                                    }
                                }
                            } finally {
                                isClearingNotifications = false
                            }
                        }
                    },
                ) {
                    Text(s.commonConfirm, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearNotificationsConfirm = false }) {
                    Text(s.commonCancel)
                }
            },
        )
    }
}

@Composable
private fun QuickToolPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val badgeAlpha = dsmgrColors.accentBadgeAlpha
    DsmgrCard(onClick = onClick) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = badgeAlpha)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun UtilizationCard(util: SystemUtilization, s: DsmgrStrings) {
    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(DsmgrIcons.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(s.dashResourceMonitor, style = MaterialTheme.typography.titleMedium)
            }

            MetricProgressRow(
                label = s.dashCpuUsage,
                detail = s.dashCpuDetail(util.cpuTotalPercent, util.cpuUserPercent, util.cpuSystemPercent),
                progress = util.cpuTotalPercent / 100f,
            )

            MetricProgressRow(
                label = s.dashMemoryUsage,
                detail = "${util.memoryUsagePercent}%",
                progress = util.memoryUsagePercent / 100f,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${s.dashDownloadRate}: ${formatRate(util.networkRxBytesPerSec)}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "${s.dashUploadRate}: ${formatRate(util.networkTxBytesPerSec)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun StorageCard(volumes: List<StorageVolumeInfo>, s: DsmgrStrings) {
    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(DsmgrIcons.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(s.dashStorageSpace, style = MaterialTheme.typography.titleMedium)
            }

            volumes.forEachIndexed { index, volume ->
                if (index > 0) HorizontalDivider()
                val percent = (volume.usageFraction * 100).toInt()
                MetricProgressRow(
                    label = "${volume.displayName} (${volume.status})",
                    detail = "${formatBytes(volume.usedBytes)} / ${formatBytes(volume.totalBytes)} ($percent%)",
                    progress = volume.usageFraction,
                )
            }
        }
    }
}

@Composable
private fun ConnectionsCard(connections: List<ConnectedUser>, s: DsmgrStrings) {
    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(DsmgrIcons.People, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(s.dashActiveConnections(connections.size), style = MaterialTheme.typography.titleMedium)
            }

            connections.take(8).forEachIndexed { index, user ->
                if (index > 0) HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${user.username} (${user.protocol})",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    Text(
                        user.ipAddress,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricProgressRow(
    label: String,
    detail: String,
    progress: Float,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DsmgrGradientProgressBar(
            progress = progress.coerceIn(0f, 1f),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun UtilizationSkeletonCard(brush: Brush) {
    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DsmgrShimmerBlock(modifier = Modifier.size(20.dp), brush = brush, cornerRadius = 6.dp)
                DsmgrShimmerBlock(modifier = Modifier.width(88.dp).height(18.dp), brush = brush)
            }
            repeat(2) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        DsmgrShimmerBlock(modifier = Modifier.width(72.dp).height(13.dp), brush = brush)
                        DsmgrShimmerBlock(modifier = Modifier.width(56.dp).height(13.dp), brush = brush)
                    }
                    DsmgrShimmerBlock(modifier = Modifier.fillMaxWidth().height(8.dp), brush = brush, cornerRadius = 4.dp)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                DsmgrShimmerBlock(modifier = Modifier.width(108.dp).height(12.dp), brush = brush)
                DsmgrShimmerBlock(modifier = Modifier.width(108.dp).height(12.dp), brush = brush)
            }
        }
    }
}

@Composable
private fun StorageSkeletonCard(brush: Brush) {
    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DsmgrShimmerBlock(modifier = Modifier.size(20.dp), brush = brush, cornerRadius = 6.dp)
                DsmgrShimmerBlock(modifier = Modifier.width(84.dp).height(18.dp), brush = brush)
            }
            repeat(2) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        DsmgrShimmerBlock(modifier = Modifier.width(130.dp).height(13.dp), brush = brush)
                        DsmgrShimmerBlock(modifier = Modifier.width(90.dp).height(13.dp), brush = brush)
                    }
                    DsmgrShimmerBlock(modifier = Modifier.fillMaxWidth().height(8.dp), brush = brush, cornerRadius = 4.dp)
                }
            }
        }
    }
}

private fun formatUptime(seconds: Long, s: DsmgrStrings): String {
    if (seconds <= 0) return s.commonUnknown
    val days = seconds / 86_400
    val hours = (seconds % 86_400) / 3_600
    val minutes = (seconds % 3_600) / 60
    return when {
        days > 0 -> s.dashUptimeDaysHours(days, hours)
        hours > 0 -> s.dashUptimeHoursMins(hours, minutes)
        else -> s.dashUptimeMins(minutes)
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var idx = 0
    while (value >= 1024.0 && idx < units.lastIndex) {
        value /= 1024.0
        idx++
    }
    val rounded = (value * 10).toLong() / 10.0
    return "$rounded ${units[idx]}"
}

private fun formatRate(bytesPerSec: Long): String = "${formatBytes(bytesPerSec)}/s"
