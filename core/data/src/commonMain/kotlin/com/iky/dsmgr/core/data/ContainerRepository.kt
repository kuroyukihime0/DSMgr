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

    private fun apiOrError(): Pair<ContainerManagerApi?, DsmError?> {
        val client = authRepository.activeClient
            ?: return null to DsmError.SessionExpired(119)
        return ContainerManagerApi(client) to null
    }

    override suspend fun listContainers(): DsmResult<List<DockerContainer>> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.listContainers()
    }

    override suspend fun start(name: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.startContainer(name)
    }

    override suspend fun stop(name: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.stopContainer(name)
    }

    override suspend fun restart(name: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.restartContainer(name)
    }

    override suspend fun fetchLogs(name: String, limit: Int): DsmResult<List<DockerLogEntry>> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.fetchLogs(name, limit)
    }
}
