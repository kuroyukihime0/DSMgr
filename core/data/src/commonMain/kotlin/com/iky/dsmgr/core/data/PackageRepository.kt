package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.PackageCenterApi
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.InstalledPackage

interface PackageRepository {
    suspend fun listInstalled(): DsmResult<List<InstalledPackage>>
    suspend fun start(packageId: String): DsmResult<Unit>
    suspend fun stop(packageId: String): DsmResult<Unit>
    suspend fun upgrade(packageId: String, downloadUrl: String? = null): DsmResult<Unit> = DsmResult.Success(Unit)
}

class DefaultPackageRepository(
    private val authRepository: AuthRepository,
) : PackageRepository {

    override suspend fun listInstalled(): DsmResult<List<InstalledPackage>> =
        authRepository.withActiveClient { PackageCenterApi(it).listInstalledPackages() }

    override suspend fun start(packageId: String): DsmResult<Unit> =
        authRepository.withActiveClient { PackageCenterApi(it).startPackage(packageId) }

    override suspend fun stop(packageId: String): DsmResult<Unit> =
        authRepository.withActiveClient { PackageCenterApi(it).stopPackage(packageId) }

    override suspend fun upgrade(packageId: String, downloadUrl: String?): DsmResult<Unit> =
        authRepository.withActiveClient { PackageCenterApi(it).upgradePackage(packageId, downloadUrl) }
}
