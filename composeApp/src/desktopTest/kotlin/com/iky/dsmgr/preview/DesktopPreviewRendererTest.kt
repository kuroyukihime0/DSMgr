package com.iky.dsmgr.preview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.OpsHubScreen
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
import com.iky.dsmgr.core.ui.components.FullScreenOverlayState
import com.iky.dsmgr.core.ui.components.LocalFullScreenOverlay
import com.iky.dsmgr.core.ui.i18n.LocalStrings
import com.iky.dsmgr.core.ui.i18n.StringsZhHans
import com.iky.dsmgr.core.ui.theme.DsmgrTheme
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.LocalIsCompactScreen
import com.iky.dsmgr.feature.auth.AuthScreen
import com.iky.dsmgr.feature.controlpanel.ControlPanelScreen
import com.iky.dsmgr.feature.dashboard.DashboardScreen
import com.iky.dsmgr.feature.docker.DockerScreen
import com.iky.dsmgr.feature.files.FilesScreen
import com.iky.dsmgr.feature.photos.PhotosScreen
import com.iky.dsmgr.feature.settings.SettingsScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Shader
import java.io.File
import kotlin.test.Test

class DesktopPreviewRendererTest {

    @Test
    fun renderMockPreviewsWhenRequested() {
        val outDirPath = System.getProperty("dsmgr.preview.outDir")?.takeIf { it.isNotBlank() }
            ?: System.getenv("DSMGR_PREVIEW_OUT_DIR")?.takeIf { it.isNotBlank() }
            ?: return
        val outDir = File(outDirPath).apply { mkdirs() }

        renderPng(File(outDir, "01_auth_light.png"), 390, 844, darkTheme = false, isCompact = true) {
            AuthScreen(
                authRepository = remember { MockAuthRepo(loggedIn = false) },
                preferencesRepository = remember { MockPrefsRepo() },
            )
        }
        renderPng(File(outDir, "02_dashboard_light.png"), 390, 844, darkTheme = false, isCompact = true) {
            DashboardScreen(
                onOpenQuickTool = {},
                authRepository = remember { MockAuthRepo() },
                dashboardRepository = remember { MockDashboardRepo() },
            )
        }
        renderPng(File(outDir, "03_dashboard_dark.png"), 390, 844, darkTheme = true, isCompact = true) {
            DashboardScreen(
                onOpenQuickTool = {},
                authRepository = remember { MockAuthRepo() },
                dashboardRepository = remember { MockDashboardRepo() },
            )
        }
        renderPng(File(outDir, "04_dashboard_desktop.png"), 1140, 760, darkTheme = false, isCompact = false) {
            DashboardScreen(
                onOpenQuickTool = {},
                authRepository = remember { MockAuthRepo() },
                dashboardRepository = remember { MockDashboardRepo() },
            )
        }
        renderPng(File(outDir, "05_files.png"), 390, 844, darkTheme = false, isCompact = true) {
            FilesScreen(
                fileStationRepository = remember { MockFileRepo() },
                transferRepository = remember { MockTransferRepo() },
            )
        }
        renderPng(File(outDir, "06_photos.png"), 390, 844, darkTheme = false, isCompact = true, settleFrames = 8, sleepMs = 40L) {
            PhotosScreen(
                photosRepository = remember { MockPhotosRepo() },
                preferencesRepository = remember { MockPrefsRepo() },
            )
        }
        renderPng(File(outDir, "07_docker.png"), 390, 844, darkTheme = false, isCompact = true) {
            DockerScreen(
                containerRepository = remember { MockDockerRepo() },
            )
        }
        renderPng(File(outDir, "08_controlpanel.png"), 390, 844, darkTheme = false, isCompact = true) {
            ControlPanelScreen(
                repository = remember { MockControlPanelRepo() },
            )
        }
        renderPng(File(outDir, "09_opshub.png"), 390, 844, darkTheme = false, isCompact = true) {
            OpsHubScreen(
                onOpenTool = {},
                authRepository = remember { MockAuthRepo() },
            )
        }
        renderPng(File(outDir, "10_settings.png"), 390, 844, darkTheme = false, isCompact = true) {
            SettingsScreen(
                authRepository = remember { MockAuthRepo() },
                dashboardRepository = remember { MockDashboardRepo() },
                preferencesRepository = remember { MockPrefsRepo() },
                updateRepository = remember { MockUpdateRepo() },
            )
        }
    }

