package com.iky.dsmgr.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.LoginRequest
import com.iky.dsmgr.core.model.NasProfile
import com.iky.dsmgr.core.model.SslPolicy
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrSectionLabel
import com.iky.dsmgr.core.ui.components.DsmgrSegmentedControl
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrBrandMark
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class ConnectionMode {
    DIRECT,
    QUICK_CONNECT,
}

@Composable
fun AuthScreen(
    modifier: Modifier = Modifier,
    autoConnectDefault: Boolean = false,
    onAutoConnectAttempted: () -> Unit = {},
    authRepository: AuthRepository = koinInject(),
    preferencesRepository: PreferencesRepository = koinInject(),
) {
    val s = strings
    val palette = dsmgrColors
    val scope = rememberCoroutineScope()
    val savedProfiles by authRepository.savedProfiles.collectAsState()
    val defaultProfileId by preferencesRepository.defaultProfileId.collectAsState()
    val sessionExpiredMessage by authRepository.sessionExpiredMessage.collectAsState()
    var autoConnectingName by remember { mutableStateOf<String?>(null) }
    var autoConnectCancelled by remember { mutableStateOf(false) }
    var autoConnectJob by remember { mutableStateOf<Job?>(null) }

    var useQuickConnect by remember { mutableStateOf(false) }
    var quickConnectId by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf("5001") }
    var useHttps by remember { mutableStateOf(true) }
    var trustSelfSigned by remember { mutableStateOf(true) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    var requireOtp by remember { mutableStateOf(false) }
    var otpCode by remember { mutableStateOf("") }
    var rememberDevice by remember { mutableStateOf(true) }

    var isLoading by remember { mutableStateOf(false) }
    var activeProfileIdForOtp by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var deletingProfile by remember { mutableStateOf<NasProfile?>(null) }

    fun connectSavedProfile(profile: NasProfile) {
        isLoading = true
        errorMessage = null
        requireOtp = false
        activeProfileIdForOtp = null
        otpCode = ""
        autoConnectJob?.cancel()
        autoConnectJob = scope.launch {
            val result = authRepository.loginWithSavedProfile(profile.id)
            isLoading = false
            autoConnectingName = null
            when (result) {
                is DsmResult.Success -> {
                    if (preferencesRepository.defaultProfileId.value.isNullOrBlank()) {
                        preferencesRepository.setDefaultProfileId(result.data.profile.id)
                    }
                }
                is DsmResult.Failure -> {
                    if (!profile.quickConnectId.isNullOrBlank()) {
                        useQuickConnect = true
                        quickConnectId = profile.quickConnectId.orEmpty()
                    } else {
                        useQuickConnect = false
                        host = profile.host
                    }
                    portText = profile.port.toString()
                    useHttps = profile.useHttps
                    trustSelfSigned = profile.sslPolicy == SslPolicy.TRUST_ALL
                    username = profile.username
                    if (result.error is DsmError.TwoFactorRequired) {
                        requireOtp = true
                        activeProfileIdForOtp = profile.id
                    }
                    errorMessage = s.errorMessage(result.error)
                }
            }
        }
    }

    LaunchedEffect(autoConnectDefault, autoConnectCancelled, defaultProfileId, savedProfiles) {
        if (autoConnectDefault && !autoConnectCancelled && !isLoading) {
            val targetId = defaultProfileId
            if (targetId == null) {
                onAutoConnectAttempted()
                return@LaunchedEffect
            }
            val target = savedProfiles.firstOrNull { it.id == targetId }
            if (target != null) {
                onAutoConnectAttempted()
                autoConnectingName = target.name
                connectSavedProfile(target)
            } else {
                onAutoConnectAttempted()
            }
        }
    }

    fun submitLogin() {
        val pendingSavedId = activeProfileIdForOtp
        if (pendingSavedId != null && requireOtp && password.isEmpty()) {
            if (otpCode.isBlank()) {
                errorMessage = s.authErrOtpEmpty
                return
            }
            isLoading = true
            errorMessage = null
            scope.launch {
                val result = authRepository.loginWithSavedProfile(pendingSavedId, otpCode.trim())
                isLoading = false
                when (result) {
                    is DsmResult.Success -> {
                        if (preferencesRepository.defaultProfileId.value.isNullOrBlank()) {
                            preferencesRepository.setDefaultProfileId(result.data.profile.id)
                        }
                    }
                    is DsmResult.Failure -> {
                        errorMessage = s.errorMessage(result.error)
                    }
                }
            }
            return
        }

        val parsedPort = portText.toIntOrNull()
        if (useQuickConnect) {
            if (quickConnectId.isBlank()) {
                errorMessage = s.authErrQcEmpty
                return
            }
        } else {
            if (host.isBlank()) {
                errorMessage = s.authErrHostEmpty
                return
            }
            if (parsedPort == null || parsedPort !in 1..65535) {
                errorMessage = s.authErrPortRange
                return
            }
        }
        if (username.isBlank() || password.isEmpty()) {
            errorMessage = s.authErrCredentialsEmpty
            return
        }
        if (requireOtp && otpCode.isBlank()) {
            errorMessage = s.authErrOtpEmpty
            return
        }

        isLoading = true
        errorMessage = null
        scope.launch {
            val result = authRepository.login(
                LoginRequest(
                    host = if (useQuickConnect) quickConnectId.trim() else host.trim(),
                    port = parsedPort ?: if (useHttps) 5001 else 5000,
                    useHttps = useHttps,
                    sslPolicy = if (trustSelfSigned) SslPolicy.TRUST_ALL else SslPolicy.STRICT_CA,
                    username = username.trim(),
                    password = password,
                    otpCode = otpCode.takeIf { requireOtp && it.isNotBlank() },
                    rememberDevice = rememberDevice,
                    quickConnectId = quickConnectId.trim().takeIf { useQuickConnect },
                ),
            )
            isLoading = false
            when (result) {
                is DsmResult.Success -> {
                    if (preferencesRepository.defaultProfileId.value.isNullOrBlank()) {
                        preferencesRepository.setDefaultProfileId(result.data.profile.id)
                    }
                }
                is DsmResult.Failure -> {
                    if (result.error is DsmError.TwoFactorRequired) {
                        requireOtp = true
                    }
                    errorMessage = s.errorMessage(result.error)
                }
            }
        }
    }

    val pendingAutoTarget = if (autoConnectDefault && !autoConnectCancelled && defaultProfileId != null) {
        savedProfiles.firstOrNull { it.id == defaultProfileId }
    } else {
        null
    }
    val autoConnectDisplayName = autoConnectingName ?: pendingAutoTarget?.name
    val showAutoConnectSplash = !autoConnectCancelled && ((autoConnectingName != null && isLoading) || pendingAutoTarget != null)

    if (showAutoConnectSplash) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            palette.headerTint,
                            palette.headerTint.copy(alpha = 0.85f),
                            palette.sheetCanvas,
                        ),
                    ),
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.widthIn(max = 360.dp),
            ) {
                DsmgrBrandMark(
                    size = 84.dp,
                    modifier = Modifier.shadow(
                        elevation = 16.dp,
                        shape = RoundedCornerShape(22.dp),
                        ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                        spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                    ),
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "DSMgr",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.headerTitle,
                    )
                    Text(
                        text = s.authAutoConnecting(autoConnectDisplayName.orEmpty()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.headerSubtitle,
                    )
                }
                CircularProgressIndicator(
                    modifier = Modifier.size(30.dp),
                    strokeWidth = 3.dp,
                )
                TextButton(
                    onClick = {
                        autoConnectCancelled = true
                        autoConnectJob?.cancel()
                        autoConnectJob = null
                        autoConnectingName = null
                        isLoading = false
                        onAutoConnectAttempted()
                    },
                ) {
                    Text(s.commonCancel)
                }
            }
        }
        return
    }

    val fieldShape = RoundedCornerShape(14.dp)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f),
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        palette.headerTint,
                        palette.headerTint.copy(alpha = 0.85f),
                        palette.sheetCanvas,
                    ),
                ),
            )
            .statusBarsPadding()
            .imePadding(),
    ) {
        // Hero brand header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DsmgrBrandMark(
                size = 72.dp,
                modifier = Modifier.shadow(
                    elevation = 14.dp,
                    shape = RoundedCornerShape(18.dp),
                    ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                ),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "DSMgr",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.headerTitle,
                )
                Text(
                    text = s.authSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.headerSubtitle,
                )
            }
        }

        // Rounded sheet canvas for saved nodes + login form
        Surface(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = palette.sheetCanvas,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (savedProfiles.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DsmgrSectionLabel(s.authSavedNodes)
                            DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                                savedProfiles.forEachIndexed { idx, profile ->
                                    val isDefault = profile.id == defaultProfileId
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 70.dp, end = 16.dp),
                                            thickness = 0.7.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !isLoading) { connectSavedProfile(profile) }
                                            .padding(horizontal = 16.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isDefault) MaterialTheme.colorScheme.primaryContainer else palette.iconBadgeBg,
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = DsmgrIcons.Storage,
                                                contentDescription = null,
                                                tint = if (isDefault) MaterialTheme.colorScheme.primary else palette.iconBadgeTint,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Row(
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
                                            Text(
                                                text = "${profile.displayEndpoint} · ${profile.username}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (!profile.dsmVersion.isNullOrBlank()) {
                                                Text(
                                                    text = profile.dsmVersion.orEmpty(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                preferencesRepository.setDefaultProfileId(if (isDefault) null else profile.id)
                                            },
                                            enabled = !isLoading,
                                        ) {
                                            Icon(
                                                imageVector = if (isDefault) DsmgrIcons.Star else DsmgrIcons.StarOutline,
                                                contentDescription = if (isDefault) s.authUnsetDefault else s.authSetDefault,
                                                tint = if (isDefault) palette.statusWarning else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = { deletingProfile = profile },
                                            enabled = !isLoading,
                                        ) {
                                            Icon(
                                                imageVector = DsmgrIcons.Delete,
                                                contentDescription = s.authDeleteNode,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Mode segmented control
                    DsmgrSegmentedControl(
                        options = ConnectionMode.entries,
                        selected = if (useQuickConnect) ConnectionMode.QUICK_CONNECT else ConnectionMode.DIRECT,
                        onSelect = { mode ->
                            useQuickConnect = mode == ConnectionMode.QUICK_CONNECT
                            activeProfileIdForOtp = null
                            requireOtp = false
                        },
                        label = { mode ->
                            when (mode) {
                                ConnectionMode.DIRECT -> s.authModeDirect
                                ConnectionMode.QUICK_CONNECT -> s.authModeQuickConnect
                            }
                        },
                    )

                    // Main credential & endpoint card
                    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (useQuickConnect) {
                                OutlinedTextField(
                                    value = quickConnectId,
                                    onValueChange = {
                                        quickConnectId = it
                                        activeProfileIdForOtp = null
                                        requireOtp = false
                                    },
                                    label = { Text(s.authQuickConnectId) },
                                    placeholder = { Text(s.authQuickConnectPlaceholder) },
                                    leadingIcon = { Icon(DsmgrIcons.Bolt, contentDescription = null) },
                                    singleLine = true,
                                    enabled = !isLoading,
                                    shape = fieldShape,
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    OutlinedTextField(
                                        value = host,
                                        onValueChange = {
                                            host = it
                                            activeProfileIdForOtp = null
                                        },
                                        label = { Text(s.authServerHost) },
                                        placeholder = { Text("192.168.1.10") },
                                        singleLine = true,
                                        enabled = !isLoading,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.weight(2.2f),
                                    )
                                    OutlinedTextField(
                                        value = portText,
                                        onValueChange = {
                                            portText = it.filter(Char::isDigit).take(5)
                                            activeProfileIdForOtp = null
                                        },
                                        label = { Text(s.authPort) },
                                        singleLine = true,
                                        enabled = !isLoading,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = username,
                                onValueChange = {
                                    username = it
                                    activeProfileIdForOtp = null
                                },
                                label = { Text(s.authUsername) },
                                leadingIcon = { Icon(DsmgrIcons.Person, contentDescription = null) },
                                singleLine = true,
                                enabled = !isLoading,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            OutlinedTextField(
                                value = password,
                                onValueChange = {
                                    password = it
                                    activeProfileIdForOtp = null
                                },
                                label = { Text(s.authPassword) },
                                leadingIcon = { Icon(DsmgrIcons.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                        Icon(
                                            imageVector = if (passwordVisible) DsmgrIcons.VisibilityOff else DsmgrIcons.Visibility,
                                            contentDescription = if (passwordVisible) s.authHidePassword else s.authShowPassword,
                                        )
                                    }
                                },
                                visualTransformation = if (passwordVisible) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                singleLine = true,
                                enabled = !isLoading,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = if (requireOtp) ImeAction.Next else ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { if (!isLoading && !requireOtp) submitLogin() },
                                ),
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            // Compact grouped security container
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(
                                                imageVector = DsmgrIcons.Security,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(s.authUseHttps, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        Switch(
                                            checked = useHttps,
                                            enabled = !isLoading,
                                            onCheckedChange = { checked ->
                                                useHttps = checked
                                                if (checked && portText == "5000") portText = "5001"
                                                if (!checked && portText == "5001") portText = "5000"
                                            },
                                        )
                                    }

                                    AnimatedVisibility(visible = useHttps) {
                                        Column {
                                            HorizontalDivider(
                                                thickness = 0.6.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant,
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = s.authTrustSelfSigned,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                                )
                                                Switch(
                                                    checked = trustSelfSigned,
                                                    enabled = !isLoading,
                                                    onCheckedChange = { trustSelfSigned = it },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = requireOtp) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = otpCode,
                                        onValueChange = { otpCode = it.filter(Char::isDigit).take(6) },
                                        label = { Text(s.authOtpLabel) },
                                        placeholder = { Text(s.authOtpPlaceholder) },
                                        singleLine = true,
                                        enabled = !isLoading,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    if (activeProfileIdForOtp == null || password.isNotEmpty()) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(
                                                checked = rememberDevice,
                                                enabled = !isLoading,
                                                onCheckedChange = { rememberDevice = it },
                                            )
                                            Text(s.authRememberDevice, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }

                            val bannerError = errorMessage ?: sessionExpiredMessage?.takeIf { it.isNotBlank() }
                            if (bannerError != null) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = bannerError,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            }

                            Button(
                                onClick = ::submitLogin,
                                enabled = !isLoading,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Text(
                                        text = if (requireOtp) s.authVerifyAndLogin else s.authConnectNas,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

    deletingProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingProfile = null },
            title = { Text(s.authDeleteNode) },
            text = { Text(s.dockerDeleteConfirm(target.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (target.id == defaultProfileId) {
                            preferencesRepository.setDefaultProfileId(null)
                        }
                        authRepository.deleteSavedProfile(target.id)
                        deletingProfile = null
                    },
                ) {
                    Text(s.commonDelete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingProfile = null }) {
                    Text(s.commonCancel)
                }
            },
        )
    }
}
