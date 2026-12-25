package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.ContainerManagerApi
import com.iky.dsmgr.core.api.ContainerTerminalSession
import com.iky.dsmgr.core.api.DockerImageRefUtils
import com.iky.dsmgr.core.api.OciRegistryClient
import com.iky.dsmgr.core.api.SynologyContainerTerminalSession
import com.iky.dsmgr.core.model.CreateContainerRequest
import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DockerTaskProgress
import com.iky.dsmgr.core.model.DockerUpdatePhase
import com.iky.dsmgr.core.model.DockerUpdateProgress
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.ImageUpdateInfo
import com.iky.dsmgr.core.model.ImageUpdateState
import com.iky.dsmgr.core.model.SslPolicy
import com.iky.dsmgr.core.network.createPlatformHttpClient
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile

interface ContainerRepository {
    suspend fun listContainers(): DsmResult<List<DockerContainer>>
    suspend fun start(name: String): DsmResult<Unit>
    suspend fun stop(name: String): DsmResult<Unit>
    suspend fun restart(name: String): DsmResult<Unit>
    suspend fun forceStop(name: String): DsmResult<Unit>
    suspend fun deleteContainer(name: String): DsmResult<Unit>
    suspend fun createContainer(request: CreateContainerRequest): DsmResult<Unit> =
        DsmResult.Failure(DsmError.ApiUnsupported("SYNO.Docker.Container"))
    suspend fun fetchContainerDetail(name: String): DsmResult<String>
    suspend fun fetchLogs(name: String, limit: Int = 100): DsmResult<List<DockerLogEntry>>

    fun openTerminal(
        containerName: String,
        command: String?,
        scope: CoroutineScope,
    ): ContainerTerminalSession? = null

    suspend fun listProjects(): DsmResult<List<DockerProject>>
    suspend fun getProject(id: String): DsmResult<DockerProject>
    suspend fun createProject(name: String, sharePath: String, content: String): DsmResult<Unit>
    suspend fun updateProject(id: String, content: String): DsmResult<Unit>
    suspend fun startProject(id: String): DsmResult<Unit>
    suspend fun stopProject(id: String): DsmResult<Unit>
    suspend fun restartProject(id: String): DsmResult<Unit>
    suspend fun buildProject(id: String): DsmResult<Unit>
    suspend fun cleanProject(id: String): DsmResult<Unit>
    suspend fun rebuildProjectCleanly(id: String, name: String = id): DsmResult<Unit> =
        DsmResult.Failure(DsmError.ApiUnsupported("SYNO.Docker.Project"))
    suspend fun deleteProject(id: String): DsmResult<Unit>

    suspend fun listImages(): DsmResult<List<DockerImage>>
    suspend fun deleteImage(repository: String, tag: String): DsmResult<Unit>
    suspend fun pullImage(repository: String, tag: String): DsmResult<Unit>
    suspend fun pullImageAndWait(
        repository: String,
        tag: String,
        allowHostShellFallback: Boolean = true,
    ): DsmResult<Unit> = pullImage(repository, tag)

    suspend fun pruneImages(): DsmResult<Unit> =
        DsmResult.Failure(DsmError.ApiUnsupported("SYNO.Docker.Image"))

    fun getCachedImageUpdates(): Map<String, ImageUpdateInfo> = emptyMap()

    suspend fun checkImagesForUpdates(
        images: List<DockerImage>,
        forceRefresh: Boolean = false,
        includePinned: Boolean = false,
    ): Map<String, ImageUpdateInfo> = emptyMap()

    suspend fun updateImageAndRestart(
        image: DockerImage,
        tag: String,
        affectedProjects: List<DockerProject>,
        affectedContainers: List<DockerContainer>,
        pruneOldImages: Boolean = false,
        onProgress: (DockerUpdateProgress) -> Unit = {},
        onProjectsNeedRebuild: ((List<DockerProject>) -> Unit)? = null,
        allowHostShellFallback: Boolean = true,
    ): DsmResult<Unit> = DsmResult.Failure(DsmError.ApiUnsupported("SYNO.Docker.Image"))
}

