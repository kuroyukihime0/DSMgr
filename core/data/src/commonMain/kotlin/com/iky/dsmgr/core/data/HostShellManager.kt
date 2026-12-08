package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class HostShellInstallStep {
    PREPARE_DIR,
    CREATE_PROJECT,
    BUILD_AND_START,
    VERIFY_READY,
}

sealed interface HostShellStatus {
    data class Unavailable(val error: DsmError) : HostShellStatus
    data object NotInstalled : HostShellStatus
    data class Installed(
        val projectId: String?,
        val containerName: String,
        val isRunning: Boolean,
        val installedVersion: Int,
        val latestVersion: Int,
        val image: String,
        val sharePath: String,
        val composeContent: String,
        val cpuPercent: Double,
        val memoryBytes: Long,
    ) : HostShellStatus {
        val hasUpdate: Boolean
            get() = installedVersion < latestVersion || (image.isNotBlank() && image != HostShellSpec.FULL_IMAGE)
    }
}

object HostShellSpec {
    const val PROJECT_NAME = "dsmgr-host-shell"
    const val CONTAINER_NAME = "dsmgr-host-shell"
    const val MANAGED_LABEL_KEY = "com.iky.dsmgr.managed"
    const val MANAGED_ROLE = "host-shell"
    const val VERSION_LABEL_KEY = "com.iky.dsmgr.version"
    const val TEMPLATE_VERSION = 1
    const val IMAGE_REPO = "alpine"
    const val IMAGE_TAG = "3.21"
    const val FULL_IMAGE = "$IMAGE_REPO:$IMAGE_TAG"
    const val DEFAULT_SHARE_PATH = "/docker/$PROJECT_NAME"

    /**
     * Single-binary PTY entrypoint passed to Synology `/docker/ws` `["create", command]`.
     * Always uses `/bin/sh` (no spaces or quotes) for 100% compatibility across all DSM versions.
     */
    const val CONTAINER_PTY_ENTRYPOINT = "/bin/sh"

    /**
     * Sent into the connected `/bin/sh` PTY to replace the container shell with the NAS host login shell.
     */
    const val INTERACTIVE_BOOTSTRAP_COMMAND =
        """exec nsenter -t 1 -m -u -i -n -p sh -c 'if command -v bash >/dev/null 2>&1; then exec bash -l; else exec sh -l; fi'"""

    /**
     * Sent into the connected `/bin/sh` PTY before executing a non-interactive AI host command.
     * Exports DSM standard paths so `synopkg`, `synosystemctl`, etc. resolve reliably.
     */
    const val NON_INTERACTIVE_BOOTSTRAP_COMMAND =
        """exec nsenter -t 1 -m -u -i -n -p /bin/sh -c 'export PATH="/usr/syno/sbin:/usr/syno/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:${'$'}PATH"; exec /bin/sh'"""

    fun composeYaml(): String = """
services:
  host-shell:
    image: $FULL_IMAGE
    container_name: $CONTAINER_NAME
    command: ["sleep", "infinity"]
    pid: host
    privileged: true
    network_mode: none
    read_only: true
    restart: "no"
    labels:
      $MANAGED_LABEL_KEY: "$MANAGED_ROLE"
      $VERSION_LABEL_KEY: "$TEMPLATE_VERSION"
""".trimIndent()

    fun isManagedContainerName(name: String): Boolean =
        name.removePrefix("/").equals(CONTAINER_NAME, ignoreCase = true)

    fun parseTemplateVersion(composeYaml: String): Int {
        if (composeYaml.isBlank()) return 0
        val regex = Regex("""${Regex.escape(VERSION_LABEL_KEY)}\s*[:=]\s*["']?(\d+)["']?""")
        return regex.find(composeYaml)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }
}

interface HostShellManager {
    suspend fun inspectStatus(): DsmResult<HostShellStatus>
    suspend fun install(
        sharePath: String = HostShellSpec.DEFAULT_SHARE_PATH,
        onStep: (HostShellInstallStep) -> Unit = {},
    ): DsmResult<HostShellStatus.Installed>
    suspend fun ensureRunning(): DsmResult<HostShellStatus.Installed>
    suspend fun acquireSessionLease(): DsmResult<HostShellStatus.Installed>
    suspend fun releaseSessionLease(
        autoStop: Boolean,
        onlyIfWokenByLease: Boolean = false,
    ): DsmResult<Boolean>
    fun releaseSessionLeaseAsync(
        autoStop: Boolean,
        onlyIfWokenByLease: Boolean = false,
    )
    suspend fun stop(): DsmResult<Unit>
    suspend fun upgrade(): DsmResult<HostShellStatus.Installed>
    suspend fun uninstall(): DsmResult<Unit>
}

