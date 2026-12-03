package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.DashboardApi
import com.iky.dsmgr.core.api.ResourceMonitorApi
import com.iky.dsmgr.core.model.DashboardSnapshot
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.ProcessInfo

interface DashboardRepository {
    suspend fun fetchDashboard(): DsmResult<DashboardSnapshot>
    suspend fun listProcesses(): DsmResult<List<ProcessInfo>>
    suspend fun rebootNas(): DsmResult<Unit>
    suspend fun shutdownNas(): DsmResult<Unit>
}

class DefaultDashboardRepository(
    private val authRepository: AuthRepository,
) : DashboardRepository {

    override suspend fun fetchDashboard(): DsmResult<DashboardSnapshot> {
        val client = authRepository.activeClient
            ?: return DsmResult.Failure(DsmError.SessionExpired(119))
        return DashboardApi(client).fetchSnapshot()
    }

    override suspend fun listProcesses(): DsmResult<List<ProcessInfo>> {
        val client = authRepository.activeClient
            ?: return DsmResult.Failure(DsmError.SessionExpired(119))
        return ResourceMonitorApi(client).listProcesses()
    }

    override suspend fun rebootNas(): DsmResult<Unit> {
        val client = authRepository.activeClient
            ?: return DsmResult.Failure(DsmError.SessionExpired(119))
        return DashboardApi(client).reboot()
    }

    override suspend fun shutdownNas(): DsmResult<Unit> {
        val client = authRepository.activeClient
            ?: return DsmResult.Failure(DsmError.SessionExpired(119))
        return DashboardApi(client).shutdown()
    }
}
