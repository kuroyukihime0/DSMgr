package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.ControlPanelApi
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmNotification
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
    suspend fun setSshSettings(enabled: Boolean, port: Int, enableTelnet: Boolean = false): DsmResult<Unit>
    suspend fun listNotifications(): DsmResult<List<DsmNotification>> = DsmResult.Success(emptyList())
    suspend fun clearNotifications(): DsmResult<Unit> = DsmResult.Success(Unit)
}

class DefaultControlPanelRepository(
    private val authRepository: AuthRepository,
) : ControlPanelRepository {
    override suspend fun listTasks(): DsmResult<List<ScheduledTask>> =
        authRepository.withActiveClient { ControlPanelApi(it).listTasks() }

    override suspend fun runTask(taskId: Int): DsmResult<Unit> =
        authRepository.withActiveClient { ControlPanelApi(it).runTask(taskId) }

    override suspend fun setTaskEnabled(taskId: Int, enabled: Boolean): DsmResult<Unit> =
        authRepository.withActiveClient { ControlPanelApi(it).setTaskEnabled(taskId, enabled) }

    override suspend fun listSharedFolders(): DsmResult<List<SharedFolderInfo>> =
        authRepository.withActiveClient { ControlPanelApi(it).listSharedFolders() }

    override suspend fun listUsers(): DsmResult<List<DsmUserInfo>> =
        authRepository.withActiveClient { ControlPanelApi(it).listUsers() }

    override suspend fun getSshSettings(): DsmResult<SshSettings> =
        authRepository.withActiveClient { ControlPanelApi(it).getSshSettings() }

    override suspend fun setSshSettings(enabled: Boolean, port: Int, enableTelnet: Boolean): DsmResult<Unit> =
        authRepository.withActiveClient { ControlPanelApi(it).setSshSettings(enabled, port, enableTelnet) }

    override suspend fun listNotifications(): DsmResult<List<DsmNotification>> =
        authRepository.withActiveClient { ControlPanelApi(it).listNotifications() }

    override suspend fun clearNotifications(): DsmResult<Unit> =
        authRepository.withActiveClient { ControlPanelApi(it).clearNotifications() }
}
