package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.LogCenterApi
import com.iky.dsmgr.core.api.VmmApi
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.SystemLogEntry
import com.iky.dsmgr.core.model.VmmGuest

interface VmmRepository {
    suspend fun listGuests(): DsmResult<List<VmmGuest>>
    suspend fun powerOn(guestId: String): DsmResult<Unit>
    suspend fun shutdown(guestId: String): DsmResult<Unit>
    suspend fun forcePowerOff(guestId: String): DsmResult<Unit>
}

class DefaultVmmRepository(
    private val authRepository: AuthRepository,
) : VmmRepository {
    override suspend fun listGuests(): DsmResult<List<VmmGuest>> =
        authRepository.withActiveClient { VmmApi(it).listGuests() }

    override suspend fun powerOn(guestId: String): DsmResult<Unit> =
        authRepository.withActiveClient { VmmApi(it).powerOn(guestId) }

    override suspend fun shutdown(guestId: String): DsmResult<Unit> =
        authRepository.withActiveClient { VmmApi(it).shutdown(guestId) }

    override suspend fun forcePowerOff(guestId: String): DsmResult<Unit> =
        authRepository.withActiveClient { VmmApi(it).forcePowerOff(guestId) }
}

interface LogCenterRepository {
    suspend fun listLogs(limit: Int = 100): DsmResult<List<SystemLogEntry>>
}

class DefaultLogCenterRepository(
    private val authRepository: AuthRepository,
) : LogCenterRepository {
    override suspend fun listLogs(limit: Int): DsmResult<List<SystemLogEntry>> =
        authRepository.withActiveClient { LogCenterApi(it).listLogs(limit) }
}
