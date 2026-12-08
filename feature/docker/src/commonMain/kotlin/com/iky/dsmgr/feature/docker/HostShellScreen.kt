package com.iky.dsmgr.feature.docker

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.ContainerRepository
import com.iky.dsmgr.core.data.HostShellInstallStep
import com.iky.dsmgr.core.data.HostShellManager
import com.iky.dsmgr.core.data.HostShellSpec
import com.iky.dsmgr.core.data.HostShellStatus
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrOpsScaffold
import com.iky.dsmgr.core.ui.components.DsmgrPullToRefreshBox
import com.iky.dsmgr.core.ui.components.DsmgrSectionLabel
import com.iky.dsmgr.core.ui.components.FullScreenOverlay
import com.iky.dsmgr.core.ui.components.OnGlobalRefresh
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

@Composable
fun HostShellScreen(
    modifier: Modifier = Modifier,
    onOpenPackages: (() -> Unit)? = null,
    onAskAi: ((String) -> Unit)? = null,
    backHandler: (@Composable (enabled: Boolean, onBack: () -> Unit) -> Unit)? = null,
    hostShellManager: HostShellManager = koinInject(),
    containerRepository: ContainerRepository = koinInject(),
    preferencesRepository: PreferencesRepository = koinInject(),
) {
    val s = strings
    val palette = dsmgrColors
    val scope = rememberCoroutineScope()
    val bottomDockPadding = LocalFloatingBarBottomPadding.current

    val autoStopOnExit by preferencesRepository.hostShellAutoStopOnExit.collectAsState()
    val allowAiExec by preferencesRepository.hostShellAllowAiExec.collectAsState()

    var status by remember { mutableStateOf<HostShellStatus?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var isInstalling by remember { mutableStateOf(false) }
    var currentInstallStep by remember { mutableStateOf<HostShellInstallStep?>(null) }
    var isBusyAction by remember { mutableStateOf(false) }
    var isWaking by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var noticeText by remember { mutableStateOf<String?>(null) }

    var sharePathInput by rememberSaveable { mutableStateOf(HostShellSpec.DEFAULT_SHARE_PATH) }
    var showDeployConfig by remember { mutableStateOf(false) }
    var composePreviewYaml by remember { mutableStateOf<String?>(null) }
    var showUninstallConfirm by remember { mutableStateOf(false) }
    var terminalContainerName by remember { mutableStateOf<String?>(null) }
    var holdsSessionLease by remember { mutableStateOf(false) }
    val latestAutoStop by rememberUpdatedState(autoStopOnExit)

    DisposableEffect(hostShellManager) {
        onDispose {
            if (holdsSessionLease) {
                holdsSessionLease = false
                hostShellManager.releaseSessionLeaseAsync(autoStop = latestAutoStop)
            }
        }
    }

    suspend fun refreshStatus() {
        isLoading = true
        try {
            when (val res = hostShellManager.inspectStatus()) {
                is DsmResult.Success -> {
                    status = res.data
                    errorText = null
                }
                is DsmResult.Failure -> {
                    errorText = s.errorMessage(res.error)
                }
            }
        } finally {
            isLoading = false
        }
    }

    fun dismissTerminal(skipAutoStop: Boolean = false) {
        if (terminalContainerName == null) return
        val hadLease = holdsSessionLease
        terminalContainerName = null
        holdsSessionLease = false
        scope.launch {
            isBusyAction = true
            try {
                if (hadLease) {
                    val released = withContext(NonCancellable) {
                        hostShellManager.releaseSessionLease(autoStop = !skipAutoStop && latestAutoStop)
                    }
                    when (released) {
                        is DsmResult.Success -> if (released.data) {
                            noticeText = s.hostShellAutoStoppedNotice
                        }
                        is DsmResult.Failure -> errorText = s.errorMessage(released.error)
                    }
                }
                refreshStatus()
            } finally {
                isBusyAction = false
            }
        }
    }

    LaunchedEffect(Unit) { refreshStatus() }
    OnGlobalRefresh { refreshStatus() }

    if (backHandler != null) {
        backHandler(terminalContainerName != null) {
            dismissTerminal()
        }
    }

    fun openTerminalAndConnect() {
        if (isWaking || isBusyAction) return
        scope.launch {
            isWaking = true
            errorText = null
            noticeText = null
            try {
                val leased = withContext(NonCancellable) { hostShellManager.acquireSessionLease() }
                when (leased) {
                    is DsmResult.Success -> {
                        if (!isActive) {
                            hostShellManager.releaseSessionLeaseAsync(autoStop = latestAutoStop)
                            return@launch
                        }
                        status = leased.data
                        holdsSessionLease = true
                        terminalContainerName = leased.data.containerName
                    }
                    is DsmResult.Failure -> {
                        errorText = s.errorMessage(leased.error)
                    }
                }
            } finally {
                isWaking = false
            }
        }
    }

    fun startInstallAndConnect() {
        if (isInstalling || isBusyAction) return
        scope.launch {
            isInstalling = true
            currentInstallStep = HostShellInstallStep.PREPARE_DIR
            errorText = null
            noticeText = null
            try {
                when (val res = hostShellManager.install(sharePathInput) { step -> currentInstallStep = step }) {
                    is DsmResult.Success -> {
                        status = res.data
                        val leased = withContext(NonCancellable) { hostShellManager.acquireSessionLease() }
                        when (leased) {
                            is DsmResult.Success -> {
                                if (!isActive) {
                                    hostShellManager.releaseSessionLeaseAsync(autoStop = latestAutoStop)
                                    return@launch
                                }
                                status = leased.data
                                holdsSessionLease = true
                                terminalContainerName = leased.data.containerName
                            }
                            is DsmResult.Failure -> errorText = s.errorMessage(leased.error)
                        }
                    }
                    is DsmResult.Failure -> {
                        errorText = s.errorMessage(res.error)
                        refreshStatus()
                    }
                }
            } finally {
                isInstalling = false
                currentInstallStep = null
            }
        }
    }

    DsmgrOpsScaffold(
        title = s.hostShellTitle,
        subtitle = s.hostShellSubtitle,
        actions = {
            IconButton(
                enabled = !isLoading && !isInstalling && !isBusyAction,
                onClick = { scope.launch { refreshStatus() } },
            ) {
                Icon(
                    imageVector = DsmgrIcons.Refresh,
                    contentDescription = s.commonRefresh,
                )
            }
        },
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (errorText != null) {
                DsmgrBanner(
                    text = errorText!!,
                    isError = true,
                    onDismiss = { errorText = null },
                )
            }
            if (noticeText != null) {
                DsmgrBanner(
                    text = noticeText!!,
                    isError = false,
                    onDismiss = { noticeText = null },
                )
            }

            DsmgrPullToRefreshBox(
                isRefreshing = isLoading && status != null,
                onRefresh = { scope.launch { refreshStatus() } },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                when (val current = status) {
                    null -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    is HostShellStatus.Unavailable -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = bottomDockPadding),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(palette.accentAmber.copy(alpha = palette.accentBadgeAlpha + 0.04f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = DsmgrIcons.Container,
                                            contentDescription = null,
                                            tint = palette.accentAmber,
                                            modifier = Modifier.size(28.dp),
                                        )
                                    }
                                    Text(
                                        text = s.hostShellUnavailableTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = s.hostShellUnavailableDesc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (onOpenPackages != null) {
                                        Button(
                                            onClick = onOpenPackages,
                                            shape = RoundedCornerShape(14.dp),
                                        ) {
                                            Text(s.hostShellOpenPackages)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HostShellStatus.NotInstalled -> {
                        HostShellOnboardingContent(
                            s = s,
                            sharePath = sharePathInput,
                            onSharePathChange = { sharePathInput = it },
                            showDeployConfig = showDeployConfig,
                            onToggleDeployConfig = { showDeployConfig = !showDeployConfig },
                            isInstalling = isInstalling,
                            currentStep = currentInstallStep,
                            bottomDockPadding = bottomDockPadding,
                            onPreviewYaml = { composePreviewYaml = HostShellSpec.composeYaml() },
                            onInstallAndConnect = { startInstallAndConnect() },
                        )
                    }

                    is HostShellStatus.Installed -> {
                        HostShellInstalledContent(
                            installed = current,
                            s = s,
                            autoStopOnExit = autoStopOnExit,
                            allowAiExec = allowAiExec,
                            isWaking = isWaking,
                            isBusyAction = isBusyAction,
                            bottomDockPadding = bottomDockPadding,
                            onConnect = { openTerminalAndConnect() },
                            onAutoStopChanged = { preferencesRepository.setHostShellAutoStopOnExit(it) },
                            onAllowAiChanged = { preferencesRepository.setHostShellAllowAiExec(it) },
                            onStopContainer = {
                                if (isBusyAction || isWaking) return@HostShellInstalledContent
                                scope.launch {
                                    isBusyAction = true
                                    errorText = null
                                    noticeText = null
                                    try {
                                        when (val res = hostShellManager.stop()) {
                                            is DsmResult.Success -> {
                                                noticeText = s.hostShellStoppedNotice
                                                refreshStatus()
                                            }
                                            is DsmResult.Failure -> errorText = s.errorMessage(res.error)
                                        }
                                    } finally {
                                        isBusyAction = false
                                    }
                                }
                            },
                            onUpgradeOrRebuild = {
                                if (isBusyAction || isWaking) return@HostShellInstalledContent
                                scope.launch {
                                    isBusyAction = true
                                    errorText = null
                                    noticeText = null
                                    try {
                                        when (val res = hostShellManager.upgrade()) {
                                            is DsmResult.Success -> {
                                                status = res.data
                                                noticeText = s.hostShellUpgraded
                                            }
                                            is DsmResult.Failure -> errorText = s.errorMessage(res.error)
                                        }
                                    } finally {
                                        isBusyAction = false
                                    }
                                }
                            },
                            onViewCompose = { composePreviewYaml = current.composeContent },
                            onRequestUninstall = { showUninstallConfirm = true },
                        )
                    }
                }
            }
        }
    }

    composePreviewYaml?.let { yaml ->
        AlertDialog(
            onDismissRequest = { composePreviewYaml = null },
            title = { Text(s.hostShellComposeTitle) },
            text = {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                ) {
                    Text(
                        text = yaml,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { composePreviewYaml = null }) {
                    Text(s.commonClose)
                }
            },
        )
    }

    if (showUninstallConfirm) {
        AlertDialog(
            onDismissRequest = { if (!isBusyAction) showUninstallConfirm = false },
            title = { Text(s.hostShellUninstallAction) },
            text = { Text(s.hostShellUninstallConfirm) },
            confirmButton = {
                TextButton(
                    enabled = !isBusyAction,
                    onClick = {
                        if (isBusyAction || isWaking) return@TextButton
                        showUninstallConfirm = false
                        scope.launch {
                            isBusyAction = true
                            errorText = null
                            noticeText = null
                            try {
                                when (val res = hostShellManager.uninstall()) {
                                    is DsmResult.Success -> {
                                        noticeText = s.hostShellUninstalledNotice
                                        refreshStatus()
                                    }
                                    is DsmResult.Failure -> errorText = s.errorMessage(res.error)
                                }
                            } finally {
                                isBusyAction = false
                            }
                        }
                    },
                ) {
                    Text(s.hostShellUninstallAction, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isBusyAction,
                    onClick = { showUninstallConfirm = false },
                ) {
                    Text(s.commonCancel)
                }
            },
        )
    }

    terminalContainerName?.let { activeContainer ->
        FullScreenOverlay {
            ContainerTerminalOverlay(
                containerName = activeContainer,
                entryCommand = HostShellSpec.CONTAINER_PTY_ENTRYPOINT,
                initialBootstrapCommand = HostShellSpec.INTERACTIVE_BOOTSTRAP_COMMAND,
                containerRepository = containerRepository,
                s = s,
                displayTitle = s.hostShellTitle,
                displaySubtitle = s.hostShellTerminalSubtitle,
                isHostShell = true,
                onAskAi = onAskAi?.let { ask ->
                    { prompt ->
                        dismissTerminal(skipAutoStop = true)
                        ask(prompt)
                    }
                },
                onDismiss = { dismissTerminal() },
            )
        }
    }
}

@Composable
private fun HostShellOnboardingContent(
    s: DsmgrStrings,
    sharePath: String,
    onSharePathChange: (String) -> Unit,
    showDeployConfig: Boolean,
    onToggleDeployConfig: () -> Unit,
    isInstalling: Boolean,
    currentStep: HostShellInstallStep?,
    bottomDockPadding: Dp,
    onPreviewYaml: () -> Unit,
    onInstallAndConnect: () -> Unit,
) {
    val palette = dsmgrColors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = bottomDockPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Hero intro card
        DsmgrCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(palette.accentTeal.copy(alpha = palette.accentBadgeAlpha + 0.04f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = DsmgrIcons.Terminal,
                        contentDescription = null,
                        tint = palette.accentTeal,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Text(
                    text = s.hostShellHeroTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = s.hostShellHeroSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // 3 transparent architecture & security assurances
        DsmgrCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OnboardingPointRow(
                    icon = DsmgrIcons.Container,
                    tint = palette.accentSky,
                    title = s.hostShellFeatureComposeTitle,
                    description = s.hostShellFeatureComposeDesc,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                OnboardingPointRow(
                    icon = DsmgrIcons.Lock,
                    tint = palette.accentBlue,
                    title = s.hostShellFeatureAuthTitle,
                    description = s.hostShellFeatureAuthDesc,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                OnboardingPointRow(
                    icon = DsmgrIcons.CheckCircle,
                    tint = palette.accentGreen,
                    title = s.hostShellFeatureSecurityTitle,
                    description = s.hostShellFeatureSecurityDesc,
                )
            }
        }

        // Collapsible deployment configuration & YAML preview
        DsmgrCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = s.hostShellDeployConfigSummary(
                            sharePath.trim().ifBlank { HostShellSpec.DEFAULT_SHARE_PATH },
                            HostShellSpec.FULL_IMAGE,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    TextButton(
                        enabled = !isInstalling,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        onClick = onToggleDeployConfig,
                    ) {
                        Text(s.hostShellEditPath, maxLines = 1, softWrap = false)
                    }
                }
                if (showDeployConfig) {
                    OutlinedTextField(
                        value = sharePath,
                        onValueChange = onSharePathChange,
                        enabled = !isInstalling,
                        label = { Text(s.hostShellSharePathLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onPreviewYaml) {
                        Text(s.hostShellPreviewYaml)
                    }
                }
            }
        }

        // Live 4-step deployment progress while installing
        if (isInstalling && currentStep != null) {
            DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val steps = listOf(
                        HostShellInstallStep.PREPARE_DIR to s.hostShellStepPrepareDir,
                        HostShellInstallStep.CREATE_PROJECT to s.hostShellStepCreateProject,
                        HostShellInstallStep.BUILD_AND_START to s.hostShellStepBuildStart,
                        HostShellInstallStep.VERIFY_READY to s.hostShellStepVerifyReady,
                    )
                    val activeOrdinal = currentStep.ordinal
                    steps.forEach { (step, label) ->
                        val done = step.ordinal < activeOrdinal
                        val active = step.ordinal == activeOrdinal
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            when {
                                done -> Icon(
                                    imageVector = DsmgrIcons.CheckCircle,
                                    contentDescription = null,
                                    tint = palette.statusSuccess,
                                    modifier = Modifier.size(18.dp),
                                )
                                active -> CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                else -> Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.outlineVariant),
                                )
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active || done) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Button(
            enabled = !isInstalling,
            onClick = onInstallAndConnect,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
            if (isInstalling) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Icon(
                    imageVector = DsmgrIcons.Terminal,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(s.hostShellInstallAndConnect)
            }
        }
    }
}

@Composable
private fun OnboardingPointRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    description: String,
) {
    val badgeAlpha = dsmgrColors.accentBadgeAlpha
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = badgeAlpha)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HostShellInstalledContent(
    installed: HostShellStatus.Installed,
    s: DsmgrStrings,
    autoStopOnExit: Boolean,
    allowAiExec: Boolean,
    isWaking: Boolean,
    isBusyAction: Boolean,
    bottomDockPadding: Dp,
    onConnect: () -> Unit,
    onAutoStopChanged: (Boolean) -> Unit,
    onAllowAiChanged: (Boolean) -> Unit,
    onStopContainer: () -> Unit,
    onUpgradeOrRebuild: () -> Unit,
    onViewCompose: () -> Unit,
    onRequestUninstall: () -> Unit,
) {
    val palette = dsmgrColors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = bottomDockPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Status & Primary Connect Hero Card
        DsmgrCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.accentTeal.copy(alpha = palette.accentBadgeAlpha + 0.02f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = DsmgrIcons.Terminal,
                                contentDescription = null,
                                tint = palette.accentTeal,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Column {
                            Text(
                                text = installed.containerName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = s.hostShellVersionBadge(installed.installedVersion, installed.image),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (installed.isRunning) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.widthIn(max = 128.dp),
                    ) {
                        Text(
                            text = if (installed.isRunning) s.commonRunning else s.hostShellStatusStandby,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (installed.isRunning) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                if (installed.hasUpdate) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = s.hostShellUpdateAvailable(installed.installedVersion, installed.latestVersion),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            TextButton(
                                enabled = !isBusyAction && !isWaking,
                                onClick = onUpgradeOrRebuild,
                            ) {
                                Text(s.hostShellUpgradeNow, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                Button(
                    enabled = !isWaking && !isBusyAction,
                    onClick = onConnect,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    if (isWaking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(s.hostShellWakingContainer)
                    } else {
                        Icon(
                            imageVector = DsmgrIcons.Terminal,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(s.hostShellConnectNow)
                    }
                }

                if (installed.isRunning) {
                    OutlinedButton(
                        enabled = !isBusyAction && !isWaking,
                        onClick = onStopContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = DsmgrIcons.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(s.hostShellStopNow)
                    }
                }
            }
        }

        // Security & AI toggles
        DsmgrCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(s.hostShellAutoStopTitle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = s.hostShellAutoStopDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = autoStopOnExit,
                        onCheckedChange = onAutoStopChanged,
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(s.hostShellAllowAiTitle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = s.hostShellAllowAiDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = allowAiExec,
                        onCheckedChange = onAllowAiChanged,
                    )
                }
            }
        }

        // Maintenance & Uninstall
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DsmgrSectionLabel(s.hostShellMaintenanceTitle)
            DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            enabled = !isBusyAction && !isWaking,
                            onClick = onViewCompose,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = s.hostShellViewCompose,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            enabled = !isBusyAction && !isWaking,
                            onClick = onUpgradeOrRebuild,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (isBusyAction) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text(
                                    text = s.hostShellRebuildAction,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        enabled = !isBusyAction && !isWaking,
                        onClick = onRequestUninstall,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(s.hostShellUninstallAction)
                    }
                }
            }
        }
    }
}
