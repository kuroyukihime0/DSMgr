package com.iky.dsmgr.feature.vmm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.VmmRepository
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.VmmGuest
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrEmptyState
import com.iky.dsmgr.core.ui.components.DsmgrOpsScaffold
import com.iky.dsmgr.core.ui.components.DsmgrPullToRefreshBox
import com.iky.dsmgr.core.ui.components.OnGlobalRefresh
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.LocalGlobalRefreshTick
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun VmmScreen(
    modifier: Modifier = Modifier,
    vmmRepository: VmmRepository = koinInject(),
) {
    val s = strings
    val palette = dsmgrColors
    val bottomDockPadding = LocalFloatingBarBottomPadding.current
    val scope = rememberCoroutineScope()

    var guests by remember { mutableStateOf<List<VmmGuest>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var busyGuestIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var forceOffTarget by remember { mutableStateOf<VmmGuest?>(null) }
    var shutdownTarget by remember { mutableStateOf<VmmGuest?>(null) }

    suspend fun reload() {
        isLoading = true
        try {
            when (val result = vmmRepository.listGuests()) {
                is DsmResult.Success -> {
                    guests = result.data
                    errorText = null
                }
                is DsmResult.Failure -> {
                    errorText = when (result.error) {
                        is DsmError.ApiUnsupported -> s.vmmUnsupported
                        else -> s.vmmLoadFailed(s.errorMessage(result.error))
                    }
                }
            }
        } finally {
            isLoading = false
        }
    }

    fun runGuestAction(guest: VmmGuest, label: String, action: suspend () -> DsmResult<Unit>) {
        if (guest.id in busyGuestIds) return
        scope.launch {
            busyGuestIds = busyGuestIds + guest.id
            try {
                when (val res = action()) {
                    is DsmResult.Success -> {
                        errorText = null
                        statusText = s.actionSucceeded(label, guest.name)
                        reload()
                    }
                    is DsmResult.Failure -> {
                        statusText = null
                        errorText = s.vmmActionFailed(label, guest.name, s.errorMessage(res.error))
                    }
                }
            } finally {
                busyGuestIds = busyGuestIds - guest.id
            }
        }
    }

    OnGlobalRefresh {
        reload()
    }

    LaunchedEffect(Unit) {
        reload()
    }

    DsmgrOpsScaffold(
        title = s.vmmTitle,
        subtitle = s.vmmSubtitle(guests.count { it.isRunning }, guests.size),
        modifier = modifier,
        actions = {
            Surface(
                onClick = { scope.launch { reload() } },
                enabled = !isLoading,
                shape = CircleShape,
                color = palette.iconBadgeBg,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = DsmgrIcons.Refresh,
                            contentDescription = s.commonRefresh,
                            tint = palette.iconBadgeTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (errorText != null) {
                DsmgrBanner(
                    text = errorText.orEmpty(),
                    isError = true,
                    onDismiss = { errorText = null },
                )
            } else if (statusText != null) {
                DsmgrBanner(
                    text = statusText.orEmpty(),
                    isError = false,
                    onDismiss = { statusText = null },
                )
            }

            DsmgrPullToRefreshBox(
                isRefreshing = isLoading && guests.isNotEmpty(),
                onRefresh = { scope.launch { reload() } },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                when {
                    isLoading && guests.isEmpty() -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }

                    guests.isEmpty() -> {
                        DsmgrEmptyState(text = s.vmmEmpty)
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = bottomDockPadding),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(guests, key = { idx, it -> "${it.id}_$idx" }) { _, guest ->
                                DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = guest.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = if (guest.isRunning) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceVariant
                                                },
                                            ) {
                                                Text(
                                                    text = if (guest.isRunning) s.commonRunning else guest.status,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (guest.isRunning) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                                )
                                            }
                                        }

                                        Text(
                                            text = s.vmmSpec(guest.vcpuCount, guest.vramMb),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (guest.description.isNotBlank()) {
                                            Text(
                                                text = guest.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                        ) {
                                            if (guest.id in busyGuestIds) {
                                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                            } else if (guest.isRunning) {
                                                OutlinedButton(
                                                    shape = RoundedCornerShape(12.dp),
                                                    onClick = { shutdownTarget = guest },
                                                ) { Text(s.vmmShutdown) }
                                                OutlinedButton(
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        contentColor = MaterialTheme.colorScheme.error,
                                                    ),
                                                    onClick = { forceOffTarget = guest },
                                                ) { Text(s.vmmForceOff) }
                                            } else {
                                                OutlinedButton(
                                                    shape = RoundedCornerShape(12.dp),
                                                    onClick = { runGuestAction(guest, s.vmmPowerOn) { vmmRepository.powerOn(guest.id) } },
                                                ) { Text(s.vmmPowerOn) }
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

    shutdownTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { shutdownTarget = null },
            title = { Text(s.vmmShutdown) },
            text = { Text("${s.vmmShutdown}: ${target.name}") },
            confirmButton = {
                TextButton(
                    onClick = {
                        shutdownTarget = null
                        runGuestAction(target, s.vmmShutdown) { vmmRepository.shutdown(target.id) }
                    },
                ) {
                    Text(s.commonConfirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { shutdownTarget = null }) {
                    Text(s.commonCancel)
                }
            },
        )
    }

    forceOffTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { forceOffTarget = null },
            title = { Text(s.vmmForceOffTitle) },
            text = { Text(s.vmmForceOffConfirm(target.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        forceOffTarget = null
                        runGuestAction(target, s.vmmForceOff) { vmmRepository.forcePowerOff(target.id) }
                    },
                ) {
                    Text(s.vmmConfirmForceOff, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { forceOffTarget = null }) { Text(s.commonCancel) }
            },
        )
    }
}
