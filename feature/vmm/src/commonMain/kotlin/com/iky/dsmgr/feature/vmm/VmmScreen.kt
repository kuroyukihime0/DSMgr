package com.iky.dsmgr.feature.vmm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.VmmRepository
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.VmmGuest
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun VmmScreen(
    modifier: Modifier = Modifier,
    vmmRepository: VmmRepository = koinInject(),
) {
    val s = strings
    val scope = rememberCoroutineScope()

    var guests by remember { mutableStateOf<List<VmmGuest>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var busyGuestIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var forceOffTarget by remember { mutableStateOf<VmmGuest?>(null) }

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
                    is DsmResult.Success -> reload()
                    is DsmResult.Failure -> errorText = s.vmmActionFailed(label, guest.name, s.errorMessage(res.error))
                }
            } finally {
                busyGuestIds = busyGuestIds - guest.id
            }
        }
    }

    LaunchedEffect(Unit) {
        reload()
    }

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(s.vmmTitle, style = MaterialTheme.typography.headlineSmall)
                Text(
                    s.vmmSubtitle(guests.count { it.isRunning }, guests.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = { scope.launch { reload() } },
                enabled = !isLoading,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(DsmgrIcons.Refresh, contentDescription = s.commonRefresh)
                }
            }
        }

        if (errorText != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = errorText.orEmpty(),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                isLoading && guests.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                guests.isEmpty() -> {
                    Text(
                        text = s.vmmEmpty,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(guests, key = { it.id }) { guest ->
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(guest.name, style = MaterialTheme.typography.titleMedium)
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = if (guest.isRunning) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                        ) {
                                            Text(
                                                text = if (guest.isRunning) s.commonRunning else guest.status,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }

                                    Text(
                                        text = s.vmmSpec(guest.vcpuCount, guest.vramMb),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                    ) {
                                        if (guest.id in busyGuestIds) {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        } else if (guest.isRunning) {
                                            OutlinedButton(
                                                onClick = { runGuestAction(guest, s.vmmShutdown) { vmmRepository.shutdown(guest.id) } },
                                            ) { Text(s.vmmShutdown) }
                                            OutlinedButton(
                                                onClick = { forceOffTarget = guest },
                                            ) { Text(s.vmmForceOff) }
                                        } else {
                                            OutlinedButton(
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
