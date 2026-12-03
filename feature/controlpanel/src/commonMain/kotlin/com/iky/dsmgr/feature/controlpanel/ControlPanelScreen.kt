package com.iky.dsmgr.feature.controlpanel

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.ControlPanelRepository
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.DsmUserInfo
import com.iky.dsmgr.core.model.ScheduledTask
import com.iky.dsmgr.core.model.SharedFolderInfo
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class ControlPanelTab {
    TASKS,
    SHARES,
    USERS,
    SSH,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlPanelScreen(
    modifier: Modifier = Modifier,
    repository: ControlPanelRepository = koinInject(),
) {
    val s = strings
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(ControlPanelTab.TASKS) }
    var isLoading by remember { mutableStateOf(false) }
    var busyTaskIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var isSavingSsh by remember { mutableStateOf(false) }
    var tabRequestSeq by remember { mutableStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var tasks by remember { mutableStateOf<List<ScheduledTask>>(emptyList()) }
    var shares by remember { mutableStateOf<List<SharedFolderInfo>>(emptyList()) }
    var users by remember { mutableStateOf<List<DsmUserInfo>>(emptyList()) }
    var sshEnabled by remember { mutableStateOf(false) }
    var sshPortText by remember { mutableStateOf("22") }

    suspend fun loadTab(tab: ControlPanelTab) {
        val seq = ++tabRequestSeq
        isLoading = true
        try {
            when (tab) {
                ControlPanelTab.TASKS -> when (val res = repository.listTasks()) {
                    is DsmResult.Success -> if (seq == tabRequestSeq) {
                        tasks = res.data
                        errorText = null
                    }
                    is DsmResult.Failure -> if (seq == tabRequestSeq) {
                        errorText = s.cpLoadTasksFailed(s.errorMessage(res.error))
                    }
                }

                ControlPanelTab.SHARES -> when (val res = repository.listSharedFolders()) {
                    is DsmResult.Success -> if (seq == tabRequestSeq) {
                        shares = res.data
                        errorText = null
                    }
                    is DsmResult.Failure -> if (seq == tabRequestSeq) {
                        errorText = s.cpLoadSharesFailed(s.errorMessage(res.error))
                    }
                }

                ControlPanelTab.USERS -> when (val res = repository.listUsers()) {
                    is DsmResult.Success -> if (seq == tabRequestSeq) {
                        users = res.data
                        errorText = null
                    }
                    is DsmResult.Failure -> if (seq == tabRequestSeq) {
                        errorText = s.cpLoadUsersFailed(s.errorMessage(res.error))
                    }
                }

                ControlPanelTab.SSH -> when (val res = repository.getSshSettings()) {
                    is DsmResult.Success -> if (seq == tabRequestSeq) {
                        sshEnabled = res.data.enabled
                        sshPortText = res.data.port.toString()
                        errorText = null
                    }
                    is DsmResult.Failure -> if (seq == tabRequestSeq) {
                        errorText = s.cpLoadSshFailed(s.errorMessage(res.error))
                    }
                }
            }
        } finally {
            if (seq == tabRequestSeq) {
                isLoading = false
            }
        }
    }

    LaunchedEffect(selectedTab) {
        statusMessage = null
        loadTab(selectedTab)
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
            Text(s.cpTitle, style = MaterialTheme.typography.headlineSmall)
            IconButton(
                onClick = { scope.launch { loadTab(selectedTab) } },
                enabled = !isLoading,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(DsmgrIcons.Refresh, contentDescription = s.commonRefresh)
                }
            }
        }

        PrimaryTabRow(selectedTabIndex = selectedTab.ordinal) {
            ControlPanelTab.entries.forEach { tab ->
                val label = when (tab) {
                    ControlPanelTab.TASKS -> s.cpTabTasks
                    ControlPanelTab.SHARES -> s.cpTabShares
                    ControlPanelTab.USERS -> s.cpTabUsers
                    ControlPanelTab.SSH -> s.cpTabSsh
                }
                Tab(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    text = { Text(label) },
                )
            }
        }

        if (statusMessage != null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = statusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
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
            when (selectedTab) {
                ControlPanelTab.TASKS -> {
                    if (tasks.isEmpty() && !isLoading) {
                        Text(s.cpEmptyTasks, modifier = Modifier.align(Alignment.Center))
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(tasks, key = { it.id }) { task ->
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
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(task.name, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    s.cpTaskMeta(task.owner, task.nextTriggerTime.ifBlank { "-" }),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            val taskBusy = task.id in busyTaskIds
                                            Switch(
                                                checked = task.enabled,
                                                enabled = !taskBusy,
                                                onCheckedChange = { enabled ->
                                                    if (task.id in busyTaskIds) return@Switch
                                                    scope.launch {
                                                        busyTaskIds = busyTaskIds + task.id
                                                        try {
                                                            when (val res = repository.setTaskEnabled(task.id, enabled)) {
                                                                is DsmResult.Success -> {
                                                                    statusMessage = s.cpTaskToggled(enabled, task.name)
                                                                    loadTab(ControlPanelTab.TASKS)
                                                                }
                                                                is DsmResult.Failure -> errorText = s.cpTaskOpFailed(s.errorMessage(res.error))
                                                            }
                                                        } finally {
                                                            busyTaskIds = busyTaskIds - task.id
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                        ) {
                                            OutlinedButton(
                                                enabled = task.id !in busyTaskIds,
                                                onClick = {
                                                    if (task.id in busyTaskIds) return@OutlinedButton
                                                    scope.launch {
                                                        busyTaskIds = busyTaskIds + task.id
                                                        try {
                                                            when (val res = repository.runTask(task.id)) {
                                                                is DsmResult.Success -> statusMessage = s.cpTaskRunTriggered(task.name)
                                                                is DsmResult.Failure -> errorText = s.cpTaskRunFailed(s.errorMessage(res.error))
                                                            }
                                                        } finally {
                                                            busyTaskIds = busyTaskIds - task.id
                                                        }
                                                    }
                                                },
                                            ) {
                                                Text(s.cpTaskRunNow)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                ControlPanelTab.SHARES -> {
                    if (shares.isEmpty() && !isLoading) {
                        Text(s.cpEmptyShares, modifier = Modifier.align(Alignment.Center))
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(shares, key = { it.name }) { share ->
                                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(share.name, style = MaterialTheme.typography.titleSmall)
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                if (share.enableRecycleBin) {
                                                    TagBadge(s.cpBadgeRecycleBin)
                                                }
                                                if (share.isEncrypted) {
                                                    TagBadge(s.cpBadgeEncrypted)
                                                }
                                            }
                                        }
                                        Text(
                                            "${s.cpShareVolPath}: ${share.volPath}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (share.description.isNotBlank()) {
                                            Text(share.description, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                ControlPanelTab.USERS -> {
                    if (users.isEmpty() && !isLoading) {
                        Text(s.cpEmptyUsers, modifier = Modifier.align(Alignment.Center))
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(users, key = { it.name }) { user ->
                                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(user.name, style = MaterialTheme.typography.titleSmall)
                                            TagBadge(if (user.expired == "normal") s.commonNormal else user.expired)
                                        }
                                        if (user.email.isNotBlank()) {
                                            Text(user.email, style = MaterialTheme.typography.bodySmall)
                                        }
                                        if (user.description.isNotBlank()) {
                                            Text(
                                                user.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                ControlPanelTab.SSH -> {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(s.cpEnableSsh, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        s.cpEnableSshDesc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = sshEnabled,
                                    onCheckedChange = { sshEnabled = it },
                                )
                            }

                            OutlinedTextField(
                                value = sshPortText,
                                onValueChange = { sshPortText = it.filter(Char::isDigit).take(5) },
                                label = { Text(s.cpSshPort) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Button(
                                enabled = !isSavingSsh,
                                onClick = {
                                    val port = sshPortText.toIntOrNull()
                                    if (port == null || port !in 1..65535) {
                                        errorText = s.cpInvalidPort
                                        return@Button
                                    }
                                    scope.launch {
                                        isSavingSsh = true
                                        try {
                                            when (val res = repository.setSshSettings(sshEnabled, port)) {
                                                is DsmResult.Success -> statusMessage = s.cpSshSaved
                                                is DsmResult.Failure -> errorText = s.cpSshSaveFailed(s.errorMessage(res.error))
                                            }
                                        } finally {
                                            isSavingSsh = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (isSavingSsh) s.commonSaving else s.cpSaveSsh)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TagBadge(text: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
