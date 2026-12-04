package com.iky.dsmgr.preview

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.iky.dsmgr.core.api.SynologyApiClient
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.ContainerRepository
import com.iky.dsmgr.core.data.ControlPanelRepository
import com.iky.dsmgr.core.data.DashboardRepository
import com.iky.dsmgr.core.data.FileStationRepository
import com.iky.dsmgr.core.data.PhotoCoverRef
import com.iky.dsmgr.core.data.PhotosRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.data.TransferRepository
import com.iky.dsmgr.core.data.UpdateRepository
import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.AppThemeMode
import com.iky.dsmgr.core.model.AppUpdateInfo
import com.iky.dsmgr.core.model.AuthSession
import com.iky.dsmgr.core.model.ConnectedUser
import com.iky.dsmgr.core.model.DashboardSnapshot
import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DsmCapabilities
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.DsmSystemInfo
import com.iky.dsmgr.core.model.DsmUserInfo
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.FileSortBy
import com.iky.dsmgr.core.model.LoginRequest
import com.iky.dsmgr.core.model.NasProfile
import com.iky.dsmgr.core.model.PhotoAlbum
import com.iky.dsmgr.core.model.PhotoFolder
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoSpace
import com.iky.dsmgr.core.model.ProcessInfo
import com.iky.dsmgr.core.model.ScheduledTask
import com.iky.dsmgr.core.model.SharedFolderInfo
import com.iky.dsmgr.core.model.SharedLink
import com.iky.dsmgr.core.model.SortDirection
import com.iky.dsmgr.core.model.SshSettings
import com.iky.dsmgr.core.model.SslPolicy
import com.iky.dsmgr.core.model.StoragePoolInfo
import com.iky.dsmgr.core.model.StorageVolumeInfo
import com.iky.dsmgr.core.model.SystemUtilization
import com.iky.dsmgr.core.model.TransferDirection
import com.iky.dsmgr.core.model.TransferStatus
import com.iky.dsmgr.core.model.TransferTask
import com.iky.dsmgr.core.model.UpdateCheckResult
import com.iky.dsmgr.core.model.UpdateInstallState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.ByteArrayOutputStream

internal object PreviewMockData {
    val homeNas = NasProfile(
        id = "preview-home-nas",
        name = "家庭主机 DS923+",
        host = "192.168.50.10",
        port = 5001,
        useHttps = true,
        sslPolicy = SslPolicy.TRUST_ALL,
        username = "admin",
        dsmVersion = "DSM 7.2.2-72806 Update 3",
        model = "DS923+",
    )

    val studioNas = NasProfile(
        id = "preview-studio-nas",
        name = "工作室备份 DS1621+",
        host = "nas.studio.local",
        port = 5001,
        useHttps = true,
        sslPolicy = SslPolicy.TOFU_PINNING,
        username = "ops",
        dsmVersion = "DSM 7.2.2",
        model = "DS1621+",
        quickConnectId = "studio-nas",
    )

    val systemInfo = DsmSystemInfo(
        model = "DS923+",
        versionString = "DSM 7.2.2-72806 Update 3",
        ramMb = 16384L,
        temperature = 41,
        temperatureWarn = false,
        uptimeSeconds = 1_483_200L,
    )

    val capabilities = DsmCapabilities(
        hasFileStation = true,
        hasContainerManager = true,
        hasContainerProjects = true,
        hasDownloadStation = true,
        hasVirtualMachineManager = true,
        hasStorageTiering = false,
        hasPhotos = true,
    )

    val session = AuthSession(
        profile = homeNas,
        sid = "preview-sid",
        synoToken = "preview-token",
        deviceId = "preview-device",
        systemInfo = systemInfo,
        capabilities = capabilities,
    )