    private fun renderPng(
        outputFile: File,
        widthDp: Int,
        heightDp: Int,
        darkTheme: Boolean,
        isCompact: Boolean,
        settleFrames: Int = 4,
        sleepMs: Long = 20L,
        content: @Composable () -> Unit,
    ) {
        val density = 2f
        val scene = ImageComposeScene(
            width = (widthDp * density).toInt(),
            height = (heightDp * density).toInt(),
            density = Density(density),
            coroutineContext = Dispatchers.Unconfined,
        ) {
            val overlayState = remember { FullScreenOverlayState() }
            CompositionLocalProvider(
                LocalStrings provides StringsZhHans,
                LocalIsCompactScreen provides isCompact,
                LocalFloatingBarBottomPadding provides if (isCompact) 24.dp else 16.dp,
                LocalFullScreenOverlay provides overlayState,
            ) {
                DsmgrTheme(darkTheme = darkTheme) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            content()
                            overlayState.content?.invoke()
                        }
                    }
                }
            }
        }
        try {
            var img = scene.render(0L)
            for (frame in 1..settleFrames) {
                if (sleepMs > 0L) Thread.sleep(sleepMs)
                img = scene.render(frame * 16_000_000L)
            }
            val data = img.encodeToData(EncodedImageFormat.PNG)
                ?: error("Failed to encode PNG for ${outputFile.name}")
            outputFile.writeBytes(data.bytes)
        } finally {
            scene.close()
        }
    }
}

private object DesktopMockData {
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
            StorageVolumeInfo("volume_1", "存储空间 1（主力影音）", "normal", "btrfs", 16_000_000_000_000L, 10_420_000_000_000L),
            StorageVolumeInfo("volume_2", "存储空间 2（NVMe Docker）", "normal", "btrfs", 2_000_000_000_000L, 740_000_000_000L),
        ),
        pools = listOf(
            StoragePoolInfo("storage_pool_1", "normal", "SHR (Btrfs)"),
            StoragePoolInfo("storage_pool_2", "normal", "RAID 1 NVMe"),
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
        PhotoItem(1010, "IMG_20261021_Alps.jpg", "photo", 4_770_000L, 1761000000L, 4032, 3024, 1010, "k10"),
        PhotoItem(1011, "IMG_20261015_Lake.jpg", "photo", 5_010_000L, 1760500000L, 4032, 3024, 1011, "k11"),
        PhotoItem(1012, "IMG_20261010_City.jpg", "photo", 3_880_000L, 1760000000L, 4032, 3024, 1012, "k12"),
    )

    fun skiaGradientPng(unitId: Long): ByteArray {
        val palettes = listOf(
            intArrayOf(0xFFFF7E5F.toInt(), 0xFFFEB47B.toInt()),
            intArrayOf(0xFF1E3C72.toInt(), 0xFF2A5298.toInt()),
            intArrayOf(0xFF11998E.toInt(), 0xFF38EF7D.toInt()),
            intArrayOf(0xFF654EA3.toInt(), 0xFFEAAFC8.toInt()),
            intArrayOf(0xFF0F2027.toInt(), 0xFF2C5364.toInt()),
            intArrayOf(0xFF2193B0.toInt(), 0xFF6DD5ED.toInt()),
        )
        val colors = palettes[(unitId % palettes.size).toInt().coerceAtLeast(0)]
        val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(200, 200)
        val canvas = surface.canvas
        val paint = Paint().apply {
            shader = Shader.makeLinearGradient(0f, 0f, 200f, 200f, colors)
        }
        canvas.drawRect(Rect.makeWH(200f, 200f), paint)
        val sunPaint = Paint().apply { color = 0x44FFFFFF }
        canvas.drawCircle(145f, 55f, 28f, sunPaint)
        val encoded = surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)
        return encoded?.bytes ?: ByteArray(0)
    }
}

