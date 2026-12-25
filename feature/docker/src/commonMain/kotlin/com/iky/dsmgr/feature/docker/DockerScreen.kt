package com.iky.dsmgr.feature.docker

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.api.DockerImageRefUtils
import com.iky.dsmgr.core.data.ContainerRepository
import com.iky.dsmgr.core.data.HostShellSpec
import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DockerUpdatePhase
import com.iky.dsmgr.core.model.DockerUpdateProgress
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.ImageUpdateInfo
import com.iky.dsmgr.core.model.ImageUpdateState
import com.iky.dsmgr.core.ui.components.BindPagerTabSync
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.DsmgrEmptyState
import com.iky.dsmgr.core.ui.components.DsmgrCopyIconButton
import com.iky.dsmgr.core.ui.components.DsmgrOpsScaffold
import com.iky.dsmgr.core.ui.components.DsmgrPullToRefreshBox
import com.iky.dsmgr.core.ui.components.DsmgrSearchField
import com.iky.dsmgr.core.ui.components.DsmgrSegmentedControl
import com.iky.dsmgr.core.ui.components.FullScreenOverlay
import com.iky.dsmgr.core.ui.components.OnGlobalRefresh
import com.iky.dsmgr.core.ui.components.YamlVisualTransformation
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.LocalGlobalRefreshTick
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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

private data class PendingConfirm(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val isDestructive: Boolean = true,
    val onConfirm: suspend () -> Unit,
)

private data class PendingImageUpdate(
    val image: DockerImage,
    val tag: String,
    val affectedProjects: List<DockerProject>,
    val affectedContainers: List<DockerContainer>,
)