    val dashboardSnapshot = DashboardSnapshot(
        systemInfo = systemInfo,
        utilization = SystemUtilization(
            cpuTotalPercent = 24,
            cpuUserPercent = 18,
            cpuSystemPercent = 6,
            memoryUsagePercent = 61,
            memoryTotalKb = 16L * 1024 * 1024,
            memoryUsedKb = 10L * 1024 * 1024,
            networkRxBytesPerSec = 14_800_000L,
            networkTxBytesPerSec = 4_920_000L,
        ),
        volumes = listOf(
            StorageVolumeInfo(
                id = "volume_1",
                displayName = "存储空间 1（主力影音）",
                status = "normal",
                fsType = "btrfs",
                totalBytes = 16_000_000_000_000L,
                usedBytes = 10_420_000_000_000L,
            ),
            StorageVolumeInfo(
                id = "volume_2",
                displayName = "存储空间 2（NVMe 缓存/Docker）",
                status = "normal",
                fsType = "btrfs",
                totalBytes = 2_000_000_000_000L,
                usedBytes = 740_000_000_000L,
            ),
        ),
        pools = listOf(
            StoragePoolInfo(id = "storage_pool_1", status = "normal", raidType = "SHR (Btrfs)"),
            StoragePoolInfo(id = "storage_pool_2", status = "normal", raidType = "RAID 1 NVMe"),
        ),
        connections = listOf(
            ConnectedUser("admin", "192.168.50.21", "HTTPS", "2026-12-04 11:30"),
            ConnectedUser("media", "192.168.50.88", "SMB3", "2026-12-04 10:12"),
        ),
    )

    val photoItems = listOf(
        PhotoItem(1001, "IMG_20261201_Sunset.jpg", "photo", 4_320_000L, 1764580000L, 4032, 3024, 1001, "k1"),
        PhotoItem(1002, "IMG_20261128_Kyoto.jpg", "photo", 5_180_000L, 1764320000L, 4032, 3024, 1002, "k2"),
        PhotoItem(1003, "VID_20261124_Drone.mp4", "video", 84_500_000L, 1764000000L, 3840, 2160, 1003, "k3"),
        PhotoItem(1004, "IMG_20261119_Coffee.jpg", "photo", 3_210_000L, 1763500000L, 3024, 4032, 1004, "k4"),
        PhotoItem(1005, "IMG_20261115_Harbor.jpg", "photo", 4_890_000L, 1763200000L, 4032, 3024, 1005, "k5"),
        PhotoItem(1006, "IMG_20261111_Snow.jpg", "photo", 6_120_000L, 1762800000L, 4032, 3024, 1006, "k6"),
        PhotoItem(1007, "IMG_20261108_Night.jpg", "photo", 4_050_000L, 1762500000L, 4032, 3024, 1007, "k7"),
        PhotoItem(1008, "IMG_20261102_Forest.jpg", "photo", 5_440_000L, 1762000000L, 4032, 3024, 1008, "k8"),
        PhotoItem(1009, "VID_20261029_Coast.mov", "video", 62_100_000L, 1761700000L, 3840, 2160, 1009, "k9"),
    )

    val photoFolders = listOf(
        PhotoFolder(11, "2026 旅行记录", 0, false, PhotoSpace.PERSONAL, 1001, "k1"),
        PhotoFolder(12, "手机自动备份", 0, false, PhotoSpace.PERSONAL, 1002, "k2"),
        PhotoFolder(13, "航拍素材", 0, false, PhotoSpace.PERSONAL, 1003, "k3"),
        PhotoFolder(14, "家庭相册", 0, true, PhotoSpace.PERSONAL, 1005, "k5"),
    )

    val photoAlbums = listOf(
        PhotoAlbum(21, "京都秋色 2026", 128, true, 1002, "k2"),
        PhotoAlbum(22, "美食与咖啡", 64, false, 1004, "k4"),
        PhotoAlbum(23, "海边日落合集", 92, true, 1001, "k1"),
    )

    fun gradientPngBytes(unitId: Long): ByteArray {
        val palettes = listOf(
            intArrayOf(0xFFFF7E5F.toInt(), 0xFFFEB47B.toInt()),
            intArrayOf(0xFF1E3C72.toInt(), 0xFF2A5298.toInt()),
            intArrayOf(0xFF11998E.toInt(), 0xFF38EF7D.toInt()),
            intArrayOf(0xFF654EA3.toInt(), 0xFFEAAFC8.toInt()),
            intArrayOf(0xFF0F2027.toInt(), 0xFF2C5364.toInt()),
            intArrayOf(0xFF2193B0.toInt(), 0xFF6DD5ED.toInt()),
        )
        val colors = palettes[(unitId % palettes.size).toInt().coerceAtLeast(0)]
        val bmp = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 160f, 160f, colors[0], colors[1], Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, 160f, 160f, paint)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
        bmp.recycle()
        return out.toByteArray()
    }
}

