package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.DownloadStationApi
import com.iky.dsmgr.core.model.DownloadTask
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult

interface DownloadStationRepository {
    suspend fun listTasks(): DsmResult<List<DownloadTask>>
    suspend fun createTask(uri: String, destination: String? = null): DsmResult<Unit>
    suspend fun pause(taskId: String): DsmResult<Unit>
    suspend fun resume(taskId: String): DsmResult<Unit>
    suspend fun delete(taskId: String): DsmResult<Unit>
}

class DefaultDownloadStationRepository(
    private val authRepository: AuthRepository,
) : DownloadStationRepository {

    private fun apiOrError(): Pair<DownloadStationApi?, DsmError?> {
        val client = authRepository.activeClient
            ?: return null to DsmError.SessionExpired(119)
        return DownloadStationApi(client) to null
    }

    override suspend fun listTasks(): DsmResult<List<DownloadTask>> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.listTasks()
    }

    override suspend fun createTask(uri: String, destination: String?): DsmResult<Unit> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.createTask(uri, destination)
    }

    override suspend fun pause(taskId: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.pauseTask(taskId)
    }

    override suspend fun resume(taskId: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.resumeTask(taskId)
    }

    override suspend fun delete(taskId: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.deleteTask(taskId)
    }
}
