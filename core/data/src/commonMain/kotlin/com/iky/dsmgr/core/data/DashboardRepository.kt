package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.DashboardApi
import com.iky.dsmgr.core.api.ResourceMonitorApi
import com.iky.dsmgr.core.model.DashboardSnapshot
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.ProcessInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DashboardCachedState(
    val profileId: String,
    val snapshot: DashboardSnapshot? = null,
    val processes: List<ProcessInfo> = emptyList(),
    val cpuHistory: List<Float> = emptyList(),
    val memHistory: List<Float> = emptyList(),
    val rxHistory: List<Float> = emptyList(),
    val txHistory: List<Float> = emptyList(),
)

interface DashboardRepository {
    val cachedState: StateFlow<DashboardCachedState?>
        get() = EmptyDashboardCacheFlow

    suspend fun fetchDashboard(): DsmResult<DashboardSnapshot>
    suspend fun listProcesses(): DsmResult<List<ProcessInfo>>
    suspend fun rebootNas(): DsmResult<Unit>
    suspend fun shutdownNas(): DsmResult<Unit>
}

private val EmptyDashboardCacheFlow: StateFlow<DashboardCachedState?> = MutableStateFlow(null)

class DefaultDashboardRepository(
    private val authRepository: AuthRepository,
) : DashboardRepository {

    private val _cachedState = MutableStateFlow<DashboardCachedState?>(null)
    override val cachedState: StateFlow<DashboardCachedState?> = _cachedState.asStateFlow()

    override suspend fun fetchDashboard(): DsmResult<DashboardSnapshot> {
        val profileId = authRepository.activeSession.value?.profile?.id
        val res = authRepository.withActiveClient { DashboardApi(it).fetchSnapshot() }
        if (res is DsmResult.Success && !profileId.isNullOrBlank()) {
            val snap = res.data
            _cachedState.update { prev ->
                val base = if (prev != null && prev.profileId == profileId) {
                    prev
                } else {
                    DashboardCachedState(profileId = profileId)
                }
                val u = snap.utilization
                base.copy(
                    snapshot = snap,
                    cpuHistory = if (u != null) (base.cpuHistory + u.cpuTotalPercent.toFloat()).takeLast(MAX_HISTORY_POINTS) else base.cpuHistory,
                    memHistory = if (u != null) (base.memHistory + u.memoryUsagePercent.toFloat()).takeLast(MAX_HISTORY_POINTS) else base.memHistory,
                    rxHistory = if (u != null) (base.rxHistory + u.networkRxBytesPerSec.toFloat()).takeLast(MAX_HISTORY_POINTS) else base.rxHistory,
                    txHistory = if (u != null) (base.txHistory + u.networkTxBytesPerSec.toFloat()).takeLast(MAX_HISTORY_POINTS) else base.txHistory,
                )
            }
        }
        return res
    }

    override suspend fun listProcesses(): DsmResult<List<ProcessInfo>> {
        val profileId = authRepository.activeSession.value?.profile?.id
        val res = authRepository.withActiveClient { ResourceMonitorApi(it).listProcesses() }
        if (res is DsmResult.Success && !profileId.isNullOrBlank()) {
            _cachedState.update { prev ->
                val base = if (prev != null && prev.profileId == profileId) {
                    prev
                } else {
                    DashboardCachedState(profileId = profileId)
                }
                base.copy(processes = res.data)
            }
        }
        return res
    }

    override suspend fun rebootNas(): DsmResult<Unit> =
        authRepository.withActiveClient { DashboardApi(it).reboot() }

    override suspend fun shutdownNas(): DsmResult<Unit> =
        authRepository.withActiveClient { DashboardApi(it).shutdown() }

    companion object {
        private const val MAX_HISTORY_POINTS = 30
    }
}
