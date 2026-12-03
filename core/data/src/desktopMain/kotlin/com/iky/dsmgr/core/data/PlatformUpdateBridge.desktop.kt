package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.model.AppPlatform
import io.ktor.client.HttpClient
import java.awt.Desktop
import java.net.URI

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
    val jpkgVer = System.getProperty("jpackage.app-version")?.takeIf { it.isNotBlank() }
    if (jpkgVer != null && jpkgVer.startsWith("1.")) {
        return "0." + jpkgVer.removePrefix("1.")
    }
    return "0.4.1"
}

actual fun currentEpochMillis(): Long = System.currentTimeMillis()

actual val supportsInAppUpdateInstall: Boolean = false

actual fun openExternalUrl(url: String): Boolean = runCatching {
    val uri = URI(url)
    if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
        Desktop.getDesktop().browse(uri)
        true
    } else if (currentPlatform() == AppPlatform.LINUX) {
        ProcessBuilder("xdg-open", url).start()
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
): Result<Unit> = if (openExternalUrl(downloadUrl)) {
    Result.success(Unit)
} else {
    Result.failure(IllegalStateException("Unable to open browser for $downloadUrl"))
}