internal class PreviewAuthRepository(
    loggedIn: Boolean = true,
) : AuthRepository {
    override val activeSession = MutableStateFlow(if (loggedIn) PreviewMockData.session else null)
    override val savedProfiles = MutableStateFlow(listOf(PreviewMockData.homeNas, PreviewMockData.studioNas))
    override val sessionExpiredMessage = MutableStateFlow<String?>(null)
    override val activeClient: SynologyApiClient? = null

    override suspend fun login(request: LoginRequest) = DsmResult.Success(PreviewMockData.session)
    override suspend fun loginWithSavedProfile(profileId: String, otpCode: String?) = DsmResult.Success(PreviewMockData.session)
    override fun deleteSavedProfile(profileId: String) = Unit
    override suspend fun handleSessionExpired(message: String) = Unit
    override fun clearSessionExpiredMessage() = Unit
    override suspend fun logout() = Unit
}

internal class PreviewDashboardRepository : DashboardRepository {
    override suspend fun fetchDashboard() = DsmResult.Success(PreviewMockData.dashboardSnapshot)
    override suspend fun listProcesses() = DsmResult.Success(
        listOf(
            ProcessInfo(1420, "emby-server", "running", 114, 820_000L),
            ProcessInfo(2091, "synofoto-index", "running", 62, 410_000L),
            ProcessInfo(904, "smbd", "sleeping", 21, 145_000L),
        ),
    )

    override suspend fun rebootNas() = DsmResult.Success(Unit)
    override suspend fun shutdownNas() = DsmResult.Success(Unit)
}

internal class PreviewFileStationRepository : FileStationRepository {
    override suspend fun listDirectory(
        path: String?,
        sortBy: FileSortBy,
        sortDirection: SortDirection,
    ): DsmResult<List<FileEntry>> = DsmResult.Success(
        listOf(
            FileEntry("video", "/video", true, 0L, 1764500000L, "admin", "4K 影音资料库"),
            FileEntry("photo", "/photo", true, 0L, 1764420000L, "admin", "Synology Photos 共享空间"),
            FileEntry("docker", "/docker", true, 0L, 1764380000L, "admin", "容器配置与 Compose"),
            FileEntry("homes", "/homes", true, 0L, 1764300000L, "admin", "用户个人目录"),
            FileEntry("docker-compose.yml", "/docker/docker-compose.yml", false, 3_420L, 1764510000L, "admin"),
            FileEntry("NAS-Backup-202612.tar.gz", "/backups/NAS-Backup-202612.tar.gz", false, 1_840_000_000L, 1764490000L, "admin"),
        ),
    )

    override suspend fun createFolder(parentPath: String, name: String) = DsmResult.Success(Unit)
    override suspend fun rename(path: String, newName: String) = DsmResult.Success(Unit)
    override suspend fun delete(path: String) = DsmResult.Success(Unit)
    override suspend fun listSharingLinks() = DsmResult.Success(
        listOf(SharedLink("lnk1", "京都秋色.zip", "/photo/京都秋色.zip", "https://nas.local/sharing/abc", "valid", "2026-12-31", true)),
    )

    override suspend fun createSharingLink(path: String, password: String?) =
        DsmResult.Success(SharedLink("lnk2", path.substringAfterLast('/'), path, "https://nas.local/sharing/new", "valid"))

    override suspend fun deleteSharingLink(linkId: String) = DsmResult.Success(Unit)
    override suspend fun readTextPreview(path: String) = DsmResult.Success("services:\n  emby:\n    image: emby/embyserver:latest")
}

internal class PreviewTransferRepository : TransferRepository {
    override val tasks: StateFlow<List<TransferTask>> = MutableStateFlow(
        listOf(
            TransferTask(
                id = "t1",
                fileName = "IMG_20261201_Sunset.jpg",
                remotePath = "/photo/IMG_20261201_Sunset.jpg",
                direction = TransferDirection.DOWNLOAD,
                status = TransferStatus.COMPLETED,
                sizeBytes = 4_320_000L,
                localPath = "/Downloads/IMG_20261201_Sunset.jpg",
            ),
        ),
    )

    override suspend fun downloadFile(remotePath: String, fileName: String) = tasks.value.first()
    override suspend fun uploadTextFile(destFolderPath: String, fileName: String, content: String) = tasks.value.first()
    override fun clearCompleted() = Unit
}

