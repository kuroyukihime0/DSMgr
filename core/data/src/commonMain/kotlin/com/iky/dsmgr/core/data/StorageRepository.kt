package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.StorageManagerApi
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.StorageOverviewSnapshot

interface StorageRepository {
    suspend fun loadOverview(): DsmResult<StorageOverviewSnapshot>
}

class DefaultStorageRepository(
    private val authRepository: AuthRepository,
) : StorageRepository {
    override suspend fun loadOverview(): DsmResult<StorageOverviewSnapshot> {
        val client = authRepository.activeClient
            ?: return DsmResult.Failure(DsmError.SessionExpired(119))
        return StorageManagerApi(client).loadOverview()
    }
}