private class MockAuthRepo(loggedIn: Boolean = true) : AuthRepository {
    override val activeSession = MutableStateFlow(if (loggedIn) DesktopMockData.session else null)
    override val savedProfiles = MutableStateFlow(listOf(DesktopMockData.homeNas, DesktopMockData.studioNas))
    override val sessionExpiredMessage = MutableStateFlow<String?>(null)
    override val activeClient: SynologyApiClient? = null
    override suspend fun login(request: LoginRequest) = DsmResult.Success(DesktopMockData.session)
    override suspend fun loginWithSavedProfile(profileId: String, otpCode: String?) = DsmResult.Success(DesktopMockData.session)
    override fun deleteSavedProfile(profileId: String) = Unit
    override suspend fun handleSessionExpired(message: String) = Unit
    override fun clearSessionExpiredMessage() = Unit
    override suspend fun logout() = Unit
}

private class MockDashboardRepo : DashboardRepository {
    override suspend fun fetchDashboard() = DsmResult.Success(DesktopMockData.dashboardSnapshot)
    override suspend fun listProcesses() = DsmResult.Success(
        listOf(
            ProcessInfo(1420, "emby-server", "running", 114, 820_000L),
            ProcessInfo(2091, "synofoto-index", "running", 62, 410_000L),
        ),
    )
    override suspend fun rebootNas() = DsmResult.Success(Unit)
    override suspend fun shutdownNas() = DsmResult.Success(Unit)
}

