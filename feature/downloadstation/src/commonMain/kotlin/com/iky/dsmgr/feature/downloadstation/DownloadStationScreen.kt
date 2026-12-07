package com.iky.dsmgr.feature.downloadstation

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.DownloadStationRepository
import com.iky.dsmgr.core.model.DownloadTask
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrGradientProgressBar
import com.iky.dsmgr.core.ui.components.DsmgrOpsScaffold
import com.iky.dsmgr.core.ui.components.DsmgrPullToRefreshBox
import com.iky.dsmgr.core.ui.components.OnGlobalRefresh
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.LocalGlobalRefreshTick
import com.iky.dsmgr.core.ui.theme.LocalPollingPaused
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class DownloadFilter {
    ALL,
    ACTIVE,
    PAUSED,
    FINISHED,
}

@Composable
fun DownloadStationScreen(
    modifier: Modifier = Modifier,
    repository: DownloadStationRepository = koinInject(),
) {
    val s = strings
    val palette = dsmgrColors
    val bottomDockPadding = LocalFloatingBarBottomPadding.current
    val scope = rememberCoroutineScope()

    var tasks by remember { mutableStateOf<List<DownloadTask>>(emptyList()) }
    var filterName by rememberSaveable { mutableStateOf(DownloadFilter.ALL.name) }
    val filter = runCatching { DownloadFilter.valueOf(filterName) }.getOrDefault(DownloadFilter.ALL)
    var isLoading by remember { mutableStateOf(false) }
    var isManualRefreshing by remember { mutableStateOf(false) }
    var hasLoadedOnce by remember { mutableStateOf(false) }
    var isUnsupported by remember { mutableStateOf(false) }
    var reloadSeq by remember { mutableStateOf(0) }
    var isCreating by remember { mutableStateOf(false) }
    var busyTaskIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var deletingTask by remember { mutableStateOf<DownloadTask?>(null) }

    suspend fun reload(manual: Boolean = false) {
        val seq = ++reloadSeq
        if (manual) isManualRefreshing = true
        isLoading = true
        try {
            when (val result = repository.listTasks()) {
                is DsmResult.Success -> if (seq == reloadSeq) {
                    tasks = result.data
                    isUnsupported = false
                    errorText = null
                }
                is DsmResult.Failure -> if (seq == reloadSeq) {
                    if (result.error is DsmError.ApiUnsupported) {
                        isUnsupported = true
                    }
                    errorText = when (result.error) {
                        is DsmError.ApiUnsupported -> s.dlUnsupported
                        else -> s.dlLoadFailed(s.errorMessage(result.error))
                    }
                }
            }
            if (seq == reloadSeq) {
                hasLoadedOnce = true
            }
        } finally {
            if (seq == reloadSeq) {
                isLoading = false
                if (manual) isManualRefreshing = false
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val isPollingPaused = LocalPollingPaused.current
    OnGlobalRefresh(enabled = !isPollingPaused) {
        reload(manual = true)
    }
    LaunchedEffect(lifecycleOwner, isPollingPaused) {
        if (isPollingPaused) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                if (!isLoading && !isUnsupported) reload()
                delay(5_000L)
            }
        }
    }

    DsmgrOpsScaffold(
        title = s.dlTitle,
        subtitle = s.dlSubtitle(tasks.size),
        modifier = modifier,
        actions = {
            Surface(
                onClick = { showCreateDialog = true },
                enabled = !isCreating && !isUnsupported,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isCreating) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = DsmgrIcons.Add,
                            contentDescription = s.dlCreateTitle,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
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
            val pagerState = rememberPagerState(
                initialPage = filter.ordinal,
                pageCount = { DownloadFilter.entries.size },
            )
            val chipRowState = rememberLazyListState()
            val displayFilter = DownloadFilter.entries.getOrElse(pagerState.currentPage) { filter }
            var programmaticTargetPage by remember { mutableStateOf<Int?>(null) }
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.currentPage }.collect { page ->
                    val targetPage = programmaticTargetPage
                    if (targetPage != null && page != targetPage) return@collect
                    val target = DownloadFilter.entries.getOrNull(page) ?: return@collect
                    if (filterName != target.name) filterName = target.name
                }
            }
            LaunchedEffect(filter) {
                val targetPage = filter.ordinal
                if (pagerState.currentPage != targetPage) {
                    programmaticTargetPage = targetPage
                    try {
                        pagerState.animateScrollToPage(targetPage)
                    } finally {
                        if (programmaticTargetPage == targetPage) {
                            programmaticTargetPage = null
                        }
                    }
                }
            }
            LaunchedEffect(displayFilter) {
                chipRowState.animateScrollToItem(displayFilter.ordinal)
            }

            LazyRow(
                state = chipRowState,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(DownloadFilter.entries, key = { _, it -> it.name }) { _, option ->
                    val label = when (option) {
                        DownloadFilter.ALL -> s.commonAll
                        DownloadFilter.ACTIVE -> s.dlFilterActive
                        DownloadFilter.PAUSED -> s.dlFilterPaused
                        DownloadFilter.FINISHED -> s.dlFilterFinished
                    }
                    FilterChip(
                        selected = displayFilter == option,
                        onClick = { filterName = option.name },
                        label = { Text(label) },
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }

            if (errorText != null) {
                DsmgrBanner(
                    text = errorText.orEmpty(),
                    isError = true,
                    onDismiss = { errorText = null },
                )
            }

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { page ->
                val pageFilter = DownloadFilter.entries[page]
                val pageFiltered = remember(tasks, pageFilter) {
                    when (pageFilter) {
                        DownloadFilter.ALL -> tasks
                        DownloadFilter.ACTIVE -> tasks.filter { it.isDownloading }
                        DownloadFilter.PAUSED -> tasks.filter { it.isPaused }
                        DownloadFilter.FINISHED -> tasks.filter { it.isFinished }
                    }
                }
                DsmgrPullToRefreshBox(
                    isRefreshing = isManualRefreshing && pagerState.currentPage == page,
                    onRefresh = { scope.launch { reload(manual = true) } },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when {
                        !hasLoadedOnce && isLoading && tasks.isEmpty() -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }

                        pageFiltered.isEmpty() -> {
                            Box(
                                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = s.dlEmpty,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = bottomDockPadding),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                itemsIndexed(pageFiltered, key = { idx, it -> "${it.id}_$idx" }) { _, task ->
                                DownloadTaskCard(
                                    task = task,
                                    s = s,
                                    isBusy = task.id in busyTaskIds,
                                    onPauseResume = {
                                        if (task.id in busyTaskIds) return@DownloadTaskCard
                                        scope.launch {
                                            busyTaskIds = busyTaskIds + task.id
                                            try {
                                                val res = if (task.isPaused) {
                                                    repository.resume(task.id)
                                                } else {
                                                    repository.pause(task.id)
                                                }
                                                when (res) {
                                                    is DsmResult.Success -> reload()
                                                    is DsmResult.Failure -> errorText = s.dlOpFailed(s.errorMessage(res.error))
                                                }
                                            } finally {
                                                busyTaskIds = busyTaskIds - task.id
                                            }
                                        }
                                    },
                                    onDelete = { deletingTask = task },
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateDownloadDialog(
            s = s,
            onDismiss = { showCreateDialog = false },
            onCreate = { uri, dest ->
                showCreateDialog = false
                scope.launch {
                    isCreating = true
                    try {
                        when (val res = repository.createTask(uri, dest)) {
                            is DsmResult.Success -> reload()
                            is DsmResult.Failure -> errorText = s.dlCreateFailed(s.errorMessage(res.error))
                        }
                    } finally {
                        isCreating = false
                    }
                }
            },
        )
    }

    deletingTask?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingTask = null },
            title = { Text(s.dlDeleteTitle) },
            text = { Text(s.dlDeleteConfirm(target.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingTask = null
                        if (target.id in busyTaskIds) return@TextButton
                        scope.launch {
                            busyTaskIds = busyTaskIds + target.id
                            try {
                                when (val res = repository.delete(target.id)) {
                                    is DsmResult.Success -> reload()
                                    is DsmResult.Failure -> errorText = s.dlDeleteFailed(s.errorMessage(res.error))
                                }
                            } finally {
                                busyTaskIds = busyTaskIds - target.id
                            }
                        }
                    },
                ) {
                    Text(s.commonDelete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTask = null }) { Text(s.commonCancel) }
            },
        )
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    s: DsmgrStrings,
    isBusy: Boolean,
    onPauseResume: () -> Unit,
    onDelete: () -> Unit,
) {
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
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                val statusLabel = when (task.status.lowercase()) {
                    "downloading" -> s.dlFilterActive
                    "paused" -> s.dlFilterPaused
                    "finished", "seeding" -> s.dlFilterFinished
                    "" -> s.commonUnknown
                    else -> task.status
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            DsmgrGradientProgressBar(progress = task.progressFraction)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val pct = (task.progressFraction * 100).toInt()
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${formatSize(task.downloadedBytes)} / ${formatSize(task.totalBytes)} ($pct%)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (task.downloadSpeedBytesPerSec > 0 || task.uploadSpeedBytesPerSec > 0) {
                        Text(
                            text = "↓ ${formatSize(task.downloadSpeedBytesPerSec)}/s  ↑ ${formatSize(task.uploadSpeedBytesPerSec)}/s",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        val canPauseOrResume = task.isPaused || task.isDownloading ||
                            task.status.equals("waiting", ignoreCase = true) ||
                            task.status.equals("seeding", ignoreCase = true)
                        if (canPauseOrResume) {
                            IconButton(onClick = onPauseResume) {
                                Icon(
                                    imageVector = if (task.isPaused) DsmgrIcons.Play else DsmgrIcons.Pause,
                                    contentDescription = if (task.isPaused) s.dlResume else s.dlPause,
                                )
                            }
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = DsmgrIcons.Delete,
                                contentDescription = s.commonDelete,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateDownloadDialog(
    s: DsmgrStrings,
    onDismiss: () -> Unit,
    onCreate: (uri: String, destination: String?) -> Unit,
) {
    var uri by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.dlCreateTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = uri,
                    onValueChange = { uri = it },
                    label = { Text(s.dlLinkLabel) },
                    placeholder = { Text("magnet:? / http:// / https://") },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = destination,
                    onValueChange = { destination = it },
                    label = { Text(s.dlDestLabel) },
                    placeholder = { Text(s.dlDestPlaceholder) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(uri.trim(), destination.trim().ifBlank { null }) },
                enabled = uri.isNotBlank(),
            ) {
                Text(s.commonAdd)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.commonCancel) }
        },
    )
}

private fun formatSize(bytes: Long): String {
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
