package com.iky.dsmgr.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.AppCacheManager
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.DashboardRepository
import com.iky.dsmgr.core.data.PhotosRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.data.UpdateRepository
import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.AppThemeMode
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.NasProfile
import com.iky.dsmgr.core.model.SslPolicy
import com.iky.dsmgr.core.model.UpdateCheckResult
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrPageShell
import com.iky.dsmgr.core.ui.components.DsmgrSectionLabel
import com.iky.dsmgr.core.ui.components.DsmgrSegmentedControl
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrBrandMark
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class PowerAction {
    REBOOT,
    SHUTDOWN,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    isPageActive: Boolean = true,
    modifier: Modifier = Modifier,
    authRepository: AuthRepository = koinInject(),
    dashboardRepository: DashboardRepository = koinInject(),
    preferencesRepository: PreferencesRepository = koinInject(),
    updateRepository: UpdateRepository = koinInject(),
    photosRepository: PhotosRepository = koinInject(),
) {
    val s = strings
    val palette = dsmgrColors
    val bottomDockPadding = LocalFloatingBarBottomPadding.current
    val session by authRepository.activeSession.collectAsState()
    val savedProfiles by authRepository.savedProfiles.collectAsState()
    val themeMode by preferencesRepository.themeMode.collectAsState()
    val language by preferencesRepository.language.collectAsState()
    val autoCheckUpdates by preferencesRepository.autoCheckUpdates.collectAsState()
    val defaultProfileId by preferencesRepository.defaultProfileId.collectAsState()
    val scope = rememberCoroutineScope()

    var pendingPowerAction by remember { mutableStateOf<PowerAction?>(null) }
    var busyPowerAction by remember { mutableStateOf<PowerAction?>(null) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var statusMessage by remember(session?.profile?.id) { mutableStateOf<String?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }
    var switchingProfileId by remember { mutableStateOf<String?>(null) }
    var switchErrorText by remember { mutableStateOf<String?>(null) }
    var otpTargetProfile by remember { mutableStateOf<NasProfile?>(null) }
    var otpInput by remember { mutableStateOf("") }
    var revealEndpoints by remember { mutableStateOf(false) }
    var cacheSizeBytes by remember { mutableStateOf<Long?>(null) }
    var isClearingCache by remember { mutableStateOf(false) }
    var showCacheClearedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(isPageActive) {
        if (isPageActive && !isClearingCache) {
            showCacheClearedFeedback = false
            cacheSizeBytes = AppCacheManager.calculateCacheSizeBytes()
        }
    }

    fun switchToProfile(profile: NasProfile, otpCode: String? = null) {
        if (switchingProfileId != null) return
        switchingProfileId = profile.id
        switchErrorText = null
        scope.launch {
            try {
                when (val res = authRepository.loginWithSavedProfile(profile.id, otpCode)) {
                    is DsmResult.Success -> {
                        otpTargetProfile = null
                        otpInput = ""
                        switchErrorText = null
                    }
                    is DsmResult.Failure -> {
                        if (res.error is DsmError.TwoFactorRequired) {
                            otpTargetProfile = profile
                            otpInput = ""
                            if (!otpCode.isNullOrBlank()) {
                                switchErrorText = s.errorMessage(res.error)
                            }
                        } else {
                            switchErrorText = s.errorMessage(res.error)
                        }
                    }
                }
            } finally {
                switchingProfileId = null
            }
        }
    }

    DsmgrPageShell(
        title = s.settingsTitle,
        subtitle = session?.serverName,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Active connection card
            session?.let { active ->
                val isDefaultNode = active.profile.id == defaultProfileId
                DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            DsmgrBrandMark(size = 46.dp)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(palette.statusSuccess),
                                    )
                                    Text(
                                        text = if (revealEndpoints) active.profile.displayEndpoint else "********",
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Surface(
                                        onClick = { revealEndpoints = !revealEndpoints },
                                        shape = CircleShape,
                                        color = Color.Transparent,
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (revealEndpoints) {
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
                                val sslLabel = when (active.profile.sslPolicy) {
                                    SslPolicy.STRICT_CA -> s.settingsSslStrict
                                    SslPolicy.TOFU_PINNING -> s.settingsSslTofu
                                    SslPolicy.TRUST_ALL -> s.settingsSslTrustAll
                                }
                                Text(
                                    text = s.settingsAccountSsl(active.profile.username, sslLabel),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isDefaultNode) s.authUnsetDefault else s.authSetDefault,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                            )
                            Switch(
                                checked = isDefaultNode,
                                onCheckedChange = { checked ->
                                    preferencesRepository.setDefaultProfileId(if (checked) active.profile.id else null)
                                },
                            )
                        }
                    }
                }
            }

            // Saved NAS nodes switcher (switch between saved nodes in-place)
            if (savedProfiles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DsmgrSectionLabel(s.authSavedNodes)
                    if (switchErrorText != null) {
                        Text(
                            text = switchErrorText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                        savedProfiles.forEachIndexed { idx, profile ->
                            val isActive = profile.id == session?.profile?.id
                            val isDefault = profile.id == defaultProfileId
                            val isSwitching = switchingProfileId == profile.id
                            if (idx > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 0.6.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isActive && switchingProfileId == null) {
                                        switchToProfile(profile)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isActive) palette.statusSuccess else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = profile.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (isDefault) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                            ) {
                                                Text(
                                                    text = s.authDefaultBadge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    val maskedEndpoint = if (revealEndpoints) profile.displayEndpoint else "********"
                                    Text(
                                        text = "$maskedEndpoint · ${profile.username}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                when {
                                    isSwitching -> CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    isActive -> Surface(
                                        shape = CircleShape,
                                        color = palette.statusSuccess.copy(alpha = 0.14f),
                                    ) {
                                        Text(
                                            text = "✓",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = palette.statusSuccess,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                    else -> Icon(
                                        imageVector = DsmgrIcons.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Appearance segmented control (Dark / Light / System)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DsmgrSectionLabel(s.settingsThemeTitle)
                DsmgrSegmentedControl(
                    options = listOf(AppThemeMode.DARK, AppThemeMode.LIGHT, AppThemeMode.SYSTEM),
                    selected = themeMode,
                    onSelect = { preferencesRepository.setThemeMode(it) },
                    label = { s.themeLabel(it) },
                    icon = { mode ->
                        when (mode) {
                            AppThemeMode.DARK -> DsmgrIcons.DarkMode
                            AppThemeMode.LIGHT -> DsmgrIcons.LightMode
                            AppThemeMode.SYSTEM -> DsmgrIcons.Contrast
                        }
                    },
                )
            }

            // Language selection card
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DsmgrSectionLabel(s.settingsLanguageTitle)
                DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                    FlowRow(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = language == lang,
                                onClick = { preferencesRepository.setLanguage(lang) },
                                label = { Text(s.languageLabel(lang)) },
                                shape = RoundedCornerShape(14.dp),
                            )
                        }
                    }
                }
            }

            // Local cache card
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DsmgrSectionLabel(s.settingsCacheTitle)
                DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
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
                                Text(
                                    text = s.settingsCacheTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = when {
                                        isClearingCache -> s.settingsCacheClearing
                                        cacheSizeBytes != null -> formatCacheSize(cacheSizeBytes!!)
                                        else -> s.settingsCacheCalculating
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(
                                enabled = !isClearingCache && cacheSizeBytes != null,
                                shape = RoundedCornerShape(14.dp),
                                onClick = {
                                    if (isClearingCache) return@OutlinedButton
                                    scope.launch {
                                        isClearingCache = true
                                        showCacheClearedFeedback = false
                                        try {
                                            cacheSizeBytes = AppCacheManager.clearAllCaches(photosRepository)
                                            showCacheClearedFeedback = true
                                        } finally {
                                            isClearingCache = false
                                        }
                                    }
                                },
                            ) {
                                if (isClearingCache) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Text(s.settingsCacheClearBtn)
                                }
                            }
                        }
                        if (showCacheClearedFeedback) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = s.settingsCacheCleared,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }

            // App updates card
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DsmgrSectionLabel(s.updateSectionTitle)
                DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "DSMgr",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = s.updateCurrentVersion(updateRepository.currentVersion),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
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
                            shape = RoundedCornerShape(14.dp),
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
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (isCheckingUpdate) s.updateChecking else s.updateCheckNow)
                        }
                        if (updateStatusText != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = updateStatusText.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Device power & sign out
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DsmgrSectionLabel(s.settingsPowerTitle)
                DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                enabled = busyPowerAction == null,
                                onClick = { pendingPowerAction = PowerAction.REBOOT },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                if (busyPowerAction == PowerAction.REBOOT) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text(s.settingsReboot)
                                }
                            }
                            OutlinedButton(
                                enabled = busyPowerAction == null,
                                onClick = { pendingPowerAction = PowerAction.SHUTDOWN },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                if (busyPowerAction == PowerAction.SHUTDOWN) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text(s.settingsShutdown)
                                }
                            }
                        }
                        if (statusMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = statusMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        OutlinedButton(
                            onClick = { showLogoutConfirm = true },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(s.settingsLogout)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(bottomDockPadding))
        }
    }

    otpTargetProfile?.let { target ->
        AlertDialog(
            onDismissRequest = {
                if (switchingProfileId == null) {
                    otpTargetProfile = null
                    switchErrorText = null
                }
            },
            title = { Text(target.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = otpInput,
                        onValueChange = { otpInput = it.filter(Char::isDigit).take(6) },
                        label = { Text(s.authOtpLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!switchErrorText.isNullOrBlank()) {
                        Text(
                            text = switchErrorText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = otpInput.isNotBlank() && switchingProfileId == null,
                    onClick = { switchToProfile(target, otpInput.trim()) },
                ) {
                    Text(s.commonConfirm)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = switchingProfileId == null,
                    onClick = {
                        otpTargetProfile = null
                        switchErrorText = null
                    },
                ) {
                    Text(s.commonCancel)
                }
            },
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text(s.settingsLogout) },
            text = { Text(s.settingsLogoutConfirmBody(session?.serverName.orEmpty())) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutConfirm = false
                        scope.launch { authRepository.logout() }
                    },
                ) {
                    Text(s.commonConfirm, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text(s.commonCancel)
                }
            },
        )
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
                            busyPowerAction = action
                            try {
                                val result = when (action) {
                                    PowerAction.REBOOT -> dashboardRepository.rebootNas()
                                    PowerAction.SHUTDOWN -> dashboardRepository.shutdownNas()
                                }
                                statusMessage = when (result) {
                                    is DsmResult.Success -> s.settingsPowerSent(actionTitle)
                                    is DsmResult.Failure -> s.settingsPowerFailed(s.errorMessage(result.error))
                                }
                            } finally {
                                busyPowerAction = null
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

private fun formatCacheSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    if (bytes < 1024L) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes / 1024.0
    var unitIdx = 0
    while (unitIdx < units.lastIndex && kotlin.math.round(value * 10.0) / 10.0 >= 1024.0) {
        value /= 1024.0
        unitIdx++
    }
    val rounded = kotlin.math.round(value * 10.0) / 10.0
    return "$rounded ${units[unitIdx]}"
}
