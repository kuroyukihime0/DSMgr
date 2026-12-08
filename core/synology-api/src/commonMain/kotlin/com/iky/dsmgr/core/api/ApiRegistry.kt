package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DsmCapabilities

interface SynoApiSpec {
    val apiName: String
    val minSupportedVersion: Int
    val maxSupportedVersion: Int
}

data class ResolvedEndpoint(
    val apiName: String,
    val path: String,
    val version: Int,
)

object CoreApiSpecs {
    val ApiInfo = object : SynoApiSpec {
        override val apiName = "SYNO.API.Info"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val Auth = object : SynoApiSpec {
        override val apiName = "SYNO.API.Auth"
        override val minSupportedVersion = 6
        override val maxSupportedVersion = 7
    }
    val EntryRequest = object : SynoApiSpec {
        override val apiName = "SYNO.Entry.Request"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val DsmInfo = object : SynoApiSpec {
        override val apiName = "SYNO.DSM.Info"
        override val minSupportedVersion = 2
        override val maxSupportedVersion = 2
    }
    val DsmNetwork = object : SynoApiSpec {
        override val apiName = "SYNO.DSM.Network"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val CoreNetwork = object : SynoApiSpec {
        override val apiName = "SYNO.Core.Network"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val SystemUtilization = object : SynoApiSpec {
        override val apiName = "SYNO.Core.System.Utilization"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val SystemProcess = object : SynoApiSpec {
        override val apiName = "SYNO.Core.System.Process"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val StorageOverview = object : SynoApiSpec {
        override val apiName = "SYNO.Storage.CGI.Storage"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val CurrentConnection = object : SynoApiSpec {
        override val apiName = "SYNO.Core.CurrentConnection"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val SystemPower = object : SynoApiSpec {
        override val apiName = "SYNO.Core.System"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 3
    }
    val CorePackage = object : SynoApiSpec {
        override val apiName = "SYNO.Core.Package"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val CorePackageControl = object : SynoApiSpec {
        override val apiName = "SYNO.Core.Package.Control"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val CorePackageServer = object : SynoApiSpec {
        override val apiName = "SYNO.Core.Package.Server"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val CorePackageInstallation = object : SynoApiSpec {
        override val apiName = "SYNO.Core.Package.Installation"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val DsmNotify = object : SynoApiSpec {
        override val apiName = "SYNO.Core.DSMNotify"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val FileStationList = object : SynoApiSpec {
        override val apiName = "SYNO.FileStation.List"
        override val minSupportedVersion = 2
        override val maxSupportedVersion = 2
    }
    val FileStationCreateFolder = object : SynoApiSpec {
        override val apiName = "SYNO.FileStation.CreateFolder"
        override val minSupportedVersion = 2
        override val maxSupportedVersion = 2
    }
    val FileStationRename = object : SynoApiSpec {
        override val apiName = "SYNO.FileStation.Rename"
        override val minSupportedVersion = 2
        override val maxSupportedVersion = 2
    }
    val FileStationDelete = object : SynoApiSpec {
        override val apiName = "SYNO.FileStation.Delete"
        override val minSupportedVersion = 2
        override val maxSupportedVersion = 2
    }
    val FileStationSharing = object : SynoApiSpec {
        override val apiName = "SYNO.FileStation.Sharing"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 3
    }
    val FileStationDownload = object : SynoApiSpec {
        override val apiName = "SYNO.FileStation.Download"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val FileStationUpload = object : SynoApiSpec {
        override val apiName = "SYNO.FileStation.Upload"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val FileStationCopyMove = object : SynoApiSpec {
        override val apiName = "SYNO.FileStation.CopyMove"
        override val minSupportedVersion = 3
        override val maxSupportedVersion = 3
    }
    val FileStationCompress = object : SynoApiSpec {
        override val apiName = "SYNO.FileStation.Compress"
        override val minSupportedVersion = 3
        override val maxSupportedVersion = 3
    }
    val FileStationExtract = object : SynoApiSpec {
        override val apiName = "SYNO.FileStation.Extract"
        override val minSupportedVersion = 2
        override val maxSupportedVersion = 2
    }
    val FileStationSearch = object : SynoApiSpec {
        override val apiName = "SYNO.FileStation.Search"
        override val minSupportedVersion = 2
        override val maxSupportedVersion = 2
    }
    val DockerContainer = object : SynoApiSpec {
        override val apiName = "SYNO.Docker.Container"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val DockerContainerResource = object : SynoApiSpec {
        override val apiName = "SYNO.Docker.Container.Resource"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val DockerLog = object : SynoApiSpec {
        override val apiName = "SYNO.Docker.Container.Log"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val DockerProject = object : SynoApiSpec {
        override val apiName = "SYNO.Docker.Project"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val DockerImage = object : SynoApiSpec {
        override val apiName = "SYNO.Docker.Image"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val DownloadStationTask = object : SynoApiSpec {
        override val apiName = "SYNO.DownloadStation2.Task"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val DownloadStationLegacyTask = object : SynoApiSpec {
        override val apiName = "SYNO.DownloadStation.Task"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 3
    }
    val VirtualizationGuest = object : SynoApiSpec {
        override val apiName = "SYNO.Virtualization.API.Guest"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val VirtualizationLegacyGuest = object : SynoApiSpec {
        override val apiName = "SYNO.Virtualization.Guest"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val VirtualizationGuestAction = object : SynoApiSpec {
        override val apiName = "SYNO.Virtualization.API.Guest.Action"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val LogCenterHistory = object : SynoApiSpec {
        override val apiName = "SYNO.LogCenter.History"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val CoreSyslogLog = object : SynoApiSpec {
        override val apiName = "SYNO.Core.SyslogClient.Log"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val TaskScheduler = object : SynoApiSpec {
        override val apiName = "SYNO.Core.TaskScheduler"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val TaskSchedulerRoot = object : SynoApiSpec {
        override val apiName = "SYNO.Core.TaskScheduler.Root"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val CoreShare = object : SynoApiSpec {
        override val apiName = "SYNO.Core.Share"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val CoreUser = object : SynoApiSpec {
        override val apiName = "SYNO.Core.User"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 1
    }
    val CoreTerminal = object : SynoApiSpec {
        override val apiName = "SYNO.Core.Terminal"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 3
    }
    val PhotosBrowse = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Browse.Item"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 10
    }
    val PhotosTeamBrowse = object : SynoApiSpec {
        override val apiName = "SYNO.FotoTeam.Browse.Item"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 10
    }
    val PhotosAlbum = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Browse.Album"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val PhotosFolder = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Browse.Folder"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val PhotosTeamFolder = object : SynoApiSpec {
        override val apiName = "SYNO.FotoTeam.Browse.Folder"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val PhotosThumbnail = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Thumbnail"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val PhotosTeamThumbnail = object : SynoApiSpec {
        override val apiName = "SYNO.FotoTeam.Thumbnail"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val PhotosDownload = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Download"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val PhotosTeamDownload = object : SynoApiSpec {
        override val apiName = "SYNO.FotoTeam.Download"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 2
    }
    val PhotosRecentlyAdded = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Browse.RecentlyAdded"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val PhotosPerson = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Browse.Person"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val PhotosConcept = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Browse.Concept"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val PhotosGeocoding = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Browse.Geocoding"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val PhotosGeneralTag = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Browse.GeneralTag"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val PhotosSimilarItem = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Browse.SimilarItem"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val PhotosTeamSimilarItem = object : SynoApiSpec {
        override val apiName = "SYNO.FotoTeam.Browse.SimilarItem"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val PhotosFavorite = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Favorite"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val PhotosNormalAlbum = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Browse.NormalAlbum"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val PhotosSearch = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Search.Search"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val PhotosTeamSearch = object : SynoApiSpec {
        override val apiName = "SYNO.FotoTeam.Search.Search"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val PhotosUploadItem = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Upload.Item"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val PhotosTeamUploadItem = object : SynoApiSpec {
        override val apiName = "SYNO.FotoTeam.Upload.Item"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 4
    }
    val PhotosTimeline = object : SynoApiSpec {
        override val apiName = "SYNO.Foto.Browse.Timeline"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 5
    }
    val PhotosTeamTimeline = object : SynoApiSpec {
        override val apiName = "SYNO.FotoTeam.Browse.Timeline"
        override val minSupportedVersion = 1
        override val maxSupportedVersion = 5
    }
}

class ApiRegistry(
    private val entries: Map<String, ApiDescriptor> = emptyMap(),
) {
    fun resolve(spec: SynoApiSpec): ResolvedEndpoint? {
        val descriptor = entries[spec.apiName] ?: return null
        val negotiatedVersion = minOf(spec.maxSupportedVersion, descriptor.maxVersion)
        if (negotiatedVersion < spec.minSupportedVersion || negotiatedVersion < descriptor.minVersion) {
            return null
        }
        return ResolvedEndpoint(
            apiName = spec.apiName,
            path = descriptor.path,
            version = negotiatedVersion,
        )
    }

    fun hasApi(apiName: String): Boolean = entries.containsKey(apiName)

    fun detectCapabilities(): DsmCapabilities = DsmCapabilities(
        hasFileStation = hasApi(CoreApiSpecs.FileStationList.apiName),
        hasContainerManager = hasApi(CoreApiSpecs.DockerContainer.apiName),
        hasContainerProjects = hasApi(CoreApiSpecs.DockerProject.apiName),
        hasDownloadStation = hasApi(CoreApiSpecs.DownloadStationTask.apiName) || hasApi("SYNO.DownloadStation.Task"),
        hasVirtualMachineManager = hasApi(CoreApiSpecs.VirtualizationGuest.apiName) ||
            hasApi(CoreApiSpecs.VirtualizationLegacyGuest.apiName),
        hasStorageTiering = entries.keys.any { it.startsWith("SYNO.Storage.Tiering") || it.contains("Tiering") },
        hasPhotos = hasApi(CoreApiSpecs.PhotosBrowse.apiName) ||
            hasApi(CoreApiSpecs.PhotosTeamBrowse.apiName),
    )
}
