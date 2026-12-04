package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoAlbum
import com.iky.dsmgr.core.model.PhotoFolder
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoSpace
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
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
}