class DefaultContainerRepository(
    private val authRepository: AuthRepository,
    private val ociHttpClientFactory: () -> HttpClient = { createPlatformHttpClient(sslPolicy = SslPolicy.STRICT_CA) },
    private val clockProvider: () -> Long = ::currentEpochMillis,
    private val hostShellManagerProvider: (() -> HostShellManager?)? = null,
    private val preferencesRepository: PreferencesRepository? = null,
    private val hostShellDockerPullExecutor: (suspend (imageRef: String, onProgressLine: (String) -> Unit) -> DsmResult<Unit>)? = null,
) : ContainerRepository {

    private val cacheMutex = Mutex()
    private var cachedNamespace: String = ""
    private var cachedNasArch: String? = null
    private val updateCache = LinkedHashMap<String, ImageUpdateInfo>()
    @Volatile
    private var updateCacheSnapshot: Pair<String, Map<String, ImageUpdateInfo>> = "" to emptyMap()

    private fun currentNamespace(): String =
        authRepository.activeSession.value?.profile?.id?.takeIf { it.isNotBlank() } ?: "no_session"

    private fun ensureCacheNamespaceLocked(ns: String) {
        if (ns != cachedNamespace) {
            cachedNamespace = ns
            cachedNasArch = null
            updateCache.clear()
            updateCacheSnapshot = ns to emptyMap()
        }
    }

    override suspend fun listContainers(): DsmResult<List<DockerContainer>> =
        authRepository.withActiveClient { ContainerManagerApi(it).listContainers() }

    override suspend fun start(name: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).startContainer(name) }

    override suspend fun stop(name: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).stopContainer(name) }

    override suspend fun restart(name: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).restartContainer(name) }

    override suspend fun forceStop(name: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).forceStopContainer(name) }

    override suspend fun deleteContainer(name: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).deleteContainer(name) }

    override suspend fun createContainer(request: CreateContainerRequest): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).createContainer(request) }

    override suspend fun fetchContainerDetail(name: String): DsmResult<String> =
        authRepository.withActiveClient { ContainerManagerApi(it).fetchContainerDetail(name) }

    override suspend fun fetchLogs(name: String, limit: Int): DsmResult<List<DockerLogEntry>> =
        authRepository.withActiveClient { ContainerManagerApi(it).fetchLogs(name, limit) }

    override fun openTerminal(
        containerName: String,
        command: String?,
        scope: CoroutineScope,
    ): ContainerTerminalSession? {
        val client = authRepository.activeClient ?: return null
        return SynologyContainerTerminalSession(
            client = client,
            containerName = containerName,
            entryCommand = command,
            parentScope = scope,
        )
    }

    override suspend fun listProjects(): DsmResult<List<DockerProject>> =
        authRepository.withActiveClient { ContainerManagerApi(it).listProjects() }

    override suspend fun getProject(id: String): DsmResult<DockerProject> =
        authRepository.withActiveClient { ContainerManagerApi(it).getProject(id) }

    override suspend fun createProject(name: String, sharePath: String, content: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).createProject(name, sharePath, content) }

    override suspend fun updateProject(id: String, content: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).updateProject(id, content) }

    override suspend fun startProject(id: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).startProject(id) }

    override suspend fun stopProject(id: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).stopProject(id) }

    override suspend fun restartProject(id: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).restartProject(id) }

    override suspend fun buildProject(id: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).buildProject(id) }

    override suspend fun cleanProject(id: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).cleanProject(id) }

    override suspend fun rebuildProjectCleanly(id: String, name: String): DsmResult<Unit> =
        authRepository.withActiveClient { client ->
            rebuildProjectCleanlyInternal(ContainerManagerApi(client), id, name)
        }

    override suspend fun deleteProject(id: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).deleteProject(id) }

    override suspend fun listImages(): DsmResult<List<DockerImage>> =
        authRepository.withActiveClient { ContainerManagerApi(it).listImages() }

    override suspend fun deleteImage(repository: String, tag: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).deleteImage(repository, tag) }

    override suspend fun pullImage(repository: String, tag: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).pullImage(repository, tag) }

    override suspend fun pullImageAndWait(
        repository: String,
        tag: String,
        allowHostShellFallback: Boolean,
    ): DsmResult<Unit> =
        authRepository.withActiveClient { client ->
            val api = ContainerManagerApi(client)
            pullImageWithHostShellFallback(
                api = api,
                repository = repository,
                tag = tag,
                allowHostShellFallback = allowHostShellFallback,
                onNativeTick = {},
                onFallbackLine = {},
            )
        }

    override suspend fun pruneImages(): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).pruneImages() }

    override fun getCachedImageUpdates(): Map<String, ImageUpdateInfo> {
        val ns = currentNamespace()
        val (snapNs, snapMap) = updateCacheSnapshot
        return if (snapNs == ns) snapMap else emptyMap()
    }

    override suspend fun checkImagesForUpdates(
        images: List<DockerImage>,
        forceRefresh: Boolean,
        includePinned: Boolean,
    ): Map<String, ImageUpdateInfo> {
        val startNamespace = currentNamespace()
        val now = clockProvider()
        val (initialArch, initialSnapshot) = cacheMutex.withLock {
            ensureCacheNamespaceLocked(startNamespace)
            cachedNasArch to updateCache.toMap()
        }
        val nasArch = initialArch ?: run {
            val detected = authRepository.activeClient?.let {
                ContainerManagerApi(it).detectNasArchitecture()
            } ?: "amd64"
            cacheMutex.withLock {
                if (currentNamespace() == startNamespace && cachedNamespace == startNamespace) {
                    cachedNasArch = detected
                }
            }
            detected
        }

        val targets = buildList {
            images.forEach { img ->
                if (img.repository.isBlank() || img.repository == "<none>") return@forEach
                val validTags = img.tags.filter { it.isNotBlank() && it != "<none>" }
                validTags.forEach { tag ->
                    add(img to tag)
                }
            }
        }
        if (targets.isEmpty()) return initialSnapshot

        val httpClient = ociHttpClientFactory()
        val ociClient = OciRegistryClient(httpClient)
        val semaphore = Semaphore(MAX_CONCURRENT_CHECKS)

        return try {
            val results = coroutineScope {
                targets.map { (img, tag) ->
                    async {
                        val key = DockerImageRefUtils.imageKey(img.repository, tag)
                        val cached = initialSnapshot[key]
                        val cacheStillValid = !forceRefresh &&
                            cached != null &&
                            cached.localImageId == img.id &&
                            (now - cached.checkedAtEpochMs) < UPDATE_CACHE_TTL_MS &&
                            !(includePinned && cached.state == ImageUpdateState.SKIPPED_PINNED) &&
                            cached.state != ImageUpdateState.CHECK_FAILED
                        if (cacheStillValid) {
                            return@async cached!!
                        }
                        semaphore.withPermit {
                            ociClient.checkImageUpdate(
                                image = img,
                                tag = tag,
                                preferredArch = nasArch,
                                includePinned = includePinned,
                                checkedAtEpochMs = now,
                            )
                        }
                    }
                }.awaitAll()
            }
            cacheMutex.withLock {
                if (currentNamespace() != startNamespace) {
                    return@withLock emptyMap()
                }
                ensureCacheNamespaceLocked(startNamespace)
                results.forEach { info ->
                    updateCache[info.imageKey] = info
                }
                val snap = updateCache.toMap()
                updateCacheSnapshot = startNamespace to snap
                snap
            }
        } finally {
            httpClient.close()
        }
    }

    override suspend fun updateImageAndRestart(
        image: DockerImage,
        tag: String,
        affectedProjects: List<DockerProject>,
        affectedContainers: List<DockerContainer>,
        pruneOldImages: Boolean,
        onProgress: (DockerUpdateProgress) -> Unit,
        onProjectsNeedRebuild: ((List<DockerProject>) -> Unit)?,
        allowHostShellFallback: Boolean,
    ): DsmResult<Unit> = authRepository.withActiveClient { client ->
        val startNamespace = currentNamespace()
        cacheMutex.withLock { ensureCacheNamespaceLocked(startNamespace) }
        val api = ContainerManagerApi(client)
        val imageKey = DockerImageRefUtils.imageKey(image.repository, tag)
        val displayRef = "${image.repository}:$tag"
        val projectsToRebuild = affectedProjects.filter { it.isRunning }
        val inlineProjectsCount = if (onProjectsNeedRebuild == null) projectsToRebuild.size else 0
        val totalSteps = 1 + inlineProjectsCount + affectedContainers.size + if (pruneOldImages) 1 else 0
        var completedSteps = 0

        // Fast-path: DSM native one-shot upgrade (`SYNO.Docker.Image` `upgrade_start`) matches
        // DSM Container Manager's official UI button whenever DSM itself marked the image upgradable
        // and the repo has a single exact matching tag (since `upgrade_start` takes `repository` only).
        val validTags = image.tags.filter { it.isNotBlank() && it != "<none>" }
        var usedNativeUpgrade = false
        if (image.dsmUpgradable && validTags.size == 1 && validTags.first() == tag) {
            onProgress(
                DockerUpdateProgress(
                    phase = DockerUpdatePhase.UPGRADING_NATIVE,
                    detail = displayRef,
                    currentStep = 1,
                    totalSteps = totalSteps.coerceAtLeast(1),
                ),
            )
            when (val startRes = api.upgradeImageStart(image.repository)) {
                is DsmResult.Success -> {
                    val taskId = startRes.data
                    if (taskId.isBlank()) {
                        return@withActiveClient DsmResult.Failure(
                            DsmError.ServerError(-1, "Image upgrade_start returned empty task_id; aborted to avoid concurrent recreate"),
                        )
                    }
                    val pollRes = pollUntilFinished(
                        poll = { api.getUpgradeImageStatus(taskId) },
                        onTick = { progress ->
                            val detailText = if (progress.message.isNotBlank()) {
                                "$displayRef · ${progress.message}"
                            } else {
                                displayRef
                            }
                            onProgress(
                                DockerUpdateProgress(
                                    phase = DockerUpdatePhase.UPGRADING_NATIVE,
                                    detail = detailText,
                                    downloadedBytes = progress.downloadedBytes,
                                    currentStep = 1,
                                    totalSteps = totalSteps.coerceAtLeast(1),
                                ),
                            )
                        },
                    )
                    when (pollRes) {
                        is DsmResult.Success -> {
                            usedNativeUpgrade = true
                            completedSteps = 1 + inlineProjectsCount + affectedContainers.size
                        }
                        is DsmResult.Failure -> {
                            // Once DSM started an upgrade task, do NOT silently fall through and launch
                            // a competing pull/clean/recreate against the same containers.
                            return@withActiveClient pollRes
                        }
                    }
                }
                is DsmResult.Failure -> {
                    // Only fall back to pull_start when the server explicitly reports `upgrade_start`
                    // unsupported. Network timeouts or server errors may mean DSM already accepted the job.
                    if (startRes.error !is DsmError.ApiUnsupported) {
                        return@withActiveClient startRes
                    }
                }
            }
        }

        if (!usedNativeUpgrade) {
            // Step 1: Pull latest image with zero downtime while old containers keep running.
            // For third-party registries (e.g. ghcr.io, lscr.io) rejected by DSM's registry-bound
            // `pull_start` (code 1050), automatically fall back to managed Host Shell `docker pull`.
            onProgress(
                DockerUpdateProgress(
                    phase = DockerUpdatePhase.PULLING_IMAGE,
                    detail = displayRef,
                    currentStep = ++completedSteps,
                    totalSteps = totalSteps,
                ),
            )
            val pullDone = pullImageWithHostShellFallback(
                api = api,
                repository = image.repository,
                tag = tag,
                allowHostShellFallback = allowHostShellFallback,
                onNativeTick = { progress ->
                    onProgress(
                        DockerUpdateProgress(
                            phase = DockerUpdatePhase.PULLING_IMAGE,
                            detail = displayRef,
                            downloadedBytes = progress.downloadedBytes,
                            currentStep = completedSteps,
                            totalSteps = totalSteps,
                        ),
                    )
                },
                onFallbackLine = { line ->
                    val shortLine = line.trim().take(64)
                    onProgress(
                        DockerUpdateProgress(
                            phase = DockerUpdatePhase.PULLING_IMAGE,
                            detail = if (shortLine.isNotEmpty()) "$displayRef · $shortLine" else displayRef,
                            currentStep = completedSteps,
                            totalSteps = totalSteps,
                        ),
                    )
                },
            )
            if (pullDone is DsmResult.Failure) return@withActiveClient pullDone

            // Step 2: Rebuild running affected Compose projects via `clean_stream` -> `build_stream`
            // (or defer to batch orchestrator via `onProjectsNeedRebuild` so multi-image stacks rebuild once).
            if (onProjectsNeedRebuild != null) {
                if (projectsToRebuild.isNotEmpty()) {
                    onProjectsNeedRebuild(projectsToRebuild)
                }
            } else {
                for (project in projectsToRebuild) {
                    onProgress(
                        DockerUpdateProgress(
                            phase = DockerUpdatePhase.REBUILDING_PROJECTS,
                            detail = project.name,
                            currentStep = ++completedSteps,
                            totalSteps = totalSteps,
                        ),
                    )
                    val rebuildRes = rebuildProjectCleanlyInternal(api, project.id, project.name)
                    if (rebuildRes is DsmResult.Failure) return@withActiveClient rebuildRes
                }
            }

            // Step 3: Recreate affected standalone containers from their full DSM profile
            for (container in affectedContainers) {
                onProgress(
                    DockerUpdateProgress(
                        phase = DockerUpdatePhase.RECREATING_CONTAINERS,
                        detail = container.name,
                        currentStep = ++completedSteps,
                        totalSteps = totalSteps,
                    ),
                )
                val recreateRes = api.recreateContainerFromProfile(
                    name = container.name,
                    wasRunning = container.isRunning,
                )
                if (recreateRes is DsmResult.Failure) return@withActiveClient recreateRes
            }
        }

        // Step 4: Optionally prune replaced dangling (<none>) images (best-effort)
        if (pruneOldImages) {
            onProgress(
                DockerUpdateProgress(
                    phase = DockerUpdatePhase.PRUNING_IMAGES,
                    detail = "",
                    currentStep = ++completedSteps,
                    totalSteps = totalSteps,
                ),
            )
            try {
                api.pruneImages()
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
            }
        }

        // Invalidate cached update status for this image so UI immediately reflects fresh state
        cacheMutex.withLock {
            if (currentNamespace() == startNamespace && cachedNamespace == startNamespace) {
                updateCache.remove(imageKey)
                updateCacheSnapshot = startNamespace to updateCache.toMap()
            }
        }
        onProgress(
            DockerUpdateProgress(
                phase = DockerUpdatePhase.COMPLETED,
                detail = displayRef,
                currentStep = totalSteps,
                totalSteps = totalSteps,
            ),
        )
        DsmResult.Success(Unit)
    }

    /**
     * Rebuilds a running Compose project via `clean_stream` (`docker compose down`, preserves volumes & YAML)
     * followed by `build_stream` (`docker compose up -d`). Once `clean` succeeds, `build` is protected with
     * [NonCancellable] so leaving the screen mid-rebuild cannot strand the project in a cleaned state.
     */
    private suspend fun rebuildProjectCleanlyInternal(
        api: ContainerManagerApi,
        projectId: String,
        projectName: String,
    ): DsmResult<Unit> {
        val cleanRes = api.cleanProject(projectId)
        if (cleanRes is DsmResult.Failure) return cleanRes
        val buildRes = withContext(NonCancellable) {
            api.buildProject(projectId)
        }
        if (buildRes is DsmResult.Failure) {
            val detail = when (val err = buildRes.error) {
                is DsmError.ServerError -> err.rawMessage?.takeIf { it.isNotBlank() } ?: "code ${err.code}"
                is DsmError.Network -> err.message
                else -> err.toString()
            }
            return DsmResult.Failure(
                DsmError.ServerError(
                    code = -1,
                    rawMessage = "Project '$projectName' was cleaned but build failed ($detail). Run Build manually in Projects tab to restore.",
                ),
            )
        }
        return DsmResult.Success(Unit)
    }

    private suspend fun pullImageWithHostShellFallback(
        api: ContainerManagerApi,
        repository: String,
        tag: String,
        allowHostShellFallback: Boolean,
        onNativeTick: (DockerTaskProgress) -> Unit,
        onFallbackLine: (String) -> Unit,
    ): DsmResult<Unit> {
        val (registry, repoPath, effectiveTag) = ContainerManagerApi.splitPullImageParams(repository, tag)
            ?: return DsmResult.Failure(
                DsmError.ServerError(-1, "Invalid Docker image reference: '$repository'"),
            )

        val nativeResult = when (val startRes = api.pullImageStart(repository, tag)) {
            is DsmResult.Failure -> startRes
            is DsmResult.Success -> {
                val taskId = startRes.data
                if (taskId.isBlank()) {
                    DsmResult.Failure(
                        DsmError.ServerError(-1, "DSM did not return a pull task_id for '$repository:$effectiveTag'"),
                    )
                } else {
                    pollUntilFinished(
                        poll = { api.getPullImageStatus(taskId) },
                        onTick = onNativeTick,
                    )
                }
            }
        }
        if (nativeResult is DsmResult.Success) return nativeResult

        val nativeError = (nativeResult as DsmResult.Failure).error
        val isLocalPollTimeout = nativeError is DsmError.ServerError &&
            nativeError.rawMessage == ERROR_DOCKER_TASK_TIMEOUT
        val shouldTryHostShell = registry != null &&
            !isLocalPollTimeout &&
            nativeError !is DsmError.SessionExpired &&
            nativeError !is DsmError.PermissionDenied &&
            nativeError !is DsmError.Network
        if (!shouldTryHostShell) return nativeResult

        val canonicalRef = "$registry/$repoPath:$effectiveTag"
        if (ContainerManagerApi.validateDockerImageRef(canonicalRef) != null ||
            !SAFE_DOCKER_PULL_REF_REGEX.matches(canonicalRef)
        ) {
            return nativeResult
        }

        if (!allowHostShellFallback) {
            return DsmResult.Failure(
                DsmError.ServerError(
                    code = -1,
                    rawMessage = "DSM Container Manager API rejected third-party registry '$registry' (${summarizeDsmError(nativeError)}). Enable AI Host Shell access in Host Shell settings (or update from the Docker screen) to pull '$canonicalRef' via Docker CLI.",
                ),
            )
        }

        hostShellDockerPullExecutor?.let { executor ->
            return executor(canonicalRef, onFallbackLine)
        }

        val hostShellManager = hostShellManagerProvider?.invoke()
            ?: return nativeResult
        val status = when (val inspected = hostShellManager.inspectStatus()) {
            is DsmResult.Success -> inspected.data
            is DsmResult.Failure -> return nativeResult
        }
        return when (status) {
            is HostShellStatus.Installed -> pullImageViaManagedHostShell(
                hostShellManager = hostShellManager,
                canonicalRef = canonicalRef,
                onProgressLine = onFallbackLine,
            )
            HostShellStatus.NotInstalled -> DsmResult.Failure(
                DsmError.ServerError(
                    code = -1,
                    rawMessage = "DSM Container Manager API rejected third-party registry '$registry' (${summarizeDsmError(nativeError)}). Install Host Shell in Ops Hub so DSMgr can pull '$canonicalRef' via Docker CLI automatically.",
                ),
            )
            is HostShellStatus.Unavailable -> nativeResult
        }
    }

    private suspend fun pullImageViaManagedHostShell(
        hostShellManager: HostShellManager,
        canonicalRef: String,
        onProgressLine: (String) -> Unit,
    ): DsmResult<Unit> {
        val leased = when (val res = hostShellManager.acquireSessionLease()) {
            is DsmResult.Success -> res.data
            is DsmResult.Failure -> return res
        }
        return try {
            onProgressLine("Host Shell: docker pull $canonicalRef")
            val command = buildString {
                append("DOCKER_BIN=\$(command -v docker || true); ")
                append("[ -x \"\$DOCKER_BIN\" ] || DOCKER_BIN=/var/packages/ContainerManager/target/usr/bin/docker; ")
                append("[ -x \"\$DOCKER_BIN\" ] || DOCKER_BIN=/var/packages/Docker/target/usr/bin/docker; ")
                append("[ -x \"\$DOCKER_BIN\" ] || { echo 'docker binary not found on NAS host'; exit 127; }; ")
                append("\"\$DOCKER_BIN\" pull '$canonicalRef'")
            }
            val outcome = runNonInteractiveTerminalCommand(
                containerRepository = this,
                containerName = leased.containerName,
                shell = HostShellSpec.CONTAINER_PTY_ENTRYPOINT,
                command = command,
                bootstrapCommand = HostShellSpec.NON_INTERACTIVE_BOOTSTRAP_COMMAND,
                timeoutMillis = TASK_POLL_TIMEOUT_MS,
                onProgressLine = onProgressLine,
            )
            when {
                outcome.exitCode == 0 -> DsmResult.Success(Unit)
                outcome.timedOut -> DsmResult.Failure(
                    DsmError.ServerError(-1, "Host Shell docker pull timed out for '$canonicalRef'"),
                )
                else -> {
                    val tail = outcome.stdout.lineSequence()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .toList()
                        .takeLast(3)
                        .joinToString(" | ")
                    val reason = outcome.errorMessage
                        ?: tail.ifBlank { "exit code ${outcome.exitCode ?: -1}" }
                    DsmResult.Failure(
                        DsmError.ServerError(-1, "Host Shell docker pull failed for '$canonicalRef': $reason"),
                    )
                }
            }
        } finally {
            withContext(NonCancellable) {
                runCatching {
                    hostShellManager.releaseSessionLease(
                        autoStop = preferencesRepository?.hostShellAutoStopOnExit?.value == true,
                        onlyIfWokenByLease = true,
                    )
                }
            }
        }
    }

    private fun summarizeDsmError(error: DsmError): String = when (error) {
        is DsmError.ServerError -> error.rawMessage?.takeIf { it.isNotBlank() } ?: "code ${error.code}"
        is DsmError.Network -> error.message
        is DsmError.ApiUnsupported -> "API unsupported: ${error.apiName}"
        else -> error.toString()
    }

    private suspend fun pollUntilFinished(
        poll: suspend () -> DsmResult<DockerTaskProgress>,
        onTick: (DockerTaskProgress) -> Unit,
    ): DsmResult<Unit> {
        val startedAt = clockProvider()
        while (true) {
            when (val res = poll()) {
                is DsmResult.Success -> {
                    onTick(res.data)
                    if (res.data.finished) return DsmResult.Success(Unit)
                }
                is DsmResult.Failure -> return res
            }
            if (clockProvider() - startedAt > TASK_POLL_TIMEOUT_MS) {
                return DsmResult.Failure(DsmError.ServerError(-1, ERROR_DOCKER_TASK_TIMEOUT))
            }
            delay(TASK_POLL_INTERVAL_MS)
        }
    }

    private companion object {
        const val MAX_CONCURRENT_CHECKS = 4
        const val UPDATE_CACHE_TTL_MS = 30L * 60L * 1000L
        const val TASK_POLL_INTERVAL_MS = 1_200L
        const val TASK_POLL_TIMEOUT_MS = 10L * 60L * 1000L
        const val ERROR_DOCKER_TASK_TIMEOUT = "Docker image task timed out"
        val SAFE_DOCKER_PULL_REF_REGEX = Regex("""^[A-Za-z0-9._:/-]+$""")
    }
}