class DefaultHostShellManager(
    private val containerRepository: ContainerRepository,
    private val fileStationRepository: FileStationRepository,
) : HostShellManager {

    private val leaseMutex = Mutex()
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeSessionLeases = 0
    private var wokeFromStoppedOnFirstLease = false

    override suspend fun inspectStatus(): DsmResult<HostShellStatus> {
        val projectsRes = containerRepository.listProjects()
        val containersRes = containerRepository.listContainers()

        if (projectsRes is DsmResult.Failure && containersRes is DsmResult.Failure) {
            val err = projectsRes.error
            return if (err is DsmError.ApiUnsupported || err is DsmError.PermissionDenied) {
                DsmResult.Success(HostShellStatus.Unavailable(err))
            } else {
                DsmResult.Failure(err)
            }
        }

        val projects = (projectsRes as? DsmResult.Success)?.data.orEmpty()
        val containers = (containersRes as? DsmResult.Success)?.data.orEmpty()

        val matchedProject = projects.firstOrNull {
            it.name.equals(HostShellSpec.PROJECT_NAME, ignoreCase = true)
        }
        val matchedContainer = containers.firstOrNull {
            HostShellSpec.isManagedContainerName(it.name)
        }

        if (matchedProject == null && matchedContainer == null) {
            if (projectsRes is DsmResult.Failure && projectsRes.error is DsmError.ApiUnsupported) {
                return DsmResult.Success(HostShellStatus.Unavailable(projectsRes.error))
            }
            return DsmResult.Success(HostShellStatus.NotInstalled)
        }

        var composeContent = matchedProject?.content.orEmpty()
        var sharePath = matchedProject?.path.orEmpty()
        if (matchedProject != null && composeContent.isBlank()) {
            val detail = containerRepository.getProject(matchedProject.id)
            if (detail is DsmResult.Success) {
                composeContent = detail.data.content
                if (sharePath.isBlank()) sharePath = detail.data.path
            }
        }

        val parsedVersion = if (composeContent.isNotBlank()) {
            HostShellSpec.parseTemplateVersion(composeContent)
        } else {
            HostShellSpec.TEMPLATE_VERSION
        }

        val isRunning = matchedContainer?.isRunning ?: (matchedProject?.isRunning == true)
        val image = matchedContainer?.image?.takeIf { it.isNotBlank() } ?: HostShellSpec.FULL_IMAGE

        return DsmResult.Success(
            HostShellStatus.Installed(
                projectId = matchedProject?.id,
                containerName = matchedContainer?.name ?: HostShellSpec.CONTAINER_NAME,
                isRunning = isRunning,
                installedVersion = parsedVersion,
                latestVersion = HostShellSpec.TEMPLATE_VERSION,
                image = image,
                sharePath = sharePath.ifBlank { HostShellSpec.DEFAULT_SHARE_PATH },
                composeContent = composeContent.ifBlank { HostShellSpec.composeYaml() },
                cpuPercent = matchedContainer?.cpuPercent ?: 0.0,
                memoryBytes = matchedContainer?.memoryBytes ?: 0L,
            ),
        )
    }

    override suspend fun install(
        sharePath: String,
        onStep: (HostShellInstallStep) -> Unit,
    ): DsmResult<HostShellStatus.Installed> = leaseMutex.withLock {
        installLocked(sharePath, onStep)
    }

    override suspend fun ensureRunning(): DsmResult<HostShellStatus.Installed> = leaseMutex.withLock {
        ensureRunningLocked()
    }

    override suspend fun acquireSessionLease(): DsmResult<HostShellStatus.Installed> = leaseMutex.withLock {
        val wasFirstLease = activeSessionLeases == 0
        val preStatus = if (wasFirstLease) {
            (inspectStatus() as? DsmResult.Success)?.data as? HostShellStatus.Installed
        } else {
            null
        }
        val started = ensureRunningLocked()
        if (started is DsmResult.Success) {
            if (wasFirstLease) {
                wokeFromStoppedOnFirstLease = preStatus != null && !preStatus.isRunning
            }
            activeSessionLeases++
        }
        started
    }

    override suspend fun releaseSessionLease(
        autoStop: Boolean,
        onlyIfWokenByLease: Boolean,
    ): DsmResult<Boolean> = leaseMutex.withLock {
        if (activeSessionLeases > 0) {
            activeSessionLeases--
        }
        if (activeSessionLeases == 0) {
            val shouldStop = autoStop && (!onlyIfWokenByLease || wokeFromStoppedOnFirstLease)
            wokeFromStoppedOnFirstLease = false
            if (shouldStop) {
                when (val res = stopLocked()) {
                    is DsmResult.Success -> DsmResult.Success(true)
                    is DsmResult.Failure -> res
                }
            } else {
                DsmResult.Success(false)
            }
        } else {
            DsmResult.Success(false)
        }
    }

    override fun releaseSessionLeaseAsync(
        autoStop: Boolean,
        onlyIfWokenByLease: Boolean,
    ) {
        backgroundScope.launch {
            runCatching { releaseSessionLease(autoStop = autoStop, onlyIfWokenByLease = onlyIfWokenByLease) }
        }
    }

    override suspend fun stop(): DsmResult<Unit> = leaseMutex.withLock {
        stopLocked()
    }

    override suspend fun upgrade(): DsmResult<HostShellStatus.Installed> = leaseMutex.withLock {
        val current = when (val res = inspectStatus()) {
            is DsmResult.Failure -> return@withLock res
            is DsmResult.Success -> when (val st = res.data) {
                is HostShellStatus.Installed -> st
                is HostShellStatus.Unavailable -> return@withLock DsmResult.Failure(st.error)
                HostShellStatus.NotInstalled -> return@withLock installLocked(HostShellSpec.DEFAULT_SHARE_PATH) {}
            }
        }
        // Best-effort image pull for latest alpine tag
        containerRepository.pullImage(HostShellSpec.IMAGE_REPO, HostShellSpec.IMAGE_TAG)

        val projectId = current.projectId
            ?: return@withLock DsmResult.Failure(DsmError.ServerError(-1, "Managed Compose project not found; reinstall recommended"))

        val updateRes = containerRepository.updateProject(projectId, HostShellSpec.composeYaml())
        if (updateRes is DsmResult.Failure) return@withLock updateRes

        val buildRes = containerRepository.buildProject(projectId)
        if (buildRes is DsmResult.Failure) return@withLock buildRes

        waitForRunningInstalled()
    }

    override suspend fun uninstall(): DsmResult<Unit> = leaseMutex.withLock {
        val current = when (val res = inspectStatus()) {
            is DsmResult.Failure -> return@withLock res
            is DsmResult.Success -> when (val st = res.data) {
                is HostShellStatus.Installed -> st
                is HostShellStatus.Unavailable -> return@withLock DsmResult.Failure(st.error)
                HostShellStatus.NotInstalled -> return@withLock DsmResult.Success(Unit)
            }
        }
        if (current.isRunning) {
            containerRepository.stop(current.containerName)
        }
        val projectId = current.projectId
        if (projectId != null) {
            containerRepository.cleanProject(projectId)
            val delProject = containerRepository.deleteProject(projectId)
            if (delProject is DsmResult.Failure) return@withLock delProject
        } else {
            val delContainer = containerRepository.deleteContainer(current.containerName)
            if (delContainer is DsmResult.Failure) return@withLock delContainer
        }
        activeSessionLeases = 0
        wokeFromStoppedOnFirstLease = false
        DsmResult.Success(Unit)
    }

    private suspend fun installLocked(
        sharePath: String,
        onStep: (HostShellInstallStep) -> Unit,
    ): DsmResult<HostShellStatus.Installed> {
        // Guard against duplicate installation
        when (val existing = inspectStatus()) {
            is DsmResult.Failure -> return existing
            is DsmResult.Success -> when (val st = existing.data) {
                is HostShellStatus.Unavailable -> return DsmResult.Failure(st.error)
                is HostShellStatus.Installed -> {
                    onStep(HostShellInstallStep.VERIFY_READY)
                    return if (st.isRunning) DsmResult.Success(st) else ensureRunningLocked()
                }
                HostShellStatus.NotInstalled -> Unit
            }
        }

        val normalizedPath = normalizeSharePath(sharePath)
        onStep(HostShellInstallStep.PREPARE_DIR)
        ensureDirectoryPathExists(normalizedPath)

        onStep(HostShellInstallStep.CREATE_PROJECT)
        val createRes = containerRepository.createProject(
            name = HostShellSpec.PROJECT_NAME,
            sharePath = normalizedPath,
            content = HostShellSpec.composeYaml(),
        )
        if (createRes is DsmResult.Failure) {
            return createRes
        }

        val createdProjectId = findProjectIdWithRetry()
            ?: return DsmResult.Failure(DsmError.ServerError(-1, "Created Compose project not found in list"))

        onStep(HostShellInstallStep.BUILD_AND_START)
        val buildRes = containerRepository.buildProject(createdProjectId)
        if (buildRes is DsmResult.Failure) {
            return buildRes
        }

        onStep(HostShellInstallStep.VERIFY_READY)
        return waitForRunningInstalled()
    }

    private suspend fun ensureRunningLocked(): DsmResult<HostShellStatus.Installed> {
        val current = when (val res = inspectStatus()) {
            is DsmResult.Failure -> return res
            is DsmResult.Success -> when (val st = res.data) {
                is HostShellStatus.Installed -> st
                is HostShellStatus.Unavailable -> return DsmResult.Failure(st.error)
                HostShellStatus.NotInstalled -> return DsmResult.Failure(
                    DsmError.ServerError(-1, "Host shell container is not installed"),
                )
            }
        }
        if (current.isRunning) return DsmResult.Success(current)

        val startRes = if (current.projectId != null) {
            val cStart = containerRepository.start(current.containerName)
            if (cStart is DsmResult.Success) {
                cStart
            } else {
                val pStart = containerRepository.startProject(current.projectId)
                if (pStart is DsmResult.Success) {
                    pStart
                } else {
                    // Recover half-installed Compose project whose container has never been built yet
                    containerRepository.buildProject(current.projectId)
                }
            }
        } else {
            containerRepository.start(current.containerName)
        }
        if (startRes is DsmResult.Failure) return startRes

        return waitForRunningInstalled()
    }

    private suspend fun stopLocked(): DsmResult<Unit> {
        val current = when (val res = inspectStatus()) {
            is DsmResult.Failure -> return res
            is DsmResult.Success -> when (val st = res.data) {
                is HostShellStatus.Installed -> st
                is HostShellStatus.Unavailable -> return DsmResult.Failure(st.error)
                HostShellStatus.NotInstalled -> return DsmResult.Success(Unit)
            }
        }
        if (!current.isRunning) return DsmResult.Success(Unit)
        val stopRes = containerRepository.stop(current.containerName)
        if (stopRes is DsmResult.Success) return stopRes
        return if (current.projectId != null) {
            containerRepository.stopProject(current.projectId)
        } else {
            stopRes
        }
    }

    private suspend fun findProjectIdWithRetry(): String? {
        repeat(4) { attempt ->
            val res = containerRepository.listProjects()
            if (res is DsmResult.Success) {
                val found = res.data.firstOrNull {
                    it.name.equals(HostShellSpec.PROJECT_NAME, ignoreCase = true)
                }
                if (found != null) return found.id
            }
            if (attempt < 3) delay(500L)
        }
        return null
    }

    private suspend fun waitForRunningInstalled(): DsmResult<HostShellStatus.Installed> {
        repeat(10) { attempt ->
            when (val res = inspectStatus()) {
                is DsmResult.Success -> {
                    val st = res.data as? HostShellStatus.Installed
                    if (st != null && st.isRunning) {
                        return DsmResult.Success(st)
                    }
                }
                is DsmResult.Failure -> Unit
            }
            if (attempt < 9) delay(600L)
        }
        return DsmResult.Failure(DsmError.ServerError(-1, "Host shell container did not reach running state"))
    }

    private suspend fun ensureDirectoryPathExists(fullPath: String) {
        val segments = fullPath.trim('/').split('/').filter { it.isNotBlank() }
        // First segment is the shared folder root (e.g. "docker"); create any nested subfolders
        if (segments.size < 2) return
        var parent = "/${segments.first()}"
        for (i in 1 until segments.size) {
            val name = segments[i]
            // Best-effort: ignore error if folder already exists
            fileStationRepository.createFolder(parent, name)
            parent = "$parent/$name"
        }
    }

    private fun normalizeSharePath(raw: String): String {
        val trimmed = raw.trim().ifBlank { HostShellSpec.DEFAULT_SHARE_PATH }
        val withLeading = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
        return withLeading.trimEnd('/').ifBlank { HostShellSpec.DEFAULT_SHARE_PATH }
    }
}
