package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.ApiRegistry
import com.iky.dsmgr.core.data.agent.DefaultDsmAgentService
import com.iky.dsmgr.core.data.agent.DsmAgentService
import com.iky.dsmgr.core.data.agent.DsmToolRegistry
import com.iky.dsmgr.core.data.agent.createBuiltinDsmTools
import com.iky.dsmgr.core.security.KeyValueStore
import com.iky.dsmgr.core.security.NasProfileStore
import com.iky.dsmgr.core.security.createSecureKeyValueStore
import org.koin.dsl.module

val coreDataModule = module {
    single { ApiRegistry() }
    single<KeyValueStore> { createSecureKeyValueStore() }
    single { NasProfileStore(get()) }
    single<PreferencesRepository> { DefaultPreferencesRepository(get()) }
    single<UpdateRepository> { DefaultUpdateRepository(get()) }
    single<AuthRepository> { DefaultAuthRepository(get()) }
    single<DashboardRepository> { DefaultDashboardRepository(get()) }
    single<FileStationRepository> { DefaultFileStationRepository(get()) }
    single<TransferRepository> { DefaultTransferRepository(get()) }
    single<ContainerRepository> {
        DefaultContainerRepository(
            authRepository = get(),
            hostShellManagerProvider = { getOrNull<HostShellManager>() },
            preferencesRepository = get(),
        )
    }
    single<HostShellManager> { DefaultHostShellManager(get(), get()) }
    single<PackageRepository> { DefaultPackageRepository(get()) }
    single<DownloadStationRepository> { DefaultDownloadStationRepository(get()) }
    single<StorageRepository> { DefaultStorageRepository(get()) }
    single<VmmRepository> { DefaultVmmRepository(get()) }
    single<LogCenterRepository> { DefaultLogCenterRepository(get()) }
    single<ControlPanelRepository> { DefaultControlPanelRepository(get()) }
    single<PhotosRepository> { DefaultPhotosRepository(get()) }
    single {
        DsmToolRegistry(
            createBuiltinDsmTools(
                authRepository = get(),
                dashboardRepository = get(),
                containerRepository = get(),
                hostShellManager = get(),
                preferencesRepository = get(),
                fileStationRepository = get(),
                transferRepository = get(),
                storageRepository = get(),
                packageRepository = get(),
                logCenterRepository = get(),
                controlPanelRepository = get(),
                vmmRepository = get(),
                downloadStationRepository = get(),
                photosRepository = get(),
            ),
        )
    }
    single<DsmAgentService> { DefaultDsmAgentService(get(), get(), get()) }
}
