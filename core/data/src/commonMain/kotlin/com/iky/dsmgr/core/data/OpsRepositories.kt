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
    private fun apiOrError(): Pair<VmmApi?, DsmError?> {
        val client = authRepository.activeClient ?: return null to DsmError.SessionExpired(119)
        return VmmApi(client) to null
    }

    override suspend fun listGuests(): DsmResult<List<VmmGuest>> {
        val (api, err) = apiOrError()
        return api?.listGuests() ?: DsmResult.Failure(err!!)
    }

    override suspend fun powerOn(guestId: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        return api?.powerOn(guestId) ?: DsmResult.Failure(err!!)
    }

    override suspend fun shutdown(guestId: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        return api?.shutdown(guestId) ?: DsmResult.Failure(err!!)
    }

    override suspend fun forcePowerOff(guestId: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        return api?.forcePowerOff(guestId) ?: DsmResult.Failure(err!!)
    }
}

interface LogCenterRepository {
    suspend fun listLogs(limit: Int = 100): DsmResult<List<SystemLogEntry>>
}

class DefaultLogCenterRepository(
    private val authRepository: AuthRepository,
) : LogCenterRepository {
    override suspend fun listLogs(limit: Int): DsmResult<List<SystemLogEntry>> {
        val client = authRepository.activeClient
            ?: return DsmResult.Failure(DsmError.SessionExpired(119))
        return LogCenterApi(client).listLogs(limit)
    }
}
