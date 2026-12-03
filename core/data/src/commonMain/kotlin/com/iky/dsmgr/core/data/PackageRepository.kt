package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.PackageCenterApi
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.InstalledPackage

interface PackageRepository {
    suspend fun listInstalled(): DsmResult<List<InstalledPackage>>
    suspend fun start(packageId: String): DsmResult<Unit>
    suspend fun stop(packageId: String): DsmResult<Unit>
}

class DefaultPackageRepository(
    private val authRepository: AuthRepository,
) : PackageRepository {

    private fun apiOrError(): Pair<PackageCenterApi?, DsmError?> {
        val client = authRepository.activeClient
            ?: return null to DsmError.SessionExpired(119)
        return PackageCenterApi(client) to null
    }

    override suspend fun listInstalled(): DsmResult<List<InstalledPackage>> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.listInstalledPackages()
    }

    override suspend fun start(packageId: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.startPackage(packageId)
    }

    override suspend fun stop(packageId: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.stopPackage(packageId)
    }
}