private data class UpdatePlanSnapshot(
    val containers: List<DockerContainer>,
    val projectYamls: List<Pair<DockerProject, String>>,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DockerScreen(
    modifier: Modifier = Modifier,
    containerRepository: ContainerRepository = koinInject(),
    onAskAi: ((String) -> Unit)? = null,
    backHandler: @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit = { _, _ -> },
) {
    val s = strings
    val palette = dsmgrColors
    val bottomDockPadding = LocalFloatingBarBottomPadding.current
    val scope = rememberCoroutineScope()

    var activeTabName by rememberSaveable { mutableStateOf(DockerTab.CONTAINERS.name) }
    val activeTab = runCatching { DockerTab.valueOf(activeTabName) }.getOrDefault(DockerTab.CONTAINERS)
    var searchQuery by rememberSaveable { mutableStateOf("") }

    var containers by remember { mutableStateOf<List<DockerContainer>>(emptyList()) }
    var projects by remember { mutableStateOf<List<DockerProject>>(emptyList()) }
    var images by remember { mutableStateOf<List<DockerImage>>(emptyList()) }

    var filter by remember { mutableStateOf(ContainerFilter.ALL) }
    var isLoading by remember { mutableStateOf(false) }
    var loadingTab by remember { mutableStateOf<DockerTab?>(null) }
    var loadedTabs by remember { mutableStateOf<Set<DockerTab>>(emptySet()) }
    val reloadSeqByTab = remember { mutableMapOf<DockerTab, Int>() }
    var busyKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var statusText by remember { mutableStateOf<String?>(null) }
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
    var isCreatingProject by remember { mutableStateOf(false) }
    var isPullingImage by remember { mutableStateOf(false) }
    var editingProject by remember { mutableStateOf<DockerProject?>(null) }
    var editingYaml by remember { mutableStateOf("") }
    var isLoadingYaml by remember { mutableStateOf(false) }
    var yamlLoadError by remember { mutableStateOf<String?>(null) }
    var yamlSaveError by remember { mutableStateOf<String?>(null) }
    var isSavingYaml by remember { mutableStateOf(false) }
    var yamlLoadSeq by remember { mutableStateOf(0) }

    // Image pull & update dialogs
    var showPullImageDialog by remember { mutableStateOf(false) }
    var activePullJob by remember { mutableStateOf<Job?>(null) }
    var activePullSpec by remember { mutableStateOf("") }
    var imageUpdates by remember { mutableStateOf<Map<String, ImageUpdateInfo>>(containerRepository.getCachedImageUpdates()) }
    var isCheckingUpdates by remember { mutableStateOf(false) }
    var includePinnedTags by rememberSaveable { mutableStateOf(false) }
    var isPreparingUpdatePlan by remember { mutableStateOf(false) }
    var pendingImageUpdate by remember { mutableStateOf<PendingImageUpdate?>(null) }
    var pruneOldAfterUpdate by rememberSaveable { mutableStateOf(true) }
    var activeUpdateProgress by remember { mutableStateOf<DockerUpdateProgress?>(null) }
    var activeUpdateTitle by remember { mutableStateOf("") }
    var isUpdatingImage by remember { mutableStateOf(false) }
    var activeUpdateJob by remember { mutableStateOf<Job?>(null) }
    var hideUpdateDialog by remember { mutableStateOf(false) }

    // Confirmation dialog for destructive actions (delete, force stop, clean)
    var pendingConfirm by remember { mutableStateOf<PendingConfirm?>(null) }

    // Interactive container terminal
    var terminalEntryTarget by remember { mutableStateOf<String?>(null) }
    var lastTerminalCommand by rememberSaveable { mutableStateOf("/bin/sh") }
    var activeTerminal by remember { mutableStateOf<Pair<String, String?>?>(null) }

    backHandler(activeTerminal != null) {
        activeTerminal = null
    }

    suspend fun reload(tab: DockerTab = activeTab, clearError: Boolean = true) {
        val seq = (reloadSeqByTab[tab] ?: 0) + 1
        reloadSeqByTab[tab] = seq
        isLoading = true
        loadingTab = tab
        try {
            when (tab) {
                DockerTab.CONTAINERS -> {
                    when (val result = containerRepository.listContainers()) {
                        is DsmResult.Success -> if (seq == reloadSeqByTab[tab]) {
                            containers = result.data
                            if (clearError) errorText = null
                        }
                        is DsmResult.Failure -> if (seq == reloadSeqByTab[tab]) {
                            errorText = when (result.error) {
                                is DsmError.ApiUnsupported -> s.dockerUnsupported
                                else -> s.dockerLoadFailed(s.errorMessage(result.error))
                            }
                        }
                    }
                }

                DockerTab.PROJECTS -> {
                    when (val result = containerRepository.listProjects()) {
                        is DsmResult.Success -> if (seq == reloadSeqByTab[tab]) {
                            projects = result.data
                            if (clearError) errorText = null
                        }
                        is DsmResult.Failure -> if (seq == reloadSeqByTab[tab]) {
                            errorText = s.dockerLoadFailed(s.errorMessage(result.error))
                        }
                    }
                }

                DockerTab.IMAGES -> {
                    when (val result = containerRepository.listImages()) {
                        is DsmResult.Success -> if (seq == reloadSeqByTab[tab]) {
                            images = result.data
                            if (clearError) errorText = null
                        }
                        is DsmResult.Failure -> if (seq == reloadSeqByTab[tab]) {
                            errorText = s.dockerLoadFailed(s.errorMessage(result.error))
                        }
                    }
                }
            }
            if (seq == reloadSeqByTab[tab]) {
                loadedTabs = loadedTabs + tab
            }
        } finally {
            if (seq == reloadSeqByTab[tab]) {
                if (loadingTab == tab) {
                    isLoading = false
                    loadingTab = null
                }
            }
        }
    }

    suspend fun loadLogs(name: String) {
        logTarget = name
        isLoadingLogs = true
        try {
            when (val result = containerRepository.fetchLogs(name)) {
                is DsmResult.Success -> if (logTarget == name) logs = result.data
                is DsmResult.Failure -> if (logTarget == name) {
                    logs = listOf(DockerLogEntry("", "stderr", s.dockerLogFailed(s.errorMessage(result.error))))
                }
            }
        } finally {
            if (logTarget == name) isLoadingLogs = false
        }
    }

    suspend fun loadDetail(name: String) {
        detailTarget = name
        detailText = ""
        isLoadingDetail = true
        try {
            when (val result = containerRepository.fetchContainerDetail(name)) {
                is DsmResult.Success -> if (detailTarget == name) detailText = result.data
                is DsmResult.Failure -> if (detailTarget == name) detailText = s.errorMessage(result.error)
            }
        } finally {
            if (detailTarget == name) isLoadingDetail = false
        }
    }

    fun runBusyAction(
        key: String,
        actionLabel: String,
        displayName: String = key,
        action: suspend () -> DsmResult<Unit>,
    ) {
        if (key in busyKeys) return
        val originTab = activeTab
        scope.launch {
            busyKeys = busyKeys + key
            try {
                when (val res = action()) {
                    is DsmResult.Success -> {
                        errorText = null
                        statusText = s.actionSucceeded(actionLabel, displayName)
                        reload(originTab)
                    }
                    is DsmResult.Failure -> {
                        statusText = null
                        errorText = s.dockerActionFailed(actionLabel, displayName, s.errorMessage(res.error))
                    }
                }
            } finally {
                busyKeys = busyKeys - key
            }
        }
    }

    suspend fun checkImageUpdates(forceRefresh: Boolean) {
        if (isCheckingUpdates) return
        isCheckingUpdates = true
        try {
            val currentImages = if (images.isEmpty()) {
                when (val res = containerRepository.listImages()) {
                    is DsmResult.Success -> {
                        images = res.data
                        loadedTabs = loadedTabs + DockerTab.IMAGES
                        res.data
                    }
                    is DsmResult.Failure -> {
                        errorText = s.dockerLoadFailed(s.errorMessage(res.error))
                        return
                    }
                }
            } else {
                images
            }
            val resultMap = containerRepository.checkImagesForUpdates(
                images = currentImages,
                forceRefresh = forceRefresh,
                includePinned = includePinnedTags,
            )
            imageUpdates = resultMap
            val availableCount = resultMap.values.count { it.state == ImageUpdateState.UPDATE_AVAILABLE }
            val failedEntries = resultMap.values.filter { it.state == ImageUpdateState.CHECK_FAILED }
            if (availableCount > 0) {
                errorText = null
                statusText = s.dockerUpdatesFoundSummary(availableCount)
            } else if (failedEntries.isNotEmpty()) {
                val sampleErr = failedEntries.first().errorMessage.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                statusText = null
                errorText = "${s.dockerCheckUpdates}: ${failedEntries.size} failed$sampleErr"
            } else {
                errorText = null
                statusText = s.dockerAllUpToDate
            }
        } finally {
            isCheckingUpdates = false
        }
    }

    suspend fun loadUpdatePlanSnapshot(): UpdatePlanSnapshot? {
        // Always refresh containers & projects before building an update plan so running state
        // and project membership are never stale. Abort safely if required metadata cannot be loaded.
        val allContainers = when (val res = containerRepository.listContainers()) {
            is DsmResult.Success -> {
                containers = res.data
                loadedTabs = loadedTabs + DockerTab.CONTAINERS
                res.data
            }
            is DsmResult.Failure -> {
                if (DockerTab.CONTAINERS !in loadedTabs) {
                    statusText = null
                    errorText = s.dockerLoadFailed(s.errorMessage(res.error))
                    return null
                }
                containers
            }
        }
        val allProjects = when (val res = containerRepository.listProjects()) {
            is DsmResult.Success -> {
                projects = res.data
                loadedTabs = loadedTabs + DockerTab.PROJECTS
                res.data
            }
            is DsmResult.Failure -> {
                if (DockerTab.PROJECTS !in loadedTabs) {
                    statusText = null
                    errorText = s.dockerLoadFailed(s.errorMessage(res.error))
                    return null
                }
                projects
            }
        }

        // Concurrently fetch missing project YAMLs with bounded parallelism and fail-fast cancellation
        // so Compose-managed containers are never misclassified as standalone containers.
        class ProjectYamlAbortException(val projectName: String, val error: DsmError) : Exception()
        val yamlSemaphore = Semaphore(6)
        val projectYamls = try {
            coroutineScope {
                allProjects.map { project ->
                    async {
                        if (project.content.isNotBlank()) {
                            project to project.content
                        } else {
                            yamlSemaphore.withPermit {
                                when (val detail = containerRepository.getProject(project.id)) {
                                    is DsmResult.Success -> project to detail.data.content
                                    is DsmResult.Failure -> throw ProjectYamlAbortException(project.name, detail.error)
                                }
                            }
                        }
                    }
                }.awaitAll()
            }
        } catch (e: ProjectYamlAbortException) {
            statusText = null
            errorText = s.dockerLoadFailed("Compose [${e.projectName}]: ${s.errorMessage(e.error)}")
            return null
        }
        errorText = null
        return UpdatePlanSnapshot(containers = allContainers, projectYamls = projectYamls)
    }

    fun buildUpdatePlan(
        image: DockerImage,
        tag: String,
        snapshot: UpdatePlanSnapshot,
    ): PendingImageUpdate {
        val targetRef = "${image.repository}:$tag"
        val matchingContainers = snapshot.containers.filter { DockerImageRefUtils.sameImageRef(it.image, targetRef) }

        val affectedProjects = mutableListOf<DockerProject>()
        val allComposeContainerNames = mutableSetOf<String>()
        val allComposeProjectServices = mutableListOf<Pair<String, String>>()
        var skippedHostShell = matchingContainers.any { HostShellSpec.isManagedContainerName(it.name) }

        for ((project, yaml) in snapshot.projectYamls) {
            val explicitNames = DockerImageRefUtils.extractComposeContainerNames(yaml)
            val serviceNames = DockerImageRefUtils.extractComposeServiceNames(yaml)
            allComposeContainerNames.addAll(explicitNames)
            serviceNames.forEach { svc -> allComposeProjectServices.add(project.name to svc) }

            val matchedByContainer = matchingContainers.any { c ->
                val cLower = c.name.lowercase()
                (c.projectId.isNotBlank() && c.projectId == project.id) ||
                    (c.projectName.isNotBlank() && c.projectName.equals(project.name, ignoreCase = true)) ||
                    cLower in explicitNames ||
                    serviceNames.any { svc ->
                        DockerImageRefUtils.matchesComposeDefaultName(c.name, project.name, svc)
                    }
            }
            val composeImages = DockerImageRefUtils.extractComposeImages(yaml)
            val matchedByYaml = composeImages.any { DockerImageRefUtils.sameImageRef(it, targetRef) }
            if (matchedByContainer || matchedByYaml) {
                if (HostShellSpec.isManagedContainerName(project.name) ||
                    explicitNames.any { HostShellSpec.isManagedContainerName(it) }
                ) {
                    skippedHostShell = true
                } else {
                    affectedProjects.add(project)
                }
            }
        }

        val standaloneContainers = matchingContainers.filterNot { c ->
            val cLower = c.name.lowercase()
            HostShellSpec.isManagedContainerName(c.name) ||
                c.projectId.isNotBlank() ||
                c.projectName.isNotBlank() ||
                cLower in allComposeContainerNames ||
                allComposeProjectServices.any { (projName, svc) ->
                    DockerImageRefUtils.matchesComposeDefaultName(c.name, projName, svc)
                }
        }

        val effectiveImage = if (skippedHostShell) image.copy(dsmUpgradable = false) else image
        return PendingImageUpdate(
            image = effectiveImage,
            tag = tag,
            affectedProjects = affectedProjects.filter { it.isRunning },
            affectedContainers = standaloneContainers,
        )
    }

    suspend fun resolveUpdatePlan(image: DockerImage, tag: String): PendingImageUpdate? {
        val snapshot = loadUpdatePlanSnapshot() ?: return null
        return buildUpdatePlan(image, tag, snapshot)
    }

    fun openImageUpdateDialog(image: DockerImage, tag: String) {
        if (isPreparingUpdatePlan || isUpdatingImage || isPullingImage) return
        scope.launch {
            isPreparingUpdatePlan = true
            try {
                pendingImageUpdate = resolveUpdatePlan(image, tag)
            } finally {
                isPreparingUpdatePlan = false
            }
        }
    }

    fun executeImageUpdate(plan: PendingImageUpdate, pruneOld: Boolean) {
        if (isUpdatingImage || isPullingImage) return
        val displayRef = "${plan.image.repository}:${plan.tag}"
        hideUpdateDialog = false
        activeUpdateJob = scope.launch {
            isUpdatingImage = true
            activeUpdateTitle = displayRef
            activeUpdateProgress = DockerUpdateProgress(
                phase = DockerUpdatePhase.PULLING_IMAGE,
                detail = displayRef,
                currentStep = 1,
                totalSteps = 1 + plan.affectedProjects.size + plan.affectedContainers.size + if (pruneOld) 1 else 0,
            )
            try {
                when (
                    val res = containerRepository.updateImageAndRestart(
                        image = plan.image,
                        tag = plan.tag,
                        affectedProjects = plan.affectedProjects,
                        affectedContainers = plan.affectedContainers,
                        pruneOldImages = pruneOld,
                        onProgress = { progress -> activeUpdateProgress = progress },
                    )
                ) {
                    is DsmResult.Success -> {
                        errorText = null
                        statusText = s.dockerUpdateSucceeded(displayRef)
                        imageUpdates = containerRepository.getCachedImageUpdates()
                        reload(DockerTab.IMAGES)
                        if (DockerTab.CONTAINERS in loadedTabs || plan.affectedContainers.isNotEmpty() || plan.affectedProjects.isNotEmpty()) {
                            reload(DockerTab.CONTAINERS)
                        }
                        if (DockerTab.PROJECTS in loadedTabs || plan.affectedProjects.isNotEmpty()) {
                            reload(DockerTab.PROJECTS)
                        }
                    }
                    is DsmResult.Failure -> {
                        val failMsg = s.dockerActionFailed(s.dockerUpdateAction, displayRef, s.errorMessage(res.error))
                        // Dismiss progress dialog and show failure immediately so cancel/reload cannot swallow it.
                        activeUpdateProgress = null
                        hideUpdateDialog = false
                        statusText = null
                        errorText = failMsg
                        reload(DockerTab.IMAGES, clearError = false)
                        if (DockerTab.CONTAINERS in loadedTabs || plan.affectedContainers.isNotEmpty() || plan.affectedProjects.isNotEmpty()) {
                            reload(DockerTab.CONTAINERS, clearError = false)
                        }
                        if (DockerTab.PROJECTS in loadedTabs || plan.affectedProjects.isNotEmpty()) {
                            reload(DockerTab.PROJECTS, clearError = false)
                        }
                    }
                }
            } finally {
                isUpdatingImage = false
                activeUpdateProgress = null
                activeUpdateJob = null
                hideUpdateDialog = false
            }
        }
    }

    fun executeUpdateAll(targets: List<Pair<DockerImage, String>>) {
        if (isUpdatingImage || isPullingImage || targets.isEmpty()) return
        hideUpdateDialog = false
        activeUpdateJob = scope.launch {
            isUpdatingImage = true
            var updatedCount = 0
            var lastError: String? = null
            val recreatedContainerNames = mutableSetOf<String>()
            val pendingProjectsToRebuild = LinkedHashMap<String, DockerProject>()
            try {
                // Phase 1: load a single snapshot of containers + projects + YAMLs (indeterminate progress)
                activeUpdateTitle = s.dockerUpdateAll(targets.size)
                activeUpdateProgress = DockerUpdateProgress(
                    phase = DockerUpdatePhase.PULLING_IMAGE,
                    detail = activeUpdateTitle,
                    currentStep = 0,
                    totalSteps = 0,
                )
                val snapshot = loadUpdatePlanSnapshot() ?: return@launch
                val resolvedPlans = targets.map { (img, tag) -> buildUpdatePlan(img, tag, snapshot) }

                // Phase 2: pull or run DSM native upgrade per image.
                // Any non-native image (including native fallback on ApiUnsupported) registers its
                // running Compose projects dynamically into `pendingProjectsToRebuild` so each
                // shared stack is rebuilt cleanly ONCE in Phase 3 even if another image fails.
                resolvedPlans.forEachIndexed { idx, plan ->
                    val displayRef = "${plan.image.repository}:${plan.tag}"
                    activeUpdateTitle = "${idx + 1}/${resolvedPlans.size} · $displayRef"
                    val uniqueContainers = plan.affectedContainers.filter { it.name !in recreatedContainerNames }
                    val res = containerRepository.updateImageAndRestart(
                        image = plan.image,
                        tag = plan.tag,
                        affectedProjects = plan.affectedProjects,
                        affectedContainers = uniqueContainers,
                        pruneOldImages = false,
                        onProgress = { progress -> activeUpdateProgress = progress },
                        onProjectsNeedRebuild = { projs ->
                            projs.forEach { proj -> pendingProjectsToRebuild[proj.id] = proj }
                        },
                    )
                    when (res) {
                        is DsmResult.Success -> {
                            updatedCount++
                            recreatedContainerNames.addAll(uniqueContainers.map { it.name })
                        }
                        is DsmResult.Failure -> lastError = s.dockerActionFailed(s.dockerUpdateAction, displayRef, s.errorMessage(res.error))
                    }
                }

                // Phase 3: rebuild all dynamically registered Compose projects once via clean_stream -> build_stream
                val projectsList = pendingProjectsToRebuild.values.toList()
                projectsList.forEachIndexed { idx, project ->
                    activeUpdateTitle = "${idx + 1}/${projectsList.size} · ${project.name}"
                    activeUpdateProgress = DockerUpdateProgress(
                        phase = DockerUpdatePhase.REBUILDING_PROJECTS,
                        detail = project.name,
                        currentStep = idx + 1,
                        totalSteps = projectsList.size,
                    )
                    val rebuildRes = containerRepository.rebuildProjectCleanly(project.id, project.name)
                    if (rebuildRes is DsmResult.Failure) {
                        lastError = s.dockerActionFailed(s.dockerUpdateAction, project.name, s.errorMessage(rebuildRes.error))
                    }
                }

                // Phase 4: optionally prune replaced dangling images after all rebuilds complete
                if (pruneOldAfterUpdate && updatedCount > 0) {
                    activeUpdateTitle = s.dockerUpdatePhasePruning
                    activeUpdateProgress = DockerUpdateProgress(
                        phase = DockerUpdatePhase.PRUNING_IMAGES,
                        detail = "",
                        currentStep = 1,
                        totalSteps = 1,
                    )
                    try {
                        containerRepository.pruneImages()
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                    }
                }

                imageUpdates = containerRepository.getCachedImageUpdates()
                reload(DockerTab.IMAGES)
                reload(DockerTab.CONTAINERS)
                if (DockerTab.PROJECTS in loadedTabs || projectsList.isNotEmpty()) {
                    reload(DockerTab.PROJECTS)
                }
                if (lastError != null) {
                    errorText = lastError
                    statusText = if (updatedCount > 0) s.dockerUpdateSucceeded("$updatedCount/${targets.size}") else null
                } else {
                    errorText = null
                    statusText = s.dockerUpdateSucceeded("$updatedCount/${targets.size}")
                }
            } finally {
                isUpdatingImage = false
                activeUpdateProgress = null
                activeUpdateJob = null
                hideUpdateDialog = false
            }
        }
    }

    OnGlobalRefresh {
        reload(activeTab)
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

    val updatableImageTargets = remember(images, imageUpdates) {
        buildList {
            images.forEach { img ->
                val validTags = img.tags.filter { it.isNotBlank() && it != "<none>" }
                validTags.forEach { tag ->
                    val key = DockerImageRefUtils.imageKey(img.repository, tag)
                    val isUpdatable = img.dsmUpgradable || imageUpdates[key]?.state == ImageUpdateState.UPDATE_AVAILABLE
                    if (isUpdatable) add(img to tag)
                }
            }
        }
    }

    val filteredImages = remember(images, searchQuery, imageUpdates) {
        val q = searchQuery.trim().lowercase()
        val matched = if (q.isEmpty()) images else images.filter {
            it.repository.lowercase().contains(q) || it.tags.any { t -> t.lowercase().contains(q) }
        }
        matched.sortedWith(
            compareByDescending<DockerImage> { img ->
                img.dsmUpgradable || img.tags.any { t ->
                    t.isNotBlank() && t != "<none>" &&
                        imageUpdates[DockerImageRefUtils.imageKey(img.repository, t)]?.state == ImageUpdateState.UPDATE_AVAILABLE
                }
            }.thenBy { it.repository.lowercase() },
        )
    }

    val subtitle = when (activeTab) {
        DockerTab.CONTAINERS -> s.dockerSubtitle(containers.count { it.isRunning }, containers.size)
        DockerTab.PROJECTS -> "${projects.count { it.isRunning }} / ${projects.size} ${s.dockerTabProjects}"
        DockerTab.IMAGES -> "${images.size} ${s.dockerTabImages}"
    }

    DsmgrOpsScaffold(
        title = s.dockerTitle,
        subtitle = subtitle,
        modifier = modifier,
        actions = {
            if (activeTab == DockerTab.PROJECTS) {
                Surface(
                    onClick = { showCreateProjectDialog = true },
                    enabled = !isCreatingProject,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isCreatingProject) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        } else {
                            Icon(
                                imageVector = DsmgrIcons.Add,
                                contentDescription = s.dockerProjectCreate,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            } else if (activeTab == DockerTab.IMAGES) {
                Surface(
                    onClick = { showPullImageDialog = true },
                    enabled = !isPullingImage && !isUpdatingImage,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isPullingImage) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        } else {
                            Icon(
                                imageVector = DsmgrIcons.Download,
                                contentDescription = s.dockerImagePull,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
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
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 3-tab segmented switcher: Containers | Compose | Images
        val pagerState = rememberPagerState(
            initialPage = activeTab.ordinal,
            pageCount = { DockerTab.entries.size },
        )
        BindPagerTabSync(
            pagerState = pagerState,
            selectedPage = activeTab.ordinal,
            onPageSelected = { page ->
                val tab = DockerTab.entries.getOrNull(page) ?: return@BindPagerTabSync
                if (activeTabName != tab.name) activeTabName = tab.name
            },
        )

        DsmgrSegmentedControl(
            options = DockerTab.entries,
            selected = DockerTab.entries.getOrElse(pagerState.currentPage) { activeTab },
            onSelect = { activeTabName = it.name },
            label = { tab ->
                when (tab) {
                    DockerTab.CONTAINERS -> s.dockerTabContainers
                    DockerTab.PROJECTS -> s.dockerTabProjects
                    DockerTab.IMAGES -> s.dockerTabImages
                }
            },
        )

        // Search input with clear button
        DsmgrSearchField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = s.dockerSearchPlaceholder,
        )

        if (isUpdatingImage && hideUpdateDialog) {
            DsmgrBanner(
                text = "${s.dockerUpdateProgressTitle}: $activeUpdateTitle",
                isError = false,
                actionLabel = s.dockerUpdateProgressTitle,
                onAction = { hideUpdateDialog = false },
            )
        } else if (isPullingImage) {
            DsmgrBanner(
                text = s.dockerUpdatePhasePulling(activePullSpec),
                isError = false,
                actionLabel = s.commonCancel,
                onAction = { activePullJob?.cancel() },
            )
        } else if (isPreparingUpdatePlan) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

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
            val pageTab = DockerTab.entries[page]
            val hasPageData = when (pageTab) {
                DockerTab.CONTAINERS -> containers.isNotEmpty()
                DockerTab.PROJECTS -> projects.isNotEmpty()
                DockerTab.IMAGES -> images.isNotEmpty()
            }
            DsmgrPullToRefreshBox(
                isRefreshing = isLoading && loadingTab == pageTab && hasPageData && pagerState.currentPage == page,
                onRefresh = { scope.launch { reload(pageTab) } },
                modifier = Modifier.fillMaxSize(),
            ) {
            when (pageTab) {
                DockerTab.CONTAINERS -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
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
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when {
                                (loadingTab == DockerTab.CONTAINERS || DockerTab.CONTAINERS !in loadedTabs) && containers.isEmpty() -> {
                                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                                }

                                filteredContainers.isEmpty() -> {
                                    DsmgrEmptyState(text = s.dockerEmpty)
                                }

                                else -> {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(bottom = bottomDockPadding),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                itemsIndexed(filteredContainers, key = { idx, it -> "${it.name}_$idx" }) { _, container ->
                                    val containerParsed = DockerImageRefUtils.parse(container.image)
                                    val containerUpdateAvailable = containerParsed?.let { parsed ->
                                        imageUpdates[parsed.canonicalKey]?.state == ImageUpdateState.UPDATE_AVAILABLE ||
                                            images.any { img ->
                                                img.dsmUpgradable && img.tags.any { t ->
                                                    DockerImageRefUtils.imageKey(img.repository, t) == parsed.canonicalKey
                                                }
                                            }
                                    } ?: false
                                    ContainerCard(
                                        container = container,
                                        s = s,
                                        isBusy = container.name in busyKeys,
                                        hasImageUpdate = containerUpdateAvailable,
                                        onUpdateImage = if (containerUpdateAvailable) {
                                            val parsed = containerParsed!!
                                            {
                                                val matchedImg = images.firstOrNull { img ->
                                                    img.tags.any { t ->
                                                        DockerImageRefUtils.imageKey(img.repository, t) == parsed.canonicalKey
                                                    }
                                                } ?: DockerImage(
                                                    id = "",
                                                    repository = parsed.rawRepositoryWithoutTag,
                                                    tags = listOf(parsed.tag),
                                                )
                                                openImageUpdateDialog(matchedImg, parsed.tag)
                                            }
                                        } else {
                                            null
                                        },
                                        onStart = { runBusyAction(container.name, s.dockerActionStart) { containerRepository.start(container.name) } },
                                        onStop = { runBusyAction(container.name, s.dockerActionStop) { containerRepository.stop(container.name) } },
                                        onForceStop = {
                                            pendingConfirm = PendingConfirm(
                                                title = s.dockerActionForceStop,
                                                message = "${s.dockerActionForceStop}: ${container.name}",
                                                confirmLabel = s.dockerActionForceStop,
                                            ) {
                                                runBusyAction(container.name, s.dockerActionForceStop) {
                                                    containerRepository.forceStop(container.name)
                                                }
                                            }
                                        },
                                        onRestart = { runBusyAction(container.name, s.dockerActionRestart) { containerRepository.restart(container.name) } },
                                        onOpenTerminal = { terminalEntryTarget = container.name },
                                        onAskAi = onAskAi?.let { ask ->
                                            {
                                                val status = if (container.isRunning) s.commonRunning else s.commonStopped
                                                ask(s.dockerAskAiContainerPrompt(container.name, container.image, status))
                                            }
                                        },
                                        onViewLogs = { scope.launch { loadLogs(container.name) } },
                                        onViewDetail = { scope.launch { loadDetail(container.name) } },
                                        onDelete = {
                                            pendingConfirm = PendingConfirm(
                                                title = s.dockerActionDelete,
                                                message = s.dockerDeleteConfirm(container.name),
                                                confirmLabel = s.dockerActionDelete,
                                            ) {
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
                    }
                }

                DockerTab.PROJECTS -> {
                    when {
                        (loadingTab == DockerTab.PROJECTS || DockerTab.PROJECTS !in loadedTabs) && projects.isEmpty() -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }

                        filteredProjects.isEmpty() -> {
                            DsmgrEmptyState(text = s.dockerProjectsEmpty)
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = bottomDockPadding),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                itemsIndexed(filteredProjects, key = { idx, it -> "${it.id}_$idx" }) { _, project ->
                                    val projectUpdatableTarget = remember(project, images, containers, imageUpdates) {
                                        val refs = DockerImageRefUtils.extractComposeImages(project.content) +
                                            containers.filter { c ->
                                                (c.projectId.isNotBlank() && c.projectId == project.id) ||
                                                    (c.projectName.isNotBlank() && c.projectName.equals(project.name, ignoreCase = true))
                                            }.map { it.image }
                                        refs.firstNotNullOfOrNull { ref ->
                                            val parsed = DockerImageRefUtils.parse(ref) ?: return@firstNotNullOfOrNull null
                                            val updatable = imageUpdates[parsed.canonicalKey]?.state == ImageUpdateState.UPDATE_AVAILABLE ||
                                                images.any { img ->
                                                    img.dsmUpgradable && img.tags.any { t ->
                                                        DockerImageRefUtils.imageKey(img.repository, t) == parsed.canonicalKey
                                                    }
                                                }
                                            if (!updatable) return@firstNotNullOfOrNull null
                                            val img = images.firstOrNull { i ->
                                                i.tags.any { t -> DockerImageRefUtils.imageKey(i.repository, t) == parsed.canonicalKey }
                                            } ?: DockerImage(
                                                id = "",
                                                repository = parsed.rawRepositoryWithoutTag,
                                                tags = listOf(parsed.tag),
                                            )
                                            img to parsed.tag
                                        }
                                    }
                                    ComposeProjectCard(
                                        project = project,
                                        s = s,
                                        isBusy = project.id in busyKeys,
                                        hasImageUpdate = projectUpdatableTarget != null,
                                        onUpdateImage = projectUpdatableTarget?.let { (img, tag) ->
                                            { openImageUpdateDialog(img, tag) }
                                        },
                                        onStart = { runBusyAction(project.id, s.dockerActionStart, project.name) { containerRepository.startProject(project.id) } },
                                        onStop = { runBusyAction(project.id, s.dockerActionStop, project.name) { containerRepository.stopProject(project.id) } },
                                        onRestart = { runBusyAction(project.id, s.dockerActionRestart, project.name) { containerRepository.restartProject(project.id) } },
                                        onBuild = { runBusyAction(project.id, s.dockerProjectBuildStart, project.name) { containerRepository.buildProject(project.id) } },
                                        onClean = {
                                            pendingConfirm = PendingConfirm(
                                                title = s.dockerProjectClean,
                                                message = "${s.dockerProjectClean}: ${project.name}",
                                                confirmLabel = s.dockerProjectClean,
                                            ) {
                                                runBusyAction(project.id, s.dockerProjectClean, project.name) {
                                                    containerRepository.cleanProject(project.id)
                                                }
                                            }
                                        },
                                        onEditYaml = {
                                            val seq = ++yamlLoadSeq
                                            editingProject = project
                                            editingYaml = project.content
                                            yamlLoadError = null
                                            yamlSaveError = null
                                            isSavingYaml = false
                                            isLoadingYaml = true
                                            scope.launch {
                                                try {
                                                    when (val res = containerRepository.getProject(project.id)) {
                                                        is DsmResult.Success -> if (seq == yamlLoadSeq && editingProject?.id == project.id) {
                                                            editingYaml = res.data.content
                                                            yamlLoadError = null
                                                        }
                                                        is DsmResult.Failure -> if (seq == yamlLoadSeq && editingProject?.id == project.id) {
                                                            yamlLoadError = s.errorMessage(res.error)
                                                        }
                                                    }
                                                } finally {
                                                    if (seq == yamlLoadSeq && editingProject?.id == project.id) {
                                                        isLoadingYaml = false
                                                    }
                                                }
                                            }
                                        },
                                        onDelete = {
                                            pendingConfirm = PendingConfirm(
                                                title = s.dockerActionDelete,
                                                message = s.dockerDeleteConfirm(project.name),
                                                confirmLabel = s.dockerActionDelete,
                                            ) {
                                                runBusyAction(project.id, s.dockerActionDelete, project.name) {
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
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChip(
                                selected = isCheckingUpdates,
                                enabled = !isCheckingUpdates && !isUpdatingImage,
                                onClick = { scope.launch { checkImageUpdates(forceRefresh = true) } },
                                label = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (isCheckingUpdates) {
                                            CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp)
                                        }
                                        Text(if (isCheckingUpdates) s.dockerCheckingUpdates else s.dockerCheckUpdates)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                            )
                            FilterChip(
                                selected = includePinnedTags,
                                enabled = !isCheckingUpdates && !isUpdatingImage,
                                onClick = { includePinnedTags = !includePinnedTags },
                                label = { Text(s.dockerIncludePinnedTags) },
                                shape = RoundedCornerShape(12.dp),
                            )
                            if (updatableImageTargets.size >= 2) {
                                FilterChip(
                                    selected = true,
                                    enabled = !isUpdatingImage && !isCheckingUpdates,
                                    onClick = {
                                        pendingConfirm = PendingConfirm(
                                            title = s.dockerUpdateAll(updatableImageTargets.size),
                                            message = updatableImageTargets.joinToString("\n") { (img, tag) -> "• ${img.repository}:$tag" },
                                            confirmLabel = s.dockerUpdateStart,
                                            isDestructive = false,
                                        ) {
                                            executeUpdateAll(updatableImageTargets)
                                        }
                                    },
                                    label = { Text(s.dockerUpdateAll(updatableImageTargets.size)) },
                                    shape = RoundedCornerShape(12.dp),
                                )
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when {
                                (loadingTab == DockerTab.IMAGES || DockerTab.IMAGES !in loadedTabs) && images.isEmpty() -> {
                                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                                }

                                filteredImages.isEmpty() -> {
                                    DsmgrEmptyState(text = s.dockerImagesEmpty)
                                }

                                else -> {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(bottom = bottomDockPadding),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        itemsIndexed(filteredImages, key = { idx, it -> "${it.repository}:${it.tags.joinToString(",")}:${it.id}_$idx" }) { _, image ->
                                            val validTags = image.tags.filter { it.isNotBlank() && it != "<none>" }
                                            val firstTag = validTags.firstOrNull()
                                            val updatableTag = validTags.firstOrNull { t ->
                                                imageUpdates[DockerImageRefUtils.imageKey(image.repository, t)]?.state == ImageUpdateState.UPDATE_AVAILABLE
                                            } ?: firstTag?.takeIf { image.dsmUpgradable }
                                            val busyKey = if (firstTag != null) "${image.repository}:$firstTag" else image.id.ifBlank { image.repository }
                                            val hasUpdate = updatableTag != null
                                            DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(16.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                ) {
                                                    Column(
                                                        modifier = Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        ) {
                                                            Text(
                                                                text = image.repository,
                                                                style = MaterialTheme.typography.titleSmall,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.weight(1f, fill = false),
                                                            )
                                                            if (hasUpdate) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(6.dp),
                                                                    color = palette.statusWarning.copy(alpha = palette.accentBadgeAlpha + 0.04f),
                                                                ) {
                                                                    Text(
                                                                        text = s.dockerUpdateAvailableBadge,
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = palette.statusWarning,
                                                                        maxLines = 1,
                                                                        softWrap = false,
                                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        Text(
                                                            text = "${image.tags.joinToString(", ").ifBlank { "<none>" }}  ·  ${formatImageSize(image.sizeBytes)}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                    if (busyKey in busyKeys) {
                                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                                    } else {
                                                        if (updatableTag != null && image.repository != "<none>" && hasUpdate) {
                                                            Surface(
                                                                onClick = { openImageUpdateDialog(image, updatableTag) },
                                                                enabled = !isUpdatingImage && !isPreparingUpdatePlan,
                                                                shape = RoundedCornerShape(10.dp),
                                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                            ) {
                                                                Text(
                                                                    text = s.dockerUpdateAction,
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                    maxLines = 1,
                                                                    softWrap = false,
                                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                                )
                                                            }
                                                        }
                                                        if (firstTag != null || image.id.isNotBlank()) {
                                                            val deleteRepo = image.repository.takeIf { it.isNotBlank() && it != "<none>" } ?: image.id
                                                            val deleteTag = firstTag ?: ""
                                                            IconButton(
                                                                onClick = {
                                                                    pendingConfirm = PendingConfirm(
                                                                        title = s.dockerActionDelete,
                                                                        message = s.dockerDeleteConfirm(busyKey),
                                                                        confirmLabel = s.dockerActionDelete,
                                                                    ) {
                                                                        runBusyAction(busyKey, s.dockerActionDelete) {
                                                                            containerRepository.deleteImage(deleteRepo, deleteTag)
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
            }
            }
        }
    }
    }

    // Logs dialog
    logTarget?.let { target ->
        val logsScrollState = rememberScrollState()
        LaunchedEffect(logs, isLoadingLogs) {
            if (!isLoadingLogs && logs.isNotEmpty()) {
                logsScrollState.scrollTo(logsScrollState.maxValue)
            }
        }
        val fullLogsText = remember(logs) {
            logs.joinToString("\n") { "${it.timestamp} ${it.message}".trim() }
        }
        AlertDialog(
            onDismissRequest = { logTarget = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = s.dockerLogsTitle(target),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (fullLogsText.isNotBlank() && !isLoadingLogs) {
                        DsmgrCopyIconButton(
                            textToCopy = fullLogsText,
                            contentDescription = s.commonCopy,
                        )
                    }
                }
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 380.dp)
                        .verticalScroll(logsScrollState),
                ) {
                    if (isLoadingLogs) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else if (logs.isEmpty()) {
                        Text(s.dockerNoLogs, style = MaterialTheme.typography.bodySmall)
                    } else {
                        SelectionContainer {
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
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isLoadingLogs,
                    onClick = { scope.launch { loadLogs(target) } },
                ) {
                    Text(s.dockerRefreshLogs)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (onAskAi != null && !isLoadingLogs) {
                        TextButton(
                            onClick = {
                                val snippet = logs.takeLast(30).joinToString("\n") { "[${it.timestamp}] ${it.message}" }.take(2400)
                                logTarget = null
                                onAskAi(s.dockerAskAiLogsPrompt(target, snippet))
                            },
                        ) {
                            Text(s.dockerAskAi)
                        }
                    }
                    TextButton(onClick = { logTarget = null }) {
                        Text(s.commonClose)
                    }
                }
            },
        )
    }

    // Container Detail dialog
    detailTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { detailTarget = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = s.dockerDetailTitle(target),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (detailText.isNotBlank() && !isLoadingDetail) {
                        DsmgrCopyIconButton(
                            textToCopy = detailText,
                            contentDescription = s.commonCopy,
                        )
                    }
                }
            },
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
                        SelectionContainer {
                            Text(
                                text = detailText,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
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

    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val yamlTransformation = remember(isDarkSurface) { YamlVisualTransformation(darkTheme = isDarkSurface) }

    // Edit Compose YAML dialog
    editingProject?.let { project ->
        AlertDialog(
            onDismissRequest = { if (!isSavingYaml) editingProject = null },
            title = { Text("${s.dockerProjectEditYaml} · ${project.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (yamlLoadError ?: yamlSaveError)?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (isLoadingYaml) {
                        Box(modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        OutlinedTextField(
                            value = editingYaml,
                            onValueChange = {
                                editingYaml = it
                                if (yamlSaveError != null) yamlSaveError = null
                            },
                            enabled = !isSavingYaml && yamlLoadError == null,
                            label = { Text(s.dockerProjectYamlLabel) },
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            visualTransformation = yamlTransformation,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp, max = 360.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isLoadingYaml && !isSavingYaml && yamlLoadError == null && editingYaml.isNotBlank(),
                    onClick = {
                        val content = editingYaml
                        yamlSaveError = null
                        scope.launch {
                            isSavingYaml = true
                            try {
                                when (val res = containerRepository.updateProject(project.id, content)) {
                                    is DsmResult.Success -> {
                                        editingProject = null
                                        reload(DockerTab.PROJECTS)
                                    }
                                    is DsmResult.Failure -> {
                                        yamlSaveError = s.dockerActionFailed(
                                            s.dockerProjectEditYaml,
                                            project.name,
                                            s.errorMessage(res.error),
                                        )
                                    }
                                }
                            } finally {
                                isSavingYaml = false
                            }
                        }
                    },
                ) {
                    Text(if (isSavingYaml) s.commonSaving else s.commonConfirm)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSavingYaml,
                    onClick = { editingProject = null },
                ) {
                    Text(s.commonCancel)
                }
            },
        )
    }

    // Create Compose Project dialog
    if (showCreateProjectDialog) {
        var newName by remember { mutableStateOf("") }
        var newPath by remember { mutableStateOf("/docker/") }
        var createError by remember { mutableStateOf<String?>(null) }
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
            onDismissRequest = { if (!isCreatingProject) showCreateProjectDialog = false },
            title = { Text(s.dockerProjectCreate) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    createError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        enabled = !isCreatingProject,
                        label = { Text(s.dockerProjectNameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newPath,
                        onValueChange = { newPath = it },
                        enabled = !isCreatingProject,
                        label = { Text(s.dockerProjectPathLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newYaml,
                        onValueChange = { newYaml = it },
                        enabled = !isCreatingProject,
                        label = { Text(s.dockerProjectYamlLabel) },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        visualTransformation = yamlTransformation,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 280.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isCreatingProject && newName.isNotBlank() && newPath.isNotBlank() && newYaml.isNotBlank(),
                    onClick = {
                        val trimmedName = newName.trim()
                        val trimmedPath = newPath.trim()
                        createError = null
                        scope.launch {
                            isCreatingProject = true
                            try {
                                when (val res = containerRepository.createProject(trimmedName, trimmedPath, newYaml)) {
                                    is DsmResult.Success -> {
                                        showCreateProjectDialog = false
                                        reload(DockerTab.PROJECTS)
                                    }
                                    is DsmResult.Failure -> {
                                        createError = s.dockerActionFailed(s.dockerProjectCreate, trimmedName, s.errorMessage(res.error))
                                    }
                                }
                            } finally {
                                isCreatingProject = false
                            }
                        }
                    },
                ) {
                    Text(if (isCreatingProject) s.commonSaving else s.commonAdd)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isCreatingProject,
                    onClick = { showCreateProjectDialog = false },
                ) {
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
                    enabled = !isPullingImage && !isUpdatingImage && imageSpec.isNotBlank(),
                    onClick = {
                        val trimmed = imageSpec.trim()
                        showPullImageDialog = false
                        activePullSpec = trimmed
                        activePullJob = scope.launch {
                            isPullingImage = true
                            errorText = null
                            statusText = null
                            try {
                                when (val res = containerRepository.pullImageAndWait(trimmed, "")) {
                                    is DsmResult.Success -> {
                                        statusText = s.actionSucceeded(s.dockerImagePull, trimmed)
                                        reload(DockerTab.IMAGES)
                                    }
                                    is DsmResult.Failure -> {
                                        statusText = null
                                        errorText = s.dockerActionFailed(s.dockerImagePull, trimmed, s.errorMessage(res.error))
                                    }
                                }
                            } finally {
                                isPullingImage = false
                                activePullJob = null
                                activePullSpec = ""
                            }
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

    // One-click image update & auto-recreate confirmation dialog
    pendingImageUpdate?.let { plan ->
        val displayRef = "${plan.image.repository}:${plan.tag}"
        AlertDialog(
            onDismissRequest = { pendingImageUpdate = null },
            title = { Text(s.dockerUpdateDialogTitle) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = displayRef,
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (plan.affectedProjects.isEmpty() && plan.affectedContainers.isEmpty()) {
                        Text(
                            text = s.dockerUpdateNoAffected,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        if (plan.affectedProjects.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = s.dockerUpdateAffectedProjects,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                plan.affectedProjects.forEach { proj ->
                                    Text(
                                        text = "• ${proj.name} (${proj.status})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (plan.affectedContainers.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = s.dockerUpdateAffectedContainers,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                plan.affectedContainers.forEach { c ->
                                    val st = if (c.isRunning) s.commonRunning else s.commonStopped
                                    Text(
                                        text = "• ${c.name} ($st)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = pruneOldAfterUpdate,
                            onCheckedChange = { pruneOldAfterUpdate = it },
                        )
                        Text(
                            text = s.dockerUpdatePruneOld,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingImageUpdate = null
                        executeImageUpdate(plan, pruneOldAfterUpdate)
                    },
                ) {
                    Text(s.dockerUpdateStart)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImageUpdate = null }) {
                    Text(s.commonCancel)
                }
            },
        )
    }

    // Live image update progress dialog (cancellable while pulling; hideable once recreating)
    activeUpdateProgress?.takeIf { !hideUpdateDialog }?.let { progress ->
        val phaseText = when (progress.phase) {
            DockerUpdatePhase.PULLING_IMAGE -> {
                val base = s.dockerUpdatePhasePulling(progress.detail)
                if (progress.downloadedBytes > 0L) "$base (${formatImageSize(progress.downloadedBytes)})" else base
            }
            DockerUpdatePhase.UPGRADING_NATIVE -> {
                val base = s.dockerUpdatePhaseUpgrading(progress.detail)
                if (progress.downloadedBytes > 0L) "$base (${formatImageSize(progress.downloadedBytes)})" else base
            }
            DockerUpdatePhase.REBUILDING_PROJECTS -> s.dockerUpdatePhaseRebuilding(progress.detail)
            DockerUpdatePhase.RECREATING_CONTAINERS -> s.dockerUpdatePhaseRecreating(progress.detail)
            DockerUpdatePhase.PRUNING_IMAGES -> s.dockerUpdatePhasePruning
            DockerUpdatePhase.COMPLETED -> s.dockerUpdateSucceeded(progress.detail)
        }
        // Only PULLING_IMAGE is safe to cancel client-side; UPGRADING_NATIVE runs container
        // recreation on DSM's backend where cancelling polling would prematurely release our lock.
        val canSafelyCancel = progress.phase == DockerUpdatePhase.PULLING_IMAGE
        AlertDialog(
            onDismissRequest = { hideUpdateDialog = true },
            title = { Text(s.dockerUpdateProgressTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (activeUpdateTitle.isNotBlank()) {
                        Text(
                            text = activeUpdateTitle,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = phaseText,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (progress.totalSteps > 0) {
                        LinearProgressIndicator(
                            progress = { (progress.currentStep.toFloat() / progress.totalSteps.toFloat()).coerceIn(0.08f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { hideUpdateDialog = true }) {
                    Text(s.commonClose)
                }
            },
            dismissButton = if (canSafelyCancel) {
                {
                    TextButton(
                        onClick = {
                            activeUpdateJob?.cancel()
                            hideUpdateDialog = false
                        },
                    ) {
                        Text(s.commonCancel, color = MaterialTheme.colorScheme.error)
                    }
                }
            } else {
                null
            },
        )
    }

    // Confirmation dialog (delete, force stop, clean, batch update)
    pendingConfirm?.let { req ->
        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            title = { Text(req.title) },
            text = { Text(req.message) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingConfirm = null
                        scope.launch { req.onConfirm() }
                    },
                ) {
                    Text(
                        text = req.confirmLabel,
                        color = if (req.isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirm = null }) {
                    Text(s.commonCancel)
                }
            },
        )
    }

    terminalEntryTarget?.let { targetName ->
        ContainerTerminalEntryDialog(
            containerName = targetName,
            initialCommand = lastTerminalCommand,
            s = s,
            onDismiss = { terminalEntryTarget = null },
            onConnect = { cmd ->
                lastTerminalCommand = cmd.orEmpty()
                terminalEntryTarget = null
                activeTerminal = targetName to cmd
            },
        )
    }

    activeTerminal?.let { (targetName, entryCmd) ->
        FullScreenOverlay {
            ContainerTerminalOverlay(
                containerName = targetName,
                entryCommand = entryCmd,
                containerRepository = containerRepository,
                s = s,
                isHostShell = false,
                onAskAi = onAskAi?.let { ask ->
                    { prompt ->
                        activeTerminal = null
                        ask(prompt)
                    }
                },
                onDismiss = { activeTerminal = null },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContainerCard(
    container: DockerContainer,
    s: DsmgrStrings,
    isBusy: Boolean,
    hasImageUpdate: Boolean = false,
    onUpdateImage: (() -> Unit)? = null,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onForceStop: () -> Unit,
    onRestart: () -> Unit,
    onOpenTerminal: () -> Unit,
    onAskAi: (() -> Unit)? = null,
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
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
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
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (HostShellSpec.isManagedContainerName(container.name)) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = palette.accentTeal.copy(alpha = palette.accentBadgeAlpha + 0.02f),
                            ) {
                                Text(
                                    text = s.hostShellManagedBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.accentTeal,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                        if (hasImageUpdate && onUpdateImage != null) {
                            Surface(
                                onClick = onUpdateImage,
                                shape = RoundedCornerShape(6.dp),
                                color = palette.statusWarning.copy(alpha = palette.accentBadgeAlpha + 0.04f),
                            ) {
                                Text(
                                    text = s.dockerUpdateAvailableBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.statusWarning,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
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
                val memText = when {
                    container.memoryBytes >= 1024L * 1024L * 1024L -> {
                        val gbTenths = (container.memoryBytes * 10L) / (1024L * 1024L * 1024L)
                        "${gbTenths / 10}.${gbTenths % 10} GB"
                    }
                    container.memoryBytes >= 1024L * 1024L -> "${container.memoryBytes / (1024L * 1024L)} MB"
                    container.memoryBytes >= 1024L -> "${container.memoryBytes / 1024L} KB"
                    else -> "0 MB"
                }
                val cpuTenths = (container.cpuPercent.coerceAtLeast(0.0) * 10.0 + 0.5).toInt()
                val cpuText = "${cpuTenths / 10}.${cpuTenths % 10}%"
                Text(
                    text = "CPU $cpuText  ·  RAM $memText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (container.isRunning && !isBusy) {
                    Surface(
                        onClick = onOpenTerminal,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = DsmgrIcons.Terminal,
                                contentDescription = s.dockerOpenTerminal,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = s.dockerOpenTerminal,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        var menuExpanded by remember { mutableStateOf(false) }
                        if (container.isRunning) {
                            IconButton(onClick = onStop) {
                                Icon(DsmgrIcons.Stop, contentDescription = s.dockerActionStop)
                            }
                            IconButton(onClick = onRestart) {
                                Icon(DsmgrIcons.Refresh, contentDescription = s.dockerActionRestart)
                            }
                        } else {
                            IconButton(onClick = onStart) {
                                Icon(DsmgrIcons.Play, contentDescription = s.dockerActionStart)
                            }
                        }
                        IconButton(onClick = onViewLogs) {
                            Icon(DsmgrIcons.File, contentDescription = s.dockerViewLogs)
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(DsmgrIcons.MoreVert, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                if (container.isRunning) {
                                    DropdownMenuItem(
                                        text = { Text(s.dockerOpenTerminal) },
                                        leadingIcon = { Icon(DsmgrIcons.Terminal, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onOpenTerminal()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(s.dockerActionForceStop) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = DsmgrIcons.Bolt,
                                                contentDescription = null,
                                                tint = palette.statusWarning,
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onForceStop()
                                        },
                                    )
                                }
                                if (hasImageUpdate && onUpdateImage != null) {
                                    DropdownMenuItem(
                                        text = { Text(s.dockerUpdateAction) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = DsmgrIcons.Download,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onUpdateImage()
                                        },
                                    )
                                }
                                if (onAskAi != null) {
                                    DropdownMenuItem(
                                        text = { Text(s.dockerAskAi) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = DsmgrIcons.Bolt,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onAskAi()
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(s.dockerDetailTitle(container.name)) },
                                    leadingIcon = { Icon(DsmgrIcons.Info, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        onViewDetail()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(s.dockerActionDelete, color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = DsmgrIcons.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onDelete()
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComposeProjectCard(
    project: DockerProject,
    s: DsmgrStrings,
    isBusy: Boolean,
    hasImageUpdate: Boolean = false,
    onUpdateImage: (() -> Unit)? = null,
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
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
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
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (hasImageUpdate && onUpdateImage != null) {
                            Surface(
                                onClick = onUpdateImage,
                                shape = RoundedCornerShape(6.dp),
                                color = palette.statusWarning.copy(alpha = palette.accentBadgeAlpha + 0.04f),
                            ) {
                                Text(
                                    text = s.dockerUpdateAvailableBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.statusWarning,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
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
