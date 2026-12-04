package com.iky.dsmgr.core.data

import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.iky.dsmgr.core.model.AppPlatform
import com.iky.dsmgr.core.security.AndroidSecurityContext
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
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

private val activeAndroidUpdatePaths: MutableSet<String> = ConcurrentHashMap.newKeySet()

internal fun protectedAndroidUpdatePaths(): Set<String> = activeAndroidUpdatePaths.toSet()

actual fun currentPlatform(): AppPlatform = AppPlatform.ANDROID

actual fun currentAppVersion(): String = runCatching {
    val context = AndroidSecurityContext.requireContext()
    @Suppress("DEPRECATION")
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
}.getOrNull()?.takeIf { it.isNotBlank() } ?: DsmgrBuildInfo.VERSION_NAME

actual fun currentEpochMillis(): Long = System.currentTimeMillis()

actual val supportsInAppUpdateInstall: Boolean = true

actual fun openExternalUrl(url: String): Boolean = runCatching {
    val context = AndroidSecurityContext.requireContext()
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
    true
}.getOrDefault(false)

actual suspend fun downloadAndInstallUpdate(
    httpClient: HttpClient,
    downloadUrl: String,
    fileName: String,
    onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
): Result<Unit> = withContext(Dispatchers.IO) {
    val context = AndroidSecurityContext.requireContext()
    val safeName = sanitizeDownloadFileName(fileName.ifBlank { "dsmgr-update.apk" })
    val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
    val partFile = File(updatesDir, "$safeName.part")
    val apkFile = File(updatesDir, safeName)
    val protectedPartPath = runCatching { partFile.canonicalPath }.getOrDefault(partFile.absolutePath)
    val protectedApkPath = runCatching { apkFile.canonicalPath }.getOrDefault(apkFile.absolutePath)
    activeAndroidUpdatePaths.add(protectedPartPath)
    activeAndroidUpdatePaths.add(protectedApkPath)

    try {
        httpClient.prepareGet(downloadUrl) {
            timeout {
                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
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
            var lastReportedMs = android.os.SystemClock.elapsedRealtime()
            onProgress(0L, totalBytes)

            FileOutputStream(partFile).use { out ->
                while (true) {
                    val read = channel.readAvailable(buffer, 0, buffer.size)
                    if (read < 0) break
                    if (read > 0) {
                        out.write(buffer, 0, read)
                        downloaded += read
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastReportedMs >= 100L || downloaded - lastReportedBytes >= 131_072L) {
                            onProgress(downloaded, totalBytes)
                            lastReportedMs = now
                            lastReportedBytes = downloaded
                        }
                    }
                }
                out.flush()
            }
            if (downloaded != lastReportedBytes) {
                onProgress(downloaded, totalBytes)
            }
        }

        if (apkFile.exists()) apkFile.delete()
        if (!partFile.renameTo(apkFile)) {
            partFile.copyTo(apkFile, overwrite = true)
            partFile.delete()
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
        Result.success(Unit)
    } catch (t: Throwable) {
        runCatching { partFile.delete() }
        if (t is CancellationException) throw t
        Result.failure(t)
    } finally {
        activeAndroidUpdatePaths.remove(protectedPartPath)
        activeAndroidUpdatePaths.remove(protectedApkPath)
    }
}
