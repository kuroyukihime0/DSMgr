package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.ApiRegistry
import org.koin.dsl.module

val coreDataModule = module {
    single { ApiRegistry() }
    single<AuthRepository> { DefaultAuthRepository() }
    single<DashboardRepository> { DefaultDashboardRepository(get()) }
    single<FileStationRepository> { DefaultFileStationRepository(get()) }
    single<ContainerRepository> { DefaultContainerRepository(get()) }
    single<PackageRepository> { DefaultPackageRepository(get()) }
    single<DownloadStationRepository> { DefaultDownloadStationRepository(get()) }
    single<StorageRepository> { DefaultStorageRepository(get()) }
}
