package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.DashboardApi
import com.iky.dsmgr.core.api.ResourceMonitorApi
import com.iky.dsmgr.core.model.DashboardSnapshot
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.ProcessInfo
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DashboardCachedState(
    val profileId: String,
    val sessionKey: String = "",
    val snapshot: DashboardSnapshot? = null,
    val hasFullSnapshot: Boolean = false,
    val processes: List<ProcessInfo> = emptyList(),
    val cpuHistory: List<Float> = emptyList(),
    val memHistory: List<Float> = emptyList(),
    val rxHistory: List<Float> = emptyList(),
    val txHistory: List<Float> = emptyList(),
    val updatedMark: TimeMark? = null,
)

interface DashboardRepository {
    val cachedState: StateFlow<DashboardCachedState?>
        get() = EmptyDashboardCacheFlow

    fun clearSessionCache() {}

    suspend fun fetchDashboard(): DsmResult<DashboardSnapshot>
    suspend fun fetchDashboardLiveMetrics(): DsmResult<DashboardSnapshot> = fetchDashboard()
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

    init {
        authRepository.addSessionChangeListener { clearSessionCache() }
    }

    private fun currentSessionKey(): Pair<String, String>? {
        val session = authRepository.activeSession.value ?: return null
        val profileId = session.profile.id
        if (profileId.isBlank()) return null
        return profileId to "${profileId}::${session.sid}"
    }

    override fun clearSessionCache() {
        _cachedState.value = null
    }

    override suspend fun fetchDashboard(): DsmResult<DashboardSnapshot> =
        fetchDashboardInternal(includeStorageAndConnections = true)

    override suspend fun fetchDashboardLiveMetrics(): DsmResult<DashboardSnapshot> =
        fetchDashboardInternal(includeStorageAndConnections = false)

    private suspend fun fetchDashboardInternal(includeStorageAndConnections: Boolean): DsmResult<DashboardSnapshot> {
        val sessionInfo = currentSessionKey()
        val res = authRepository.withActiveClient {
            DashboardApi(it).fetchSnapshot(includeStorageAndConnections = includeStorageAndConnections)
        }
        if (res is DsmResult.Success && sessionInfo != null && currentSessionKey() == sessionInfo) {
            val (profileId, sessionKey) = sessionInfo
            val incoming = res.data
            val nowMark = TimeSource.Monotonic.markNow()
            var mergedSnapshot = incoming
            _cachedState.update { prev ->
                val base = if (prev != null && prev.sessionKey == sessionKey) {
                    prev
                } else {
                    DashboardCachedState(profileId = profileId, sessionKey = sessionKey)
                }
                val prevSnap = base.snapshot
                val effectiveSnap = if (!includeStorageAndConnections && prevSnap != null) {
                    incoming.copy(
                        systemInfo = incoming.systemInfo ?: prevSnap.systemInfo,
                        utilization = incoming.utilization ?: prevSnap.utilization,
                        volumes = prevSnap.volumes,
                        pools = prevSnap.pools,
                        connections = prevSnap.connections,
                    )
                } else {
                    incoming
                }
                mergedSnapshot = effectiveSnap
                val u = effectiveSnap.utilization
                base.copy(
                    snapshot = effectiveSnap,
                    hasFullSnapshot = base.hasFullSnapshot || includeStorageAndConnections,
                    cpuHistory = if (u != null) (base.cpuHistory + u.cpuTotalPercent.toFloat()).takeLast(MAX_HISTORY_POINTS) else base.cpuHistory,
                    memHistory = if (u != null) (base.memHistory + u.memoryUsagePercent.toFloat()).takeLast(MAX_HISTORY_POINTS) else base.memHistory,
                    rxHistory = if (u != null) (base.rxHistory + u.networkRxBytesPerSec.toFloat()).takeLast(MAX_HISTORY_POINTS) else base.rxHistory,
                    txHistory = if (u != null) (base.txHistory + u.networkTxBytesPerSec.toFloat()).takeLast(MAX_HISTORY_POINTS) else base.txHistory,
                    updatedMark = nowMark,
                )
            }
            return DsmResult.Success(mergedSnapshot)
        }
        return res
    }

    override suspend fun listProcesses(): DsmResult<List<ProcessInfo>> {
        val sessionInfo = currentSessionKey()
        val res = authRepository.withActiveClient { ResourceMonitorApi(it).listProcesses() }
        if (res is DsmResult.Success && sessionInfo != null && currentSessionKey() == sessionInfo) {
            val (profileId, sessionKey) = sessionInfo
            _cachedState.update { prev ->
                val base = if (prev != null && prev.sessionKey == sessionKey) {
                    prev
                } else {
                    DashboardCachedState(profileId = profileId, sessionKey = sessionKey)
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
