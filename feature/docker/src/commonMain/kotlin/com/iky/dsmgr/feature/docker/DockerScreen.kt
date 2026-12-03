package com.iky.dsmgr.feature.docker

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.data.ContainerRepository
import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrSegmentedControl
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class DockerTab {
    CONTAINERS,
    PROJECTS,
    IMAGES,
}

private enum class ContainerFilter {
    ALL,
    RUNNING,
    STOPPED,
}

private data class PendingDelete(
    val title: String,
    val onConfirm: suspend () -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DockerScreen(
    modifier: Modifier = Modifier,
    containerRepository: ContainerRepository = koinInject(),
) {
    val s = strings
    val palette = dsmgrColors
    val bottomDockPadding = LocalFloatingBarBottomPadding.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(DockerTab.CONTAINERS) }
    var searchQuery by remember { mutableStateOf("") }

    var containers by remember { mutableStateOf<List<DockerContainer>>(emptyList()) }
    var projects by remember { mutableStateOf<List<DockerProject>>(emptyList()) }
    var images by remember { mutableStateOf<List<DockerImage>>(emptyList()) }

    var filter by remember { mutableStateOf(ContainerFilter.ALL) }
    var isLoading by remember { mutableStateOf(false) }
    var busyKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    // Container logs & detail dialogs
    var logTarget by remember { mutableStateOf<String?>(null) }
    var logs by remember { mutableStateOf<List<DockerLogEntry>>(emptyList()) }
    var isLoadingLogs by remember { mutableStateOf(false) }

    var detailTarget by remember { mutableStateOf<String?>(null) }
    var detailText by remember { mutableStateOf("") }
    var isLoadingDetail by remember { mutableStateOf(false) }

    // Compose dialogs
    var showCreateProjectDialog by remember { mutableStateOf(false) }
    var editingProject by remember { mutableStateOf<DockerProject?>(null) }
    var editingYaml by remember { mutableStateOf("") }
    var isLoadingYaml by remember { mutableStateOf(false) }

    // Image pull dialog
    var showPullImageDialog by remember { mutableStateOf(false) }

    // Delete confirmation
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }

    suspend fun reload(tab: DockerTab = activeTab) {
        isLoading = true
        try {
            when (tab) {
                DockerTab.CONTAINERS -> {
                    when (val result = containerRepository.listContainers()) {
                        is DsmResult.Success -> {
                            containers = result.data
                            errorText = null
                        }
                        is DsmResult.Failure -> {
                            errorText = when (result.error) {
                                is DsmError.ApiUnsupported -> s.dockerUnsupported
                                else -> s.dockerLoadFailed(s.errorMessage(result.error))
                            }
                        }
                    }
                }

                DockerTab.PROJECTS -> {
                    when (val result = containerRepository.listProjects()) {
                        is DsmResult.Success -> {
                            projects = result.data
                            errorText = null
                        }
                        is DsmResult.Failure -> {
                            errorText = s.dockerLoadFailed(s.errorMessage(result.error))
                        }
                    }
                }

                DockerTab.IMAGES -> {
                    when (val result = containerRepository.listImages()) {
                        is DsmResult.Success -> {
                            images = result.data
                            errorText = null
                        }
                        is DsmResult.Failure -> {
                            errorText = s.dockerLoadFailed(s.errorMessage(result.error))
                        }
                    }
                }
            }
        } finally {
            isLoading = false
        }
    }

    suspend fun loadLogs(name: String) {
        logTarget = name
        isLoadingLogs = true
        try {
            when (val result = containerRepository.fetchLogs(name)) {
                is DsmResult.Success -> logs = result.data
                is DsmResult.Failure -> logs = listOf(
                    DockerLogEntry("", "stderr", s.dockerLogFailed(s.errorMessage(result.error))),
                )
            }
        } finally {
            isLoadingLogs = false
        }
    }

    suspend fun loadDetail(name: String) {
        detailTarget = name
        detailText = ""
        isLoadingDetail = true
        try {
            when (val result = containerRepository.fetchContainerDetail(name)) {
                is DsmResult.Success -> detailText = result.data
                is DsmResult.Failure -> detailText = s.errorMessage(result.error)
            }
        } finally {
            isLoadingDetail = false
        }
    }

    fun runBusyAction(key: String, actionLabel: String, action: suspend () -> DsmResult<Unit>) {
        if (key in busyKeys) return
        scope.launch {
            busyKeys = busyKeys + key
            try {
                when (val res = action()) {
                    is DsmResult.Success -> reload()
                    is DsmResult.Failure -> errorText = s.dockerActionFailed(actionLabel, key, s.errorMessage(res.error))
                }
            } finally {
                busyKeys = busyKeys - key
            }
        }
    }

    LaunchedEffect(activeTab) {
        reload(activeTab)
    }

    val filteredContainers = remember(containers, filter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        containers.filter { c ->
            val matchFilter = when (filter) {
                ContainerFilter.ALL -> true
                ContainerFilter.RUNNING -> c.isRunning
                ContainerFilter.STOPPED -> !c.isRunning
            }
            val matchQuery = q.isEmpty() ||
                c.name.lowercase().contains(q) ||
                c.image.lowercase().contains(q)
            matchFilter && matchQuery
        }
    }

    val filteredProjects = remember(projects, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) projects else projects.filter {
            it.name.lowercase().contains(q) || it.path.lowercase().contains(q)
        }
    }

    val filteredImages = remember(images, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) images else images.filter {
            it.repository.lowercase().contains(q) || it.tags.any { t -> t.lowercase().contains(q) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header row with summary + contextual Add + Refresh
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(s.dockerTitle, style = MaterialTheme.typography.titleLarge)
                val subtitle = when (activeTab) {
                    DockerTab.CONTAINERS -> s.dockerSubtitle(containers.count { it.isRunning }, containers.size)
                    DockerTab.PROJECTS -> "${projects.count { it.isRunning }} / ${projects.size} ${s.dockerTabProjects}"
                    DockerTab.IMAGES -> "${images.size} ${s.dockerTabImages}"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (activeTab == DockerTab.PROJECTS) {
                    Surface(
                        onClick = { showCreateProjectDialog = true },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = DsmgrIcons.Add,
                                contentDescription = s.dockerProjectCreate,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                } else if (activeTab == DockerTab.IMAGES) {
                    Surface(
                        onClick = { showPullImageDialog = true },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = DsmgrIcons.Download,
                                contentDescription = s.dockerImagePull,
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
            }
        }

        // 3-tab segmented switcher: Containers | Compose | Images
        DsmgrSegmentedControl(
            options = DockerTab.entries,
            selected = activeTab,
            onSelect = { activeTab = it },
            label = { tab ->
                when (tab) {
                    DockerTab.CONTAINERS -> s.dockerTabContainers
                    DockerTab.PROJECTS -> s.dockerTabProjects
                    DockerTab.IMAGES -> s.dockerTabImages
                }
            },
        )

        // Search input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(s.dockerSearchPlaceholder) },
            leadingIcon = { Icon(DsmgrIcons.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        if (activeTab == DockerTab.CONTAINERS) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ContainerFilter.entries.forEach { option ->
                    val label = when (option) {
                        ContainerFilter.ALL -> s.commonAll
                        ContainerFilter.RUNNING -> s.commonRunning
                        ContainerFilter.STOPPED -> s.commonStopped
                    }
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        label = { Text(label) },
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }
        }

        if (errorText != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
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
            when (activeTab) {
                DockerTab.CONTAINERS -> {
                    when {
                        isLoading && containers.isEmpty() -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }

                        filteredContainers.isEmpty() -> {
                            Text(
                                text = s.dockerEmpty,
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
                                items(filteredContainers, key = { it.name }) { container ->
                                    ContainerCard(
                                        container = container,
                                        s = s,
                                        isBusy = container.name in busyKeys,
                                        onStart = { runBusyAction(container.name, s.dockerActionStart) { containerRepository.start(container.name) } },
                                        onStop = { runBusyAction(container.name, s.dockerActionStop) { containerRepository.stop(container.name) } },
                                        onForceStop = { runBusyAction(container.name, s.dockerActionForceStop) { containerRepository.forceStop(container.name) } },
                                        onRestart = { runBusyAction(container.name, s.dockerActionRestart) { containerRepository.restart(container.name) } },
                                        onViewLogs = { scope.launch { loadLogs(container.name) } },
                                        onViewDetail = { scope.launch { loadDetail(container.name) } },
                                        onDelete = {
                                            pendingDelete = PendingDelete(container.name) {
                                                runBusyAction(container.name, s.dockerActionDelete) {
                                                    containerRepository.deleteContainer(container.name)
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                DockerTab.PROJECTS -> {
                    when {
                        isLoading && projects.isEmpty() -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }

                        filteredProjects.isEmpty() -> {
                            Text(
                                text = s.dockerProjectsEmpty,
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
                                items(filteredProjects, key = { it.id }) { project ->
                                    ComposeProjectCard(
                                        project = project,
                                        s = s,
                                        isBusy = project.id in busyKeys,
                                        onStart = { runBusyAction(project.id, s.dockerActionStart) { containerRepository.startProject(project.id) } },
                                        onStop = { runBusyAction(project.id, s.dockerActionStop) { containerRepository.stopProject(project.id) } },
                                        onRestart = { runBusyAction(project.id, s.dockerActionRestart) { containerRepository.restartProject(project.id) } },
                                        onBuild = { runBusyAction(project.id, s.dockerProjectBuildStart) { containerRepository.buildProject(project.id) } },
                                        onClean = { runBusyAction(project.id, s.dockerProjectClean) { containerRepository.cleanProject(project.id) } },
                                        onEditYaml = {
                                            editingProject = project
                                            editingYaml = project.content
                                            isLoadingYaml = true
                                            scope.launch {
                                                try {
                                                    when (val res = containerRepository.getProject(project.id)) {
                                                        is DsmResult.Success -> editingYaml = res.data.content
                                                        is DsmResult.Failure -> errorText = s.errorMessage(res.error)
                                                    }
                                                } finally {
                                                    isLoadingYaml = false
                                                }
                                            }
                                        },
                                        onDelete = {
                                            pendingDelete = PendingDelete(project.name) {
                                                runBusyAction(project.id, s.dockerActionDelete) {
                                                    containerRepository.deleteProject(project.id)
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                DockerTab.IMAGES -> {
                    when {
                        isLoading && images.isEmpty() -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }

                        filteredImages.isEmpty() -> {
                            Text(
                                text = s.dockerImagesEmpty,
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
                                items(filteredImages, key = { "${it.repository}:${it.tags.joinToString(",")}:${it.id}" }) { image ->
                                    val firstTag = image.tags.firstOrNull() ?: "latest"
                                    val busyKey = "${image.repository}:$firstTag"
                                    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(
                                                    text = image.repository,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${image.tags.joinToString(", ")}  ·  ${formatImageSize(image.sizeBytes)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            if (busyKey in busyKeys) {
                                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                            } else {
                                                IconButton(
                                                    onClick = {
                                                        pendingDelete = PendingDelete(busyKey) {
                                                            runBusyAction(busyKey, s.dockerActionDelete) {
                                                                containerRepository.deleteImage(image.repository, firstTag)
                                                            }
                                                        }
                                                    },
                                                ) {
                                                    Icon(
                                                        imageVector = DsmgrIcons.Delete,
                                                        contentDescription = s.dockerActionDelete,
                                                        tint = MaterialTheme.colorScheme.error,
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

    // Logs dialog
    logTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { logTarget = null },
            title = { Text(s.dockerLogsTitle(target)) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (isLoadingLogs) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else if (logs.isEmpty()) {
                        Text(s.dockerNoLogs, style = MaterialTheme.typography.bodySmall)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            logs.forEach { entry ->
                                Text(
                                    text = "${entry.timestamp} ${entry.message}".trim(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { scope.launch { loadLogs(target) } }) {
                    Text(s.dockerRefreshLogs)
                }
            },
            dismissButton = {
                TextButton(onClick = { logTarget = null }) {
                    Text(s.commonClose)
                }
            },
        )
    }

    // Container Detail dialog
    detailTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { detailTarget = null },
            title = { Text(s.dockerDetailTitle(target)) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (isLoadingDetail) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else {
                        Text(
                            text = detailText,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailTarget = null }) {
                    Text(s.commonClose)
                }
            },
        )
    }

    // Edit Compose YAML dialog
    editingProject?.let { project ->
        AlertDialog(
            onDismissRequest = { editingProject = null },
            title = { Text("${s.dockerProjectEditYaml} · ${project.name}") },
            text = {
                if (isLoadingYaml) {
                    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    OutlinedTextField(
                        value = editingYaml,
                        onValueChange = { editingYaml = it },
                        label = { Text(s.dockerProjectYamlLabel) },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 340.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isLoadingYaml,
                    onClick = {
                        val content = editingYaml
                        editingProject = null
                        runBusyAction(project.id, s.dockerProjectEditYaml) {
                            containerRepository.updateProject(project.id, content)
                        }
                    },
                ) {
                    Text(s.commonConfirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingProject = null }) {
                    Text(s.commonCancel)
                }
            },
        )
    }

    // Create Compose Project dialog
    if (showCreateProjectDialog) {
        var newName by remember { mutableStateOf("") }
        var newPath by remember { mutableStateOf("/docker/") }
        var newYaml by remember {
            mutableStateOf(
                """
                services:
                  app:
                    image: nginx:alpine
                    restart: unless-stopped
                """.trimIndent(),
            )
        }
        AlertDialog(
            onDismissRequest = { showCreateProjectDialog = false },
            title = { Text(s.dockerProjectCreate) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(s.dockerProjectNameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newPath,
                        onValueChange = { newPath = it },
                        label = { Text(s.dockerProjectPathLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newYaml,
                        onValueChange = { newYaml = it },
                        label = { Text(s.dockerProjectYamlLabel) },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 260.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank() && newPath.isNotBlank() && newYaml.isNotBlank(),
                    onClick = {
                        showCreateProjectDialog = false
                        runBusyAction(newName.trim(), s.dockerProjectCreate) {
                            containerRepository.createProject(newName, newPath, newYaml)
                        }
                    },
                ) {
                    Text(s.commonAdd)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateProjectDialog = false }) {
                    Text(s.commonCancel)
                }
            },
        )
    }

    // Pull Image dialog
    if (showPullImageDialog) {
        var imageSpec by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPullImageDialog = false },
            title = { Text(s.dockerImagePull) },
            text = {
                OutlinedTextField(
                    value = imageSpec,
                    onValueChange = { imageSpec = it },
                    placeholder = { Text(s.dockerImagePullHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = imageSpec.isNotBlank(),
                    onClick = {
                        val trimmed = imageSpec.trim()
                        val parts = trimmed.split(":", limit = 2)
                        val repo = parts[0]
                        val tag = parts.getOrNull(1)?.ifBlank { "latest" } ?: "latest"
                        showPullImageDialog = false
                        runBusyAction(trimmed, s.dockerImagePull) {
                            containerRepository.pullImage(repo, tag)
                        }
                    },
                ) {
                    Text(s.dockerImagePull)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPullImageDialog = false }) {
                    Text(s.commonCancel)
                }
            },
        )
    }

    // Delete confirmation dialog
    pendingDelete?.let { req ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(s.dockerActionDelete) },
            text = { Text(s.dockerDeleteConfirm(req.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        scope.launch { req.onConfirm() }
                    },
                ) {
                    Text(s.dockerActionDelete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(s.commonCancel)
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContainerCard(
    container: DockerContainer,
    s: DsmgrStrings,
    isBusy: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onForceStop: () -> Unit,
    onRestart: () -> Unit,
    onViewLogs: () -> Unit,
    onViewDetail: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = dsmgrColors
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
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (container.isRunning) palette.statusSuccess else MaterialTheme.colorScheme.outline,
                                ),
                        )
                        Text(
                            text = container.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = container.image,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (container.isRunning) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Text(
                        text = if (container.isRunning) s.commonRunning else s.commonStopped,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (container.isRunning) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            if (container.isRunning) {
                val memMb = container.memoryBytes / (1024 * 1024)
                val cpuRounded = (container.cpuPercent * 10).toInt() / 10.0
                Text(
                    text = "CPU $cpuRounded%  ·  RAM $memMb MB",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    if (container.isRunning) {
                        IconButton(onClick = onStop) {
                            Icon(DsmgrIcons.Stop, contentDescription = s.dockerActionStop)
                        }
                        IconButton(onClick = onRestart) {
                            Icon(DsmgrIcons.Refresh, contentDescription = s.dockerActionRestart)
                        }
                        IconButton(onClick = onForceStop) {
                            Icon(
                                imageVector = DsmgrIcons.Bolt,
                                contentDescription = s.dockerActionForceStop,
                                tint = palette.statusWarning,
                            )
                        }
                    } else {
                        IconButton(onClick = onStart) {
                            Icon(DsmgrIcons.Play, contentDescription = s.dockerActionStart)
                        }
                    }
                    IconButton(onClick = onViewLogs) {
                        Icon(DsmgrIcons.Terminal, contentDescription = s.dockerViewLogs)
                    }
                    IconButton(onClick = onViewDetail) {
                        Icon(DsmgrIcons.Info, contentDescription = s.dockerDetailTitle(container.name))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = DsmgrIcons.Delete,
                            contentDescription = s.dockerActionDelete,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComposeProjectCard(
    project: DockerProject,
    s: DsmgrStrings,
    isBusy: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit,
    onBuild: () -> Unit,
    onClean: () -> Unit,
    onEditYaml: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = dsmgrColors
    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (project.isRunning) palette.statusSuccess else MaterialTheme.colorScheme.outline,
                                ),
                        )
                        Text(
                            text = project.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (project.path.isNotBlank()) {
                        Text(
                            text = project.path,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = if (project.isRunning) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Text(
                        text = project.status,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (project.isRunning) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            if (isBusy) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (project.isRunning) {
                        OutlinedButton(onClick = onStop, shape = RoundedCornerShape(12.dp)) {
                            Text(s.dockerActionStop)
                        }
                        OutlinedButton(onClick = onRestart, shape = RoundedCornerShape(12.dp)) {
                            Text(s.dockerActionRestart)
                        }
                    } else {
                        OutlinedButton(onClick = onStart, shape = RoundedCornerShape(12.dp)) {
                            Text(s.dockerActionStart)
                        }
                    }
                    OutlinedButton(onClick = onBuild, shape = RoundedCornerShape(12.dp)) {
                        Text(s.dockerProjectBuildStart)
                    }
                    OutlinedButton(onClick = onClean, shape = RoundedCornerShape(12.dp)) {
                        Text(s.dockerProjectClean)
                    }
                    OutlinedButton(onClick = onEditYaml, shape = RoundedCornerShape(12.dp)) {
                        Text(s.dockerProjectEditYaml)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = DsmgrIcons.Delete,
                            contentDescription = s.dockerActionDelete,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

private fun formatImageSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    if (gb >= 1.0) {
        val rounded = (gb * 100).toInt() / 100.0
        return "$rounded GB"
    }
    val mb = (bytes / (1024.0 * 1024.0) * 10).toInt() / 10.0
    return "$mb MB"
}
