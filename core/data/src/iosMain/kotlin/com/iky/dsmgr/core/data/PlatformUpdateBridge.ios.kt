package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.model.AppPlatform
import io.ktor.client.HttpClient
import platform.Foundation.NSBundle
import platform.Foundation.NSDate
import platform.Foundation.NSURL
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

actual fun currentPlatform(): AppPlatform = AppPlatform.IOS

actual fun currentAppVersion(): String =
    (NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String)
        ?.takeIf { it.isNotBlank() }
        ?: DsmgrBuildInfo.VERSION_NAME

actual fun currentEpochMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

actual val supportsInAppUpdateInstall: Boolean = false

actual fun openExternalUrl(url: String): Boolean {
    val nsUrl = NSURL.URLWithString(url) ?: return false
    dispatch_async(dispatch_get_main_queue()) {
        UIApplication.sharedApplication.openURL(
            url = nsUrl,
            options = emptyMap<Any?, Any>(),
            completionHandler = null,
        )
    }
    return true
}

actual suspend fun downloadAndInstallUpdate(
    httpClient: HttpClient,
    downloadUrl: String,
    fileName: String,
    onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
): Result<Unit> = if (openExternalUrl(downloadUrl)) {
    Result.success(Unit)
} else {
    Result.failure(IllegalStateException("Unable to open URL: $downloadUrl"))
}
