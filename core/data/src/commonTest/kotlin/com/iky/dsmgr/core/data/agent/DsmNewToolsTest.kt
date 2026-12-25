package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.data.ContainerRepository
import com.iky.dsmgr.core.data.ControlPanelRepository
import com.iky.dsmgr.core.data.DashboardRepository
import com.iky.dsmgr.core.data.DefaultAuthRepository
import com.iky.dsmgr.core.data.DownloadStationRepository
import com.iky.dsmgr.core.data.FileStationRepository
import com.iky.dsmgr.core.data.LogCenterRepository
import com.iky.dsmgr.core.data.PackageRepository
import com.iky.dsmgr.core.data.PhotosRepository
import com.iky.dsmgr.core.data.StorageRepository
import com.iky.dsmgr.core.data.TransferRepository
import com.iky.dsmgr.core.data.VmmRepository
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.CreateContainerRequest
import com.iky.dsmgr.core.model.DashboardSnapshot
import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DockerUpdateProgress
import com.iky.dsmgr.core.model.DownloadTask
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmNotification
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.DsmUserInfo
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.FileSortBy
import com.iky.dsmgr.core.model.ImageUpdateInfo
import com.iky.dsmgr.core.model.ImageUpdateState
import com.iky.dsmgr.core.model.InstalledPackage
import com.iky.dsmgr.core.model.PhotoAlbum
import com.iky.dsmgr.core.model.PhotoCategoryItem
import com.iky.dsmgr.core.model.PhotoDetailInfo
import com.iky.dsmgr.core.model.PhotoFolder
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoSpace
import com.iky.dsmgr.core.model.PhotoSystemAlbumKind
import com.iky.dsmgr.core.model.ProcessInfo
import com.iky.dsmgr.core.model.ScheduledTask
import com.iky.dsmgr.core.model.SharedFolderInfo
import com.iky.dsmgr.core.model.SharedLink
import com.iky.dsmgr.core.model.SortDirection
import com.iky.dsmgr.core.model.SshSettings
import com.iky.dsmgr.core.model.StorageOverviewSnapshot
import com.iky.dsmgr.core.model.SystemLogEntry
import com.iky.dsmgr.core.model.TextFileDocument
import com.iky.dsmgr.core.model.TextLineEnding
import com.iky.dsmgr.core.model.TransferDirection
import com.iky.dsmgr.core.model.TransferStatus
import com.iky.dsmgr.core.model.TransferTask
import com.iky.dsmgr.core.model.VmmGuest
import com.iky.dsmgr.core.security.KeyValueStore
import com.iky.dsmgr.core.security.NasProfileStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DsmNewToolsTest {

    private class FakePhotosRepo : PhotosRepository {
        val deletedItems = mutableListOf<PhotoItem>()
        override fun activeCacheNamespace() = "test"
        override suspend fun listItems(space: PhotoSpace, albumId: Long?, folderId: Long?, offset: Int, limit: Int) =
            DsmResult.Success(
                listOf(
                    PhotoItem(id = 10L, filename = "beach.jpg", type = "photo", fileSizeBytes = 2048L, width = 4000, height = 3000, space = space),
                ),
            )
        override suspend fun listAlbums(offset: Int, limit: Int) =
            DsmResult.Success(listOf(PhotoAlbum(id = 5L, name = "Vacation", itemCount = 12, shared = true)))
        override suspend fun listFolders(space: PhotoSpace, parentId: Long?, offset: Int, limit: Int) =
            DsmResult.Success(listOf(PhotoFolder(id = 88L, name = "2026", parentId = parentId ?: 0L, space = space)))
        override suspend fun resolveRootFolderId(space: PhotoSpace) = if (space == PhotoSpace.SHARED) 12L else 0L
        override suspend fun listSystemAlbumItems(kind: PhotoSystemAlbumKind, categoryId: Long?, offset: Int, limit: Int, space: PhotoSpace, memberItemIds: List<Long>) =
            DsmResult.Success(listOf(PhotoItem(id = 77L, filename = "clip.mp4", type = "video", fileSizeBytes = 4096L)))
        override suspend fun listSystemCategories(kind: PhotoSystemAlbumKind, offset: Int, limit: Int) =
            DsmResult.Success(listOf(PhotoCategoryItem(id = 3L, name = "Alice", itemCount = 9, kind = kind)))
        override suspend fun resolveFolderCover(space: PhotoSpace, folderId: Long) = null
        override suspend fun fetchThumbnailBytes(space: PhotoSpace, unitId: Long, cacheKey: String, size: String) =
            when (size) {
                "xl" -> DsmResult.Success("""{"success":false,"error":{"code":119}}""".encodeToByteArray()) // non-image JSON error body should be rejected and fall back to 'm'
                else -> DsmResult.Success(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()))
            }
        override suspend fun fetchOriginalBytes(item: PhotoItem, onProgress: (Long, Long) -> Unit) =
            DsmResult.Success(ByteArray(0))
        override suspend fun downloadOriginal(item: PhotoItem) = DsmResult.Success("/tmp/${item.filename}")
        override suspend fun getItemDetail(item: PhotoItem) = DsmResult.Success(
            PhotoDetailInfo(
                id = item.id,
                filename = "IMG_10.HEIC",
                type = "photo",
                space = item.space,
                fileSizeBytes = 3_145_728L,
                width = 4032,
                height = 3024,
                camera = "iPhone 15 Pro",
                aperture = "f/1.78",
                address = "Japan · Tokyo",
                tags = listOf("Travel"),
            ),
        )
        override suspend fun deleteItem(item: PhotoItem): DsmResult<Unit> {
            deletedItems += item
            return DsmResult.Success(Unit)
        }
        val createdAlbums = mutableListOf<Pair<String, List<Long>>>()
        val addedAlbumItems = mutableListOf<Pair<Long, List<Long>>>()
        override suspend fun searchItems(keyword: String, space: PhotoSpace, offset: Int, limit: Int) =
            DsmResult.Success(
                listOf(
                    PhotoItem(id = 42L, filename = "${keyword}_pic.jpg", type = "photo", fileSizeBytes = 1024L, width = 1920, height = 1080, space = space),
                ),
            )
        override suspend fun createAlbum(name: String, itemIds: List<Long>): DsmResult<PhotoAlbum> {
            createdAlbums += name to itemIds
            return DsmResult.Success(PhotoAlbum(id = 99L, name = name, itemCount = itemIds.size))
        }
        override suspend fun addItemsToAlbum(albumId: Long, itemIds: List<Long>): DsmResult<Unit> {
            addedAlbumItems += albumId to itemIds
            return DsmResult.Success(Unit)
        }
    }

    private class FakeFileRepo(
        private val createFolderHandler: ((parentPath: String, name: String) -> DsmResult<Unit>)? = null,
        private val listDirectoryHandler: ((path: String?) -> DsmResult<List<FileEntry>>)? = null,
    ) : FileStationRepository {
        val invalidated = mutableListOf<String?>()
        val createdFolders = mutableListOf<Pair<String, String>>()
        val copiedOrMoved = mutableListOf<Triple<List<String>, String, Boolean>>()
        val compressed = mutableListOf<Pair<List<String>, String>>()
        val extracted = mutableListOf<Pair<String, String>>()
        val emptiedBins = mutableListOf<String>()
        var imageBytesToReturn: ByteArray = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00)
        var readImageError: DsmError? = null
        var textPreviewHandler: ((path: String) -> DsmResult<String>)? = null
        var textFileHandler: ((path: String, maxBytes: Int) -> DsmResult<TextFileDocument>)? = null
        override fun invalidateDirectory(path: String?) { invalidated += path }
        override suspend fun listDirectory(path: String?, sortBy: FileSortBy, sortDirection: SortDirection) =
            listDirectoryHandler?.invoke(path) ?: DsmResult.Success(emptyList<FileEntry>())
        override suspend fun createFolder(parentPath: String, name: String): DsmResult<Unit> {
            createdFolders += parentPath to name
            return createFolderHandler?.invoke(parentPath, name) ?: DsmResult.Success(Unit)
        }
        override suspend fun readImageBytes(path: String, maxBytes: Int) =
            readImageError?.let { DsmResult.Failure(it) } ?: DsmResult.Success(imageBytesToReturn)
        override suspend fun copyOrMove(paths: List<String>, destFolderPath: String, removeSrc: Boolean): DsmResult<Unit> {
            copiedOrMoved += Triple(paths, destFolderPath, removeSrc)
            return DsmResult.Success(Unit)
        }
        override suspend fun compressToZip(paths: List<String>, destFilePath: String): DsmResult<Unit> {
            compressed += paths to destFilePath
            return DsmResult.Success(Unit)
        }
        override suspend fun extractArchive(archivePath: String, destFolderPath: String): DsmResult<Unit> {
            extracted += archivePath to destFolderPath
            return DsmResult.Success(Unit)
        }
        override suspend fun searchRecursive(folderPath: String, pattern: String, limit: Int) = DsmResult.Success(
            listOf(FileEntry(name = ".env", path = "$folderPath/app/.env", isDirectory = false, sizeBytes = 128L)),
        )
        override suspend fun emptyRecycleBin(sharePath: String): DsmResult<Unit> {
            emptiedBins += sharePath
            return DsmResult.Success(Unit)
        }
        override suspend fun rename(path: String, newName: String) = DsmResult.Success(Unit)
        override suspend fun delete(path: String) = DsmResult.Success(Unit)
        override suspend fun listSharingLinks() = DsmResult.Success(emptyList<SharedLink>())
        override suspend fun createSharingLink(path: String, password: String?) =
            DsmResult.Success(SharedLink(id = "1", name = "n", path = path, url = "url", status = "valid", expireDate = "", hasPassword = false))
        override suspend fun deleteSharingLink(linkId: String) = DsmResult.Success(Unit)
        override suspend fun readTextPreview(path: String) = textPreviewHandler?.invoke(path) ?: DsmResult.Success("")
        override suspend fun readTextFile(path: String, maxBytes: Int): DsmResult<TextFileDocument> =
            textFileHandler?.invoke(path, maxBytes) ?: super.readTextFile(path, maxBytes)
    }

    private class FakeTransferRepo : TransferRepository {
        override val tasks: StateFlow<List<TransferTask>> = MutableStateFlow(emptyList())
        val uploads = mutableListOf<Triple<String, String, String>>()
        val rawUploads = mutableListOf<Triple<String, String, ByteArray>>()
        override suspend fun downloadFile(remotePath: String, fileName: String) =
            TransferTask("1", fileName, remotePath, TransferDirection.DOWNLOAD, TransferStatus.COMPLETED)
        override suspend fun uploadTextFile(destFolderPath: String, fileName: String, content: String): TransferTask {
            uploads += Triple(destFolderPath, fileName, content)
            return TransferTask("2", fileName, "$destFolderPath/$fileName", TransferDirection.UPLOAD, TransferStatus.COMPLETED)
        }
        override suspend fun uploadFile(destFolderPath: String, fileName: String, bytes: ByteArray): TransferTask {
            rawUploads += Triple(destFolderPath, fileName, bytes)
            return TransferTask("3", fileName, "$destFolderPath/$fileName", TransferDirection.UPLOAD, TransferStatus.COMPLETED)
        }
        override fun clearCompleted() {}
    }

    private class FakeDashboardRepo : DashboardRepository {
        override suspend fun fetchDashboard() = DsmResult.Success(DashboardSnapshot())
        override suspend fun listProcesses() = DsmResult.Success(
            listOf(
                ProcessInfo(pid = 101, command = "ffmpeg", cpuPermille = 654, memoryKb = 100L * 1024),
                ProcessInfo(pid = 202, command = "postgres", cpuPermille = 52, memoryKb = 800L * 1024),
            ),
        )
        override suspend fun rebootNas() = DsmResult.Success(Unit)
        override suspend fun shutdownNas() = DsmResult.Success(Unit)
    }

    @Test
    fun photosToolsWorkAndEnforceRisks() = runTest {
        val repo = FakePhotosRepo()
        val tools = createPhotosTools(repo).associateBy { it.name }
        assertEquals(8, tools.size)

        val albumsRes = tools.getValue("list_photo_albums").execute(buildJsonObject {})
        assertFalse(albumsRes.isError)
        assertTrue(albumsRes.content.contains("Vacation"))

        val peopleRes = tools.getValue("list_photo_albums").execute(buildJsonObject { put("system_category", "people") })
        assertFalse(peopleRes.isError)
        assertTrue(peopleRes.content.contains("Alice"))

        val foldersRes = tools.getValue("list_photo_folders").execute(buildJsonObject { put("space", "shared") })
        assertFalse(foldersRes.isError)
        assertTrue(foldersRes.content.contains("parent_id=12"))

        val missingCat = tools.getValue("list_photos").execute(buildJsonObject { put("system_album", "people") })
        assertTrue(missingCat.isError)

        val videosRes = tools.getValue("list_photos").execute(buildJsonObject { put("system_album", "videos") })
        assertFalse(videosRes.isError)
        assertTrue(videosRes.content.contains("clip.mp4"))

        // Conflicting / invalid parameter combinations must fail explicitly
        assertTrue(tools.getValue("list_photos").execute(buildJsonObject {
            put("system_album", "videos")
            put("space", "shared")
        }).isError)
        assertTrue(tools.getValue("list_photos").execute(buildJsonObject {
            put("album_id", 1)
            put("folder_id", 2)
        }).isError)
        assertTrue(tools.getValue("list_photos").execute(buildJsonObject { put("album_id", -5) }).isError)
        assertTrue(tools.getValue("list_photo_folders").execute(buildJsonObject { put("parent_id", "abc") }).isError)

        val detailRes = tools.getValue("get_photo_detail").execute(buildJsonObject { put("photo_id", 10) })
        assertFalse(detailRes.isError)
        assertTrue(detailRes.content.contains("iPhone 15 Pro"))
        assertTrue(detailRes.content.contains("Japan · Tokyo"))
        assertTrue(tools.getValue("get_photo_detail").execute(buildJsonObject { put("photo_id", 0) }).isError)

        val viewTool = tools.getValue("view_photo")
        assertEquals(AgentToolRisk.READ_ONLY, viewTool.riskFor(buildJsonObject { put("photo_id", 10) }))
        assertTrue(viewTool.execute(buildJsonObject { put("photo_id", 10); put("quality", "ultra") }).isError)
        val viewRes = viewTool.execute(buildJsonObject { put("photo_id", 10); put("quality", "high") })
        assertFalse(viewRes.isError)
        assertEquals(1, viewRes.attachedImages.size)
        assertEquals("image/jpeg", viewRes.attachedImages[0].mimeType)
        assertEquals("auto", viewRes.attachedImages[0].detail)
        assertTrue(viewRes.attachedImages[0].base64Data.isNotBlank())
        assertTrue(viewRes.content.contains("preview tier: m", ignoreCase = true))

        // Verify multimodal rejection detection across major providers (DeepSeek / OpenAI / Ollama / OpenRouter)
        assertTrue(isMultimodalRejectionError("Failed to deserialize: unknown variant `image_url`, expected `text`", 400))
        assertTrue(isMultimodalRejectionError("Model does not support image inputs.", null))
        assertTrue(isMultimodalRejectionError("this model does not support vision", 400))
        assertFalse(isMultimodalRejectionError("Rate limit exceeded", 429))
        assertFalse(isMultimodalRejectionError("Internal server error on image pipeline", 500))

        val delTool = tools.getValue("delete_photo")
        assertEquals(AgentToolRisk.DANGEROUS, delTool.riskFor(buildJsonObject { put("photo_id", 10) }))
        assertTrue(delTool.execute(buildJsonObject { put("photo_id", -1) }).isError)
        val delRes = delTool.execute(buildJsonObject {
            put("photo_id", 10)
            put("space", "shared")
            put("filename", "beach.jpg")
        })
        assertFalse(delRes.isError)
        assertEquals(1, repo.deletedItems.size)
        assertEquals(PhotoSpace.SHARED, repo.deletedItems[0].space)

        // Verify localization titles for all 5 languages
        for (tool in tools.values) {
            for (lang in listOf(AppLanguage.ZH_HANS, AppLanguage.ZH_HANT, AppLanguage.EN, AppLanguage.ES, AppLanguage.DE)) {
                assertTrue(AgentToolLocalizer.titleFor(tool, lang).isNotBlank())
            }
        }
    }

    @Test
    fun writeTextFileToolValidatesAndInvalidatesCache() = runTest {
        val fileRepo = FakeFileRepo()
        val transferRepo = FakeTransferRepo()
        val writeTool = createFileStationExtraTools(fileRepo, transferRepo).first { it.name == "write_text_file" }
        assertEquals(AgentToolRisk.MUTATION, writeTool.riskFor(buildJsonObject {}))

        val badPath = writeTool.execute(buildJsonObject {
            put("dest_folder_path", "/")
            put("filename", "test.txt")
            put("content", "hi")
        })
        assertTrue(badPath.isError)

        // Missing / null / non-string content and unsafe filenames must be rejected
        assertTrue(writeTool.execute(buildJsonObject {
            put("dest_folder_path", "/docker/app")
            put("filename", ".env")
            put("content", JsonNull)
        }).isError)
        assertTrue(writeTool.execute(buildJsonObject {
            put("dest_folder_path", "/docker/app")
            put("filename", ".env")
            put("content", buildJsonObject { put("a", 1) })
        }).isError)
        assertTrue(writeTool.execute(buildJsonObject {
            put("dest_folder_path", "/docker/app")
            put("filename", "bad\"name.txt")
            put("content", "ok")
        }).isError)
        assertTrue(writeTool.execute(buildJsonObject {
            put("dest_folder_path", "/docker/app")
            put("filename", "big.txt")
            put("content", "a".repeat(256 * 1024 + 1))
        }).isError)

        val ok = writeTool.execute(buildJsonObject {
            put("dest_folder_path", "/docker/app/")
            put("filename", ".env")
            put("content", "PORT=8080\n")
        })
        assertFalse(ok.isError)
        assertEquals(listOf(Triple("/docker/app", ".env", "PORT=8080\n")), transferRepo.uploads)
        assertEquals(listOf<String?>("/docker/app"), fileRepo.invalidated)
    }

    @Test
    fun listSystemProcessesSortsByCpuAndMemory() = runTest {
        val dash = FakeDashboardRepo()
        val tools = createBuiltinDsmTools(
            authRepository = DefaultAuthRepository(
                NasProfileStore(
                    object : KeyValueStore {
                        private val m = mutableMapOf<String, String>()
                        override fun getString(key: String) = m[key]
                        override fun putString(key: String, value: String) { m[key] = value }
                        override fun remove(key: String) { m.remove(key) }
                    },
                ),
            ),
            dashboardRepository = dash,
            containerRepository = object : ContainerRepository {
                override suspend fun listContainers() = DsmResult.Success(emptyList<DockerContainer>())
                override suspend fun start(name: String) = DsmResult.Success(Unit)
                override suspend fun stop(name: String) = DsmResult.Success(Unit)
                override suspend fun restart(name: String) = DsmResult.Success(Unit)
                override suspend fun forceStop(name: String) = DsmResult.Success(Unit)
                override suspend fun deleteContainer(name: String) = DsmResult.Success(Unit)
                override suspend fun fetchContainerDetail(name: String) = DsmResult.Success("")
                override suspend fun fetchLogs(name: String, limit: Int) = DsmResult.Success(emptyList<DockerLogEntry>())
                override suspend fun listProjects() = DsmResult.Success(emptyList<DockerProject>())
                override suspend fun getProject(id: String) = DsmResult.Success(DockerProject(id, id, "", ""))
                override suspend fun createProject(name: String, sharePath: String, content: String) = DsmResult.Success(Unit)
                override suspend fun updateProject(id: String, content: String) = DsmResult.Success(Unit)
                override suspend fun startProject(id: String) = DsmResult.Success(Unit)
                override suspend fun stopProject(id: String) = DsmResult.Success(Unit)
                override suspend fun restartProject(id: String) = DsmResult.Success(Unit)
                override suspend fun buildProject(id: String) = DsmResult.Success(Unit)
                override suspend fun cleanProject(id: String) = DsmResult.Success(Unit)
                override suspend fun deleteProject(id: String) = DsmResult.Success(Unit)
                override suspend fun listImages() = DsmResult.Success(emptyList<DockerImage>())
                override suspend fun deleteImage(repository: String, tag: String) = DsmResult.Success(Unit)
                override suspend fun pullImage(repository: String, tag: String) = DsmResult.Success(Unit)
            },
            fileStationRepository = FakeFileRepo(),
            transferRepository = FakeTransferRepo(),
            storageRepository = object : StorageRepository {
                override suspend fun loadOverview() = DsmResult.Success(StorageOverviewSnapshot())
            },
            packageRepository = object : PackageRepository {
                override suspend fun listInstalled() = DsmResult.Success(emptyList<InstalledPackage>())
                override suspend fun start(packageId: String) = DsmResult.Success(Unit)
                override suspend fun stop(packageId: String) = DsmResult.Success(Unit)
            },
            logCenterRepository = object : LogCenterRepository {
                override suspend fun listLogs(limit: Int) = DsmResult.Success(emptyList<SystemLogEntry>())
            },
            controlPanelRepository = object : ControlPanelRepository {
                override suspend fun listTasks() = DsmResult.Success(emptyList<ScheduledTask>())
                override suspend fun runTask(taskId: Int) = DsmResult.Success(Unit)
                override suspend fun setTaskEnabled(taskId: Int, enabled: Boolean) = DsmResult.Success(Unit)
                override suspend fun listSharedFolders() = DsmResult.Success(emptyList<SharedFolderInfo>())
                override suspend fun listUsers() = DsmResult.Success(emptyList<DsmUserInfo>())
                override suspend fun getSshSettings() = DsmResult.Success(SshSettings(false, 22, false))
                override suspend fun setSshSettings(enabled: Boolean, port: Int, enableTelnet: Boolean) = DsmResult.Success(Unit)
            },
            vmmRepository = object : VmmRepository {
                override suspend fun listGuests() = DsmResult.Success(emptyList<VmmGuest>())
                override suspend fun powerOn(guestId: String) = DsmResult.Success(Unit)
                override suspend fun shutdown(guestId: String) = DsmResult.Success(Unit)
                override suspend fun forcePowerOff(guestId: String) = DsmResult.Success(Unit)
            },
            downloadStationRepository = object : DownloadStationRepository {
                override suspend fun listTasks() = DsmResult.Success(emptyList<DownloadTask>())
                override suspend fun createTask(uri: String, destination: String?) = DsmResult.Success(Unit)
                override suspend fun pause(taskId: String) = DsmResult.Success(Unit)
                override suspend fun resume(taskId: String) = DsmResult.Success(Unit)
                override suspend fun delete(taskId: String) = DsmResult.Success(Unit)
            },
            photosRepository = FakePhotosRepo(),
        )
        assertEquals(54, tools.size)
        val registry = DsmToolRegistry(tools)
        val procTool = registry.find("list_system_processes")!!

        val byMem = procTool.execute(buildJsonObject {
            put("sort_by", "memory")
            put("limit", 1)
        })
        assertFalse(byMem.isError)
        assertTrue(byMem.content.contains("postgres"))
        assertFalse(byMem.content.contains("ffmpeg"))
        assertTrue(procTool.execute(buildJsonObject { put("sort_by", "pid") }).isError)
    }

    @Test
    fun createContainerAutoPullsMissingImageRedactsPreviewAndValidates() = runTest {
        val pulledImages = mutableListOf<Pair<String, String>>()
        val createdRequests = mutableListOf<CreateContainerRequest>()
        val localImages = mutableListOf(
            DockerImage(id = "sha256:111", repository = "nginx", tags = listOf("latest")),
        )
        val fakeContainerRepo = object : ContainerRepository {
            override suspend fun listContainers() = DsmResult.Success(emptyList<DockerContainer>())
            override suspend fun start(name: String) = DsmResult.Success(Unit)
            override suspend fun stop(name: String) = DsmResult.Success(Unit)
            override suspend fun restart(name: String) = DsmResult.Success(Unit)
            override suspend fun forceStop(name: String) = DsmResult.Success(Unit)
            override suspend fun deleteContainer(name: String) = DsmResult.Success(Unit)
            override suspend fun createContainer(request: CreateContainerRequest): DsmResult<Unit> {
                createdRequests += request
                return DsmResult.Success(Unit)
            }
            override suspend fun fetchContainerDetail(name: String) = DsmResult.Success("")
            override suspend fun fetchLogs(name: String, limit: Int) = DsmResult.Success(emptyList<DockerLogEntry>())
            override suspend fun listProjects() = DsmResult.Success(emptyList<DockerProject>())
            override suspend fun getProject(id: String) = DsmResult.Success(DockerProject(id, id, "", ""))
            override suspend fun createProject(name: String, sharePath: String, content: String) = DsmResult.Success(Unit)
            override suspend fun updateProject(id: String, content: String) = DsmResult.Success(Unit)
            override suspend fun startProject(id: String) = DsmResult.Success(Unit)
            override suspend fun stopProject(id: String) = DsmResult.Success(Unit)
            override suspend fun restartProject(id: String) = DsmResult.Success(Unit)
            override suspend fun buildProject(id: String) = DsmResult.Success(Unit)
            override suspend fun cleanProject(id: String) = DsmResult.Success(Unit)
            override suspend fun deleteProject(id: String) = DsmResult.Success(Unit)
            override suspend fun listImages() = DsmResult.Success(localImages.toList())
            override suspend fun deleteImage(repository: String, tag: String) = DsmResult.Success(Unit)
            override suspend fun pullImage(repository: String, tag: String): DsmResult<Unit> =
                DsmResult.Failure(DsmError.ServerError(-1, "create_container must call pullImageAndWait, not async pullImage"))
            override suspend fun pullImageAndWait(
                repository: String,
                tag: String,
                allowHostShellFallback: Boolean,
            ): DsmResult<Unit> {
                pulledImages += repository to tag
                localImages += DockerImage(id = "sha256:222", repository = repository, tags = listOf(tag))
                return DsmResult.Success(Unit)
            }
        }
        val tool = createBuiltinDsmToolsForTest(containerRepo = fakeContainerRepo).first { it.name == "create_container" }
        val args = buildJsonObject {
            put("name", "my-redis")
            put("image", "redis:7-alpine")
            put("ports", buildJsonArray { add(JsonPrimitive("6379:6379")); add(JsonPrimitive("5353/udp")) })
            put("volumes", buildJsonArray { add(JsonPrimitive("/docker/redis/data:/data:rw")) })
            put(
                "env",
                buildJsonArray {
                    add(JsonPrimitive("TZ=Asia/Shanghai"))
                    add(JsonPrimitive("REDIS_PASSWORD=topsecret"))
                    add(JsonPrimitive("DATABASE_URL=postgres://admin:dbpass99@db:5432/app"))
                },
            )
            put("cmd", "redis-server --replicaof redis://user:cmdpass@master:6379")
            put("memory_limit_mb", 256)
        }
        assertEquals(AgentToolRisk.DANGEROUS, tool.riskFor(args))
        val preview = tool.previewFor(args)
        assertTrue(preview.contains("TZ=Asia/Shanghai"))
        assertTrue(preview.contains("REDIS_PASSWORD=***"))
        assertTrue(preview.contains("DATABASE_URL=postgres://admin:***@db:5432/app"))
        assertTrue(preview.contains("redis://user:***@master:6379"))
        assertFalse(preview.contains("topsecret"))
        assertFalse(preview.contains("dbpass99"))
        assertFalse(preview.contains("cmdpass"))

        // Verify all 5 locale titles for create_container
        assertEquals("创建 Docker 容器", AgentToolLocalizer.titleFor(tool, AppLanguage.ZH_HANS))
        assertEquals("建立 Docker 容器", AgentToolLocalizer.titleFor(tool, AppLanguage.ZH_HANT))
        assertEquals("Create Docker Container", AgentToolLocalizer.titleFor(tool, AppLanguage.EN))
        assertEquals("Crear contenedor Docker", AgentToolLocalizer.titleFor(tool, AppLanguage.ES))
        assertEquals("Docker-Container erstellen", AgentToolLocalizer.titleFor(tool, AppLanguage.DE))
        assertEquals("Create Docker Container · my-redis (redis:7-alpine)", AgentToolLocalizer.summaryFor(tool, args, AppLanguage.EN))

        val res = tool.execute(args)
        assertFalse(res.isError, res.content)
        assertEquals(listOf("redis" to "7-alpine"), pulledImages)
        assertEquals(1, createdRequests.size)
        assertEquals(2, createdRequests[0].ports.size)
        assertEquals(0, createdRequests[0].ports[1].hostPort)
        assertEquals("udp", createdRequests[0].ports[1].protocol)
        assertEquals(256L * 1024L * 1024L, createdRequests[0].memoryLimitBytes)

        // Existing local image (nginx -> nginx:latest) skips pullImageAndWait
        val existingRes = tool.execute(buildJsonObject {
            put("name", "web-1")
            put("image", "nginx")
        })
        assertFalse(existingRes.isError, existingRes.content)
        assertEquals(1, pulledImages.size)
        assertEquals("nginx:latest", createdRequests[1].image)

        // Strict type & edge-case rejections (no silent degradation)
        assertTrue(tool.execute(buildJsonObject { put("name", "dsmgr-host-shell"); put("image", "alpine") }).isError)
        assertTrue(tool.execute(buildJsonObject { put("name", "bad-img"); put("image", "nginx:") }).isError)
        assertTrue(tool.execute(buildJsonObject { put("name", "bad-img2"); put("image", "nginx@") }).isError)
        assertTrue(tool.execute(buildJsonObject {
            put("name", "bad-port")
            put("image", "nginx")
            put("ports", buildJsonArray { add(JsonPrimitive("99999:80")) })
        }).isError)
        assertTrue(tool.execute(buildJsonObject {
            put("name", "bad-ports-type")
            put("image", "nginx")
            put("ports", "8080:80")
        }).isError)
        assertTrue(tool.execute(buildJsonObject {
            put("name", "bad-ports-elem")
            put("image", "nginx")
            put("ports", buildJsonArray { add(buildJsonObject { put("host_port", 8080) }) })
        }).isError)
        assertTrue(tool.execute(buildJsonObject {
            put("name", "bad-mem")
            put("image", "nginx")
            put("memory_limit_mb", "512MB")
        }).isError)
        assertTrue(tool.execute(buildJsonObject {
            put("name", "bad-bool")
            put("image", "nginx")
            put("start_immediately", "false")
        }).isError)
        assertTrue(tool.execute(buildJsonObject {
            put("name", "bad-mount-root")
            put("image", "nginx")
            put("volumes", buildJsonArray { add(JsonPrimitive("/docker/app:/")) })
        }).isError)
    }

    @Test
    fun createAndControlComposeProjectSupportsAutoFolderAutoBuildCleanDeleteAndProtectsHostShell() = runTest {
        val fileRepo = FakeFileRepo()
        val projects = mutableListOf(
            DockerProject(id = "host-id", name = "dsmgr-host-shell", status = "RUNNING", path = "/docker/dsmgr-host-shell"),
        )
        val actions = mutableListOf<String>()
        var failNextBuild = false
        val fakeContainerRepo = object : ContainerRepository {
            override suspend fun listContainers() = DsmResult.Success(emptyList<DockerContainer>())
            override suspend fun start(name: String) = DsmResult.Success(Unit)
            override suspend fun stop(name: String) = DsmResult.Success(Unit)
            override suspend fun restart(name: String) = DsmResult.Success(Unit)
            override suspend fun forceStop(name: String) = DsmResult.Success(Unit)
            override suspend fun deleteContainer(name: String) = DsmResult.Success(Unit)
            override suspend fun fetchContainerDetail(name: String) = DsmResult.Success("")
            override suspend fun fetchLogs(name: String, limit: Int) = DsmResult.Success(emptyList<DockerLogEntry>())
            override suspend fun listProjects() = DsmResult.Success(projects.toList())
            override suspend fun getProject(id: String) =
                projects.firstOrNull { it.id == id }?.let { DsmResult.Success(it) }
                    ?: DsmResult.Failure(DsmError.ServerError(-1, "not found"))
            override suspend fun createProject(name: String, sharePath: String, content: String): DsmResult<Unit> {
                actions += "create:$name@$sharePath"
                projects += DockerProject(id = "proj-$name", name = name, status = "STOPPED", path = sharePath, content = content)
                return DsmResult.Success(Unit)
            }
            override suspend fun updateProject(id: String, content: String) = DsmResult.Success(Unit)
            override suspend fun startProject(id: String) = DsmResult.Success(Unit).also { actions += "start:$id" }
            override suspend fun stopProject(id: String) = DsmResult.Success(Unit).also { actions += "stop:$id" }
            override suspend fun restartProject(id: String) = DsmResult.Success(Unit).also { actions += "restart:$id" }
            override suspend fun buildProject(id: String): DsmResult<Unit> {
                actions += "build:$id"
                return if (failNextBuild) DsmResult.Failure(DsmError.ServerError(-1, "port busy")) else DsmResult.Success(Unit)
            }
            override suspend fun cleanProject(id: String) = DsmResult.Success(Unit).also { actions += "clean:$id" }
            override suspend fun deleteProject(id: String) = DsmResult.Success(Unit).also { actions += "delete:$id" }
            override suspend fun listImages() = DsmResult.Success(emptyList<DockerImage>())
            override suspend fun deleteImage(repository: String, tag: String) = DsmResult.Success(Unit)
            override suspend fun pullImage(repository: String, tag: String) = DsmResult.Success(Unit)
        }

        val tools = createBuiltinDsmToolsForTest(containerRepo = fakeContainerRepo, fileRepo = fileRepo)
        val createCompose = tools.first { it.name == "create_compose_project" }
        val controlCompose = tools.first { it.name == "control_compose_project" }

        // Auto-create nested subfolders + create + auto-build
        val okRes = createCompose.execute(buildJsonObject {
            put("name", "my-stack")
            put("share_path", "/docker/apps/my-stack/")
            put("yaml_content", "services:\n  web:\n    image: nginx:latest\n")
        })
        assertFalse(okRes.isError, okRes.content)
        assertEquals(listOf("/docker" to "apps", "/docker/apps" to "my-stack"), fileRepo.createdFolders)
        assertEquals(listOf("create:my-stack@/docker/apps/my-stack", "build:proj-my-stack"), actions)

        // auto_build = false skips build
        val noBuildRes = createCompose.execute(buildJsonObject {
            put("name", "draft-stack")
            put("share_path", "/docker/draft")
            put("yaml_content", "services:\n  app:\n    image: alpine\n")
            put("auto_create_folder", false)
            put("auto_build", false)
        })
        assertFalse(noBuildRes.isError, noBuildRes.content)
        assertEquals("create:draft-stack@/docker/draft", actions.last())

        // Build failure clearly states project was created
        failNextBuild = true
        val buildFailRes = createCompose.execute(buildJsonObject {
            put("name", "fail-build")
            put("share_path", "/docker/fail-build")
            put("yaml_content", "services:\n  app:\n    image: alpine\n")
        })
        assertTrue(buildFailRes.isError)
        assertTrue(buildFailRes.content.contains("was created"))

        // control_compose_project clean & delete risk and execution
        val cleanArgs = buildJsonObject { put("project_id", "proj-my-stack"); put("action", "clean") }
        val deleteArgs = buildJsonObject { put("project_id", "proj-my-stack"); put("action", "delete") }
        val startArgs = buildJsonObject { put("project_id", "proj-my-stack"); put("action", "start") }
        assertEquals(AgentToolRisk.DANGEROUS, controlCompose.riskFor(cleanArgs))
        assertEquals(AgentToolRisk.DANGEROUS, controlCompose.riskFor(deleteArgs))
        assertEquals(AgentToolRisk.MUTATION, controlCompose.riskFor(startArgs))
        assertFalse(controlCompose.execute(cleanArgs).isError)
        assertFalse(controlCompose.execute(deleteArgs).isError)
        assertTrue(actions.contains("clean:proj-my-stack"))
        assertTrue(actions.contains("delete:proj-my-stack"))

        // Managed Host Shell Compose project cannot be cleaned or deleted via Agent
        assertTrue(controlCompose.execute(buildJsonObject { put("project_id", "host-id"); put("action", "delete") }).isError)
        assertTrue(controlCompose.execute(buildJsonObject { put("project_id", "host-id"); put("action", "clean") }).isError)
        assertTrue(createCompose.execute(buildJsonObject {
            put("name", "dsmgr-host-shell")
            put("share_path", "/docker/dsmgr-host-shell")
            put("yaml_content", "services: {}")
        }).isError)
        assertTrue(createCompose.execute(buildJsonObject {
            put("name", "sneaky-stack")
            put("share_path", "/docker/sneaky")
            put("yaml_content", "services:\n  sh:\n    image: alpine\n    container_name: dsmgr-host-shell\n")
        }).isError)

        // Fail-closed protection when getProject fails: fallback to listProjects blocks Host Shell, unknown ID rejected
        var forceGetProjectFailure = true
        val fallbackRepo = object : ContainerRepository by fakeContainerRepo {
            override suspend fun getProject(id: String): DsmResult<DockerProject> =
                if (forceGetProjectFailure) DsmResult.Failure(DsmError.Network("timeout")) else fakeContainerRepo.getProject(id)
        }
        val fallbackControl = createBuiltinDsmToolsForTest(containerRepo = fallbackRepo, fileRepo = fileRepo)
            .first { it.name == "control_compose_project" }
        // Host Shell still blocked via listProjects fallback even when getProject fails
        val hostBlocked = fallbackControl.execute(buildJsonObject { put("project_id", "host-id"); put("action", "delete") })
        assertTrue(hostBlocked.isError)
        assertTrue(hostBlocked.content.contains("Host Shell"))
        // Unknown project ID rejected fail-closed without calling deleteProject
        val actionsBeforeUnknown = actions.size
        val unknownBlocked = fallbackControl.execute(buildJsonObject { put("project_id", "unknown-uuid"); put("action", "delete") })
        assertTrue(unknownBlocked.isError)
        assertTrue(unknownBlocked.content.contains("fail-closed"))
        assertEquals(actionsBeforeUnknown, actions.size)

        // ensureNasSubfoldersExist propagates permission error and missing parent share, while tolerating already-existing folder
        val permDeniedFileRepo = FakeFileRepo(
            createFolderHandler = { _, _ -> DsmResult.Failure(DsmError.PermissionDenied(105)) },
        )
        val createWithPermErr = createBuiltinDsmToolsForTest(containerRepo = fakeContainerRepo, fileRepo = permDeniedFileRepo)
            .first { it.name == "create_compose_project" }
        val permRes = createWithPermErr.execute(buildJsonObject {
            put("name", "perm-test")
            put("share_path", "/docker/perm-test")
            put("yaml_content", "services:\n  a:\n    image: alpine\n")
        })
        assertTrue(permRes.isError)
        assertTrue(permRes.content.contains("Failed to create folder"))

        val existingFolderFileRepo = FakeFileRepo(
            createFolderHandler = { _, _ -> DsmResult.Failure(DsmError.ServerError(1100, "Folder already exists")) },
            listDirectoryHandler = { DsmResult.Success(emptyList()) },
        )
        val createWithExistingFolder = createBuiltinDsmToolsForTest(containerRepo = fakeContainerRepo, fileRepo = existingFolderFileRepo)
            .first { it.name == "create_compose_project" }
        val existingFolderRes = createWithExistingFolder.execute(buildJsonObject {
            put("name", "existing-dir")
            put("share_path", "/docker/existing-dir")
            put("yaml_content", "services:\n  a:\n    image: alpine\n")
            put("auto_build", false)
        })
        assertFalse(existingFolderRes.isError, existingFolderRes.content)

        val missingShareFileRepo = FakeFileRepo(
            createFolderHandler = { _, _ -> DsmResult.Failure(DsmError.ServerError(408, "No such file or directory")) },
            listDirectoryHandler = { DsmResult.Failure(DsmError.ServerError(408, "No such file or directory")) },
        )
        val createWithMissingShare = createBuiltinDsmToolsForTest(containerRepo = fakeContainerRepo, fileRepo = missingShareFileRepo)
            .first { it.name == "create_compose_project" }
        val missingShareRes = createWithMissingShare.execute(buildJsonObject {
            put("name", "missing-share")
            put("share_path", "/nonexistent/app")
            put("yaml_content", "services:\n  a:\n    image: alpine\n")
        })
        assertTrue(missingShareRes.isError)
        assertTrue(missingShareRes.content.contains("Failed to ensure folder"))
    }

    @Test
    fun fileStationNewToolsSearchViewImageCopyMoveArchiveAndEmptyRecycleBin() = runTest {
        val fileRepo = FakeFileRepo()
        val tools = createFileStationExtraTools(fileRepo, FakeTransferRepo()).associateBy { it.name }

        val search = tools["search_files"]!!
        assertEquals(AgentToolRisk.READ_ONLY, search.riskFor(buildJsonObject {}))
        val searchOk = search.execute(buildJsonObject { put("folder_path", "/docker"); put("pattern", "*.env") })
        assertFalse(searchOk.isError, searchOk.content)
        assertTrue(searchOk.content.contains("/docker/app/.env"))
        assertTrue(search.execute(buildJsonObject { put("folder_path", "/docker"); put("pattern", "") }).isError)

        val viewImg = tools["view_nas_image"]!!
        val imgOk = viewImg.execute(buildJsonObject { put("path", "/docker/app/screen.png") })
        assertFalse(imgOk.isError, imgOk.content)
        assertEquals(1, imgOk.attachedImages.size)
        assertEquals("image/png", imgOk.attachedImages[0].mimeType)
        fileRepo.readImageError = DsmError.Network("IMAGE_TOO_LARGE")
        val tooLargeRes = viewImg.execute(buildJsonObject { put("path", "/docker/app/huge.png") })
        assertTrue(tooLargeRes.isError)
        assertTrue(tooLargeRes.content.contains("800 KB"))
        fileRepo.readImageError = null
        fileRepo.imageBytesToReturn = ByteArray(0)
        assertTrue(viewImg.execute(buildJsonObject { put("path", "/docker/app/empty.png") }).isError)
        assertTrue(viewImg.execute(buildJsonObject { put("path", "/docker") }).isError)
        fileRepo.imageBytesToReturn = "plain text".encodeToByteArray()
        assertTrue(viewImg.execute(buildJsonObject { put("path", "/docker/app/readme.txt") }).isError)

        val copyMove = tools["copy_or_move_files"]!!
        assertEquals(AgentToolRisk.MUTATION, copyMove.riskFor(buildJsonObject { put("action", "copy") }))
        assertEquals(AgentToolRisk.DANGEROUS, copyMove.riskFor(buildJsonObject { put("action", "move") }))
        assertFalse(copyMove.execute(buildJsonObject {
            put("action", "copy")
            put("paths", buildJsonArray { add(JsonPrimitive("/docker/a.txt")); add(JsonPrimitive("/docker/a.txt")) })
            put("dest_folder_path", "/docker/bak")
        }).isError)
        assertEquals(listOf("/docker/a.txt"), fileRepo.copiedOrMoved.last().first)
        // Refuse copying or moving folder into itself/subfolder, in-place move, or control chars
        assertTrue(copyMove.execute(buildJsonObject {
            put("action", "copy")
            put("paths", buildJsonArray { add(JsonPrimitive("/docker/app")) })
            put("dest_folder_path", "/docker/app/sub")
        }).isError)
        assertTrue(copyMove.execute(buildJsonObject {
            put("action", "move")
            put("paths", buildJsonArray { add(JsonPrimitive("/docker/app")) })
            put("dest_folder_path", "/docker/app/sub")
        }).isError)
        assertTrue(copyMove.execute(buildJsonObject {
            put("action", "move")
            put("paths", buildJsonArray { add(JsonPrimitive("/docker/app/a.txt")) })
            put("dest_folder_path", "/docker/app")
        }).isError)
        assertTrue(copyMove.execute(buildJsonObject {
            put("action", "copy")
            put("paths", buildJsonArray { add(JsonPrimitive("/docker/a\nb.txt")) })
            put("dest_folder_path", "/docker/bak")
        }).isError)

        val archive = tools["manage_archive"]!!
        assertEquals(AgentToolRisk.MUTATION, archive.riskFor(buildJsonObject { put("action", "compress") }))
        assertEquals(AgentToolRisk.DANGEROUS, archive.riskFor(buildJsonObject { put("action", "extract") }))
        assertFalse(archive.execute(buildJsonObject {
            put("action", "compress")
            put("paths", buildJsonArray { add(JsonPrimitive("/docker/app")); add(JsonPrimitive("/docker/app")) })
            put("dest_file_path", "/docker/app.zip")
        }).isError)
        assertEquals(listOf("/docker/app"), fileRepo.compressed.last().first)
        assertTrue(archive.execute(buildJsonObject {
            put("action", "compress")
            put("paths", buildJsonArray { add(JsonPrimitive("/docker/app")) })
            put("dest_file_path", "/docker/app/out.zip")
        }).isError)
        assertTrue(archive.execute(buildJsonObject {
            put("action", "compress")
            put("paths", buildJsonArray { add(JsonPrimitive("/docker/app")) })
            put("dest_file_path", "/docker/.zip")
        }).isError)
        assertTrue(archive.execute(buildJsonObject {
            put("action", "compress")
            put("paths", buildJsonArray { add(JsonPrimitive("/docker/app")) })
            put("dest_file_path", "/docker/app.tar")
        }).isError)
        assertFalse(archive.execute(buildJsonObject {
            put("action", "extract")
            put("archive_path", "/docker/app.zip")
            put("dest_folder_path", "/docker/out")
        }).isError)

        val recycle = tools["empty_recycle_bin"]!!
        assertEquals(AgentToolRisk.DANGEROUS, recycle.riskFor(buildJsonObject { put("share_path", "/docker") }))
        assertFalse(recycle.execute(buildJsonObject { put("share_path", "/docker/") }).isError)
        assertEquals(listOf("/docker"), fileRepo.emptiedBins)
        assertEquals("EMPTY RECYCLE BIN: /docker/#recycle", recycle.previewFor(buildJsonObject { put("share_path", "/docker/") }))
        assertTrue(recycle.execute(buildJsonObject { put("share_path", "/docker/sub") }).isError)
        assertTrue(recycle.execute(buildJsonObject { put("share_path", "/#recycle") }).isError)
    }

    @Test
    fun dockerImageUpdateCheckPruneRebuildAndPackageNotificationAndPhotosToolsWork() = runTest {
        var pruned = false
        var rebuiltId: String? = null
        var updatedImageRef: String? = null
        var updatedImageDsmUpgradable: Boolean? = null
        var updatedProjects = emptyList<String>()
        var updatedContainers = emptyList<String>()
        val pulledWithWait = mutableListOf<Pair<String, String>>()
        var failGetProject = false
        val fakeContainerRepo = object : ContainerRepository {
            override suspend fun listContainers() = DsmResult.Success(
                listOf(
                    DockerContainer("ambra-web-1", "ghcr.io/iky002/ambra:latest", "Up", true, projectId = "p1", projectName = "ambra"),
                    DockerContainer("solo-ambra", "ghcr.io/iky002/ambra:latest", "Up", true),
                    DockerContainer("dsmgr-host-shell", "ghcr.io/iky002/ambra:latest", "Up", true),
                    DockerContainer("dsmgr-host-shell-1", "ghcr.io/iky002/ambra:latest", "Up", true),
                ),
            )
            override suspend fun start(name: String) = DsmResult.Success(Unit)
            override suspend fun stop(name: String) = DsmResult.Success(Unit)
            override suspend fun restart(name: String) = DsmResult.Success(Unit)
            override suspend fun forceStop(name: String) = DsmResult.Success(Unit)
            override suspend fun deleteContainer(name: String) = DsmResult.Success(Unit)
            override suspend fun fetchContainerDetail(name: String) = DsmResult.Success("")
            override suspend fun fetchLogs(name: String, limit: Int) = DsmResult.Success(emptyList<DockerLogEntry>())
            override suspend fun listProjects() = DsmResult.Success(
                listOf(
                    DockerProject("p1", "ambra", "RUNNING", "/docker/ambra", isRunning = true, content = "services:\n  web:\n    image: ghcr.io/iky002/ambra:latest\n"),
                    DockerProject("p-host", "dsmgr-host-shell", "RUNNING", "/docker/dsmgr-host-shell", isRunning = true, content = "services:\n  shell:\n    image: ghcr.io/iky002/ambra:latest\n    container_name: dsmgr-host-shell\n"),
                    DockerProject("p-lazy", "lazy-proj", "STOPPED", "/docker/lazy", isRunning = false, content = ""),
                ),
            )
            override suspend fun getProject(id: String): DsmResult<DockerProject> {
                if (failGetProject) return DsmResult.Failure(DsmError.Network("timeout"))
                val found = (listProjects() as DsmResult.Success).data.firstOrNull { it.id == id }
                return if (found != null) DsmResult.Success(found.copy(content = found.content.ifBlank { "services: {}" }))
                else DsmResult.Failure(DsmError.ServerError(-1, "not found"))
            }
            override suspend fun createProject(name: String, sharePath: String, content: String) = DsmResult.Success(Unit)
            override suspend fun updateProject(id: String, content: String) = DsmResult.Success(Unit)
            override suspend fun startProject(id: String) = DsmResult.Success(Unit)
            override suspend fun stopProject(id: String) = DsmResult.Success(Unit)
            override suspend fun restartProject(id: String) = DsmResult.Success(Unit)
            override suspend fun buildProject(id: String) = DsmResult.Success(Unit)
            override suspend fun cleanProject(id: String) = DsmResult.Success(Unit)
            override suspend fun rebuildProjectCleanly(id: String, name: String): DsmResult<Unit> {
                rebuiltId = "$id:$name"
                return DsmResult.Success(Unit)
            }
            override suspend fun deleteProject(id: String) = DsmResult.Success(Unit)
            override suspend fun listImages() = DsmResult.Success(
                listOf(DockerImage("sha256:1", "ghcr.io/iky002/ambra", listOf("latest"), 1000L, dsmUpgradable = true)),
            )
            override suspend fun deleteImage(repository: String, tag: String) = DsmResult.Success(Unit)
            override suspend fun pullImage(repository: String, tag: String) =
                DsmResult.Failure(DsmError.ServerError(-1, "manage_docker_image must call pullImageAndWait"))
            override suspend fun pullImageAndWait(
                repository: String,
                tag: String,
                allowHostShellFallback: Boolean,
            ): DsmResult<Unit> {
                pulledWithWait += repository to tag
                return DsmResult.Success(Unit)
            }
            override suspend fun pruneImages(): DsmResult<Unit> {
                pruned = true
                return DsmResult.Success(Unit)
            }
            override suspend fun checkImagesForUpdates(images: List<DockerImage>, forceRefresh: Boolean, includePinned: Boolean) =
                mapOf(
                    "ghcr.io/iky002/ambra:latest" to ImageUpdateInfo(
                        imageKey = "ghcr.io/iky002/ambra:latest",
                        repository = "ghcr.io/iky002/ambra",
                        tag = "latest",
                        localImageId = "sha256:1",
                        state = ImageUpdateState.UPDATE_AVAILABLE,
                        source = "ghcr.io",
                    ),
                )
            override suspend fun updateImageAndRestart(
                image: DockerImage,
                tag: String,
                affectedProjects: List<DockerProject>,
                affectedContainers: List<DockerContainer>,
                pruneOldImages: Boolean,
                onProgress: (DockerUpdateProgress) -> Unit,
                onProjectsNeedRebuild: ((List<DockerProject>) -> Unit)?,
                allowHostShellFallback: Boolean,
            ): DsmResult<Unit> {
                updatedImageRef = "${image.repository}:$tag"
                updatedImageDsmUpgradable = image.dsmUpgradable
                updatedProjects = affectedProjects.map { it.name }
                updatedContainers = affectedContainers.map { it.name }
                return DsmResult.Success(Unit)
            }
        }

        val upgradedPkgs = mutableListOf<Pair<String, String?>>()
        var failListPackages = false
        val fakePkgRepo = object : PackageRepository {
            override suspend fun listInstalled(): DsmResult<List<InstalledPackage>> =
                if (failListPackages) {
                    DsmResult.Failure(DsmError.Network("offline"))
                } else {
                    DsmResult.Success(
                        listOf(
                            InstalledPackage("ContainerManager", "Container Manager", "24.0.2", "running", true, availableUpdateVersion = "24.0.5", upgradeUrl = "https://synology/pkg.spk"),
                            InstalledPackage("SynologyPhotos", "Synology Photos", "1.7.0", "running", true, availableUpdateVersion = null),
                        ),
                    )
                }
            override suspend fun start(packageId: String) = DsmResult.Success(Unit)
            override suspend fun stop(packageId: String) = DsmResult.Success(Unit)
            override suspend fun upgrade(packageId: String, downloadUrl: String?): DsmResult<Unit> {
                upgradedPkgs += packageId to downloadUrl
                return DsmResult.Success(Unit)
            }
        }
        var clearedNotifs = false
        val fakeCpRepo = object : ControlPanelRepository {
            override suspend fun listTasks() = DsmResult.Success(emptyList<ScheduledTask>())
            override suspend fun runTask(taskId: Int) = DsmResult.Success(Unit)
            override suspend fun setTaskEnabled(taskId: Int, enabled: Boolean) = DsmResult.Success(Unit)
            override suspend fun listSharedFolders() = DsmResult.Success(emptyList<SharedFolderInfo>())
            override suspend fun listUsers() = DsmResult.Success(emptyList<DsmUserInfo>())
            override suspend fun getSshSettings() = DsmResult.Success(SshSettings(false, 22, false))
            override suspend fun setSshSettings(enabled: Boolean, port: Int, enableTelnet: Boolean) = DsmResult.Success(Unit)
            override suspend fun listNotifications() = DsmResult.Success(
                listOf(DsmNotification("n1", "Storage", "Volume 1 degraded", 100L, "warning")),
            )
            override suspend fun clearNotifications(): DsmResult<Unit> {
                clearedNotifs = true
                return DsmResult.Success(Unit)
            }
        }
        val fakePhotos = FakePhotosRepo()

        val tools = createBuiltinDsmToolsForTest(
            containerRepo = fakeContainerRepo,
            packageRepo = fakePkgRepo,
            controlPanelRepo = fakeCpRepo,
            photosRepo = fakePhotos,
        ).associateBy { it.name }

        // Docker check/update/prune/rebuild
        val checkRes = tools["check_docker_image_updates"]!!.execute(buildJsonObject {})
        assertFalse(checkRes.isError, checkRes.content)
        assertTrue(checkRes.content.contains("ghcr.io/iky002/ambra:latest"))

        val updRes = tools["update_docker_image"]!!.execute(buildJsonObject {
            put("repository", "ghcr.io/iky002/ambra:latest")
            put("prune_old_images", true)
        })
        assertFalse(updRes.isError, updRes.content)
        assertEquals("ghcr.io/iky002/ambra:latest", updatedImageRef)
        assertEquals(false, updatedImageDsmUpgradable) // Disabled native upgrade_start because Host Shell uses this image
        assertEquals(listOf("ambra"), updatedProjects) // dsmgr-host-shell Compose project excluded
        assertEquals(listOf("solo-ambra"), updatedContainers) // Host Shell & Compose container excluded
        assertTrue(updRes.content.contains("Host Shell"))

        // Conflicting embedded tag vs explicit tag rejected
        assertTrue(tools["update_docker_image"]!!.execute(buildJsonObject {
            put("repository", "ghcr.io/iky002/ambra:v1")
            put("tag", "v2")
        }).isError)
        // getProject YAML failure aborts fail-closed
        failGetProject = true
        assertTrue(tools["update_docker_image"]!!.execute(buildJsonObject {
            put("repository", "ghcr.io/iky002/ambra")
        }).isError)
        failGetProject = false

        // manage_docker_image pull uses pullImageAndWait, splits repo:tag, rejects invalid ref, and supports prune
        val imgTool = tools["manage_docker_image"]!!
        assertFalse(imgTool.execute(buildJsonObject { put("action", "pull"); put("repository", "nginx:1.27") }).isError)
        assertEquals(listOf("nginx" to "1.27"), pulledWithWait)
        assertTrue(imgTool.execute(buildJsonObject { put("action", "pull"); put("repository", "nginx:") }).isError)
        assertEquals(AgentToolRisk.DANGEROUS, imgTool.riskFor(buildJsonObject { put("action", "prune") }))
        assertFalse(imgTool.execute(buildJsonObject { put("action", "prune") }).isError)
        assertTrue(pruned)

        // control_compose_project rebuild + Host Shell & unknown fail-closed protection
        val composeCtrl = tools["control_compose_project"]!!
        assertEquals(AgentToolRisk.DANGEROUS, composeCtrl.riskFor(buildJsonObject { put("project_id", "p1"); put("action", "rebuild") }))
        assertFalse(composeCtrl.execute(buildJsonObject { put("project_id", "p1"); put("action", "rebuild") }).isError)
        assertEquals("p1:ambra", rebuiltId)
        assertTrue(composeCtrl.execute(buildJsonObject { put("project_id", "p-host"); put("action", "rebuild") }).isError)
        assertTrue(composeCtrl.execute(buildJsonObject { put("project_id", "unknown-id"); put("action", "rebuild") }).isError)

        // Package list + upgrade fail-closed checks & Control Panel notifications
        val pkgsOut = tools["list_packages"]!!.execute(buildJsonObject {})
        assertTrue(pkgsOut.content.contains("update=v24.0.5"))
        val pkgCtrl = tools["control_package"]!!
        assertEquals(AgentToolRisk.DANGEROUS, pkgCtrl.riskFor(buildJsonObject { put("package_id", "ContainerManager"); put("action", "upgrade") }))
        assertFalse(pkgCtrl.execute(buildJsonObject { put("package_id", "ContainerManager"); put("action", "upgrade") }).isError)
        assertEquals(listOf<Pair<String, String?>>("ContainerManager" to "https://synology/pkg.spk"), upgradedPkgs)
        // Package without update or missing package rejected; listInstalled failure fails closed
        assertTrue(pkgCtrl.execute(buildJsonObject { put("package_id", "SynologyPhotos"); put("action", "upgrade") }).isError)
        assertTrue(pkgCtrl.execute(buildJsonObject { put("package_id", "NonExistent"); put("action", "upgrade") }).isError)
        failListPackages = true
        assertTrue(pkgCtrl.execute(buildJsonObject { put("package_id", "ContainerManager"); put("action", "upgrade") }).isError)
        failListPackages = false
        assertEquals(1, upgradedPkgs.size)

        // Verify all 54 tools have non-empty localized titles & summaries in all 5 locales
        for (lang in listOf(AppLanguage.ZH_HANS, AppLanguage.ZH_HANT, AppLanguage.EN, AppLanguage.ES, AppLanguage.DE)) {
            for (tool in tools.values) {
                assertTrue(AgentToolLocalizer.titleFor(tool, lang).isNotBlank(), "Blank title for ${tool.name} in $lang")
                assertTrue(AgentToolLocalizer.summaryFor(tool, buildJsonObject {}, lang).isNotBlank(), "Blank summary for ${tool.name} in $lang")
            }
        }

        val notifOut = tools["get_control_panel_info"]!!.execute(buildJsonObject { put("section", "notifications") })
        assertTrue(notifOut.content.contains("Volume 1 degraded"))
        assertEquals(AgentToolRisk.DANGEROUS, tools["clear_dsm_notifications"]!!.riskFor(buildJsonObject {}))
        assertFalse(tools["clear_dsm_notifications"]!!.execute(buildJsonObject {}).isError)
        assertTrue(clearedNotifs)

        // Photos search & album management
        val photoSearch = tools["search_photos"]!!.execute(buildJsonObject { put("keyword", "cat"); put("space", "shared") })
        assertFalse(photoSearch.isError, photoSearch.content)
        assertTrue(photoSearch.content.contains("cat_pic.jpg"))

        val albumTool = tools["manage_photo_album"]!!
        assertFalse(albumTool.execute(buildJsonObject {
            put("action", "create")
            put("name", "Cats")
            put("photo_ids", buildJsonArray { add(JsonPrimitive(42)); add(JsonPrimitive(42)) })
        }).isError)
        assertEquals(listOf("Cats" to listOf(42L)), fakePhotos.createdAlbums)
        assertFalse(albumTool.execute(buildJsonObject {
            put("action", "add_items")
            put("album_id", 99)
            put("photo_ids", buildJsonArray { add(JsonPrimitive(10)); add(JsonPrimitive(11)) })
        }).isError)
        assertEquals(listOf(99L to listOf(10L, 11L)), fakePhotos.addedAlbumItems)
        assertTrue(albumTool.execute(buildJsonObject {
            put("action", "add_items")
            put("album_id", 99)
            put("photo_ids", buildJsonArray { add(JsonPrimitive(-1)) })
        }).isError)
    }

    @Test
    fun readTextFileAndEditTextFileToolsSupportSlicingAndPartialEdits() = runTest {
        val fileRepo = FakeFileRepo()
        val transferRepo = FakeTransferRepo()
        val bomCrlfDoc = TextFileDocument(
            path = "/docker/app/config.env",
            content = "HOST=0.0.0.0\nPORT=8080\nDEBUG=false\nWORKERS=2\nMODE=dev",
            lineEnding = TextLineEnding.CRLF,
            hasUtf8Bom = true,
            originalSizeBytes = 64,
        )
        fileRepo.textFileHandler = { path, _ ->
            when (path) {
                "/docker/app/config.env" -> DsmResult.Success(bomCrlfDoc)
                "/docker/app/empty.txt" -> DsmResult.Success(TextFileDocument(path = path, content = ""))
                "/docker/app/minified.json" -> DsmResult.Success(TextFileDocument(path = path, content = "{\"a\":\"" + "x".repeat(15_000) + "\"}"))
                "/docker/app/multi.env" -> DsmResult.Success(TextFileDocument(path = path, content = "A=1\nB=1\nC=1"))
                "/docker/app/big.log" -> DsmResult.Failure(DsmError.ServerError(-1, TextFileDocument.ERROR_FILE_TOO_LARGE))
                "/docker/app/bin.dat" -> DsmResult.Failure(DsmError.ServerError(-1, TextFileDocument.ERROR_BINARY_FILE))
                else -> DsmResult.Failure(DsmError.ServerError(408, "No such file"))
            }
        }
        fileRepo.textPreviewHandler = { DsmResult.Success("head-preview-line-1\nhead-preview-line-2") }

        val builtinTools = createBuiltinDsmToolsForTest(
            containerRepo = object : ContainerRepository {
                override suspend fun listContainers() = DsmResult.Success(emptyList<DockerContainer>())
                override suspend fun start(name: String) = DsmResult.Success(Unit)
                override suspend fun stop(name: String) = DsmResult.Success(Unit)
                override suspend fun restart(name: String) = DsmResult.Success(Unit)
                override suspend fun forceStop(name: String) = DsmResult.Success(Unit)
                override suspend fun deleteContainer(name: String) = DsmResult.Success(Unit)
                override suspend fun fetchContainerDetail(name: String) = DsmResult.Success("")
                override suspend fun fetchLogs(name: String, limit: Int) = DsmResult.Success(emptyList<DockerLogEntry>())
                override suspend fun listProjects() = DsmResult.Success(emptyList<DockerProject>())
                override suspend fun getProject(id: String) = DsmResult.Success(DockerProject(id, id, "", ""))
                override suspend fun createProject(name: String, sharePath: String, content: String) = DsmResult.Success(Unit)
                override suspend fun updateProject(id: String, content: String) = DsmResult.Success(Unit)
                override suspend fun startProject(id: String) = DsmResult.Success(Unit)
                override suspend fun stopProject(id: String) = DsmResult.Success(Unit)
                override suspend fun restartProject(id: String) = DsmResult.Success(Unit)
                override suspend fun buildProject(id: String) = DsmResult.Success(Unit)
                override suspend fun cleanProject(id: String) = DsmResult.Success(Unit)
                override suspend fun deleteProject(id: String) = DsmResult.Success(Unit)
                override suspend fun listImages() = DsmResult.Success(emptyList<DockerImage>())
                override suspend fun deleteImage(repository: String, tag: String) = DsmResult.Success(Unit)
                override suspend fun pullImage(repository: String, tag: String) = DsmResult.Success(Unit)
            },
            fileRepo = fileRepo,
            transferRepo = transferRepo,
        ).associateBy { it.name }

        val readTool = builtinTools.getValue("read_text_file")
        val sliced = readTool.execute(buildJsonObject {
            put("path", "/docker/app/config.env")
            put("start_line", 2)
            put("end_line", 4)
        })
        assertFalse(sliced.isError, sliced.content)
        assertTrue(sliced.content.contains("Lines 2-4 of 5 | CRLF | UTF-8 BOM"))
        assertTrue(sliced.content.contains("2: PORT=8080"))
        assertTrue(sliced.content.contains("4: WORKERS=2"))
        assertTrue(sliced.content.contains("start_line=5"))

        // Invalid range & binary rejection & >2MB fallback
        assertTrue(readTool.execute(buildJsonObject {
            put("path", "/docker/app/config.env")
            put("start_line", 5)
            put("end_line", 2)
        }).isError)
        assertTrue(readTool.execute(buildJsonObject {
            put("path", "/docker/app/config.env")
            put("start_line", "2")
        }).isError)
        val binaryRes = readTool.execute(buildJsonObject { put("path", "/docker/app/bin.dat") })
        assertTrue(binaryRes.isError)
        assertTrue(binaryRes.content.contains("binary"))
        val largeFallback = readTool.execute(buildJsonObject { put("path", "/docker/app/big.log") })
        assertFalse(largeFallback.isError, largeFallback.content)
        assertTrue(largeFallback.content.contains("head-preview-line-1"))
        assertTrue(readTool.execute(buildJsonObject {
            put("path", "/docker/app/big.log")
            put("start_line", 10)
        }).isError)

        // edit_text_file multi-edit preserves CRLF and UTF-8 BOM
        val editTool = builtinTools.getValue("edit_text_file")
        assertEquals(AgentToolRisk.MUTATION, editTool.riskFor(buildJsonObject {}))
        val editRes = editTool.execute(buildJsonObject {
            put("path", "/docker/app/config.env")
            put(
                "edits",
                buildJsonArray {
                    add(buildJsonObject {
                        put("old_text", "PORT=8080")
                        put("new_text", "PORT=9090")
                    })
                    add(buildJsonObject {
                        put("old_text", "MODE=dev")
                        put("new_text", "MODE=prod")
                    })
                },
            )
        })
        assertFalse(editRes.isError, editRes.content)
        assertTrue(editRes.content.contains("2 replacement(s) applied"))
        assertTrue(editRes.content.contains("CRLF, UTF-8 BOM"))
        assertTrue(editRes.content.contains("-PORT=8080"))
        assertTrue(editRes.content.contains("+PORT=9090"))
        assertEquals(1, transferRepo.rawUploads.size)
        val (dir, name, uploadedBytes) = transferRepo.rawUploads.first()
        assertEquals("/docker/app", dir)
        assertEquals("config.env", name)
        val expectedBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            "HOST=0.0.0.0\r\nPORT=9090\r\nDEBUG=false\r\nWORKERS=2\r\nMODE=prod".encodeToByteArray()
        assertTrue(uploadedBytes.contentEquals(expectedBytes), "Uploaded bytes should preserve UTF-8 BOM and CRLF")
        assertEquals(listOf<String?>("/docker/app"), fileRepo.invalidated)

        // Shorthand old_text / new_text also works
        val shorthandRes = editTool.execute(buildJsonObject {
            put("path", "/docker/app/config.env")
            put("old_text", "DEBUG=false")
            put("new_text", "DEBUG=true")
        })
        assertFalse(shorthandRes.isError, shorthandRes.content)
        assertEquals(2, transferRepo.rawUploads.size)

        // Reject conflicting parameters, binary file, non-string values, and missing match
        assertTrue(editTool.execute(buildJsonObject {
            put("path", "/docker/app/config.env")
            put("edits", buildJsonArray {
                add(buildJsonObject { put("old_text", "PORT=8080"); put("new_text", "PORT=1") })
            })
            put("old_text", "PORT=8080")
            put("new_text", "PORT=2")
        }).isError)
        assertTrue(editTool.execute(buildJsonObject {
            put("path", "/docker/app/bin.dat")
            put("old_text", "x")
            put("new_text", "y")
        }).isError)
        assertTrue(editTool.execute(buildJsonObject {
            put("path", "/docker/app/config.env")
            put("old_text", 123)
            put("new_text", "y")
        }).isError)
        assertTrue(editTool.execute(buildJsonObject {
            put("path", "/docker/app/config.env")
            put("old_text", "NON_EXISTENT_LINE")
            put("new_text", "y")
        }).isError)

        // Empty file, out-of-range start_line, and oversized single line (must NOT loop with start_line=1)
        val emptyRead = readTool.execute(buildJsonObject { put("path", "/docker/app/empty.txt") })
        assertFalse(emptyRead.isError)
        assertTrue(emptyRead.content.contains("Empty file"))
        assertTrue(readTool.execute(buildJsonObject {
            put("path", "/docker/app/config.env")
            put("start_line", 50)
        }).isError)
        val minifiedRead = readTool.execute(buildJsonObject { put("path", "/docker/app/minified.json") })
        assertFalse(minifiedRead.isError)
        assertTrue(minifiedRead.content.contains("exceeded character limit"))
        assertFalse(minifiedRead.content.contains("start_line=1"))

        // edit_text_file: replace_all, mixed edits + replace_all rejection, >50 edits rejection, step-2 failure does not upload
        val replaceAllRes = editTool.execute(buildJsonObject {
            put("path", "/docker/app/multi.env")
            put("old_text", "=1")
            put("new_text", "=2")
            put("replace_all", true)
        })
        assertFalse(replaceAllRes.isError, replaceAllRes.content)
        assertTrue(replaceAllRes.content.contains("3 replacement(s) applied"))

        assertTrue(editTool.execute(buildJsonObject {
            put("path", "/docker/app/multi.env")
            put("edits", buildJsonArray { add(buildJsonObject { put("old_text", "A=1"); put("new_text", "A=2") }) })
            put("replace_all", true)
        }).isError)

        assertTrue(editTool.execute(buildJsonObject {
            put("path", "/docker/app/multi.env")
            put("edits", buildJsonArray {
                repeat(51) { idx ->
                    add(buildJsonObject { put("old_text", "k$idx"); put("new_text", "v$idx") })
                }
            })
        }).isError)

        val uploadsBeforePartialFail = transferRepo.rawUploads.size
        assertTrue(editTool.execute(buildJsonObject {
            put("path", "/docker/app/multi.env")
            put("edits", buildJsonArray {
                add(buildJsonObject { put("old_text", "A=1"); put("new_text", "A=9") })
                add(buildJsonObject { put("old_text", "MISSING_KEY"); put("new_text", "X=1") })
            })
        }).isError)
        assertEquals(uploadsBeforePartialFail, transferRepo.rawUploads.size)

        // Malformed args must not crash previewFor / summaryFor
        val malformed = buildJsonObject { put("path", "/docker/app/config.env"); put("edits", 123) }
        assertTrue(editTool.summaryFor(malformed).isNotBlank())
        assertTrue(editTool.previewFor(malformed).contains("error:"))
    }

    private fun createBuiltinDsmToolsForTest(
        containerRepo: ContainerRepository,
        fileRepo: FileStationRepository = FakeFileRepo(),
        transferRepo: TransferRepository = FakeTransferRepo(),
        packageRepo: PackageRepository = object : PackageRepository {
            override suspend fun listInstalled() = DsmResult.Success(emptyList<InstalledPackage>())
            override suspend fun start(packageId: String) = DsmResult.Success(Unit)
            override suspend fun stop(packageId: String) = DsmResult.Success(Unit)
        },
        controlPanelRepo: ControlPanelRepository = object : ControlPanelRepository {
            override suspend fun listTasks() = DsmResult.Success(emptyList<ScheduledTask>())
            override suspend fun runTask(taskId: Int) = DsmResult.Success(Unit)
            override suspend fun setTaskEnabled(taskId: Int, enabled: Boolean) = DsmResult.Success(Unit)
            override suspend fun listSharedFolders() = DsmResult.Success(emptyList<SharedFolderInfo>())
            override suspend fun listUsers() = DsmResult.Success(emptyList<DsmUserInfo>())
            override suspend fun getSshSettings() = DsmResult.Success(SshSettings(false, 22, false))
            override suspend fun setSshSettings(enabled: Boolean, port: Int, enableTelnet: Boolean) = DsmResult.Success(Unit)
        },
        photosRepo: PhotosRepository = FakePhotosRepo(),
    ): List<DsmTool> = createBuiltinDsmTools(
        authRepository = DefaultAuthRepository(
            NasProfileStore(
                object : KeyValueStore {
                    private val m = mutableMapOf<String, String>()
                    override fun getString(key: String) = m[key]
                    override fun putString(key: String, value: String) { m[key] = value }
                    override fun remove(key: String) { m.remove(key) }
                },
            ),
        ),
        dashboardRepository = FakeDashboardRepo(),
        containerRepository = containerRepo,
        fileStationRepository = fileRepo,
        transferRepository = transferRepo,
        storageRepository = object : StorageRepository {
            override suspend fun loadOverview() = DsmResult.Success(StorageOverviewSnapshot())
        },
        packageRepository = packageRepo,
        logCenterRepository = object : LogCenterRepository {
            override suspend fun listLogs(limit: Int) = DsmResult.Success(emptyList<SystemLogEntry>())
        },
        controlPanelRepository = controlPanelRepo,
        vmmRepository = object : VmmRepository {
            override suspend fun listGuests() = DsmResult.Success(emptyList<VmmGuest>())
            override suspend fun powerOn(guestId: String) = DsmResult.Success(Unit)
            override suspend fun shutdown(guestId: String) = DsmResult.Success(Unit)
            override suspend fun forcePowerOff(guestId: String) = DsmResult.Success(Unit)
        },
        downloadStationRepository = object : DownloadStationRepository {
            override suspend fun listTasks() = DsmResult.Success(emptyList<DownloadTask>())
            override suspend fun createTask(uri: String, destination: String?) = DsmResult.Success(Unit)
            override suspend fun pause(taskId: String) = DsmResult.Success(Unit)
            override suspend fun resume(taskId: String) = DsmResult.Success(Unit)
            override suspend fun delete(taskId: String) = DsmResult.Success(Unit)
        },
        photosRepository = photosRepo,
    )
}
