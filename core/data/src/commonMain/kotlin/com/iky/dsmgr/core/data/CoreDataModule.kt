package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.ApiRegistry
import com.iky.dsmgr.core.security.NasProfileStore
import org.koin.dsl.module

val coreDataModule = module {
    single { ApiRegistry() }
    single { NasProfileStore() }
    single<AuthRepository> { DefaultAuthRepository(get()) }
    single<DashboardRepository> { DefaultDashboardRepository(get()) }
    single<FileStationRepository> { DefaultFileStationRepository(get()) }
    single<ContainerRepository> { DefaultContainerRepository(get()) }
    single<PackageRepository> { DefaultPackageRepository(get()) }
    single<DownloadStationRepository> { DefaultDownloadStationRepository(get()) }
    single<StorageRepository> { DefaultStorageRepository(get()) }
    single<VmmRepository> { DefaultVmmRepository(get()) }
    single<LogCenterRepository> { DefaultLogCenterRepository(get()) }
    single<ControlPanelRepository> { DefaultControlPanelRepository(get()) }
}
