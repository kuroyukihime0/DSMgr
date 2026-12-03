package com.iky.dsmgr.feature.packages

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
import com.iky.dsmgr.core.data.PackageRepository
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.InstalledPackage
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class PackageFilter {
    ALL,
    RUNNING,
    STOPPED,
}

@Composable
fun PackagesScreen(
    modifier: Modifier = Modifier,
    packageRepository: PackageRepository = koinInject(),
) {
    val s = strings
    val scope = rememberCoroutineScope()

    var packages by remember { mutableStateOf<List<InstalledPackage>>(emptyList()) }
    var filter by remember { mutableStateOf(PackageFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var busyPackageIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        isLoading = true
        try {
            when (val result = packageRepository.listInstalled()) {
                is DsmResult.Success -> {
                    packages = result.data
                    errorText = null
                }
                is DsmResult.Failure -> errorText = s.pkgLoadFailed(s.errorMessage(result.error))
            }
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        reload()
    }

    val filtered = remember(packages, filter, searchQuery) {
        val q = searchQuery.trim()
        packages.filter { pkg ->
            val matchFilter = when (filter) {
                PackageFilter.ALL -> true
                PackageFilter.RUNNING -> pkg.isRunning
                PackageFilter.STOPPED -> !pkg.isRunning
            }
            val matchQuery = q.isEmpty() ||
                pkg.name.contains(q, ignoreCase = true) ||
                pkg.id.contains(q, ignoreCase = true)
            matchFilter && matchQuery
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
                Text(s.pkgTitle, style = MaterialTheme.typography.headlineSmall)
                Text(
                    s.pkgSubtitle(packages.size, packages.count { it.isRunning }),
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
            PackageFilter.entries.forEach { option ->
                val label = when (option) {
                    PackageFilter.ALL -> s.commonAll
                    PackageFilter.RUNNING -> s.commonRunning
                    PackageFilter.STOPPED -> s.commonStopped
                }
                FilterChip(
                    selected = filter == option,
                    onClick = { filter = option },
                    label = { Text(label) },
                )
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(s.pkgSearchPlaceholder) },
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
                isLoading && packages.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                filtered.isEmpty() -> {
                    Text(
                        text = s.pkgEmpty,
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
                        items(filtered, key = { it.id }) { pkg ->
                            PackageCard(
                                pkg = pkg,
                                s = s,
                                isBusy = pkg.id in busyPackageIds,
                                onToggle = {
                                    if (pkg.id in busyPackageIds) return@PackageCard
                                    scope.launch {
                                        busyPackageIds = busyPackageIds + pkg.id
                                        try {
                                            val res = if (pkg.isRunning) {
                                                packageRepository.stop(pkg.id)
                                            } else {
                                                packageRepository.start(pkg.id)
                                            }
                                            when (res) {
                                                is DsmResult.Success -> reload()
                                                is DsmResult.Failure -> errorText = s.pkgOpFailed(s.errorMessage(res.error))
                                            }
                                        } finally {
                                            busyPackageIds = busyPackageIds - pkg.id
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PackageCard(
    pkg: InstalledPackage,
    s: DsmgrStrings,
    isBusy: Boolean,
    onToggle: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(pkg.name, style = MaterialTheme.typography.titleMedium)
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (pkg.isRunning) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    ) {
                        Text(
                            text = if (pkg.isRunning) s.commonRunning else s.commonStopped,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (pkg.isRunning) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = "${s.pkgVersion}: ${pkg.version}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (pkg.description.isNotBlank()) {
                    Text(
                        text = pkg.description,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                    )
                }
            }

            if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                IconButton(onClick = onToggle) {
                    Icon(
                        imageVector = if (pkg.isRunning) DsmgrIcons.Stop else DsmgrIcons.Play,
                        contentDescription = if (pkg.isRunning) s.pkgStop else s.pkgStart,
                    )
                }
            }
        }
    }
}
