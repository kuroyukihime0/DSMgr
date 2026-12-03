package com.iky.dsmgr.feature.logs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.LogCenterRepository
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.SystemLogEntry
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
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
    logRepository: LogCenterRepository = koinInject(),
) {
    val s = strings
    val scope = rememberCoroutineScope()

    var logs by remember { mutableStateOf<List<SystemLogEntry>>(emptyList()) }
    var filter by remember { mutableStateOf(LogLevelFilter.ALL) }
    var query by remember { mutableStateOf("") }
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

    LaunchedEffect(Unit) {
        reload()
    }

    val filtered = remember(logs, filter, query) {
        val q = query.trim()
        logs.filter { entry ->
            val matchLevel = when (filter) {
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
                Text(s.logsTitle, style = MaterialTheme.typography.headlineSmall)
                Text(
                    s.logsCount(filtered.size),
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

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LogLevelFilter.entries.forEach { option ->
                val label = when (option) {
                    LogLevelFilter.ALL -> s.commonAll
                    LogLevelFilter.INFO -> s.logsFilterInfo
                    LogLevelFilter.WARN -> s.logsFilterWarn
                    LogLevelFilter.ERROR -> s.logsFilterError
                }
                FilterChip(
                    selected = filter == option,
                    onClick = { filter = option },
                    label = { Text(label) },
                )
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(s.logsSearchPlaceholder) },
            leadingIcon = { Icon(DsmgrIcons.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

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
                isLoading && logs.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                filtered.isEmpty() -> {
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
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(
                            items = filtered,
                            key = { index, entry -> "${index}_${entry.time}_${entry.user}_${entry.description.hashCode()}" },
                        ) { _, entry ->
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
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
                                        val isError = entry.level.contains("err", ignoreCase = true)
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = if (isError) {
                                                MaterialTheme.colorScheme.errorContainer
                                            } else {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            },
                                        ) {
                                            Text(
                                                text = entry.level.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    Text(entry.description, style = MaterialTheme.typography.bodySmall)
                                    if (entry.user.isNotBlank()) {
                                        Text(
                                            text = "${s.commonUser}: ${entry.user}",
                                            style = MaterialTheme.typography.labelSmall,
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
    }
}
