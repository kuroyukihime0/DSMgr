package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.data.DashboardRepository
import com.iky.dsmgr.core.data.FileStationRepository
import com.iky.dsmgr.core.data.PhotosRepository
import com.iky.dsmgr.core.data.TransferRepository
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.DashboardSnapshot
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.FileSortBy
import com.iky.dsmgr.core.model.PhotoAlbum
import com.iky.dsmgr.core.model.PhotoCategoryItem
import com.iky.dsmgr.core.model.PhotoDetailInfo
import com.iky.dsmgr.core.model.PhotoFolder
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoSpace
import com.iky.dsmgr.core.model.PhotoSystemAlbumKind
import com.iky.dsmgr.core.model.ProcessInfo
import com.iky.dsmgr.core.model.SharedLink
import com.iky.dsmgr.core.model.SortDirection
import com.iky.dsmgr.core.model.TransferDirection
import com.iky.dsmgr.core.model.TransferStatus
import com.iky.dsmgr.core.model.TransferTask
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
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
    }

    private class FakeFileRepo : FileStationRepository {
        val invalidated = mutableListOf<String?>()
        override fun invalidateDirectory(path: String?) { invalidated += path }
        override suspend fun listDirectory(path: String?, sortBy: FileSortBy, sortDirection: SortDirection) =
            DsmResult.Success(emptyList<FileEntry>())
        override suspend fun createFolder(parentPath: String, name: String) = DsmResult.Success(Unit)
        override suspend fun rename(path: String, newName: String) = DsmResult.Success(Unit)
        override suspend fun delete(path: String) = DsmResult.Success(Unit)
        override suspend fun listSharingLinks() = DsmResult.Success(emptyList<SharedLink>())
        override suspend fun createSharingLink(path: String, password: String?) =
            DsmResult.Success(SharedLink(id = "1", name = "n", path = path, url = "url", status = "valid", expireDate = "", hasPassword = false))
        override suspend fun deleteSharingLink(linkId: String) = DsmResult.Success(Unit)
        override suspend fun readTextPreview(path: String) = DsmResult.Success("")
    }

    private class FakeTransferRepo : TransferRepository {
        override val tasks: StateFlow<List<TransferTask>> = MutableStateFlow(emptyList())
        val uploads = mutableListOf<Triple<String, String, String>>()
        override suspend fun downloadFile(remotePath: String, fileName: String) =
            TransferTask("1", fileName, remotePath, TransferDirection.DOWNLOAD, TransferStatus.COMPLETED)
        override suspend fun uploadTextFile(destFolderPath: String, fileName: String, content: String): TransferTask {
            uploads += Triple(destFolderPath, fileName, content)
            return TransferTask("2", fileName, "$destFolderPath/$fileName", TransferDirection.UPLOAD, TransferStatus.COMPLETED)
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
        assertEquals(6, tools.size)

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
            authRepository = com.iky.dsmgr.core.data.DefaultAuthRepository(
                com.iky.dsmgr.core.security.NasProfileStore(
                    object : com.iky.dsmgr.core.security.KeyValueStore {
                        private val m = mutableMapOf<String, String>()
                        override fun getString(key: String) = m[key]
                        override fun putString(key: String, value: String) { m[key] = value }
                        override fun remove(key: String) { m.remove(key) }
                    },
                ),
            ),
            dashboardRepository = dash,
            containerRepository = object : com.iky.dsmgr.core.data.ContainerRepository {
                override suspend fun listContainers() = DsmResult.Success(emptyList<com.iky.dsmgr.core.model.DockerContainer>())
                override suspend fun start(name: String) = DsmResult.Success(Unit)
                override suspend fun stop(name: String) = DsmResult.Success(Unit)
                override suspend fun restart(name: String) = DsmResult.Success(Unit)
                override suspend fun forceStop(name: String) = DsmResult.Success(Unit)
                override suspend fun deleteContainer(name: String) = DsmResult.Success(Unit)
                override suspend fun fetchContainerDetail(name: String) = DsmResult.Success("")
                override suspend fun fetchLogs(name: String, limit: Int) = DsmResult.Success(emptyList<com.iky.dsmgr.core.model.DockerLogEntry>())
                override suspend fun listProjects() = DsmResult.Success(emptyList<com.iky.dsmgr.core.model.DockerProject>())
                override suspend fun getProject(id: String) = DsmResult.Success(com.iky.dsmgr.core.model.DockerProject(id, id, "", ""))
                override suspend fun createProject(name: String, sharePath: String, content: String) = DsmResult.Success(Unit)
                override suspend fun updateProject(id: String, content: String) = DsmResult.Success(Unit)
                override suspend fun startProject(id: String) = DsmResult.Success(Unit)
                override suspend fun stopProject(id: String) = DsmResult.Success(Unit)
                override suspend fun restartProject(id: String) = DsmResult.Success(Unit)
                override suspend fun buildProject(id: String) = DsmResult.Success(Unit)
                override suspend fun cleanProject(id: String) = DsmResult.Success(Unit)
                override suspend fun deleteProject(id: String) = DsmResult.Success(Unit)
                override suspend fun listImages() = DsmResult.Success(emptyList<com.iky.dsmgr.core.model.DockerImage>())
                override suspend fun deleteImage(repository: String, tag: String) = DsmResult.Success(Unit)
                override suspend fun pullImage(repository: String, tag: String) = DsmResult.Success(Unit)
            },
            fileStationRepository = FakeFileRepo(),
            transferRepository = FakeTransferRepo(),
            storageRepository = object : com.iky.dsmgr.core.data.StorageRepository {
                override suspend fun loadOverview() = DsmResult.Success(com.iky.dsmgr.core.model.StorageOverviewSnapshot())
            },
            packageRepository = object : com.iky.dsmgr.core.data.PackageRepository {
                override suspend fun listInstalled() = DsmResult.Success(emptyList<com.iky.dsmgr.core.model.InstalledPackage>())
                override suspend fun start(packageId: String) = DsmResult.Success(Unit)
                override suspend fun stop(packageId: String) = DsmResult.Success(Unit)
            },
            logCenterRepository = object : com.iky.dsmgr.core.data.LogCenterRepository {
                override suspend fun listLogs(limit: Int) = DsmResult.Success(emptyList<com.iky.dsmgr.core.model.SystemLogEntry>())
            },
            controlPanelRepository = object : com.iky.dsmgr.core.data.ControlPanelRepository {
                override suspend fun listTasks() = DsmResult.Success(emptyList<com.iky.dsmgr.core.model.ScheduledTask>())
                override suspend fun runTask(taskId: Int) = DsmResult.Success(Unit)
                override suspend fun setTaskEnabled(taskId: Int, enabled: Boolean) = DsmResult.Success(Unit)
                override suspend fun listSharedFolders() = DsmResult.Success(emptyList<com.iky.dsmgr.core.model.SharedFolderInfo>())
                override suspend fun listUsers() = DsmResult.Success(emptyList<com.iky.dsmgr.core.model.DsmUserInfo>())
                override suspend fun getSshSettings() = DsmResult.Success(com.iky.dsmgr.core.model.SshSettings(false, 22, false))
                override suspend fun setSshSettings(enabled: Boolean, port: Int, enableTelnet: Boolean) = DsmResult.Success(Unit)
            },
            vmmRepository = object : com.iky.dsmgr.core.data.VmmRepository {
                override suspend fun listGuests() = DsmResult.Success(emptyList<com.iky.dsmgr.core.model.VmmGuest>())
                override suspend fun powerOn(guestId: String) = DsmResult.Success(Unit)
                override suspend fun shutdown(guestId: String) = DsmResult.Success(Unit)
                override suspend fun forcePowerOff(guestId: String) = DsmResult.Success(Unit)
            },
            downloadStationRepository = object : com.iky.dsmgr.core.data.DownloadStationRepository {
                override suspend fun listTasks() = DsmResult.Success(emptyList<com.iky.dsmgr.core.model.DownloadTask>())
                override suspend fun createTask(uri: String, destination: String?) = DsmResult.Success(Unit)
                override suspend fun pause(taskId: String) = DsmResult.Success(Unit)
                override suspend fun resume(taskId: String) = DsmResult.Success(Unit)
                override suspend fun delete(taskId: String) = DsmResult.Success(Unit)
            },
            photosRepository = FakePhotosRepo(),
        )
        assertEquals(42, tools.size)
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
}
