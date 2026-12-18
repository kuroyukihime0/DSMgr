package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.model.AppPlatform
import com.iky.dsmgr.core.model.inAppInstallerExtension
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

private val activeDesktopUpdatePaths: MutableSet<String> = ConcurrentHashMap.newKeySet()
private val lastLaunchedDesktopUpdatePath = AtomicReference<String?>(null)

internal fun protectedDesktopUpdatePaths(): Set<String> = buildSet {
    addAll(activeDesktopUpdatePaths)
    lastLaunchedDesktopUpdatePath.get()?.let { add(it) }
}

internal fun resetLastLaunchedDesktopUpdatePathForTest() {
    lastLaunchedDesktopUpdatePath.set(null)
}

internal fun desktopUpdatesCacheDir(): File =
    File(System.getProperty("user.home"), ".dsmgr/cache/updates")

actual fun currentPlatform(): AppPlatform {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    return when {
        os.contains("mac") || os.contains("darwin") -> AppPlatform.MACOS
        os.contains("win") -> AppPlatform.WINDOWS
        else -> AppPlatform.LINUX
    }
}

actual fun currentAppVersion(): String {
    System.getProperty("dsmgr.app.version")?.takeIf { it.isNotBlank() }?.let { return it }
    System.getProperty("jpackage.app-version")?.takeIf { it.isNotBlank() }?.let { return it }
    return DsmgrBuildInfo.VERSION_NAME
}

actual fun currentEpochMillis(): Long = System.currentTimeMillis()

actual val supportsInAppUpdateInstall: Boolean = true

actual fun openExternalUrl(url: String): Boolean = runCatching {
    val uri = URI(url)
    val scheme = uri.scheme?.lowercase()
    if ((scheme != "https" && scheme != "http") || uri.host.isNullOrBlank()) {
        return false
    }
    if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
        Desktop.getDesktop().browse(uri)
        true
    } else if (currentPlatform() == AppPlatform.LINUX) {
        startDetachedProcess("xdg-open", uri.toString())
        true
    } else {
        false
    }
}.getOrDefault(false)

actual suspend fun downloadAndInstallUpdate(
    httpClient: HttpClient,
    downloadUrl: String,
    fileName: String,
    onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
): Result<Unit> = downloadAndLaunchDesktopUpdate(
    httpClient = httpClient,
    downloadUrl = downloadUrl,
    fileName = fileName,
    onProgress = onProgress,
)

