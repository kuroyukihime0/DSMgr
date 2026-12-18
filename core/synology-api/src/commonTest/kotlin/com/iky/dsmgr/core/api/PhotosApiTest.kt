package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoAlbum
import com.iky.dsmgr.core.model.PhotoCategoryItem
import com.iky.dsmgr.core.model.PhotoDetailInfo
import com.iky.dsmgr.core.model.PhotoFolder
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoPage
import com.iky.dsmgr.core.model.PhotoSpace
import com.iky.dsmgr.core.model.PhotoSystemAlbumKind
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PhotosApiTest {

    private val registry = ApiRegistry(
        mapOf(
            "SYNO.Foto.Browse.Item" to ApiDescriptor("SYNO.Foto.Browse.Item", "entry.cgi", 1, 5),
            "SYNO.FotoTeam.Browse.Item" to ApiDescriptor("SYNO.FotoTeam.Browse.Item", "entry.cgi", 1, 5),
            "SYNO.Foto.Browse.Album" to ApiDescriptor("SYNO.Foto.Browse.Album", "entry.cgi", 1, 4),
            "SYNO.Foto.Browse.Folder" to ApiDescriptor("SYNO.Foto.Browse.Folder", "entry.cgi", 1, 2),
            "SYNO.FotoTeam.Browse.Folder" to ApiDescriptor("SYNO.FotoTeam.Browse.Folder", "entry.cgi", 1, 2),
            "SYNO.Foto.Thumbnail" to ApiDescriptor("SYNO.Foto.Thumbnail", "entry.cgi", 1, 2),
            "SYNO.Foto.Browse.RecentlyAdded" to ApiDescriptor("SYNO.Foto.Browse.RecentlyAdded", "entry.cgi", 1, 4),
            "SYNO.Foto.Browse.Person" to ApiDescriptor("SYNO.Foto.Browse.Person", "entry.cgi", 1, 4),
            "SYNO.Foto.Browse.SimilarItem" to ApiDescriptor("SYNO.Foto.Browse.SimilarItem", "entry.cgi", 1, 4),
            "SYNO.Foto.Favorite" to ApiDescriptor("SYNO.Foto.Favorite", "entry.cgi", 1, 1),
            "SYNO.Foto.Upload.Item" to ApiDescriptor("SYNO.Foto.Upload.Item", "entry.cgi", 1, 4),
            "SYNO.FotoTeam.Upload.Item" to ApiDescriptor("SYNO.FotoTeam.Upload.Item", "entry.cgi", 1, 4),
        ),
    )

    @Test
    fun listsPersonalItemsAlbumsAndThumbnails() = runTest {
        val engine = MockEngine { request ->
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val apiParam = request.url.parameters["api"]
            if (apiParam == "SYNO.Foto.Thumbnail") {
                respond(
                    content = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "image/jpeg"),
                )
            } else {
                val form = assertIs<FormDataContent>(request.body).formData
                when (form["api"]) {
                    "SYNO.Foto.Browse.Item" -> respond(
                        """
                        {
                          "success": true,
                          "data": {
                            "list": [
                              {
                                "id": 10874,
                                "filename": "sunset.jpg",
                                "type": "photo",
                                "filesize": 2048576,
                                "time": 1711958400,
                                "additional": {
                                  "resolution": {"width": 4032, "height": 3024},
                                  "thumbnail": {"unit_id": 10874, "cache_key": "10874_1652165051"}
                                }
                              }
                            ]
                          }
                        }
                        """.trimIndent(),
                        HttpStatusCode.OK,
                        headers,
                    )

                    "SYNO.Foto.Browse.Album" -> respond(
                        """
                        {
                          "success": true,
                          "data": {
                            "list": [
                              {
                                "id": 19,
                                "name": "Tokyo Trip",
                                "item_count": 42,
                                "shared": true,
                                "additional": {
                                  "thumbnail": {"unit_id": 10874, "cache_key": "10874_1652165051"}
                                }
                              }
                            ]
                          }
                        }
                        """.trimIndent(),
                        HttpStatusCode.OK,
                        headers,
                    )

                    "SYNO.Foto.Browse.Folder" -> respond(
                        """
                        {
                          "success": true,
                          "data": {
                            "list": [
                              {
                                "id": 7,
                                "name": "/2025/Travel",
                                "parent": 0,
                                "shared": false
                              }
                            ]
                          }
                        }
                        """.trimIndent(),
                        HttpStatusCode.OK,
                        headers,
                    )

                    else -> respond("""{"success": false, "error": {"code": 102}}""", HttpStatusCode.OK, headers)
                }
            }
        }

        val api = PhotosApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        val items = assertIs<DsmResult.Success<List<PhotoItem>>>(api.listItems(PhotoSpace.PERSONAL)).data
        assertEquals(1, items.size)
        assertEquals("sunset.jpg", items[0].filename)
        assertEquals("10874_1652165051", items[0].cacheKey)
        assertEquals(4032, items[0].width)

        val albums = assertIs<DsmResult.Success<List<PhotoAlbum>>>(api.listAlbums()).data
        assertEquals(1, albums.size)
        assertEquals("Tokyo Trip", albums[0].name)
        assertEquals(42, albums[0].itemCount)
        assertTrue(albums[0].shared)

        val folders = assertIs<DsmResult.Success<List<PhotoFolder>>>(api.listFolders(PhotoSpace.PERSONAL)).data
        assertEquals(1, folders.size)
        assertEquals(7L, folders[0].id)
        assertEquals("Travel", folders[0].name)

        val thumb = assertIs<DsmResult.Success<ByteArray>>(
            api.fetchThumbnailBytes(PhotoSpace.PERSONAL, 10874L, "10874_1652165051", "sm"),
        ).data
        assertEquals(3, thumb.size)
    }

    @Test
    fun resolvesSharedRootFolderIdAndListsSystemAlbumsAndCategories() = runTest {
        val engine = MockEngine { request ->
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val form = assertIs<FormDataContent>(request.body).formData
            when {
                form["api"] == "SYNO.FotoTeam.Browse.Folder" && form["method"] == "get" -> respond(
                    """{"success": true, "data": {"folder": {"id": 12, "name": "/"}}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                form["api"] == "SYNO.Foto.Browse.RecentlyAdded" -> respond(
                    """{"success": true, "data": {"list": [{"id": 501, "filename": "clip.mp4", "type": "video", "filesize": 1024}]}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                form["api"] == "SYNO.Foto.Browse.Person" -> respond(
                    """{"success": true, "data": {"list": [{"id": 8, "name": "Alice", "item_count": 15, "additional": {"thumbnail": {"person_id": 8, "cache_key": "ck"}}}]}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                form["api"] == "SYNO.Foto.Browse.Item" && form["type"] == "video" -> respond(
                    """{"success": true, "data": {"list": [{"id": 777, "filename": "demo.mp4", "type": "video"}]}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                else -> respond("""{"success": false, "error": {"code": 102}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = PhotosApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))
        assertEquals(12L, api.resolveRootFolderId(PhotoSpace.SHARED))

        val recent = assertIs<DsmResult.Success<List<PhotoItem>>>(
            api.listSystemAlbumItems(PhotoSystemAlbumKind.RECENTLY_ADDED),
        ).data
        assertEquals(1, recent.size)
        assertEquals("clip.mp4", recent[0].filename)

        val videos = assertIs<DsmResult.Success<List<PhotoItem>>>(
            api.listSystemAlbumItems(PhotoSystemAlbumKind.VIDEOS),
        ).data
        assertEquals(1, videos.size)
        assertTrue(videos[0].isVideo)

        val people = assertIs<DsmResult.Success<List<PhotoCategoryItem>>>(
            api.listSystemCategories(PhotoSystemAlbumKind.PEOPLE),
        ).data
        assertEquals(1, people.size)
        assertEquals("Alice", people[0].name)
        assertEquals(15, people[0].itemCount)
        assertEquals(8L, people[0].coverUnitId)
        assertEquals("person", people[0].coverThumbnailType)
    }

    @Test
    fun getsItemDetailAndDeletesPersonalOrSharedItem() = runTest {
        val deletedCalls = mutableListOf<Pair<String, String>>()
        val engine = MockEngine { request ->
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val form = assertIs<FormDataContent>(request.body).formData
            when {
                form["api"] == "SYNO.Foto.Browse.Item" && form["method"] == "get" -> respond(
                    """
                    {
                      "success": true,
                      "data": {
                        "list": [
                          {
                            "id": 42,
                            "filename": "IMG_0042.HEIC",
                            "folder_id": 15,
                            "type": "photo",
                            "filesize": 3145728,
                            "time": 1711958400,
                            "additional": {
                              "resolution": {"width": 4032, "height": 3024},
                              "description": "Night skyline",
                              "exif": {
                                "camera": "iPhone 15 Pro",
                                "lens": "24mm f/1.78",
                                "aperture": "f/1.78",
                                "exposure_time": "1/60",
                                "iso": "125",
                                "focal_length": "24 mm"
                              },
                              "address": {"country": "Japan", "city": "Tokyo", "district": "Shibuya"},
                              "gps": {"latitude": 35.6595, "longitude": 139.7005},
                              "tag": [{"id": 1, "name": "Travel"}, {"id": 2, "name": "Night"}]
                            }
                          }
                        ]
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    headers,
                )
                form["api"] == "SYNO.Foto.Browse.Folder" && form["method"] == "get" && form["id"] == "15" -> respond(
                    """{"success": true, "data": {"folder": {"id": 15, "name": "/2026/Tokyo"}}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                form["method"] == "delete" -> {
                    deletedCalls += (form["api"].orEmpty() to form["id"].orEmpty())
                    respond("""{"success": true}""", HttpStatusCode.OK, headers)
                }
                else -> respond("""{"success": false, "error": {"code": 102}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = PhotosApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))
        val personalItem = PhotoItem(id = 42L, filename = "IMG_0042.HEIC", type = "photo", space = PhotoSpace.PERSONAL)
        val sharedItem = PhotoItem(id = 99L, filename = "team.jpg", type = "photo", space = PhotoSpace.SHARED)

        val detail = assertIs<DsmResult.Success<PhotoDetailInfo>>(api.getItemDetail(personalItem)).data
        assertEquals("/Photos/2026/Tokyo/IMG_0042.HEIC", detail.filePath)
        assertEquals("iPhone 15 Pro", detail.camera)
        assertEquals("f/1.78", detail.aperture)
        assertEquals("Japan · Tokyo · Shibuya", detail.address)
        assertEquals(listOf("Travel", "Night"), detail.tags)
        assertEquals("Night skyline", detail.description)
        assertEquals(35.6595, detail.latitude)

        assertIs<DsmResult.Success<Unit>>(api.deleteItem(personalItem))
        assertIs<DsmResult.Success<Unit>>(api.deleteItem(sharedItem))
        assertEquals(
            listOf(
                "SYNO.Foto.Browse.Item" to "[42]",
                "SYNO.FotoTeam.Browse.Item" to "[99]",
            ),
            deletedCalls,
        )
    }

    @Test
    fun listsFavoritesViaFilterAndSimilarGroupsWithTotalCounts() = runTest {
        val engine = MockEngine { request ->
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val form = assertIs<FormDataContent>(request.body).formData
            when {
                form["api"] == "SYNO.Foto.Browse.Item" && form["method"] == "list_with_filter" && form["favorite"] == "true" -> respond(
                    """{"success": true, "data": {"list": [{"id": 888, "filename": "fav_only.jpg", "type": "photo", "filesize": 512}]}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                form["api"] == "SYNO.Foto.Browse.Item" && form["method"] == "count_with_filter" && form["favorite"] == "true" -> respond(
                    """{"success": true, "data": {"count": 1}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                form["api"] == "SYNO.Foto.Browse.SimilarItem" && form["method"] == "list" -> respond(
                    """
                    {
                      "success": true,
                      "data": {
                        "list": [
                          {
                            "id": 9001,
                            "filename": "burst_1.jpg",
                            "type": "photo",
                            "similar": {"id": 501, "count": 3, "top_pick": 9001, "item_id": [9001, 9002, 9003]},
                            "additional": {"thumbnail": {"unit_id": 9001, "cache_key": "k1"}}
                          },
                          {
                            "id": 9999,
                            "filename": "ungrouped.jpg",
                            "type": "photo"
                          }
                        ]
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    headers,
                )
                form["api"] == "SYNO.Foto.Browse.Item" && form["method"] == "get" && form["id"] == "[9001,9002,9003]" -> respond(
                    """{"success": true, "data": {"list": [{"id": 9001, "filename": "burst_1.jpg", "type": "photo"}, {"id": 9002, "filename": "burst_2.jpg", "type": "photo"}, {"id": 9003, "filename": "burst_3.jpg", "type": "photo"}]}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                else -> respond("""{"success": false, "error": {"code": 102}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = PhotosApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        val favPage = assertIs<DsmResult.Success<PhotoPage<PhotoItem>>>(
            api.listSystemAlbumItemsPage(PhotoSystemAlbumKind.FAVORITES),
        ).data
        assertEquals(1, favPage.items.size)
        assertEquals("fav_only.jpg", favPage.items[0].filename)
        assertEquals(1, favPage.totalCount)

        assertTrue(PhotoSystemAlbumKind.SIMILAR.isCategoryList)
        val similarGroups = assertIs<DsmResult.Success<PhotoPage<PhotoCategoryItem>>>(
            api.listSystemCategoriesPage(PhotoSystemAlbumKind.SIMILAR),
        ).data
        assertEquals(1, similarGroups.items.size)
        assertEquals(501L, similarGroups.items[0].id)
        assertEquals(3, similarGroups.items[0].itemCount)
        assertEquals(listOf(9001L, 9002L, 9003L), similarGroups.items[0].memberItemIds)
        assertEquals(1, similarGroups.totalCount)

        val groupPhotos = assertIs<DsmResult.Success<PhotoPage<PhotoItem>>>(
            api.listSystemAlbumItemsPage(
                PhotoSystemAlbumKind.SIMILAR,
                categoryId = 501L,
                memberItemIds = similarGroups.items[0].memberItemIds,
            ),
        ).data
        assertEquals(3, groupPhotos.items.size)
        assertEquals(3, groupPhotos.totalCount)
    }

    @Test
    fun nonPagedWrappersSkipCountAndFavoritesNeverFallbackToUnfilteredList() = runTest {
        val methodsCalled = mutableListOf<String>()
        val engine = MockEngine { request ->
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val form = assertIs<FormDataContent>(request.body).formData
            methodsCalled += "${form["api"]}:${form["method"]}"
            when {
                form["api"] == "SYNO.Foto.Browse.Item" && form["method"] == "list" -> respond(
                    """{"success": true, "data": {"list": [{"id": 1, "filename": "a.jpg", "type": "photo"}]}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                form["api"] == "SYNO.Foto.Browse.Item" && form["method"] == "list_with_filter" -> respond(
                    """{"success": false, "error": {"code": 103}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                else -> respond("""{"success": false, "error": {"code": 102}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = PhotosApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        val items = assertIs<DsmResult.Success<List<PhotoItem>>>(api.listItems(offset = 0, limit = 1)).data
        assertEquals(1, items.size)
        assertTrue(methodsCalled.none { it.endsWith(":count") || it.endsWith(":count_with_filter") })

        methodsCalled.clear()
        val favRes = api.listSystemAlbumItemsPage(PhotoSystemAlbumKind.FAVORITES)
        assertIs<DsmResult.Failure>(favRes)
        assertTrue(methodsCalled.none { it == "SYNO.Foto.Browse.Item:list" })
    }

    @Test
    fun uploadPhotoSendsRfc7578MultipartForTimelineFolderAnd103Fallback() = runTest {
        val jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)
        val captured = mutableListOf<HttpRequestData>()
        var failUploadToFolderWith103 = false

        val engine = MockEngine { request ->
            captured += request
            val method = request.url.parameters["method"]
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            if (failUploadToFolderWith103 && method == "upload_to_folder") {
                respond("""{"success": false, "error": {"code": 103}}""", HttpStatusCode.OK, headers)
            } else {
                respond("""{"success": true, "data": {}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = PhotosApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        // 1. Personal timeline upload (no folderId -> method=upload)
        assertIs<DsmResult.Success<Unit>>(
            api.uploadPhoto(PhotoSpace.PERSONAL, "晚霞_01.jpg", jpegBytes, folderId = null),
        )
        assertEquals(1, captured.size)
        assertValidMultipartRequest(
            request = captured[0],
            expectedApi = "SYNO.Foto.Upload.Item",
            expectedVersion = 4,
            expectedMethod = "upload",
            expectedFields = listOf(
                "name" to "晚霞_01.jpg",
                "filename" to "晚霞_01.jpg",
                "duplicate" to "rename",
            ),
            expectedFileName = "晚霞_01.jpg",
            expectedFileBytes = jpegBytes,
        )

        // 2. Folder upload normal success (folderId=42 -> method=upload_to_folder)
        captured.clear()
        assertIs<DsmResult.Success<Unit>>(
            api.uploadPhoto(PhotoSpace.PERSONAL, "trip.jpg", jpegBytes, folderId = 42L),
        )
        assertEquals(1, captured.size)
        assertValidMultipartRequest(
            request = captured[0],
            expectedApi = "SYNO.Foto.Upload.Item",
            expectedVersion = 4,
            expectedMethod = "upload_to_folder",
            expectedFields = listOf(
                "name" to "trip.jpg",
                "filename" to "trip.jpg",
                "duplicate" to "rename",
                "target_folder_id" to "42",
            ),
            expectedFileName = "trip.jpg",
            expectedFileBytes = jpegBytes,
        )

        // 3. Folder upload 103 fallback (upload_to_folder -> 103 -> fallback to upload)
        captured.clear()
        failUploadToFolderWith103 = true
        assertIs<DsmResult.Success<Unit>>(
            api.uploadPhoto(PhotoSpace.SHARED, "team_photo.jpg", jpegBytes, folderId = 99L),
        )
        assertEquals(2, captured.size)
        assertValidMultipartRequest(
            request = captured[0],
            expectedApi = "SYNO.FotoTeam.Upload.Item",
            expectedVersion = 4,
            expectedMethod = "upload_to_folder",
            expectedFields = listOf(
                "name" to "team_photo.jpg",
                "filename" to "team_photo.jpg",
                "duplicate" to "rename",
                "target_folder_id" to "99",
            ),
            expectedFileName = "team_photo.jpg",
            expectedFileBytes = jpegBytes,
        )
        assertValidMultipartRequest(
            request = captured[1],
            expectedApi = "SYNO.FotoTeam.Upload.Item",
            expectedVersion = 4,
            expectedMethod = "upload",
            expectedFields = listOf(
                "name" to "team_photo.jpg",
                "filename" to "team_photo.jpg",
                "duplicate" to "rename",
                "target_folder_id" to "99",
            ),
            expectedFileName = "team_photo.jpg",
            expectedFileBytes = jpegBytes,
        )
    }
}
