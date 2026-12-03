package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.ControlPanelApi
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.DsmUserInfo
import com.iky.dsmgr.core.model.ScheduledTask
import com.iky.dsmgr.core.model.SharedFolderInfo
import com.iky.dsmgr.core.model.SshSettings

interface ControlPanelRepository {
    suspend fun listTasks(): DsmResult<List<ScheduledTask>>
    suspend fun runTask(taskId: Int): DsmResult<Unit>
    suspend fun setTaskEnabled(taskId: Int, enabled: Boolean): DsmResult<Unit>
    suspend fun listSharedFolders(): DsmResult<List<SharedFolderInfo>>
    suspend fun listUsers(): DsmResult<List<DsmUserInfo>>
    suspend fun getSshSettings(): DsmResult<SshSettings>
    suspend fun setSshSettings(enabled: Boolean, port: Int): DsmResult<Unit>
}

class DefaultControlPanelRepository(
    private val authRepository: AuthRepository,
) : ControlPanelRepository {
    private fun apiOrError(): Pair<ControlPanelApi?, DsmError?> {
        val client = authRepository.activeClient ?: return null to DsmError.SessionExpired(119)
        return ControlPanelApi(client) to null
    }

    override suspend fun listTasks(): DsmResult<List<ScheduledTask>> {
        val (api, err) = apiOrError()
        return api?.listTasks() ?: DsmResult.Failure(err!!)
    }

    override suspend fun runTask(taskId: Int): DsmResult<Unit> {
        val (api, err) = apiOrError()
        return api?.runTask(taskId) ?: DsmResult.Failure(err!!)
    }

    override suspend fun setTaskEnabled(taskId: Int, enabled: Boolean): DsmResult<Unit> {
        val (api, err) = apiOrError()
        return api?.setTaskEnabled(taskId, enabled) ?: DsmResult.Failure(err!!)
    }

    override suspend fun listSharedFolders(): DsmResult<List<SharedFolderInfo>> {
        val (api, err) = apiOrError()
        return api?.listSharedFolders() ?: DsmResult.Failure(err!!)
    }

    override suspend fun listUsers(): DsmResult<List<DsmUserInfo>> {
        val (api, err) = apiOrError()
        return api?.listUsers() ?: DsmResult.Failure(err!!)
    }

    override suspend fun getSshSettings(): DsmResult<SshSettings> {
        val (api, err) = apiOrError()
        return api?.getSshSettings() ?: DsmResult.Failure(err!!)
    }

    override suspend fun setSshSettings(enabled: Boolean, port: Int): DsmResult<Unit> {
        val (api, err) = apiOrError()
        return api?.setSshSettings(enabled, port) ?: DsmResult.Failure(err!!)
    }
}