private class MockFileRepo : FileStationRepository {
    override suspend fun listDirectory(path: String?, sortBy: FileSortBy, sortDirection: SortDirection) = DsmResult.Success(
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
    override suspend fun listSharingLinks() = DsmResult.Success(emptyList<SharedLink>())
    override suspend fun createSharingLink(path: String, password: String?) = DsmResult.Success(SharedLink("1", "link", path, "https://nas/s/1"))
    override suspend fun deleteSharingLink(linkId: String) = DsmResult.Success(Unit)
    override suspend fun readTextPreview(path: String) = DsmResult.Success("services:\n  emby:\n    image: emby/embyserver:latest")
}

private class MockTransferRepo : TransferRepository {
    override val tasks: StateFlow<List<TransferTask>> = MutableStateFlow(
        listOf(TransferTask("t1", "IMG_20261201_Sunset.jpg", "/photo/IMG_20261201_Sunset.jpg", TransferDirection.DOWNLOAD, TransferStatus.COMPLETED, 4_320_000L)),
    )
    override suspend fun downloadFile(remotePath: String, fileName: String) = tasks.value.first()
    override suspend fun uploadTextFile(destFolderPath: String, fileName: String, content: String) = tasks.value.first()
    override fun clearCompleted() = Unit
}

private class MockPhotosRepo : PhotosRepository {
    override fun activeCacheNamespace() = "desktop-preview"
    override suspend fun listItems(space: PhotoSpace, albumId: Long?, folderId: Long?, offset: Int, limit: Int) = DsmResult.Success(DesktopMockData.photoItems)
    override suspend fun listAlbums(offset: Int, limit: Int) = DsmResult.Success(listOf(PhotoAlbum(1, "京都秋色 2026", 128, true, 1002, "k2")))
    override suspend fun listFolders(space: PhotoSpace, parentId: Long?, offset: Int, limit: Int) = DsmResult.Success(listOf(PhotoFolder(11, "2026 旅行记录", 0, false, PhotoSpace.PERSONAL, 1001, "k1")))
    override suspend fun resolveFolderCover(space: PhotoSpace, folderId: Long) = PhotoCoverRef(1001L, "k1")
    override suspend fun fetchThumbnailBytes(space: PhotoSpace, unitId: Long, cacheKey: String, size: String) = DsmResult.Success(DesktopMockData.skiaGradientPng(unitId))
    override suspend fun fetchOriginalBytes(item: PhotoItem, onProgress: (Long, Long) -> Unit) = DsmResult.Success(DesktopMockData.skiaGradientPng(item.unitId))
    override suspend fun downloadOriginal(item: PhotoItem) = DsmResult.Success("/Downloads/${item.filename}")
}

private class MockDockerRepo : ContainerRepository {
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
    override suspend fun fetchContainerDetail(name: String) = DsmResult.Success("running")
    override suspend fun fetchLogs(name: String, limit: Int) = DsmResult.Success(emptyList<DockerLogEntry>())
    override suspend fun listProjects() = DsmResult.Success(listOf(DockerProject("p1", "media-stack", "RUNNING", "/docker/media-stack", true)))
    override suspend fun getProject(id: String) = DsmResult.Success(DockerProject(id, "media-stack", "RUNNING", "/docker/media-stack", true))
    override suspend fun createProject(name: String, sharePath: String, content: String) = DsmResult.Success(Unit)
    override suspend fun updateProject(id: String, content: String) = DsmResult.Success(Unit)
    override suspend fun startProject(id: String) = DsmResult.Success(Unit)
    override suspend fun stopProject(id: String) = DsmResult.Success(Unit)
    override suspend fun restartProject(id: String) = DsmResult.Success(Unit)
    override suspend fun buildProject(id: String) = DsmResult.Success(Unit)
    override suspend fun cleanProject(id: String) = DsmResult.Success(Unit)
    override suspend fun deleteProject(id: String) = DsmResult.Success(Unit)
    override suspend fun listImages() = DsmResult.Success(listOf(DockerImage("i1", "emby/embyserver", listOf("4.10"), 620_000_000L)))
    override suspend fun deleteImage(repository: String, tag: String) = DsmResult.Success(Unit)
    override suspend fun pullImage(repository: String, tag: String) = DsmResult.Success(Unit)
}

private class MockControlPanelRepo : ControlPanelRepository {
    override suspend fun listTasks() = DsmResult.Success(
        listOf(
            ScheduledTask(1, "每日凌晨 Docker 配置快照", "root", "script", true, "2026-12-05 03:00"),
            ScheduledTask(2, "每周清理缩略图与回收站", "admin", "recycle", true, "2026-12-07 04:30"),
            ScheduledTask(3, "DDNS 证书自动续期", "root", "script", false, "已停用"),
        ),
    )
    override suspend fun runTask(taskId: Int) = DsmResult.Success(Unit)
    override suspend fun setTaskEnabled(taskId: Int, enabled: Boolean) = DsmResult.Success(Unit)
    override suspend fun listSharedFolders() = DsmResult.Success(listOf(SharedFolderInfo("video", "/volume1", "4K 影音", true, false)))
    override suspend fun listUsers() = DsmResult.Success(listOf(DsmUserInfo("admin", "系统管理员", "admin@home.local", "normal")))
    override suspend fun getSshSettings() = DsmResult.Success(SshSettings(true, 2222, false))
    override suspend fun setSshSettings(enabled: Boolean, port: Int, enableTelnet: Boolean) = DsmResult.Success(Unit)
}

private class MockPrefsRepo : PreferencesRepository {
    override val themeMode = MutableStateFlow(AppThemeMode.SYSTEM)
    override val language = MutableStateFlow(AppLanguage.ZH_HANS)
    override val autoCheckUpdates = MutableStateFlow(true)
    override val defaultProfileId = MutableStateFlow<String?>(DesktopMockData.homeNas.id)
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

private class MockUpdateRepo : UpdateRepository {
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
