package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.ContainerManagerApi
import com.iky.dsmgr.core.api.ContainerTerminalSession
import com.iky.dsmgr.core.api.SynologyContainerTerminalSession
import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DsmResult
import kotlinx.coroutines.CoroutineScope

interface ContainerRepository {
    suspend fun listContainers(): DsmResult<List<DockerContainer>>
    suspend fun start(name: String): DsmResult<Unit>
    suspend fun stop(name: String): DsmResult<Unit>
    suspend fun restart(name: String): DsmResult<Unit>
    suspend fun forceStop(name: String): DsmResult<Unit>
    suspend fun deleteContainer(name: String): DsmResult<Unit>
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
    suspend fun deleteProject(id: String): DsmResult<Unit>

    suspend fun listImages(): DsmResult<List<DockerImage>>
    suspend fun deleteImage(repository: String, tag: String): DsmResult<Unit>
    suspend fun pullImage(repository: String, tag: String): DsmResult<Unit>
}

class DefaultContainerRepository(
    private val authRepository: AuthRepository,
) : ContainerRepository {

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

    override suspend fun deleteProject(id: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).deleteProject(id) }

    override suspend fun listImages(): DsmResult<List<DockerImage>> =
        authRepository.withActiveClient { ContainerManagerApi(it).listImages() }

    override suspend fun deleteImage(repository: String, tag: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).deleteImage(repository, tag) }

    override suspend fun pullImage(repository: String, tag: String): DsmResult<Unit> =
        authRepository.withActiveClient { ContainerManagerApi(it).pullImage(repository, tag) }
}