internal class PreviewPhotosRepository : PhotosRepository {
    override fun activeCacheNamespace() = "preview"

    override suspend fun listItems(
        space: PhotoSpace,
        albumId: Long?,
        folderId: Long?,
        offset: Int,
        limit: Int,
    ) = DsmResult.Success(PreviewMockData.photoItems)

    override suspend fun listAlbums(offset: Int, limit: Int) = DsmResult.Success(PreviewMockData.photoAlbums)

    override suspend fun listFolders(
        space: PhotoSpace,
        parentId: Long?,
        offset: Int,
        limit: Int,
    ) = DsmResult.Success(PreviewMockData.photoFolders)

    override suspend fun resolveFolderCover(space: PhotoSpace, folderId: Long) =
        PhotoCoverRef(unitId = 1001L + (folderId % 6), cacheKey = "k$folderId")

    override suspend fun fetchThumbnailBytes(
        space: PhotoSpace,
        unitId: Long,
        cacheKey: String,
        size: String,
    ) = DsmResult.Success(PreviewMockData.gradientPngBytes(unitId))

    override suspend fun fetchOriginalBytes(
        item: PhotoItem,
        onProgress: (loadedBytes: Long, totalBytes: Long) -> Unit,
    ): DsmResult<ByteArray> {
        val bytes = PreviewMockData.gradientPngBytes(item.unitId)
        onProgress(bytes.size.toLong(), bytes.size.toLong())
        return DsmResult.Success(bytes)
    }

    override suspend fun downloadOriginal(item: PhotoItem) = DsmResult.Success("/Downloads/${item.filename}")
}

internal class PreviewContainerRepository : ContainerRepository {
    override suspend fun listContainers() = DsmResult.Success(
        listOf(
            DockerContainer("emby-server", "emby/embyserver:4.10", "Up 14 days", true, 8.4, 1_120_000_000L, 6.8),
            DockerContainer("immich-server", "ghcr.io/immich-app/immich-server:release", "Up 6 days", true, 4.1, 780_000_000L, 4.7),
            DockerContainer("nginx-proxy-manager", "jc21/nginx-proxy-manager:latest", "Up 32 days", true, 0.4, 128_000_000L, 0.8),
            DockerContainer("qbittorrent", "linuxserver/qbittorrent:latest", "Exited (0) 2 hours ago", false, 0.0, 0L, 0.0),
        ),
    )

    override suspend fun start(name: String) = DsmResult.Success(Unit)
    override suspend fun stop(name: String) = DsmResult.Success(Unit)
    override suspend fun restart(name: String) = DsmResult.Success(Unit)
    override suspend fun forceStop(name: String) = DsmResult.Success(Unit)
    override suspend fun deleteContainer(name: String) = DsmResult.Success(Unit)
    override suspend fun fetchContainerDetail(name: String) = DsmResult.Success("Container: $name\nStatus: running")
    override suspend fun fetchLogs(name: String, limit: Int) = DsmResult.Success(
        listOf(DockerLogEntry("2026-12-04 11:40:01", "stdout", "Server started cleanly on :8096")),
    )

    override suspend fun listProjects() = DsmResult.Success(
        listOf(
            DockerProject("p1", "media-stack", "RUNNING", "/docker/media-stack", true, "services:\n  emby:\n    image: emby/embyserver:latest\n    ports:\n      - \"8096:8096\""),
            DockerProject("p2", "immich", "RUNNING", "/docker/immich", true, "services:\n  immich:\n    image: ghcr.io/immich-app/immich-server:release"),
            DockerProject("p3", "homelab-tools", "STOPPED", "/docker/homelab-tools", false, "services:\n  uptime-kuma:\n    image: louislam/uptime-kuma:1"),
        ),
    )

    override suspend fun getProject(id: String) = DsmResult.Success(
        DockerProject(id, "media-stack", "RUNNING", "/docker/media-stack", true, "services:\n  emby:\n    image: emby/embyserver:latest"),
    )

