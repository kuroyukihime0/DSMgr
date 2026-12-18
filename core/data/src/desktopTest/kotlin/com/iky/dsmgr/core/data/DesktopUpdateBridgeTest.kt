package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.model.AppPlatform
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopUpdateBridgeTest {

    @Test
    fun downloadsInstallerReportsProgressCleansStaleFilesAndProtectsLaunchedFile() = runTest {
        val tempDir = Files.createTempDirectory("dsmgr-update-test").toFile()
        val payload = ByteArray(200_000) { (it % 251).toByte() }
        val client = HttpClient(
            MockEngine {
                respond(
                    content = payload,
                    status = HttpStatusCode.OK,
                    headers = headersOf(
                        HttpHeaders.ContentType to listOf("application/octet-stream"),
                        HttpHeaders.ContentLength to listOf(payload.size.toString()),
                    ),
                )
            },
        )
        try {
            resetLastLaunchedDesktopUpdatePathForTest()
            val staleFile = File(tempDir, "DSMgr-1.0.0.dmg").apply { writeText("old-installer") }
            val progressEvents = mutableListOf<Pair<Long, Long>>()
            var launchedFile: File? = null
            var launchedPlatform: AppPlatform? = null

            val result = downloadAndLaunchDesktopUpdate(
                httpClient = client,
                downloadUrl = "https://example.com/DSMgr-1.8.4.dmg",
                fileName = "DSMgr-1.8.4.dmg",
                updatesDir = tempDir,
                platform = AppPlatform.MACOS,
                onProgress = { downloaded, total -> progressEvents += downloaded to total },
                installerLauncher = { file, platform ->
                    launchedFile = file
                    launchedPlatform = platform
                    Result.success(Unit)
                },
            )

            assertTrue(result.isSuccess, "Expected success, got: ${result.exceptionOrNull()}")
            assertFalse(staleFile.exists(), "Stale installer should be cleaned up")
            val target = assertNotNull(launchedFile)
            assertEquals("DSMgr-1.8.4.dmg", target.name)
            assertEquals(AppPlatform.MACOS, launchedPlatform)
            assertTrue(target.isFile)
            assertContentEquals(payload, target.readBytes())
            assertFalse(File(tempDir, "DSMgr-1.8.4.dmg.part").exists())
            assertTrue(progressEvents.isNotEmpty())
            assertEquals(0L to payload.size.toLong(), progressEvents.first())
            assertEquals(payload.size.toLong() to payload.size.toLong(), progressEvents.last())

            // Newly launched installer remains protected from concurrent cache clear
            assertTrue(target.canonicalPath in protectedDesktopUpdatePaths())
            clearDirectoryContentsSafelyNoFollow(tempDir, protectedDesktopUpdatePaths())
            assertTrue(target.exists(), "Launched installer should survive immediate cache clear")
        } finally {
            resetLastLaunchedDesktopUpdatePathForTest()
            client.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun rejectsNonHttpsDownloadUrlsAndInvalidExternalSchemes() = runTest {
        val tempDir = Files.createTempDirectory("dsmgr-update-scheme-test").toFile()
        var requestCount = 0
        val client = HttpClient(
            MockEngine {
                requestCount++
                respond("ok", HttpStatusCode.OK)
            },
        )
        try {
            for (badUrl in listOf(
                "http://example.com/DSMgr.dmg",
                "file:///tmp/DSMgr.dmg",
                "javascript:alert(1)",
                "https:///no-host.dmg",
                "not-a-url",
            )) {
                val res = downloadAndLaunchDesktopUpdate(
                    httpClient = client,
                    downloadUrl = badUrl,
                    fileName = "DSMgr.dmg",
                    updatesDir = tempDir,
                    platform = AppPlatform.MACOS,
                    onProgress = { _, _ -> },
                    installerLauncher = { _, _ -> Result.success(Unit) },
                )
                assertTrue(res.isFailure, "Expected failure for $badUrl")
            }
            assertEquals(0, requestCount)

            assertFalse(openExternalUrl("file:///etc/passwd"))
            assertFalse(openExternalUrl("javascript:alert(1)"))
            assertFalse(openExternalUrl("smb://nas.local/share"))
            assertFalse(openExternalUrl("https:///missing-host"))
        } finally {
            resetLastLaunchedDesktopUpdatePathForTest()
            client.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun cleansUpPartFileOnHttpErrorEmptyOrTruncatedResponse() = runTest {
        val tempDir = Files.createTempDirectory("dsmgr-update-err-test").toFile()
        val errorClient = HttpClient(MockEngine { respond("Not Found", HttpStatusCode.NotFound) })
        val emptyClient = HttpClient(MockEngine { respond(ByteArray(0), HttpStatusCode.OK) })
        val truncatedClient = HttpClient(
            MockEngine {
                respond(
                    content = ByteArray(1024) { 1 },
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentLength to listOf("4096")),
                )
            },
        )
        try {
            var launcherCalled = false
            val errResult = downloadAndLaunchDesktopUpdate(
                httpClient = errorClient,
                downloadUrl = "https://example.com/missing.msi",
                fileName = "DSMgr-1.8.4.msi",
                updatesDir = tempDir,
                platform = AppPlatform.WINDOWS,
                onProgress = { _, _ -> },
                installerLauncher = { _, _ ->
                    launcherCalled = true
                    Result.success(Unit)
                },
            )
            assertTrue(errResult.isFailure)
            assertFalse(launcherCalled)
            assertFalse(File(tempDir, "DSMgr-1.8.4.msi.part").exists())
            assertFalse(File(tempDir, "DSMgr-1.8.4.msi").exists())

            val emptyResult = downloadAndLaunchDesktopUpdate(
                httpClient = emptyClient,
                downloadUrl = "https://example.com/empty.deb",
                fileName = "DSMgr-1.8.4.deb",
                updatesDir = tempDir,
                platform = AppPlatform.LINUX,
                onProgress = { _, _ -> },
                installerLauncher = { _, _ ->
                    launcherCalled = true
                    Result.success(Unit)
                },
            )
            assertTrue(emptyResult.isFailure)
            assertFalse(launcherCalled)
            assertFalse(File(tempDir, "DSMgr-1.8.4.deb.part").exists())
            assertFalse(File(tempDir, "DSMgr-1.8.4.deb").exists())

            val truncatedResult = downloadAndLaunchDesktopUpdate(
                httpClient = truncatedClient,
                downloadUrl = "https://example.com/partial.dmg",
                fileName = "DSMgr-1.8.4.dmg",
                updatesDir = tempDir,
                platform = AppPlatform.MACOS,
                onProgress = { _, _ -> },
                installerLauncher = { _, _ ->
                    launcherCalled = true
                    Result.success(Unit)
                },
            )
            assertTrue(truncatedResult.isFailure)
            assertTrue(truncatedResult.exceptionOrNull()?.message?.contains("Incomplete") == true)
            assertFalse(launcherCalled)
            assertFalse(File(tempDir, "DSMgr-1.8.4.dmg.part").exists())
            assertFalse(File(tempDir, "DSMgr-1.8.4.dmg").exists())
        } finally {
            resetLastLaunchedDesktopUpdatePathForTest()
            errorClient.close()
            emptyClient.close()
            truncatedClient.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun cancellationCleansUpPartFileAndReleasesProtection() = runTest {
        val tempDir = Files.createTempDirectory("dsmgr-update-cancel-test").toFile()
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val client = HttpClient(
            MockEngine {
                started.complete(Unit)
                gate.await()
                respond(ByteArray(16) { 1 }, HttpStatusCode.OK)
            },
        )
        try {
            resetLastLaunchedDesktopUpdatePathForTest()
            var cancelled = false
            val job = launch {
                try {
                    downloadAndLaunchDesktopUpdate(
                        httpClient = client,
                        downloadUrl = "https://example.com/DSMgr-1.8.4.dmg",
                        fileName = "DSMgr-1.8.4.dmg",
                        updatesDir = tempDir,
                        platform = AppPlatform.MACOS,
                        onProgress = { _, _ -> },
                        installerLauncher = { _, _ -> Result.success(Unit) },
                    )
                } catch (_: CancellationException) {
                    cancelled = true
                }
            }
            started.await()
            assertTrue(protectedDesktopUpdatePaths().isNotEmpty())
            job.cancel()
            job.join()
            assertTrue(cancelled)
            assertFalse(File(tempDir, "DSMgr-1.8.4.dmg.part").exists())
            assertTrue(protectedDesktopUpdatePaths().isEmpty())
        } finally {
            resetLastLaunchedDesktopUpdatePathForTest()
            client.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun doesNotFollowSymlinkDuringCleanupAndRejectsSymlinkUpdatesDir() = runTest {
        val rootDir = Files.createTempDirectory("dsmgr-update-symlink-test").toFile()
        val updatesDir = File(rootDir, "updates").apply { mkdirs() }
        val outsideDir = File(rootDir, "outside").apply { mkdirs() }
        val preciousFile = File(outsideDir, "keep.txt").apply { writeText("do-not-delete") }
        val symlinkChild = File(updatesDir, "escape-link").toPath()
        val symlinkUpdatesDir = File(rootDir, "updates-link").toPath()
        val payload = "installer-bytes".encodeToByteArray()
        val client = HttpClient(MockEngine { respond(payload, HttpStatusCode.OK) })
        try {
            Files.createSymbolicLink(symlinkChild, outsideDir.toPath())
            Files.createSymbolicLink(symlinkUpdatesDir, updatesDir.toPath())

            val symlinkDirResult = downloadAndLaunchDesktopUpdate(
                httpClient = client,
                downloadUrl = "https://example.com/DSMgr-1.8.4.dmg",
                fileName = "DSMgr-1.8.4.dmg",
                updatesDir = symlinkUpdatesDir.toFile(),
                platform = AppPlatform.MACOS,
                onProgress = { _, _ -> },
                installerLauncher = { _, _ -> Result.success(Unit) },
            )
            assertTrue(symlinkDirResult.isFailure)

            val okResult = downloadAndLaunchDesktopUpdate(
                httpClient = client,
                downloadUrl = "https://example.com/DSMgr-1.8.4.dmg",
                fileName = "DSMgr-1.8.4.dmg",
                updatesDir = updatesDir,
                platform = AppPlatform.MACOS,
                onProgress = { _, _ -> },
                installerLauncher = { _, _ -> Result.success(Unit) },
            )
            assertTrue(okResult.isSuccess, "Expected success, got: ${okResult.exceptionOrNull()}")
            assertFalse(Files.exists(symlinkChild, java.nio.file.LinkOption.NOFOLLOW_LINKS))
            assertTrue(preciousFile.exists(), "External file behind symlink must NOT be deleted")
            assertEquals("do-not-delete", preciousFile.readText())
        } finally {
            resetLastLaunchedDesktopUpdatePathForTest()
            client.close()
            deletePathSafelyNoFollow(rootDir.toPath())
        }
    }

    @Test
    fun sanitizesTraversalFilenameAndEnforcesPlatformExtension() = runTest {
        val tempDir = Files.createTempDirectory("dsmgr-update-san-test").toFile()
        val payload = "installer-bytes".encodeToByteArray()
        val client = HttpClient(MockEngine { respond(payload, HttpStatusCode.OK) })
        try {
            var launchedFile: File? = null
            val result = downloadAndLaunchDesktopUpdate(
                httpClient = client,
                downloadUrl = "https://example.com/evil.dmg",
                fileName = "../../evil/DSMgr-1.8.4.dmg",
                updatesDir = tempDir,
                platform = AppPlatform.MACOS,
                onProgress = { _, _ -> },
                installerLauncher = { file, _ ->
                    launchedFile = file
                    Result.success(Unit)
                },
            )
            assertTrue(result.isSuccess)
            val target = assertNotNull(launchedFile)
            assertEquals("DSMgr-1.8.4.dmg", target.name)
            assertTrue(target.canonicalFile.toPath().startsWith(tempDir.canonicalFile.toPath()))
            assertContentEquals(payload, target.readBytes())

            // Mismatched extension falls back to platform-specific filename
            val wrongExtResult = downloadAndLaunchDesktopUpdate(
                httpClient = client,
                downloadUrl = "https://example.com/weird.exe",
                fileName = "weird.exe",
                updatesDir = tempDir,
                platform = AppPlatform.MACOS,
                onProgress = { _, _ -> },
                installerLauncher = { file, _ ->
                    launchedFile = file
                    Result.success(Unit)
                },
            )
            assertTrue(wrongExtResult.isSuccess)
            assertEquals("DSMgr-update.dmg", launchedFile?.name)
        } finally {
            resetLastLaunchedDesktopUpdatePathForTest()
            client.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun finalizeDownloadedInstallerProtectsFallbackTargetBeforeMove() {
        val tempDir = Files.createTempDirectory("dsmgr-finalize-test").toFile()
        try {
            val partFile = File(tempDir, "DSMgr.msi.part").apply { writeText("new-msi") }
            // Place a non-empty directory at preferredTarget so direct REPLACE_EXISTING fails cleanly
            val blockingDir = File(tempDir, "DSMgr.msi").apply {
                mkdirs()
                File(this, "lock").writeText("busy")
            }
            val registeredBeforeMove = mutableListOf<Pair<File, Boolean>>()
            val finalFile = finalizeDownloadedInstaller(
                partFile = partFile,
                preferredTarget = blockingDir,
                updatesDir = tempDir,
                safeName = "DSMgr.msi",
                onBeforeMoveToTarget = { candidate ->
                    registeredBeforeMove += candidate to candidate.exists()
                },
            )
            assertEquals("DSMgr (1).msi", finalFile.name)
            assertEquals("new-msi", finalFile.readText())
            assertFalse(partFile.exists())
            assertTrue(
                registeredBeforeMove.any { (file, existedAtRegistration) ->
                    file.name == "DSMgr (1).msi" && !existedAtRegistration
                },
                "Fallback candidate must be registered before move",
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun launchDesktopInstallerRejectsMissingFileAndNonDesktopPlatforms() {
        val tempDir = Files.createTempDirectory("dsmgr-launch-test").toFile()
        try {
            val missing = File(tempDir, "missing.dmg")
            assertTrue(launchDesktopInstaller(missing, AppPlatform.MACOS).isFailure)

            val existing = File(tempDir, "app.apk").apply { writeText("apk") }
            assertTrue(launchDesktopInstaller(existing, AppPlatform.ANDROID).isFailure)
            assertTrue(launchDesktopInstaller(existing, AppPlatform.IOS).isFailure)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