internal suspend fun downloadAndLaunchDesktopUpdate(
    httpClient: HttpClient,
    downloadUrl: String,
    fileName: String,
    updatesDir: File = desktopUpdatesCacheDir(),
    platform: AppPlatform = currentPlatform(),
    onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    installerLauncher: (installerFile: File, platform: AppPlatform) -> Result<Unit> = ::launchDesktopInstaller,
): Result<Unit> = withContext(Dispatchers.IO) {
    val parsedUri = runCatching { URI(downloadUrl) }.getOrNull()
    if (
        parsedUri == null ||
        !parsedUri.scheme.equals("https", ignoreCase = true) ||
        parsedUri.host.isNullOrBlank()
    ) {
        return@withContext Result.failure(
            IllegalArgumentException("Refusing to download installer from non-HTTPS URL: $downloadUrl"),
        )
    }

    val expectedExt = platform.inAppInstallerExtension()
    val fallbackName = "DSMgr-update$expectedExt"
    val baseName = fileName.substringAfterLast('/').substringAfterLast('\\')
    val sanitized = sanitizeDownloadFileName(baseName.ifBlank { fallbackName })
    val safeName = if (sanitized.endsWith(expectedExt, ignoreCase = true)) sanitized else fallbackName

    val rawUpdatesPath = updatesDir.toPath()
    if (Files.exists(rawUpdatesPath, LinkOption.NOFOLLOW_LINKS)) {
        if (Files.isSymbolicLink(rawUpdatesPath) || !Files.isDirectory(rawUpdatesPath, LinkOption.NOFOLLOW_LINKS)) {
            return@withContext Result.failure(
                IllegalStateException("Invalid updates directory (not a real directory): ${updatesDir.absolutePath}"),
            )
        }
    } else if (!updatesDir.mkdirs()) {
        return@withContext Result.failure(
            IllegalStateException("Failed to create updates directory: ${updatesDir.absolutePath}"),
        )
    }

    val canonicalUpdatesDir = updatesDir.canonicalFile
    val canonicalUpdatesPath = canonicalUpdatesDir.toPath()
    val rawPartPath = canonicalUpdatesPath.resolve("$safeName.part").normalize()
    val rawTargetPath = canonicalUpdatesPath.resolve(safeName).normalize()
    if (
        !rawPartPath.startsWith(canonicalUpdatesPath) ||
        !rawTargetPath.startsWith(canonicalUpdatesPath) ||
        Files.isSymbolicLink(rawPartPath) ||
        Files.isSymbolicLink(rawTargetPath)
    ) {
        return@withContext Result.failure(IllegalArgumentException("Invalid installer path for: $fileName"))
    }
    val partFile = rawPartPath.toFile()
    val preferredTarget = rawTargetPath.toFile()

    val trackedPaths = mutableSetOf<String>()
    fun registerProtected(file: File) {
        val abs = file.toPath().toAbsolutePath().normalize().toString()
        if (trackedPaths.add(abs)) {
            activeDesktopUpdatePaths.add(abs)
        }
        val canon = runCatching { file.canonicalPath }.getOrNull()
        if (canon != null && trackedPaths.add(canon)) {
            activeDesktopUpdatePaths.add(canon)
        }
    }
    registerProtected(partFile)
    registerProtected(preferredTarget)

    try {
        // Release protection of any previous update run so stale installers can be cleaned safely
        lastLaunchedDesktopUpdatePath.set(null)
        clearDirectoryContentsSafelyNoFollow(
            dir = canonicalUpdatesDir,
            protectedPaths = protectedDesktopUpdatePaths(),
        )

        httpClient.prepareGet(downloadUrl) {
            timeout {
                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                socketTimeoutMillis = 300_000L
            }
        }.execute { response ->
            if (!response.status.isSuccess()) {
                error("HTTP ${response.status.value} ${response.status.description}")
            }
            val totalBytes = response.contentLength() ?: -1L
            val channel = response.bodyAsChannel()
            val buffer = ByteArray(16 * 1024)
            var downloaded = 0L
            var lastReportedBytes = 0L
            var lastReportedNs = System.nanoTime()
            onProgress(0L, totalBytes)

            FileOutputStream(partFile).use { out ->
                while (true) {
                    val read = channel.readAvailable(buffer, 0, buffer.size)
                    if (read < 0) break
                    if (read > 0) {
                        out.write(buffer, 0, read)
                        downloaded += read
                        val nowNs = System.nanoTime()
                        if (nowNs - lastReportedNs >= 100_000_000L || downloaded - lastReportedBytes >= 131_072L) {
                            onProgress(downloaded, totalBytes)
                            lastReportedNs = nowNs
                            lastReportedBytes = downloaded
                        }
                    }
                }
                out.flush()
            }
            if (downloaded <= 0L) {
                error("Downloaded installer file is empty")
            }
            if (totalBytes > 0L && downloaded != totalBytes) {
                error("Incomplete installer download: expected $totalBytes bytes, got $downloaded bytes")
            }
            if (downloaded != lastReportedBytes) {
                onProgress(downloaded, totalBytes)
            }
        }

        val finalInstallerFile = finalizeDownloadedInstaller(
            partFile = partFile,
            preferredTarget = preferredTarget,
            updatesDir = canonicalUpdatesDir,
            safeName = safeName,
            onBeforeMoveToTarget = ::registerProtected,
        )

        val launchResult = installerLauncher(finalInstallerFile, platform)
        if (launchResult.isSuccess) {
            lastLaunchedDesktopUpdatePath.set(
                runCatching { finalInstallerFile.canonicalPath }.getOrDefault(finalInstallerFile.absolutePath),
            )
        }
        launchResult
    } catch (t: Throwable) {
        deletePathSafelyNoFollow(partFile.toPath())
        if (t is CancellationException) throw t
        Result.failure(t)
    } finally {
        trackedPaths.forEach { activeDesktopUpdatePaths.remove(it) }
    }
}

