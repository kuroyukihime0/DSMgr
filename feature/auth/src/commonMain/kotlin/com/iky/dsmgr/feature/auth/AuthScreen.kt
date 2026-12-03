package com.iky.dsmgr.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.LoginRequest
import com.iky.dsmgr.core.model.NasProfile
import com.iky.dsmgr.core.model.SslPolicy
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun AuthScreen(
    modifier: Modifier = Modifier,
    authRepository: AuthRepository = koinInject(),
) {
    val s = strings
    val scope = rememberCoroutineScope()
    val savedProfiles by authRepository.savedProfiles.collectAsState()
    val sessionExpiredMessage by authRepository.sessionExpiredMessage.collectAsState()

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

    fun connectSavedProfile(profile: NasProfile) {
        isLoading = true
        errorMessage = null
        scope.launch {
            val result = authRepository.loginWithSavedProfile(profile.id)
            isLoading = false
            when (result) {
                is DsmResult.Success -> Unit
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
                if (result is DsmResult.Failure) {
                    errorMessage = s.errorMessage(result.error)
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
                is DsmResult.Success -> Unit
                is DsmResult.Failure -> {
                    if (result.error is DsmError.TwoFactorRequired) {
                        requireOtp = true
                    }
                    errorMessage = s.errorMessage(result.error)
                }
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (savedProfiles.isNotEmpty()) {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(s.authSavedNodes, style = MaterialTheme.typography.titleSmall)
                            savedProfiles.forEachIndexed { idx, profile ->
                                if (idx > 0) HorizontalDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !isLoading) { connectSavedProfile(profile) }
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = profile.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                        Text(
                                            text = "${profile.displayEndpoint} · ${profile.username}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                        onClick = { authRepository.deleteSavedProfile(profile.id) },
                                        enabled = !isLoading,
                                    ) {
                                        Icon(DsmgrIcons.Delete, contentDescription = s.authDeleteNode)
                                    }
                                }
                            }
                        }
                    }
                }

                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = DsmgrIcons.Storage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp),
                            )
                            Column {
                                Text("DSMgr", style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    s.authSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !useQuickConnect,
                                onClick = {
                                    useQuickConnect = false
                                    activeProfileIdForOtp = null
                                    requireOtp = false
                                },
                                label = { Text(s.authModeDirect) },
                            )
                            FilterChip(
                                selected = useQuickConnect,
                                onClick = {
                                    useQuickConnect = true
                                    activeProfileIdForOtp = null
                                    requireOtp = false
                                },
                                label = { Text(s.authModeQuickConnect) },
                            )
                        }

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
                                singleLine = true,
                                enabled = !isLoading,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                                    modifier = Modifier.weight(2f),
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
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(s.authUseHttps, style = MaterialTheme.typography.bodyMedium)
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    s.authTrustSelfSigned,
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
                            modifier = Modifier.fillMaxWidth(),
                        )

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
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = rememberDevice,
                                        enabled = !isLoading,
                                        onCheckedChange = { rememberDevice = it },
                                    )
                                    Text(s.authRememberDevice, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        val bannerError = errorMessage ?: sessionExpiredMessage?.let { s.errSessionExpired(119) }
                        if (bannerError != null) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                ),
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

                        Spacer(modifier = Modifier.height(4.dp))

                        Button(
                            onClick = ::submitLogin,
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text(if (requireOtp) s.authVerifyAndLogin else s.authConnectNas)
                            }
                        }
                    }
                }
            }
        }
    }
}
