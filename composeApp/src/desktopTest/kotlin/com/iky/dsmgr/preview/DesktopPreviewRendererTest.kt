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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iky.dsmgr.OpsHubScreen
import com.iky.dsmgr.agent.AgentOverlayScreen
import com.iky.dsmgr.core.api.ContainerTerminalSession
import com.iky.dsmgr.core.api.SynologyApiClient
import com.iky.dsmgr.core.api.TerminalConnectionState
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.ContainerRepository
import com.iky.dsmgr.core.data.ControlPanelRepository
import com.iky.dsmgr.core.data.DashboardRepository
import com.iky.dsmgr.core.data.DownloadStationRepository
import com.iky.dsmgr.core.data.FileStationRepository
import com.iky.dsmgr.core.data.PackageRepository
import com.iky.dsmgr.core.data.PhotoCoverRef
import com.iky.dsmgr.core.data.PhotosRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.data.StorageRepository
import com.iky.dsmgr.core.data.TransferRepository
import com.iky.dsmgr.core.data.UpdateRepository
import com.iky.dsmgr.core.data.VmmRepository
import com.iky.dsmgr.core.data.agent.DsmAgentService
import com.iky.dsmgr.core.model.AgentContextUsage
import com.iky.dsmgr.core.model.AgentMessage
import com.iky.dsmgr.core.model.AgentRole
import com.iky.dsmgr.core.model.AgentSessionStats
import com.iky.dsmgr.core.model.AgentSessionSummary
import com.iky.dsmgr.core.model.AgentToolCallRecord
import com.iky.dsmgr.core.model.AgentToolCallStatus
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.AiProviderConfig
import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.AppThemeMode
import com.iky.dsmgr.core.model.AppUpdateInfo
import com.iky.dsmgr.core.model.AuthSession
import com.iky.dsmgr.core.model.ConnectedUser
import com.iky.dsmgr.core.model.DashboardSnapshot
import com.iky.dsmgr.core.model.DiskDriveInfo
import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DownloadTask
import com.iky.dsmgr.core.model.DsmCapabilities
import com.iky.dsmgr.core.model.DsmNotification
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.DsmSystemInfo
import com.iky.dsmgr.core.model.DsmUserInfo
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.FileSortBy
import com.iky.dsmgr.core.model.InstalledPackage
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
import com.iky.dsmgr.core.model.SsdCacheInfo
import com.iky.dsmgr.core.model.SshSettings
import com.iky.dsmgr.core.model.SslPolicy
import com.iky.dsmgr.core.model.StorageOverviewSnapshot
import com.iky.dsmgr.core.model.StoragePoolInfo
import com.iky.dsmgr.core.model.StorageVolumeInfo
import com.iky.dsmgr.core.model.SystemUtilization
import com.iky.dsmgr.core.model.TransferDirection
import com.iky.dsmgr.core.model.TransferStatus
import com.iky.dsmgr.core.model.TransferTask
import com.iky.dsmgr.core.model.UpdateCheckResult
import com.iky.dsmgr.core.model.UpdateInstallState
import com.iky.dsmgr.core.model.VmmGuest
import com.iky.dsmgr.core.ui.components.FullScreenOverlayState
import com.iky.dsmgr.core.ui.components.LocalFullScreenOverlay
import com.iky.dsmgr.core.ui.i18n.LocalStrings
import com.iky.dsmgr.core.ui.i18n.StringsZhHans
import com.iky.dsmgr.core.ui.theme.DsmgrTheme
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.LocalIsCompactScreen
import com.iky.dsmgr.core.ui.theme.LocalPollingPaused
import com.iky.dsmgr.feature.auth.AuthScreen
import com.iky.dsmgr.feature.controlpanel.ControlPanelScreen
import com.iky.dsmgr.feature.dashboard.DashboardScreen
import com.iky.dsmgr.feature.docker.ContainerTerminalOverlay
import com.iky.dsmgr.feature.docker.DockerScreen
import com.iky.dsmgr.feature.downloadstation.DownloadStationScreen
import com.iky.dsmgr.feature.files.FilesScreen
import com.iky.dsmgr.feature.packages.PackagesScreen
import com.iky.dsmgr.feature.photos.PhotoFullScreenPreview
import com.iky.dsmgr.feature.photos.PhotosScreen
import com.iky.dsmgr.feature.settings.SettingsScreen
import com.iky.dsmgr.feature.storage.StorageScreen
import com.iky.dsmgr.feature.vmm.VmmScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface as SkiaSurface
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
                onOpenAiAssistant = {},
                authRepository = remember { MockAuthRepo() },
                dashboardRepository = remember { MockDashboardRepo() },
                controlPanelRepository = remember { MockControlPanelRepo() },
            )
        }
        renderPng(File(outDir, "03_dashboard_dark.png"), 390, 844, darkTheme = true, isCompact = true) {
            DashboardScreen(
                onOpenQuickTool = {},
                onOpenAiAssistant = {},
                authRepository = remember { MockAuthRepo() },
                dashboardRepository = remember { MockDashboardRepo() },
                controlPanelRepository = remember { MockControlPanelRepo() },
            )
        }
        renderPng(File(outDir, "04_dashboard_desktop.png"), 1140, 760, darkTheme = false, isCompact = false) {
            DashboardScreen(
                onOpenQuickTool = {},
                onOpenAiAssistant = {},
                authRepository = remember { MockAuthRepo() },
                dashboardRepository = remember { MockDashboardRepo() },
                controlPanelRepository = remember { MockControlPanelRepo() },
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
                onAskAi = {},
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
                onOpenAiAssistant = {},
                authRepository = remember { MockAuthRepo() },
            )
        }
        renderPng(File(outDir, "10_settings.png"), 390, 844, darkTheme = false, isCompact = true) {
            SettingsScreen(
                authRepository = remember { MockAuthRepo() },
                dashboardRepository = remember { MockDashboardRepo() },
                preferencesRepository = remember { MockPrefsRepo() },
                updateRepository = remember { MockUpdateRepo() },
                photosRepository = remember { MockPhotosRepo() },
            )
        }
        renderPng(File(outDir, "11_photo_detail.png"), 390, 844, darkTheme = true, isCompact = true, settleFrames = 10, sleepMs = 50L) {
            PhotoFullScreenPreview(
                items = DesktopMockData.photoItems,
                initialIndex = 0,
                photosRepository = remember { MockPhotosRepo() },
            )
        }
        renderPng(File(outDir, "12_docker_terminal.png"), 390, 844, darkTheme = true, isCompact = true, settleFrames = 8, sleepMs = 40L) {
            ContainerTerminalOverlay(
                containerName = "emby-server",
                entryCommand = "/bin/bash",
                containerRepository = remember { MockDockerRepo() },
                s = StringsZhHans,
                onDismiss = {},
            )
        }
        renderPng(File(outDir, "13_ai_agent.png"), 390, 844, darkTheme = false, isCompact = true, settleFrames = 6, sleepMs = 30L) {
            AgentOverlayScreen(
                onDismiss = {},
                agentService = remember { MockAgentService() },
                preferencesRepository = remember { MockPrefsRepo() },
            )
        }
        renderPng(File(outDir, "14_storage.png"), 390, 844, darkTheme = false, isCompact = true) {
            StorageScreen(
                onAskAi = {},
                storageRepository = remember { MockStorageRepo() },
            )
        }
        renderPng(File(outDir, "15_packages.png"), 390, 844, darkTheme = false, isCompact = true) {
            PackagesScreen(
                packageRepository = remember { MockPackageRepo() },
            )
        }
        renderPng(File(outDir, "16_downloads.png"), 390, 844, darkTheme = false, isCompact = true, pollingPaused = false) {
            DownloadStationScreen(
                repository = remember { MockDownloadRepo() },
            )
        }
        renderPng(File(outDir, "17_vmm.png"), 390, 844, darkTheme = false, isCompact = true) {
            VmmScreen(
                vmmRepository = remember { MockVmmRepo() },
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
        pollingPaused: Boolean = true,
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
            val testLifecycleOwner = remember {
                object : LifecycleOwner {
                    override val lifecycle: Lifecycle =
                        LifecycleRegistry.createUnsafe(this).apply {
                            currentState = Lifecycle.State.STARTED
                        }
                }
            }
            CompositionLocalProvider(
                LocalLifecycleOwner provides testLifecycleOwner,
                LocalPollingPaused provides pollingPaused,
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
        dsmVersion = "DSM 7.3.1-72806 Update 2",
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
        dsmVersion = "DSM 7.3.1",
        model = "DS1621+",
        quickConnectId = "studio-nas",
    )
    val systemInfo = DsmSystemInfo(
        model = "DS923+",
        versionString = "DSM 7.3.1-72806 Update 2",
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
        PhotoItem(1001, "IMG_20261205_Sunset.jpg", "photo", 4_320_000L, 1796428800L, 4032, 3024, 1001, "k1"),
        PhotoItem(1002, "IMG_20261202_Kyoto.jpg", "photo", 5_180_000L, 1796169600L, 4032, 3024, 1002, "k2"),
        PhotoItem(1003, "VID_20261201_Drone.mp4", "video", 84_500_000L, 1796083200L, 3840, 2160, 1003, "k3"),
        PhotoItem(1004, "IMG_20261124_Coffee.jpg", "photo", 3_210_000L, 1795478400L, 3024, 4032, 1004, "k4"),
        PhotoItem(1005, "IMG_20261119_Harbor.jpg", "photo", 4_890_000L, 1795046400L, 4032, 3024, 1005, "k5"),
        PhotoItem(1006, "IMG_20261115_Snow.jpg", "photo", 6_120_000L, 1794700800L, 4032, 3024, 1006, "k6"),
        PhotoItem(1007, "IMG_20261108_Night.jpg", "photo", 4_050_000L, 1794096000L, 4032, 3024, 1007, "k7"),
        PhotoItem(1008, "IMG_20261029_Forest.jpg", "photo", 5_440_000L, 1793232000L, 4032, 3024, 1008, "k8"),
        PhotoItem(1009, "VID_20261021_Coast.mov", "video", 62_100_000L, 1792540800L, 3840, 2160, 1009, "k9"),
        PhotoItem(1010, "IMG_20261015_Alps.jpg", "photo", 4_770_000L, 1792022400L, 4032, 3024, 1010, "k10"),
        PhotoItem(1011, "IMG_20260918_Lake.jpg", "photo", 5_010_000L, 1789689600L, 4032, 3024, 1011, "k11"),
        PhotoItem(1012, "IMG_20260910_City.jpg", "photo", 3_880_000L, 1788998400L, 4032, 3024, 1012, "k12"),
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
        val surface = SkiaSurface.makeRasterN32Premul(200, 200)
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
    override fun openTerminal(containerName: String, command: String?, scope: CoroutineScope): ContainerTerminalSession =
        object : ContainerTerminalSession {
            override val containerName = containerName
            override val entryCommand = command
            override val state: StateFlow<TerminalConnectionState> = MutableStateFlow(TerminalConnectionState.Connected)
            override val outputChunks: Flow<String> = flowOf(
                "\u001B[1;32mroot@emby-server\u001B[0m:\u001B[1;34m/config\u001B[0m# uname -a\r\n" +
                    "Linux emby-server 5.10.55+ #86009 SMP x86_64 GNU/Linux\r\n" +
                    "\u001B[1;32mroot@emby-server\u001B[0m:\u001B[1;34m/config\u001B[0m# ls -lh /config\r\n" +
                    "total 48K\r\n" +
                    "drwxr-xr-x 6 emby emby 4.0K Dec  4 18:10 \u001B[1;34mcache\u001B[0m\r\n" +
                    "drwxr-xr-x 4 emby emby 4.0K Dec  4 17:42 \u001B[1;34mconfig\u001B[0m\r\n" +
                    "drwxr-xr-x 5 emby emby 4.0K Dec  4 18:55 \u001B[1;34mdata\u001B[0m\r\n" +
                    "drwxr-xr-x 2 emby emby 4.0K Dec  4 18:00 \u001B[1;34mlogs\u001B[0m\r\n" +
                    "\u001B[1;32mroot@emby-server\u001B[0m:\u001B[1;34m/config\u001B[0m# tail -n 3 logs/embyserver.txt\r\n" +
                    "2026-12-04 18:55:11.204 \u001B[36mInfo\u001B[0m Server: Library scan completed in 1.4s\r\n" +
                    "2026-12-04 18:55:14.889 \u001B[32mInfo\u001B[0m HttpServer: Listening on :8096 (HTTP/2)\r\n" +
                    "2026-12-04 18:55:18.012 \u001B[33mInfo\u001B[0m Transcoder: VAAPI hardware accel ready\r\n" +
                    "\u001B[1;32mroot@emby-server\u001B[0m:\u001B[1;34m/config\u001B[0m# ",
            )
            override suspend fun sendInput(text: String) = Unit
            override suspend fun resize(rows: Int, cols: Int) = Unit
            override suspend fun forceAttach() = Unit
            override suspend fun close() = Unit
        }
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
    override suspend fun listNotifications() = DsmResult.Success(
        listOf(
            DsmNotification("n1", "存储空间健康报告", "存储空间 1 月度 S.M.A.R.T. 检测完成，所有硬盘状态正常。", 1796515200L, "info"),
            DsmNotification("n2", "套件更新可用", "Container Manager 与 Synology Photos 有新版本可供更新。", 1796480000L, "warning"),
        ),
    )
}

private class MockPrefsRepo : PreferencesRepository {
    override val themeMode = MutableStateFlow(AppThemeMode.SYSTEM)
    override val language = MutableStateFlow(AppLanguage.ZH_HANS)
    override val autoCheckUpdates = MutableStateFlow(true)
    override val defaultProfileId = MutableStateFlow<String?>(DesktopMockData.homeNas.id)
    override val photosViewMode = MutableStateFlow("ALL")
    override val aiConfig = MutableStateFlow(
        AiProviderConfig(
            baseUrl = "https://api.deepseek.com/v1",
            apiKey = "sk-preview-demo",
            model = "deepseek-chat",
            contextWindowTokens = 272_000,
        ),
    )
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
    override val currentVersion = "1.6.0"
    override val supportsInAppInstall = true
    override val availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    override val installState = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)
    override suspend fun checkForUpdates(manual: Boolean) = UpdateCheckResult.UpToDate(currentVersion)
    override suspend fun installOrOpenUpdate(info: AppUpdateInfo) = Unit
    override fun ignoreVersion(versionTag: String) = Unit
    override fun dismissUpdatePrompt() = Unit
    override fun resetInstallState() = Unit
}

private class MockAgentService : DsmAgentService {
    override val messages: StateFlow<List<AgentMessage>> = MutableStateFlow(
        listOf(
            AgentMessage(
                id = "u_1",
                role = AgentRole.USER,
                text = "帮我巡检一下 NAS 存储与硬盘温度，并检查容器运行状态",
            ),
            AgentMessage(
                id = "a_2",
                role = AgentRole.ASSISTANT,
                toolCalls = listOf(
                    AgentToolCallRecord(
                        id = "tc_1",
                        toolName = "get_storage_health",
                        displayTitle = "查询存储空间与硬盘健康",
                        argumentsSummary = "获取存储池、卷与各硬盘温度/SMART 健康状态",
                        argumentsPreview = "{}",
                        risk = AgentToolRisk.READ_ONLY,
                        status = AgentToolCallStatus.SUCCEEDED,
                        resultText = "Volume 1 (Btrfs): 7.12 TB / 14.55 TB (48%)\nDisk 1: 36°C normal\nDisk 2: 38°C normal",
                    ),
                    AgentToolCallRecord(
                        id = "tc_2",
                        toolName = "list_containers",
                        displayTitle = "列出 Docker 容器",
                        argumentsSummary = "获取所有容器及运行状态",
                        argumentsPreview = "{}",
                        risk = AgentToolRisk.READ_ONLY,
                        status = AgentToolCallStatus.SUCCEEDED,
                        resultText = "4 containers (3 running, 1 stopped)",
                    ),
                ),
                text = """
                    ## NAS 健康巡检报告

                    | 检查项 | 实时状态 | 结论 |
                    |---|---|---|
                    | CPU / 内存 | **18%** / `6.4 GB` | 负载平稳 |
                    | 物理硬盘温度 | `36°C` ~ `38°C` | SMART 正常 |
                    | 存储卷 1 | `7.12 / 14.55 TB` | 48% 充裕 |
                    | Docker 容器 | 3 运行 / 1 已停止 | `qbittorrent` 已退出 |

                    > 提示：`qbittorrent` 已于 2 小时前退出，如需自动拉起可直接点击下方确认。
                """.trimIndent(),
            ),
        ),
    )
    override val isBusy: StateFlow<Boolean> = MutableStateFlow(false)
    override val isStreaming: StateFlow<Boolean> = MutableStateFlow(false)
    override val sessions: StateFlow<List<AgentSessionSummary>> = MutableStateFlow(
        listOf(
            AgentSessionSummary("s1", "NAS 存储与容器健康巡检", 1764500000L, 2, 14_200, isActive = true),
            AgentSessionSummary("s2", "排查 nginx 502 日志", 1764420000L, 6, 38_400, isActive = false),
        ),
    )
    override val activeSessionId: StateFlow<String?> = MutableStateFlow("s1")
    override val contextUsage: StateFlow<AgentContextUsage> = MutableStateFlow(
        AgentContextUsage(estimatedTokens = 14_200, contextWindowTokens = 272_000, compactionCount = 0),
    )
    override val sessionStats: StateFlow<AgentSessionStats> = MutableStateFlow(
        AgentSessionStats(
            requestRounds = 2,
            lastInputTokens = 8_400,
            lastOutputTokens = 520,
            lastCachedTokens = 5_200,
            totalInputTokens = 14_200L,
            totalOutputTokens = 890L,
            totalCachedTokens = 8_600L,
            usageReportedByApi = true,
            lastTokensPerSecond = 68.4f,
            toolCallCounts = mapOf("get_storage_health" to 1, "list_containers" to 1),
        ),
    )
    override fun sendMessage(userPrompt: String) = Unit
    override fun retryLastTurn() = Unit
    override fun continueInterruptedTurn() = Unit
    override fun approveToolCall(callId: String, approved: Boolean) = Unit
    override fun stop() = Unit
    override fun clearConversation() = Unit
    override fun createNewSession() = Unit
    override fun selectSession(sessionId: String) = Unit
    override fun deleteSession(sessionId: String) = Unit
    override fun compactConversation() = Unit
    override suspend fun searchSessions(query: String) = sessions.value
    override suspend fun testConnection(config: AiProviderConfig) = Result.success("OK")
}

private class MockStorageRepo : StorageRepository {
    override suspend fun loadOverview() = DsmResult.Success(
        StorageOverviewSnapshot(
            volumes = DesktopMockData.dashboardSnapshot.volumes,
            pools = DesktopMockData.dashboardSnapshot.pools,
            disks = listOf(
                DiskDriveInfo(
                    id = "sata1",
                    name = "硬盘 1",
                    model = "ST16000NM001G-2KK103",
                    vendor = "Seagate",
                    serial = "ZL28K9A1",
                    diskType = "SATA",
                    sizeBytes = 16_000_000_000_000L,
                    temperature = 36,
                    status = "normal",
                    smartStatus = "normal",
                    badSectorCount = 0,
                    powerOnHours = 8420,
                    isSsd = false,
                ),
                DiskDriveInfo(
                    id = "sata2",
                    name = "硬盘 2",
                    model = "ST16000NM001G-2KK103",
                    vendor = "Seagate",
                    serial = "ZL28K9B2",
                    diskType = "SATA",
                    sizeBytes = 16_000_000_000_000L,
                    temperature = 38,
                    status = "normal",
                    smartStatus = "normal",
                    badSectorCount = 0,
                    powerOnHours = 8420,
                    isSsd = false,
                ),
                DiskDriveInfo(
                    id = "nvme0n1",
                    name = "M.2 硬盘 1",
                    model = "SNV3410-800G",
                    vendor = "Synology",
                    serial = "2410SNV8001",
                    diskType = "NVMe",
                    sizeBytes = 800_000_000_000L,
                    temperature = 42,
                    status = "normal",
                    smartStatus = "normal",
                    remainLifePercent = 96,
                    badSectorCount = 0,
                    powerOnHours = 4120,
                    isSsd = true,
                ),
            ),
            ssdCaches = listOf(
                SsdCacheInfo(
                    id = "ssdcache_1",
                    status = "normal",
                    raidType = "RAID 1",
                    mode = "read_write",
                    totalBytes = 800_000_000_000L,
                    usedBytes = 294_000_000_000L,
                ),
            ),
        ),
    )
}

private class MockPackageRepo : PackageRepository {
    override suspend fun listInstalled() = DsmResult.Success(
        listOf(
            InstalledPackage(
                id = "ContainerManager",
                name = "Container Manager",
                version = "24.0.2-1535",
                status = "running",
                isRunning = true,
                description = "轻量级虚拟化与 Docker Compose 管理",
                availableUpdateVersion = "24.0.5-1560",
            ),
            InstalledPackage(
                id = "SynologyPhotos",
                name = "Synology Photos",
                version = "1.7.0-0795",
                status = "running",
                isRunning = true,
                description = "智能照片管理与人脸/地点识别",
                availableUpdateVersion = "1.8.0-0812",
            ),
            InstalledPackage(
                id = "HyperBackup",
                name = "Hyper Backup",
                version = "4.1.2-4039",
                status = "running",
                isRunning = true,
                description = "多版本加密异地与云端备份",
            ),
            InstalledPackage(
                id = "DownloadStation",
                name = "Download Station",
                version = "4.0.1-4711",
                status = "running",
                isRunning = true,
                description = "BT / PT / HTTP 离线下载服务",
            ),
            InstalledPackage(
                id = "Virtualization",
                name = "Virtual Machine Manager",
                version = "2.7.0-12198",
                status = "stopped",
                isRunning = false,
                description = "轻量级虚拟机与快照管理",
            ),
        ),
    )
    override suspend fun start(packageId: String) = DsmResult.Success(Unit)
    override suspend fun stop(packageId: String) = DsmResult.Success(Unit)
    override suspend fun upgrade(packageId: String, downloadUrl: String?) = DsmResult.Success(Unit)
}

private class MockDownloadRepo : DownloadStationRepository {
    override suspend fun listTasks() = DsmResult.Success(
        listOf(
            DownloadTask(
                id = "dl_1",
                title = "Ubuntu-24.04.2-live-server-amd64.iso",
                type = "bt",
                status = "downloading",
                totalBytes = 2_760_000_000L,
                downloadedBytes = 1_890_000_000L,
                downloadSpeedBytesPerSec = 38_400_000L,
                uploadSpeedBytesPerSec = 4_200_000L,
                destination = "downloads/iso",
            ),
            DownloadTask(
                id = "dl_2",
                title = "Planet.Earth.III.2160p.UHD.BluRay.REMUX.mkv",
                type = "bt",
                status = "paused",
                totalBytes = 42_500_000_000L,
                downloadedBytes = 18_700_000_000L,
                downloadSpeedBytesPerSec = 0L,
                uploadSpeedBytesPerSec = 0L,
                destination = "video/documentary",
            ),
            DownloadTask(
                id = "dl_3",
                title = "DSM_DS923+_72806.pat",
                type = "https",
                status = "finished",
                totalBytes = 382_000_000L,
                downloadedBytes = 382_000_000L,
                downloadSpeedBytesPerSec = 0L,
                uploadSpeedBytesPerSec = 0L,
                destination = "downloads/firmware",
            ),
        ),
    )
    override suspend fun createTask(uri: String, destination: String?) = DsmResult.Success(Unit)
    override suspend fun pause(taskId: String) = DsmResult.Success(Unit)
    override suspend fun resume(taskId: String) = DsmResult.Success(Unit)
    override suspend fun delete(taskId: String) = DsmResult.Success(Unit)
}

private class MockVmmRepo : VmmRepository {
    override suspend fun listGuests() = DsmResult.Success(
        listOf(
            VmmGuest("vm_1", "HomeAssistant-OS", "running", true, vcpuCount = 2, vramMb = 4096L, description = "全屋智能中枢 · Zigbee2MQTT"),
            VmmGuest("vm_2", "Ubuntu-Dev-Runner", "running", true, vcpuCount = 4, vramMb = 8192L, description = "CI/CD 构建与内网服务节点"),
            VmmGuest("vm_3", "Windows-11-Sandbox", "shutdown", false, vcpuCount = 4, vramMb = 8192L, description = "临时远程办公测试环境"),
        ),
    )
    override suspend fun powerOn(guestId: String) = DsmResult.Success(Unit)
    override suspend fun shutdown(guestId: String) = DsmResult.Success(Unit)
    override suspend fun forcePowerOff(guestId: String) = DsmResult.Success(Unit)
}
