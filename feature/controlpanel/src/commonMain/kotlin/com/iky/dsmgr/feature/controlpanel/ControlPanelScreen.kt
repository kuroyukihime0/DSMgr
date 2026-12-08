package com.iky.dsmgr.feature.controlpanel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.ControlPanelRepository
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.DsmUserInfo
import com.iky.dsmgr.core.model.ScheduledTask
import com.iky.dsmgr.core.model.SharedFolderInfo
import com.iky.dsmgr.core.ui.components.BindPagerTabSync
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrOpsScaffold
import com.iky.dsmgr.core.ui.components.DsmgrPullToRefreshBox
import com.iky.dsmgr.core.ui.components.DsmgrSegmentedControl
import com.iky.dsmgr.core.ui.components.OnGlobalRefresh
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.LocalGlobalRefreshTick
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class ControlPanelTab {
    TASKS,
    SHARES,
    USERS,
    SSH,
}

@Composable
fun ControlPanelScreen(
    modifier: Modifier = Modifier,
    repository: ControlPanelRepository = koinInject(),
) {
    val s = strings
    val palette = dsmgrColors
    val bottomDockPadding = LocalFloatingBarBottomPadding.current
    val scope = rememberCoroutineScope()

    var selectedTabName by rememberSaveable { mutableStateOf(ControlPanelTab.TASKS.name) }
    val selectedTab = runCatching { ControlPanelTab.valueOf(selectedTabName) }.getOrDefault(ControlPanelTab.TASKS)
    var isLoading by remember { mutableStateOf(false) }
    var loadingTab by remember { mutableStateOf<ControlPanelTab?>(null) }
    var loadedTabs by remember { mutableStateOf<Set<ControlPanelTab>>(emptySet()) }
    var busyTaskIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var pendingRunTask by remember { mutableStateOf<ScheduledTask?>(null) }
    var isSavingSsh by remember { mutableStateOf(false) }
    val tabRequestSeqByTab = remember { mutableMapOf<ControlPanelTab, Int>() }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var tasks by remember { mutableStateOf<List<ScheduledTask>>(emptyList()) }
    var shares by remember { mutableStateOf<List<SharedFolderInfo>>(emptyList()) }
    var users by remember { mutableStateOf<List<DsmUserInfo>>(emptyList()) }
    var sshEnabled by remember { mutableStateOf(false) }
    var sshPortText by remember { mutableStateOf("22") }
    var telnetEnabled by remember { mutableStateOf(false) }
    var sshLoaded by remember { mutableStateOf(false) }
    var sshDirty by remember { mutableStateOf(false) }

    suspend fun loadTab(tab: ControlPanelTab) {
        val seq = (tabRequestSeqByTab[tab] ?: 0) + 1
        tabRequestSeqByTab[tab] = seq
        isLoading = true
        loadingTab = tab
        try {
            when (tab) {
                ControlPanelTab.TASKS -> when (val res = repository.listTasks()) {
                    is DsmResult.Success -> if (seq == tabRequestSeqByTab[tab]) {
                        tasks = res.data
                        errorText = null
                    }
                    is DsmResult.Failure -> if (seq == tabRequestSeqByTab[tab]) {
                        errorText = s.cpLoadTasksFailed(s.errorMessage(res.error))
                        statusMessage = null
                    }
                }

                ControlPanelTab.SHARES -> when (val res = repository.listSharedFolders()) {
                    is DsmResult.Success -> if (seq == tabRequestSeqByTab[tab]) {
                        shares = res.data
                        errorText = null
                    }
                    is DsmResult.Failure -> if (seq == tabRequestSeqByTab[tab]) {
                        errorText = s.cpLoadSharesFailed(s.errorMessage(res.error))
                        statusMessage = null
                    }
                }

                ControlPanelTab.USERS -> when (val res = repository.listUsers()) {
                    is DsmResult.Success -> if (seq == tabRequestSeqByTab[tab]) {
                        users = res.data
                        errorText = null
                    }
                    is DsmResult.Failure -> if (seq == tabRequestSeqByTab[tab]) {
                        errorText = s.cpLoadUsersFailed(s.errorMessage(res.error))
                        statusMessage = null
                    }
                }

                ControlPanelTab.SSH -> when (val res = repository.getSshSettings()) {
                    is DsmResult.Success -> if (seq == tabRequestSeqByTab[tab]) {
                        sshEnabled = res.data.enabled
                        sshPortText = res.data.port.toString()
                        telnetEnabled = res.data.enableTelnet
                        sshLoaded = true
                        sshDirty = false
                        errorText = null
                    }
                    is DsmResult.Failure -> if (seq == tabRequestSeqByTab[tab]) {
                        errorText = s.cpLoadSshFailed(s.errorMessage(res.error))
                        statusMessage = null
                    }
                }
            }
            if (seq == tabRequestSeqByTab[tab]) {
                loadedTabs = loadedTabs + tab
            }
        } finally {
            if (seq == tabRequestSeqByTab[tab]) {
                if (loadingTab == tab) {
                    isLoading = false
                    loadingTab = null
                }
            }
        }
    }

    OnGlobalRefresh(enabled = !(selectedTab == ControlPanelTab.SSH && (isSavingSsh || sshDirty))) {
        loadTab(selectedTab)
    }

    LaunchedEffect(selectedTab) {
        statusMessage = null
        if (selectedTab == ControlPanelTab.SSH && sshLoaded && sshDirty) return@LaunchedEffect
        loadTab(selectedTab)
    }

    DsmgrOpsScaffold(
        title = s.cpTitle,
        subtitle = s.settingsToolCpDesc,
        modifier = modifier,
        actions = {
            Surface(
                onClick = { scope.launch { loadTab(selectedTab) } },
                enabled = !isLoading && !isSavingSsh,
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
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val pagerState = rememberPagerState(
                initialPage = selectedTab.ordinal,
                pageCount = { ControlPanelTab.entries.size },
            )
            BindPagerTabSync(
                pagerState = pagerState,
                selectedPage = selectedTab.ordinal,
                onPageSelected = { page ->
                    val tab = ControlPanelTab.entries.getOrNull(page) ?: return@BindPagerTabSync
                    if (selectedTabName != tab.name) selectedTabName = tab.name
                },
            )

            DsmgrSegmentedControl(
                options = ControlPanelTab.entries,
                selected = ControlPanelTab.entries.getOrElse(pagerState.currentPage) { selectedTab },
                onSelect = { selectedTabName = it.name },
                label = { tab ->
                    when (tab) {
                        ControlPanelTab.TASKS -> s.cpTabTasks
                        ControlPanelTab.SHARES -> s.cpTabShares
                        ControlPanelTab.USERS -> s.cpTabUsers
                        ControlPanelTab.SSH -> s.cpTabSsh
                    }
                },
            )

            if (errorText != null) {
                DsmgrBanner(
                    text = errorText.orEmpty(),
                    isError = true,
                    onDismiss = { errorText = null },
                )
            } else if (statusMessage != null) {
                DsmgrBanner(
                    text = statusMessage.orEmpty(),
                    isError = false,
                    onDismiss = { statusMessage = null },
                )
            }

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { page ->
                val pageTab = ControlPanelTab.entries[page]
                val hasPageData = when (pageTab) {
                    ControlPanelTab.TASKS -> tasks.isNotEmpty()
                    ControlPanelTab.SHARES -> shares.isNotEmpty()
                    ControlPanelTab.USERS -> users.isNotEmpty()
                    ControlPanelTab.SSH -> sshLoaded
                }
                DsmgrPullToRefreshBox(
                    isRefreshing = isLoading && loadingTab == pageTab && hasPageData && pagerState.currentPage == page,
                    onRefresh = {
                        if (pageTab == ControlPanelTab.SSH && isSavingSsh) return@DsmgrPullToRefreshBox
                        scope.launch { loadTab(pageTab) }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                when (pageTab) {
                    ControlPanelTab.TASKS -> {
                        when {
                            (loadingTab == ControlPanelTab.TASKS || ControlPanelTab.TASKS !in loadedTabs) && tasks.isEmpty() -> {
                                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                            }

                            tasks.isEmpty() -> {
                                Text(
                                    text = s.cpEmptyTasks,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            }

                            else -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = bottomDockPadding),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    itemsIndexed(tasks, key = { idx, it -> "${it.id}_$idx" }) { _, task ->
                                        val taskBusy = task.id in busyTaskIds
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
                                                    Column(
                                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        ) {
                                                            Text(
                                                                text = task.name,
                                                                style = MaterialTheme.typography.titleSmall,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.weight(1f, fill = false),
                                                            )
                                                            if (task.appName.isNotBlank()) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(6.dp),
                                                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                                                    modifier = Modifier.widthIn(max = 132.dp),
                                                                ) {
                                                                    Text(
                                                                        text = task.appName,
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                                        maxLines = 1,
                                                                        softWrap = false,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        if (task.action.isNotBlank()) {
                                                            Text(
                                                                text = s.cpTaskAction(task.action),
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurface,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                        Text(
                                                            s.cpTaskMeta(task.owner, task.nextTriggerTime.ifBlank { "-" }),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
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
                                                                            errorText = null
                                                                            statusMessage = s.cpTaskToggled(enabled, task.name)
                                                                            loadTab(ControlPanelTab.TASKS)
                                                                        }
                                                                        is DsmResult.Failure -> {
                                                                            statusMessage = null
                                                                            errorText = s.cpTaskOpFailed(s.errorMessage(res.error))
                                                                        }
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
                                                        enabled = !taskBusy,
                                                        shape = RoundedCornerShape(12.dp),
                                                        onClick = {
                                                            if (task.id !in busyTaskIds) {
                                                                pendingRunTask = task
                                                            }
                                                        },
                                                    ) {
                                                        if (taskBusy) {
                                                            CircularProgressIndicator(
                                                                modifier = Modifier.size(16.dp),
                                                                strokeWidth = 2.dp,
                                                            )
                                                        } else {
                                                            Text(s.cpTaskRunNow)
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

                    ControlPanelTab.SHARES -> {
                        when {
                            (loadingTab == ControlPanelTab.SHARES || ControlPanelTab.SHARES !in loadedTabs) && shares.isEmpty() -> {
                                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                            }

                            shares.isEmpty() -> {
                                Text(
                                    text = s.cpEmptyShares,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            }

                            else -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = bottomDockPadding),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    itemsIndexed(shares, key = { idx, it -> "${it.name}_$idx" }) { _, share ->
                                        DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                                            Column(
                                                modifier = Modifier.padding(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = share.name,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                                    )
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
                    }

                    ControlPanelTab.USERS -> {
                        when {
                            (loadingTab == ControlPanelTab.USERS || ControlPanelTab.USERS !in loadedTabs) && users.isEmpty() -> {
                                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                            }

                            users.isEmpty() -> {
                                Text(
                                    text = s.cpEmptyUsers,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            }

                            else -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = bottomDockPadding),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    itemsIndexed(users, key = { idx, it -> "${it.name}_$idx" }) { _, user ->
                                        DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                                            Column(
                                                modifier = Modifier.padding(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = user.name,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                                    )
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
                    }

                    ControlPanelTab.SSH -> {
                        if ((loadingTab == ControlPanelTab.SSH || ControlPanelTab.SSH !in loadedTabs) && !sshLoaded) {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            DsmgrCard(modifier = Modifier.fillMaxWidth()) {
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
                                            enabled = sshLoaded && !isSavingSsh,
                                            onCheckedChange = {
                                                sshEnabled = it
                                                sshDirty = true
                                            },
                                        )
                                    }

                                    OutlinedTextField(
                                        value = sshPortText,
                                        onValueChange = {
                                            sshPortText = it.filter(Char::isDigit).take(5)
                                            sshDirty = true
                                        },
                                        label = { Text(s.cpSshPort) },
                                        singleLine = true,
                                        enabled = sshLoaded && !isSavingSsh,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    )

                                    Button(
                                        enabled = sshLoaded && !isSavingSsh,
                                        shape = RoundedCornerShape(14.dp),
                                        onClick = {
                                            val port = sshPortText.toIntOrNull()
                                            if (port == null || port !in 1..65535) {
                                                statusMessage = null
                                                errorText = s.cpInvalidPort
                                                return@Button
                                            }
                                            scope.launch {
                                                isSavingSsh = true
                                                try {
                                                    when (val res = repository.setSshSettings(sshEnabled, port, telnetEnabled)) {
                                                        is DsmResult.Success -> {
                                                            errorText = null
                                                            sshDirty = false
                                                            statusMessage = s.cpSshSaved
                                                        }
                                                        is DsmResult.Failure -> {
                                                            statusMessage = null
                                                            errorText = s.cpSshSaveFailed(s.errorMessage(res.error))
                                                        }
                                                    }
                                                } finally {
                                                    isSavingSsh = false
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                    ) {
                                        Text(if (isSavingSsh) s.commonSaving else s.cpSaveSsh)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(bottomDockPadding))
                        }
                        }
                    }
                }
                }
            }
        }
    }

    pendingRunTask?.let { target ->
        val detailLines = buildList {
            add("${s.cpTaskRunNow}: ${target.name}")
            if (target.appName.isNotBlank()) add(target.appName)
            if (target.action.isNotBlank()) add(s.cpTaskAction(target.action))
        }.joinToString("\n")
        AlertDialog(
            onDismissRequest = { pendingRunTask = null },
            title = { Text(s.cpTaskRunNow) },
            text = { Text(detailLines) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRunTask = null
                        if (target.id in busyTaskIds) return@TextButton
                        scope.launch {
                            busyTaskIds = busyTaskIds + target.id
                            try {
                                when (val res = repository.runTask(target.id)) {
                                    is DsmResult.Success -> {
                                        errorText = null
                                        statusMessage = s.cpTaskRunTriggered(target.name)
                                    }
                                    is DsmResult.Failure -> {
                                        statusMessage = null
                                        errorText = s.cpTaskRunFailed(s.errorMessage(res.error))
                                    }
                                }
                            } finally {
                                busyTaskIds = busyTaskIds - target.id
                            }
                        }
                    },
                ) {
                    Text(s.commonConfirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRunTask = null }) {
                    Text(s.commonCancel)
                }
            },
        )
    }
}

@Composable
private fun TagBadge(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
