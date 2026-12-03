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

    override suspend fun listTasks(): DsmResult<List<DownloadTask>> =
        authRepository.withActiveClient { DownloadStationApi(it).listTasks() }

    override suspend fun createTask(uri: String, destination: String?): DsmResult<Unit> =
        authRepository.withActiveClient { DownloadStationApi(it).createTask(uri, destination) }

    override suspend fun pause(taskId: String): DsmResult<Unit> =
        authRepository.withActiveClient { DownloadStationApi(it).pauseTask(taskId) }

    override suspend fun resume(taskId: String): DsmResult<Unit> =
        authRepository.withActiveClient { DownloadStationApi(it).resumeTask(taskId) }

    override suspend fun delete(taskId: String): DsmResult<Unit> =
        authRepository.withActiveClient { DownloadStationApi(it).deleteTask(taskId) }
}