    override suspend fun createProject(name: String, sharePath: String, content: String) = DsmResult.Success(Unit)
    override suspend fun updateProject(id: String, content: String) = DsmResult.Success(Unit)
    override suspend fun startProject(id: String) = DsmResult.Success(Unit)
    override suspend fun stopProject(id: String) = DsmResult.Success(Unit)
    override suspend fun restartProject(id: String) = DsmResult.Success(Unit)
    override suspend fun buildProject(id: String) = DsmResult.Success(Unit)
    override suspend fun cleanProject(id: String) = DsmResult.Success(Unit)
    override suspend fun deleteProject(id: String) = DsmResult.Success(Unit)
    override suspend fun listImages() = DsmResult.Success(
        listOf(
            DockerImage("img1", "emby/embyserver", listOf("4.10", "latest"), 620_000_000L),
            DockerImage("img2", "ghcr.io/immich-app/immich-server", listOf("release"), 890_000_000L),
        ),
    )

    override suspend fun deleteImage(repository: String, tag: String) = DsmResult.Success(Unit)
    override suspend fun pullImage(repository: String, tag: String) = DsmResult.Success(Unit)
}

internal class PreviewControlPanelRepository : ControlPanelRepository {
    override suspend fun listTasks() = DsmResult.Success(
        listOf(
            ScheduledTask(1, "每日凌晨 Docker 配置快照", "root", "script", true, "2026-12-05 03:00"),
            ScheduledTask(2, "每周清理缩略图与回收站", "admin", "recycle", true, "2026-12-07 04:30"),
            ScheduledTask(3, "DDNS 证书自动续期", "root", "script", false, "已停用"),
        ),
    )

    override suspend fun runTask(taskId: Int) = DsmResult.Success(Unit)
    override suspend fun setTaskEnabled(taskId: Int, enabled: Boolean) = DsmResult.Success(Unit)
    override suspend fun listSharedFolders() = DsmResult.Success(
        listOf(
            SharedFolderInfo("video", "/volume1", "4K 影音资料库", true, false),
            SharedFolderInfo("photo", "/volume1", "家庭照片空间", true, false),
            SharedFolderInfo("vault", "/volume1", "加密重要文档", false, true),
        ),
    )

    override suspend fun listUsers() = DsmResult.Success(
        listOf(
            DsmUserInfo("admin", "系统管理员", "admin@home.local", "normal"),
            DsmUserInfo("family", "家庭共享账号", "family@home.local", "normal"),
        ),
    )

    override suspend fun getSshSettings() = DsmResult.Success(SshSettings(enabled = true, port = 2222, enableTelnet = false))
    override suspend fun setSshSettings(enabled: Boolean, port: Int, enableTelnet: Boolean) = DsmResult.Success(Unit)
}

internal class PreviewPreferencesRepository : PreferencesRepository {
    override val themeMode = MutableStateFlow(AppThemeMode.SYSTEM)
    override val language = MutableStateFlow(AppLanguage.ZH_HANS)
    override val autoCheckUpdates = MutableStateFlow(true)
    override val defaultProfileId = MutableStateFlow<String?>(PreviewMockData.homeNas.id)
    override val photosViewMode = MutableStateFlow("ALL")

    override fun setThemeMode(mode: AppThemeMode) { themeMode.value = mode }
    override fun setLanguage(language: AppLanguage) { this.language.value = language }
    override fun setAutoCheckUpdates(enabled: Boolean) { autoCheckUpdates.value = enabled }
    override fun setDefaultProfileId(profileId: String?) { defaultProfileId.value = profileId }
    override fun setPhotosViewMode(mode: String) { photosViewMode.value = mode }
    override fun getLastUpdateCheckEpochMs() = 0L
    override fun setLastUpdateCheckEpochMs(epochMs: Long) = Unit
    override fun getIgnoredUpdateVersion(): String? = null
    override fun setIgnoredUpdateVersion(versionTag: String?) = Unit
    override fun getUpdateEtag(): String? = null
    override fun setUpdateEtag(etag: String?) = Unit
}

internal class PreviewUpdateRepository : UpdateRepository {
    override val currentVersion = "0.5.1"
    override val supportsInAppInstall = true
    override val availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    override val installState = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)

    override suspend fun checkForUpdates(manual: Boolean) = UpdateCheckResult.UpToDate(currentVersion)
    override suspend fun installOrOpenUpdate(info: AppUpdateInfo) = Unit
    override fun ignoreVersion(versionTag: String) = Unit
    override fun dismissUpdatePrompt() = Unit
    override fun resetInstallState() = Unit
}
