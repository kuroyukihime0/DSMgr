package com.iky.dsmgr.feature.packages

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.PackageRepository
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.InstalledPackage
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrOpsScaffold
import com.iky.dsmgr.core.ui.components.DsmgrPullToRefreshBox
import com.iky.dsmgr.core.ui.components.DsmgrSearchField
import com.iky.dsmgr.core.ui.components.OnGlobalRefresh
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.LocalGlobalRefreshTick
import com.iky.dsmgr.core.ui.theme.dsmgrColors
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
    val palette = dsmgrColors
    val bottomDockPadding = LocalFloatingBarBottomPadding.current
    val scope = rememberCoroutineScope()

    var packages by remember { mutableStateOf<List<InstalledPackage>>(emptyList()) }
    var filterName by rememberSaveable { mutableStateOf(PackageFilter.ALL.name) }
    val filter = runCatching { PackageFilter.valueOf(filterName) }.getOrDefault(PackageFilter.ALL)
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var busyPackageIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var stoppingPackage by remember { mutableStateOf<InstalledPackage?>(null) }
    var upgradingPackage by remember { mutableStateOf<InstalledPackage?>(null) }
    var reloadSeq by remember { mutableStateOf(0) }

    suspend fun reload() {
        val seq = ++reloadSeq
        isLoading = true
        try {
            when (val result = packageRepository.listInstalled()) {
                is DsmResult.Success -> if (seq == reloadSeq) {
                    packages = result.data
                    errorText = null
                }
                is DsmResult.Failure -> if (seq == reloadSeq) {
                    errorText = s.pkgLoadFailed(s.errorMessage(result.error))
                }
            }
        } finally {
            if (seq == reloadSeq) {
                isLoading = false
            }
        }
    }

    fun executeToggle(pkg: InstalledPackage) {
        if (pkg.id in busyPackageIds) return
        val actionLabel = if (pkg.isRunning) s.pkgStop else s.pkgStart
        scope.launch {
            busyPackageIds = busyPackageIds + pkg.id
            try {
                val res = if (pkg.isRunning) {
                    packageRepository.stop(pkg.id)
                } else {
                    packageRepository.start(pkg.id)
                }
                when (res) {
                    is DsmResult.Success -> {
                        errorText = null
                        statusText = s.actionSucceeded(actionLabel, pkg.name)
                        reload()
                    }
                    is DsmResult.Failure -> {
                        statusText = null
                        errorText = s.pkgOpFailed(s.errorMessage(res.error))
                    }
                }
            } finally {
                busyPackageIds = busyPackageIds - pkg.id
            }
        }
    }

    fun executeUpgrade(pkg: InstalledPackage) {
        if (pkg.id in busyPackageIds) return
        scope.launch {
            busyPackageIds = busyPackageIds + pkg.id
            try {
                when (val res = packageRepository.upgrade(pkg.id, pkg.upgradeUrl)) {
                    is DsmResult.Success -> {
                        errorText = null
                        statusText = s.pkgUpgradeTriggered(pkg.name)
                        reload()
                    }
                    is DsmResult.Failure -> {
                        statusText = null
                        errorText = s.pkgOpFailed(s.errorMessage(res.error))
                    }
                }
            } finally {
                busyPackageIds = busyPackageIds - pkg.id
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
        title = s.pkgTitle,
        subtitle = s.pkgSubtitle(packages.size, packages.count { it.isRunning }),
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
            val pagerState = rememberPagerState(
                initialPage = filter.ordinal,
                pageCount = { PackageFilter.entries.size },
            )
            var programmaticTargetPage by remember { mutableStateOf<Int?>(null) }
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.currentPage }.collect { page ->
                    val targetPage = programmaticTargetPage
                    if (targetPage != null && page != targetPage) return@collect
                    val target = PackageFilter.entries.getOrNull(page) ?: return@collect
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

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val displayFilter = PackageFilter.entries.getOrElse(pagerState.currentPage) { filter }
                PackageFilter.entries.forEach { option ->
                    val label = when (option) {
                        PackageFilter.ALL -> s.commonAll
                        PackageFilter.RUNNING -> s.commonRunning
                        PackageFilter.STOPPED -> s.commonStopped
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
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = s.pkgSearchPlaceholder,
            )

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

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { page ->
                val pageFilter = PackageFilter.entries[page]
                val pageFiltered = remember(packages, pageFilter, searchQuery) {
                    val q = searchQuery.trim()
                    packages.filter { pkg ->
                        val matchFilter = when (pageFilter) {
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
                DsmgrPullToRefreshBox(
                    isRefreshing = isLoading && packages.isNotEmpty() && pagerState.currentPage == page,
                    onRefresh = { scope.launch { reload() } },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when {
                        isLoading && packages.isEmpty() -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }

                        pageFiltered.isEmpty() -> {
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
                                contentPadding = PaddingValues(bottom = bottomDockPadding),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                itemsIndexed(pageFiltered, key = { idx, it -> "${it.id}_$idx" }) { _, pkg ->
                                PackageCard(
                                    pkg = pkg,
                                    s = s,
                                    isBusy = pkg.id in busyPackageIds,
                                    onToggle = {
                                        if (pkg.isRunning) {
                                            stoppingPackage = pkg
                                        } else {
                                            executeToggle(pkg)
                                        }
                                    },
                                    onUpgrade = if (pkg.availableUpdateVersion != null) {
                                        { upgradingPackage = pkg }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }

    stoppingPackage?.let { target ->
        AlertDialog(
            onDismissRequest = { stoppingPackage = null },
            title = { Text(s.pkgStop) },
            text = { Text("${s.pkgStop}: ${target.name}") },
            confirmButton = {
                TextButton(
                    onClick = {
                        stoppingPackage = null
                        executeToggle(target)
                    },
                ) {
                    Text(s.pkgStop, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { stoppingPackage = null }) { Text(s.commonCancel) }
            },
        )
    }

    upgradingPackage?.let { target ->
        AlertDialog(
            onDismissRequest = { upgradingPackage = null },
            title = { Text(s.pkgUpgradeAction) },
            text = { Text("${target.name} (${target.version} → ${target.availableUpdateVersion.orEmpty()})") },
            confirmButton = {
                TextButton(
                    onClick = {
                        upgradingPackage = null
                        executeUpgrade(target)
                    },
                ) {
                    Text(s.pkgUpgradeAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { upgradingPackage = null }) { Text(s.commonCancel) }
            },
        )
    }
}

@Composable
private fun PackageCard(
    pkg: InstalledPackage,
    s: DsmgrStrings,
    isBusy: Boolean,
    onToggle: () -> Unit,
    onUpgrade: (() -> Unit)? = null,
) {
    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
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
                    Text(
                        text = pkg.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        shape = CircleShape,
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
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = "${s.pkgVersion}: ${pkg.version}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (pkg.availableUpdateVersion != null) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Text(
                            text = s.pkgUpdateAvailable(pkg.availableUpdateVersion!!),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                if (pkg.description.isNotBlank()) {
                    Text(
                        text = pkg.description,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (onUpgrade != null) {
                        TextButton(
                            onClick = onUpgrade,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text(s.pkgUpgradeAction, style = MaterialTheme.typography.labelMedium)
                        }
                    }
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
}
