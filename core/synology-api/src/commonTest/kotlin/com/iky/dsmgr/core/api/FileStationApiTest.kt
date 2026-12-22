package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.SharedLink
import com.iky.dsmgr.core.model.TextFileDocument
import com.iky.dsmgr.core.model.TextLineEnding
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FileStationApiTest {

    private val registry = ApiRegistry(
        mapOf(
            "SYNO.FileStation.List" to ApiDescriptor("SYNO.FileStation.List", "entry.cgi", 1, 2),
            "SYNO.FileStation.CreateFolder" to ApiDescriptor("SYNO.FileStation.CreateFolder", "entry.cgi", 1, 2),
            "SYNO.FileStation.Rename" to ApiDescriptor("SYNO.FileStation.Rename", "entry.cgi", 1, 2),
            "SYNO.FileStation.Delete" to ApiDescriptor("SYNO.FileStation.Delete", "entry.cgi", 1, 2),
            "SYNO.FileStation.Sharing" to ApiDescriptor("SYNO.FileStation.Sharing", "entry.cgi", 1, 3),
            "SYNO.FileStation.Download" to ApiDescriptor("SYNO.FileStation.Download", "entry.cgi", 1, 2),
            "SYNO.FileStation.Upload" to ApiDescriptor("SYNO.FileStation.Upload", "entry.cgi", 1, 2),
        ),
    )

    @Test
    fun listsSharesAndFolderWithDirectoriesFirst() = runTest {
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            when (form["method"]) {
                "list_share" -> respond(
                    """
                    {
                      "success": true,
                      "data": {
                        "shares": [
                          {"name": "docker", "path": "/docker", "isdir": true, "additional": {"description": "Container data"}},
                          {"name": "video", "path": "/video", "isdir": true}
                        ]
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    headers,
                )

                "list" -> {
                    assertEquals("/docker", form["folder_path"])
                    respond(
                        """
                        {
                          "success": true,
                          "data": {
                            "files": [
                              {"name": "compose.yaml", "path": "/docker/compose.yaml", "isdir": false, "additional": {"size": 2048, "time": {"mtime": 1733200000}, "owner": {"user": "admin"}}},
                              {"name": "nginx", "path": "/docker/nginx", "isdir": true}
                            ]
                          }
                        }
                        """.trimIndent(),
                        HttpStatusCode.OK,
                        headers,
                    )
                }

                else -> respond("""{"success": false, "error": {"code": 103}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = FileStationApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        val shares = assertIs<DsmResult.Success<List<FileEntry>>>(api.listShares()).data
        assertEquals(2, shares.size)
        assertEquals("Container data", shares.first().description)

        val entries = assertIs<DsmResult.Success<List<FileEntry>>>(api.listFolder("/docker")).data
        assertEquals(2, entries.size)
        assertTrue(entries[0].isDirectory)
        assertEquals("nginx", entries[0].name)
        assertFalse(entries[1].isDirectory)
        assertEquals(2048L, entries[1].sizeBytes)
        assertEquals("admin", entries[1].owner)
    }

    @Test
    fun performsCreateFolderRenameAndDelete() = runTest {
        val recordedCalls = mutableListOf<Pair<String, String>>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            recordedCalls.add(form["api"].orEmpty() to form["method"].orEmpty())
            respond(
                """{"success": true, "data": {}}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val api = FileStationApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        assertIs<DsmResult.Success<Unit>>(api.createFolder("/docker", "redis"))
        assertIs<DsmResult.Success<Unit>>(api.rename("/docker/redis", "redis-data"))
        assertIs<DsmResult.Success<Unit>>(api.delete(listOf("/docker/redis-data")))

        assertEquals(
            listOf(
                "SYNO.FileStation.CreateFolder" to "create",
                "SYNO.FileStation.Rename" to "rename",
                "SYNO.FileStation.Delete" to "delete",
            ),
            recordedCalls,
        )
    }

    @Test
    fun supportsSharingLinksTextPreviewAndUpload() = runTest {
        val engine = MockEngine { request ->
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val url = request.url.toString()
            if (url.contains("SYNO.FileStation.Download")) {
                return@MockEngine respond(
                    "version: '3'\nservices:\n  web:\n    image: nginx",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "text/plain"),
                )
            }
            val body = request.body
            if (body is FormDataContent) {
                when (body.formData["method"]) {
                    "list", "create" -> respond(
                        """{"success":true,"data":{"links":[{"id":"lnk1","name":"compose.yaml","path":"/docker/compose.yaml","url":"https://nas.local/sharing/abc","status":"valid"}]}}""",
                        HttpStatusCode.OK,
                        headers,
                    )
                    else -> respond("""{"success":true,"data":{}}""", HttpStatusCode.OK, headers)
                }
            } else {
                assertValidMultipartRequest(
                    request = request,
                    expectedApi = "SYNO.FileStation.Upload",
                    expectedVersion = 2,
                    expectedMethod = "upload",
                    expectedFields = listOf(
                        "path" to "/docker",
                        "create_parents" to "true",
                        "overwrite" to "true",
                    ),
                    expectedFileName = "test.txt",
                    expectedFileBytes = "hello".encodeToByteArray(),
                )
                respond("""{"success":true,"data":{}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = FileStationApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        val links = assertIs<DsmResult.Success<List<SharedLink>>>(api.listSharingLinks()).data
        assertEquals(1, links.size)
        assertEquals("https://nas.local/sharing/abc", links.first().url)

        val created = assertIs<DsmResult.Success<SharedLink>>(api.createSharingLink("/docker/compose.yaml")).data
        assertEquals("lnk1", created.id)
        assertIs<DsmResult.Success<Unit>>(api.deleteSharingLink("lnk1"))

        val preview = assertIs<DsmResult.Success<String>>(api.readTextPreview("/docker/compose.yaml")).data
        assertTrue(preview.contains("nginx"))

        assertIs<DsmResult.Success<Unit>>(api.uploadBytes("/docker", "test.txt", "hello".encodeToByteArray()))
    }

    @Test
    fun downloadBytesRejectsDsmJsonErrorBody() = runTest {
        val engine = MockEngine {
            respond(
                """{"success":false,"error":{"code":119}}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val api = FileStationApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        val result = assertIs<DsmResult.Failure>(api.downloadBytes("/docker/secret.txt"))
        val err = assertIs<DsmError.SessionExpired>(result.error)
        assertEquals(119, err.code)
    }

    @Test
    fun downloadToStreamWritesChunksAndPreviewTruncatesLargeFiles() = runTest {
        val largeText = "A".repeat(20_000)
        val engine = MockEngine {
            respond(
                largeText,
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "text/plain"),
            )
        }
        val api = FileStationApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        val collected = StringBuilder()
        val streamed = assertIs<DsmResult.Success<Long>>(
            api.downloadToStream("/docker/big.log") { buf, len ->
                collected.append(buf.decodeToString(0, len))
            },
        )
        assertEquals(20_000L, streamed.data)
        assertEquals(20_000, collected.length)

        val preview = assertIs<DsmResult.Success<String>>(api.readTextPreview("/docker/big.log", maxChars = 1024)).data
        assertTrue(preview.contains("已截断预览"))
        assertTrue(preview.length < 1100)
    }

    @Test
    fun uploadBytesSendsRfc7578MultipartWithQueryParamsForNormalEmptyUtf8AndTrailingSlashPaths() = runTest {
        val capturedRequests = mutableListOf<HttpRequestData>()
        val engine = MockEngine { request ->
            capturedRequests += request
            respond(
                """{"success":true,"data":{}}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val api = FileStationApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        val normalBytes = "hello synology\nline2".encodeToByteArray()
        assertIs<DsmResult.Success<Unit>>(
            api.uploadBytes("/docker", "test.txt", normalBytes, overwrite = true),
        )
        assertValidMultipartRequest(
            request = capturedRequests.last(),
            expectedApi = "SYNO.FileStation.Upload",
            expectedVersion = 2,
            expectedMethod = "upload",
            expectedFields = listOf(
                "path" to "/docker",
                "create_parents" to "true",
                "overwrite" to "true",
            ),
            expectedFileName = "test.txt",
            expectedFileBytes = normalBytes,
        )

        val emptyBytes = ByteArray(0)
        assertIs<DsmResult.Success<Unit>>(
            api.uploadBytes("/docker", "empty.txt", emptyBytes, overwrite = false),
        )
        assertValidMultipartRequest(
            request = capturedRequests.last(),
            expectedApi = "SYNO.FileStation.Upload",
            expectedVersion = 2,
            expectedMethod = "upload",
            expectedFields = listOf(
                "path" to "/docker",
                "create_parents" to "true",
                "overwrite" to "false",
            ),
            expectedFileName = "empty.txt",
            expectedFileBytes = emptyBytes,
        )

        val utf8Bytes = "你好，群晖 NAS！🚀".encodeToByteArray()
        assertIs<DsmResult.Success<Unit>>(
            api.uploadBytes("/文档/子目录/", "测试报告_2026.txt", utf8Bytes, overwrite = true),
        )
        assertValidMultipartRequest(
            request = capturedRequests.last(),
            expectedApi = "SYNO.FileStation.Upload",
            expectedVersion = 2,
            expectedMethod = "upload",
            expectedFields = listOf(
                "path" to "/文档/子目录",
                "create_parents" to "true",
                "overwrite" to "true",
            ),
            expectedFileName = "测试报告_2026.txt",
            expectedFileBytes = utf8Bytes,
        )

        assertIs<DsmResult.Success<Unit>>(
            api.uploadBytes("  docker//nested///  ", "data.bin", byteArrayOf(0x00, 0x01, 0xFF.toByte())),
        )
        assertValidMultipartRequest(
            request = capturedRequests.last(),
            expectedApi = "SYNO.FileStation.Upload",
            expectedVersion = 2,
            expectedMethod = "upload",
            expectedFields = listOf(
                "path" to "/docker/nested",
                "create_parents" to "true",
                "overwrite" to "true",
            ),
            expectedFileName = "data.bin",
            expectedFileBytes = byteArrayOf(0x00, 0x01, 0xFF.toByte()),
        )

        assertEquals(4, capturedRequests.size)
    }

    @Test
    fun uploadBytesRejectsBlankAndRootFolderPathsWithoutSendingRequest() = runTest {
        var requestCount = 0
        val engine = MockEngine {
            requestCount++
            respond("""{"success":true,"data":{}}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val api = FileStationApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        for (invalidPath in listOf("", "   ", "/", "///", " / ", "/   /", "/ /", "/docker/..", "/docker/.", "/docker/   /sub")) {
            val result = assertIs<DsmResult.Failure>(api.uploadBytes(invalidPath, "note.txt", "abc".encodeToByteArray()))
            val err = assertIs<DsmError.ServerError>(result.error)
            assertEquals(-1, err.code)
            assertEquals("Destination folder path must be inside a shared folder", err.rawMessage)
        }
        assertEquals(0, requestCount)
    }

    @Test
    fun uploadBytesSendsAuthHeadersAndMaps119ToSessionExpired() = runTest {
        val capturedRequests = mutableListOf<HttpRequestData>()
        val authRegistry = ApiRegistry(
            mapOf(
                "SYNO.API.Auth" to ApiDescriptor("SYNO.API.Auth", "entry.cgi", 1, 7),
                "SYNO.FileStation.Upload" to ApiDescriptor("SYNO.FileStation.Upload", "entry.cgi", 1, 2),
            ),
        )
        var uploadCalls = 0
        val engine = MockEngine { request ->
            capturedRequests += request
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            if (request.url.parameters["api"] == "SYNO.FileStation.Upload") {
                uploadCalls++
                if (uploadCalls == 1) {
                    respond("""{"success":true,"data":{}}""", HttpStatusCode.OK, headers)
                } else {
                    respond("""{"success":false,"error":{"code":119}}""", HttpStatusCode.OK, headers)
                }
            } else {
                respond(
                    """{"success":true,"data":{"sid":"SID_TEST_1","synotoken":"TOK_TEST_1","did":"DID_TEST_1"}}""",
                    HttpStatusCode.OK,
                    headers,
                )
            }
        }
        val client = SynologyApiClient("https://nas.local:5001", HttpClient(engine), authRegistry)
        assertIs<DsmResult.Success<LoginOutcome>>(client.login("admin", "secret"))

        val api = FileStationApi(client)
        assertIs<DsmResult.Success<Unit>>(api.uploadBytes("/docker", "ok.txt", "hi".encodeToByteArray()))
        val uploadReq = capturedRequests.last()
        assertEquals("TOK_TEST_1", uploadReq.headers["X-SYNO-TOKEN"])
        assertEquals("id=SID_TEST_1; did=DID_TEST_1", uploadReq.headers[HttpHeaders.Cookie])
        assertValidMultipartRequest(
            request = uploadReq,
            expectedApi = "SYNO.FileStation.Upload",
            expectedVersion = 2,
            expectedMethod = "upload",
            expectedFields = listOf(
                "path" to "/docker",
                "create_parents" to "true",
                "overwrite" to "true",
            ),
            expectedFileName = "ok.txt",
            expectedFileBytes = "hi".encodeToByteArray(),
        )

        val expired = assertIs<DsmResult.Failure>(api.uploadBytes("/docker", "ok.txt", "hi".encodeToByteArray()))
        assertIs<DsmError.SessionExpired>(expired.error)
    }

    @Test
    fun buildMultipartFormBodyDeduplicatesReservedKeysAndSanitizesFilename() {
        val body = buildMultipartFormBody(
            apiName = "SYNO.FileStation.Upload",
            version = 2,
            method = "upload",
            fields = linkedMapOf(
                "api" to "SHOULD_IGNORE",
                "version" to "999",
                "method" to "bad",
                "file" to "SHOULD_ALSO_IGNORE",
                "path" to "/docker",
            ),
            fileName = "a\r\n\t\u0007\u007F\"b\\c/d\u0000.txt",
            fileBytes = "ok".encodeToByteArray(),
        )
        assertValidMultipartBody(
            body = body,
            expectedApi = "SYNO.FileStation.Upload",
            expectedVersion = 2,
            expectedMethod = "upload",
            expectedFields = listOf("path" to "/docker"),
            expectedFileName = "a_b_c_d.txt",
            expectedFileBytes = "ok".encodeToByteArray(),
        )

        for (degenerateName in listOf("", "   ", "\r\n\t\u007F", ".", "..", " .. ")) {
            val fallbackBody = buildMultipartFormBody(
                apiName = "SYNO.FileStation.Upload",
                version = 2,
                method = "upload",
                fields = mapOf("path" to "/docker"),
                fileName = degenerateName,
                fileBytes = ByteArray(0),
            )
            assertValidMultipartBody(
                body = fallbackBody,
                expectedApi = "SYNO.FileStation.Upload",
                expectedVersion = 2,
                expectedMethod = "upload",
                expectedFields = listOf("path" to "/docker"),
                expectedFileName = "file",
                expectedFileBytes = ByteArray(0),
            )
        }
    }

    @Test
    fun readTextFilePreservesLineEndingBomAndRejectsUnsafeInputs() = runTest {
        val bomCrlfBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            "line1=a\r\nline2=b\r\n".encodeToByteArray()
        val bomOnlyBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val binaryBytes = byteArrayOf(0x7F, 0x45, 0x4C, 0x46, 0x00, 0x02, 0x01)
        val largeBinaryBytes = ByteArray(2048) { if (it == 100) 0 else 0x41 }
        val invalidUtf8Bytes = byteArrayOf(0xC3.toByte(), 0x28.toByte(), 0xFF.toByte())
        val exactLimitBytes = "a".repeat(1024).encodeToByteArray()
        val largeBytes = "a".repeat(2048).encodeToByteArray()

        val engine = MockEngine { request ->
            val path = request.url.parameters["path"].orEmpty()
            val payload = when (path) {
                "/docker/bom.env" -> bomCrlfBytes
                "/docker/bom-empty.txt" -> bomOnlyBytes
                "/docker/empty.txt" -> ByteArray(0)
                "/docker/app.bin" -> binaryBytes
                "/docker/big.bin" -> largeBinaryBytes
                "/docker/gbk.txt" -> invalidUtf8Bytes
                "/docker/exact.txt" -> exactLimitBytes
                "/docker/large.log" -> largeBytes
                else -> "hello\nworld".encodeToByteArray()
            }
            respond(
                content = payload,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/octet-stream"),
            )
        }
        val api = FileStationApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        val bomDoc = assertIs<DsmResult.Success<TextFileDocument>>(api.readTextFile("/docker/bom.env")).data
        assertEquals("line1=a\nline2=b\n", bomDoc.content)
        assertEquals(TextLineEnding.CRLF, bomDoc.lineEnding)
        assertTrue(bomDoc.hasUtf8Bom)
        assertEquals(bomCrlfBytes.size, bomDoc.originalSizeBytes)
        assertContentEquals(bomCrlfBytes, bomDoc.toEncodedBytes())

        val emptyDoc = assertIs<DsmResult.Success<TextFileDocument>>(api.readTextFile("/docker/empty.txt")).data
        assertEquals("", emptyDoc.content)
        assertFalse(emptyDoc.hasUtf8Bom)
        assertContentEquals(ByteArray(0), emptyDoc.toEncodedBytes())

        val bomEmptyDoc = assertIs<DsmResult.Success<TextFileDocument>>(api.readTextFile("/docker/bom-empty.txt")).data
        assertEquals("", bomEmptyDoc.content)
        assertTrue(bomEmptyDoc.hasUtf8Bom)
        assertContentEquals(bomOnlyBytes, bomEmptyDoc.toEncodedBytes())

        val exactDoc = assertIs<DsmResult.Success<TextFileDocument>>(api.readTextFile("/docker/exact.txt", maxBytes = 1024)).data
        assertEquals(1024, exactDoc.content.length)

        val lfDoc = assertIs<DsmResult.Success<TextFileDocument>>(api.readTextFile("/docker/plain.txt")).data
        assertEquals("hello\nworld", lfDoc.content)
        assertEquals(TextLineEnding.LF, lfDoc.lineEnding)
        assertFalse(lfDoc.hasUtf8Bom)
        assertContentEquals("hello\nworld".encodeToByteArray(), lfDoc.toEncodedBytes())

        val binErr = assertIs<DsmResult.Failure>(api.readTextFile("/docker/app.bin")).error
        assertEquals(TextFileDocument.ERROR_BINARY_FILE, assertIs<DsmError.ServerError>(binErr).rawMessage)

        val bigBinErr = assertIs<DsmResult.Failure>(api.readTextFile("/docker/big.bin", maxBytes = 1024)).error
        assertEquals(TextFileDocument.ERROR_BINARY_FILE, assertIs<DsmError.ServerError>(bigBinErr).rawMessage)

        val encErr = assertIs<DsmResult.Failure>(api.readTextFile("/docker/gbk.txt")).error
        assertEquals(TextFileDocument.ERROR_UNSUPPORTED_ENCODING, assertIs<DsmError.ServerError>(encErr).rawMessage)

        val sizeErr = assertIs<DsmResult.Failure>(api.readTextFile("/docker/large.log", maxBytes = 1024)).error
        assertEquals(TextFileDocument.ERROR_FILE_TOO_LARGE, assertIs<DsmError.ServerError>(sizeErr).rawMessage)
    }
}

internal data class ParsedMultipartPart(
    val headers: List<String>,
    val name: String,
    val filename: String?,
    val body: ByteArray,
)

internal fun assertValidMultipartRequest(
    request: HttpRequestData,
    expectedApi: String,
    expectedVersion: Int,
    expectedMethod: String,
    expectedFields: List<Pair<String, String>>,
    expectedFileName: String,
    expectedFileBytes: ByteArray,
) {
    assertEquals(HttpMethod.Post, request.method)
    assertEquals("/webapi/entry.cgi", request.url.encodedPath)
    assertEquals(expectedApi, request.url.parameters["api"])
    assertEquals(expectedVersion.toString(), request.url.parameters["version"])
    assertEquals(expectedMethod, request.url.parameters["method"])

    val body = assertIs<OutgoingContent.ByteArrayContent>(request.body)
    assertValidMultipartBody(
        body = body,
        expectedApi = expectedApi,
        expectedVersion = expectedVersion,
        expectedMethod = expectedMethod,
        expectedFields = expectedFields,
        expectedFileName = expectedFileName,
        expectedFileBytes = expectedFileBytes,
    )
}

internal fun assertValidMultipartBody(
    body: OutgoingContent.ByteArrayContent,
    expectedApi: String,
    expectedVersion: Int,
    expectedMethod: String,
    expectedFields: List<Pair<String, String>>,
    expectedFileName: String,
    expectedFileBytes: ByteArray,
) {
    val contentType = assertNotNull(body.contentType, "Multipart Content-Type must be set")
    assertEquals("multipart", contentType.contentType)
    assertEquals("form-data", contentType.contentSubtype)
    assertFalse(
        contentType.toString().contains("charset", ignoreCase = true),
        "Outer Content-Type must not include charset: $contentType",
    )
    val boundary = assertNotNull(contentType.parameter("boundary"), "Boundary parameter must be set")
    assertTrue(
        Regex("^DSMgrBoundary[0-9a-f]{24}$").matches(boundary),
        "Boundary must be alphanumeric DSMgrBoundary + 24 lowercase hex chars, got: $boundary",
    )

    val rawBytes = body.bytes()
    assertEquals(rawBytes.size.toLong(), body.contentLength, "Outer Content-Length must match raw byte size")

    val parts = parseMultipartParts(rawBytes, boundary)
    val expectedTextParts = listOf(
        "api" to expectedApi,
        "version" to expectedVersion.toString(),
        "method" to expectedMethod,
    ) + expectedFields

    assertEquals(expectedTextParts.size + 1, parts.size, "Unexpected number of multipart parts")

    // Every part must have double-quoted name="..." and NO sub-part Content-Length
    parts.forEach { part ->
        assertTrue(
            part.headers.none { it.startsWith("Content-Length:", ignoreCase = true) },
            "Sub-part must not include Content-Length header: ${part.headers}",
        )
        val disposition = part.headers.firstOrNull { it.startsWith("Content-Disposition:", ignoreCase = true) }
        assertNotNull(disposition, "Part missing Content-Disposition")
        assertTrue(
            disposition.startsWith("Content-Disposition: form-data; name=\""),
            "Content-Disposition name must be double-quoted: $disposition",
        )
    }

    expectedTextParts.forEachIndexed { idx, (key, value) ->
        val part = parts[idx]
        assertEquals(key, part.name)
        assertEquals(null, part.filename)
        assertEquals(1, part.headers.size, "Text part should only have Content-Disposition: ${part.headers}")
        assertEquals(value, part.body.decodeToString())
    }

    val filePart = parts.last()
    assertEquals("file", filePart.name)
    assertEquals(expectedFileName, filePart.filename)
    assertEquals(2, filePart.headers.size, "File part should only have Content-Disposition and Content-Type: ${filePart.headers}")
    assertTrue(
        filePart.headers.any { it == "Content-Type: application/octet-stream" },
        "File part must include Content-Type: application/octet-stream, got: ${filePart.headers}",
    )
    assertContentEquals(expectedFileBytes, filePart.body)
}

private fun parseMultipartParts(rawBytes: ByteArray, boundary: String): List<ParsedMultipartPart> {
    val firstBoundary = "--$boundary\r\n".encodeToByteArray()
    val closingBoundary = "\r\n--$boundary--\r\n".encodeToByteArray()
    val midBoundary = "\r\n--$boundary\r\n".encodeToByteArray()
    val headerSeparator = "\r\n\r\n".encodeToByteArray()

    assertTrue(rawBytes.startsWithBytes(firstBoundary), "Multipart body must start with --boundary\\r\\n")
    assertTrue(rawBytes.endsWithBytes(closingBoundary), "Multipart body must end with \\r\\n--boundary--\\r\\n")

    val innerEnd = rawBytes.size - closingBoundary.size
    val parts = mutableListOf<ParsedMultipartPart>()
    var cursor = firstBoundary.size

    while (cursor <= innerEnd) {
        val nextBoundaryIdx = rawBytes.indexOfBytes(midBoundary, startIndex = cursor, endIndex = innerEnd)
        val partEnd = if (nextBoundaryIdx >= 0) nextBoundaryIdx else innerEnd

        val headerEndIdx = rawBytes.indexOfBytes(headerSeparator, startIndex = cursor, endIndex = partEnd)
        assertTrue(headerEndIdx >= cursor, "Part missing \\r\\n\\r\\n header/body separator")

        val headerText = rawBytes.copyOfRange(cursor, headerEndIdx).decodeToString()
        val headerLines = headerText.split("\r\n")
        val disposition = headerLines.firstOrNull { it.startsWith("Content-Disposition:") }
        assertNotNull(disposition, "Part missing Content-Disposition header")
        val match = Regex("""^Content-Disposition: form-data; name="([^"]+)"(?:; filename="([^"]*)")?$""")
            .matchEntire(disposition)
        assertNotNull(match, "Malformed Content-Disposition header: $disposition")

        val bodyBytes = rawBytes.copyOfRange(headerEndIdx + headerSeparator.size, partEnd)
        parts += ParsedMultipartPart(
            headers = headerLines,
            name = match.groupValues[1],
            filename = match.groups[2]?.value,
            body = bodyBytes,
        )

        if (nextBoundaryIdx < 0) break
        cursor = nextBoundaryIdx + midBoundary.size
    }
    return parts
}

private fun ByteArray.startsWithBytes(prefix: ByteArray): Boolean {
    if (size < prefix.size) return false
    for (i in prefix.indices) {
        if (this[i] != prefix[i]) return false
    }
    return true
}

private fun ByteArray.endsWithBytes(suffix: ByteArray): Boolean {
    if (size < suffix.size) return false
    val offset = size - suffix.size
    for (i in suffix.indices) {
        if (this[offset + i] != suffix[i]) return false
    }
    return true
}

private fun ByteArray.indexOfBytes(target: ByteArray, startIndex: Int, endIndex: Int): Int {
    if (target.isEmpty()) return startIndex
    val limit = endIndex - target.size
    outer@ for (i in startIndex..limit) {
        for (j in target.indices) {
            if (this[i + j] != target[j]) continue@outer
        }
        return i
    }
    return -1
}