internal fun finalizeDownloadedInstaller(
    partFile: File,
    preferredTarget: File,
    updatesDir: File,
    safeName: String,
    onBeforeMoveToTarget: (File) -> Unit = {},
): File {
    val updatesPath = updatesDir.canonicalFile.toPath()
    val preferredPath = preferredTarget.toPath().toAbsolutePath().normalize()
    if (preferredPath.startsWith(updatesPath) && !Files.isSymbolicLink(preferredPath)) {
        onBeforeMoveToTarget(preferredTarget)
        val movedDirectly = runCatching {
            moveReplacing(partFile, preferredTarget)
            preferredTarget
        }.getOrNull()
        if (movedDirectly != null) return movedDirectly
    }

    // Fallback when target file is locked (e.g. previous Windows MSI still open)
    val dot = safeName.lastIndexOf('.')
    val stem = if (dot > 0) safeName.substring(0, dot) else safeName
    val ext = if (dot > 0) safeName.substring(dot) else ""

    for (idx in 1..999) {
        val candidatePath = updatesPath.resolve("$stem ($idx)$ext").normalize()
        if (!candidatePath.startsWith(updatesPath)) continue
        if (Files.exists(candidatePath, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(candidatePath)) continue
        val candidateFile = candidatePath.toFile()
        onBeforeMoveToTarget(candidateFile)
        moveReplacing(partFile, candidateFile)
        return candidateFile
    }

    val uniqueName = "$stem-${System.currentTimeMillis()}-${System.nanoTime() and 0xFFFF}$ext"
    val fallbackPath = updatesPath.resolve(uniqueName).normalize()
    require(fallbackPath.startsWith(updatesPath) && !Files.isSymbolicLink(fallbackPath)) {
        "Unable to allocate safe installer target path in ${updatesDir.absolutePath}"
    }
    require(!Files.exists(fallbackPath, LinkOption.NOFOLLOW_LINKS)) {
        "Unable to allocate unused installer filename in ${updatesDir.absolutePath}"
    }
    val fallbackFile = fallbackPath.toFile()
    onBeforeMoveToTarget(fallbackFile)
    moveReplacing(partFile, fallbackFile)
    return fallbackFile
}

private fun moveReplacing(source: File, target: File) {
    try {
        Files.move(
            source.toPath(),
            target.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    } catch (_: AtomicMoveNotSupportedException) {
        Files.move(
            source.toPath(),
            target.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
        )
    }
}

internal fun launchDesktopInstaller(
    installerFile: File,
    platform: AppPlatform = currentPlatform(),
): Result<Unit> = runCatching {
    require(installerFile.isFile) { "Installer file not found: ${installerFile.absolutePath}" }
    when (platform) {
        AppPlatform.MACOS -> {
            val openedViaCli = runProcessCheck("open", installerFile.absolutePath, waitTimeoutMs = 15_000L)
            if (!openedViaCli && !openFileWithAwtDesktop(installerFile)) {
                error("Failed to open macOS installer: ${installerFile.absolutePath}")
            }
        }

        AppPlatform.WINDOWS -> {
            val launchedViaMsiExec = if (installerFile.name.endsWith(".msi", ignoreCase = true)) {
                val msiExecBin = resolveWindowsMsiExecBinary()
                runProcessCheck(msiExecBin, "/i", installerFile.absolutePath, waitTimeoutMs = 300L)
            } else {
                false
            }
            if (!launchedViaMsiExec && !openFileWithAwtDesktop(installerFile)) {
                error("Failed to launch Windows installer: ${installerFile.absolutePath}")
            }
        }

        AppPlatform.LINUX -> {
            val openedViaXdg = runProcessCheck("xdg-open", installerFile.absolutePath, waitTimeoutMs = 5_000L)
            if (!openedViaXdg && !openFileWithAwtDesktop(installerFile)) {
                installerFile.parentFile?.let { parent ->
                    runCatching { startDetachedProcess("xdg-open", parent.absolutePath) }
                }
                error("Unable to launch installer automatically. Saved to: ${installerFile.absolutePath}")
            }
        }

        AppPlatform.ANDROID, AppPlatform.IOS -> {
            error("Unsupported desktop installer platform: $platform")
        }
    }
}

private fun resolveWindowsMsiExecBinary(): String {
    val systemRoot = System.getenv("SystemRoot")?.takeIf { it.isNotBlank() } ?: "C:\\Windows"
    val candidate = File(systemRoot, "System32\\msiexec.exe")
    return if (candidate.isFile) candidate.absolutePath else "msiexec"
}

private fun startDetachedProcess(vararg command: String): Process =
    ProcessBuilder(*command)
        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
        .redirectError(ProcessBuilder.Redirect.DISCARD)
        .start()
        .also { runCatching { it.outputStream.close() } }

private fun runProcessCheck(vararg command: String, waitTimeoutMs: Long): Boolean = try {
    val proc = startDetachedProcess(*command)
    val finished = proc.waitFor(waitTimeoutMs, TimeUnit.MILLISECONDS)
    !finished || proc.exitValue() == 0
} catch (ie: InterruptedException) {
    Thread.currentThread().interrupt()
    false
} catch (_: Throwable) {
    false
}

private fun openFileWithAwtDesktop(file: File): Boolean = runCatching {
    if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
        Desktop.getDesktop().open(file)
        true
    } else {
        false
    }
}.getOrDefault(false)
