package com.iky.dsmgr.feature.logs

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.LogCenterRepository
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.SystemLogEntry
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrOpsScaffold
import com.iky.dsmgr.core.ui.components.DsmgrPullToRefreshBox
import com.iky.dsmgr.core.ui.components.DsmgrSearchField
import com.iky.dsmgr.core.ui.components.OnGlobalRefresh
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.LocalGlobalRefreshTick
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class LogLevelFilter {
    ALL,
    INFO,
    WARN,
    ERROR,
}

@Composable
fun LogsScreen(
    modifier: Modifier = Modifier,
    onAskAi: ((String) -> Unit)? = null,
    logRepository: LogCenterRepository = koinInject(),
) {
    val s = strings
    val palette = dsmgrColors
    val bottomDockPadding = LocalFloatingBarBottomPadding.current
    val scope = rememberCoroutineScope()

    var logs by remember { mutableStateOf<List<SystemLogEntry>>(emptyList()) }
    var filterName by rememberSaveable { mutableStateOf(LogLevelFilter.ALL.name) }
    val filter = runCatching { LogLevelFilter.valueOf(filterName) }.getOrDefault(LogLevelFilter.ALL)
    var query by rememberSaveable { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        isLoading = true
        try {
            when (val result = logRepository.listLogs()) {
                is DsmResult.Success -> {
                    logs = result.data
                    errorText = null
                }
                is DsmResult.Failure -> errorText = s.logsLoadFailed(s.errorMessage(result.error))
            }
        } finally {
            isLoading = false
        }
    }

    OnGlobalRefresh {
        reload()
    }

    LaunchedEffect(Unit) {
        reload()
    }

    val pagerState = rememberPagerState(
        initialPage = filter.ordinal,
        pageCount = { LogLevelFilter.entries.size },
    )
    val chipRowState = rememberLazyListState()
    val displayFilter = LogLevelFilter.entries.getOrElse(pagerState.currentPage) { filter }
    var programmaticTargetPage by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            val targetPage = programmaticTargetPage
            if (targetPage != null && page != targetPage) return@collect
            val target = LogLevelFilter.entries.getOrNull(page) ?: return@collect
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

    val filteredCount = remember(logs, displayFilter, query) {
        filterLogs(logs, displayFilter, query).size
    }

    DsmgrOpsScaffold(
        title = s.logsTitle,
        subtitle = s.logsCount(filteredCount),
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
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LazyRow(
                state = chipRowState,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(LogLevelFilter.entries, key = { _, it -> it.name }) { _, option ->
                    val label = when (option) {
                        LogLevelFilter.ALL -> s.commonAll
                        LogLevelFilter.INFO -> s.logsFilterInfo
                        LogLevelFilter.WARN -> s.logsFilterWarn
                        LogLevelFilter.ERROR -> s.logsFilterError
                    }
                    FilterChip(
                        selected = displayFilter == option,
                        onClick = { filterName = option.name },
                        label = { Text(label) },
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }

            DsmgrSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = s.logsSearchPlaceholder,
            )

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
                val pageFilter = LogLevelFilter.entries[page]
                val pageFiltered = remember(logs, pageFilter, query) {
                    filterLogs(logs, pageFilter, query)
                }
                DsmgrPullToRefreshBox(
                    isRefreshing = isLoading && logs.isNotEmpty() && pagerState.currentPage == page,
                    onRefresh = { scope.launch { reload() } },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when {
                        isLoading && logs.isEmpty() -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }

                        pageFiltered.isEmpty() -> {
                            Text(
                                text = s.logsEmpty,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = bottomDockPadding),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                itemsIndexed(
                                    items = pageFiltered,
                                    key = { index, entry -> "${index}_${entry.time}_${entry.user}_${entry.description.hashCode()}" },
                                ) { _, entry ->
                                DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        val isError = entry.level.contains("err", ignoreCase = true)
                                        val isWarn = entry.level.contains("warn", ignoreCase = true)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = entry.time,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            val badgeBg = when {
                                                isError -> MaterialTheme.colorScheme.errorContainer
                                                isWarn -> palette.statusWarning.copy(alpha = 0.16f)
                                                else -> MaterialTheme.colorScheme.secondaryContainer
                                            }
                                            val badgeFg = when {
                                                isError -> MaterialTheme.colorScheme.onErrorContainer
                                                isWarn -> palette.statusWarning
                                                else -> MaterialTheme.colorScheme.onSecondaryContainer
                                            }
                                            Surface(
                                                shape = CircleShape,
                                                color = badgeBg,
                                            ) {
                                                Text(
                                                    text = entry.level.uppercase(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = badgeFg,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                        SelectionContainer {
                                            Text(entry.description, style = MaterialTheme.typography.bodySmall)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            if (entry.user.isNotBlank()) {
                                                Text(
                                                    text = "${s.commonUser}: ${entry.user}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            } else {
                                                Box(modifier = Modifier.size(0.dp))
                                            }
                                            if (onAskAi != null && (isError || isWarn)) {
                                                TextButton(
                                                    onClick = {
                                                        onAskAi(s.logsAskAiPrompt(entry.level.uppercase(), entry.description))
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = DsmgrIcons.Bolt,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                    Text(
                                                        text = s.commonAskAi,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(start = 4.dp),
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
            }
        }
    }
}

private fun filterLogs(
    logs: List<SystemLogEntry>,
    level: LogLevelFilter,
    query: String,
): List<SystemLogEntry> {
    val q = query.trim()
    return logs.filter { entry ->
        val matchLevel = when (level) {
            LogLevelFilter.ALL -> true
            LogLevelFilter.INFO -> entry.level.contains("info", ignoreCase = true)
            LogLevelFilter.WARN -> entry.level.contains("warn", ignoreCase = true)
            LogLevelFilter.ERROR -> entry.level.contains("err", ignoreCase = true)
        }
        val matchQuery = q.isEmpty() ||
            entry.description.contains(q, ignoreCase = true) ||
            entry.user.contains(q, ignoreCase = true)
        matchLevel && matchQuery
    }
}
