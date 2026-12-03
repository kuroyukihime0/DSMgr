package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.ContainerManagerApi
import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult

interface ContainerRepository {
    suspend fun listContainers(): DsmResult<List<DockerContainer>>
    suspend fun start(name: String): DsmResult<Unit>
    suspend fun stop(name: String): DsmResult<Unit>
    suspend fun restart(name: String): DsmResult<Unit>
    suspend fun fetchLogs(name: String, limit: Int = 100): DsmResult<List<DockerLogEntry>>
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

    override suspend fun fetchLogs(name: String, limit: Int): DsmResult<List<DockerLogEntry>> =
        authRepository.withActiveClient { ContainerManagerApi(it).fetchLogs(name, limit) }
}
