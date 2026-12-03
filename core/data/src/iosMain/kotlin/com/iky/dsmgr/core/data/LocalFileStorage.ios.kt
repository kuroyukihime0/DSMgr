package com.iky.dsmgr.core.data

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSHomeDirectory
import platform.Foundation.create
import platform.Foundation.writeToFile

@OptIn(ExperimentalForeignApi::class)
actual fun saveDownloadedFile(fileName: String, bytes: ByteArray): String {
    val safeName = fileName.replace(Regex("[/\\\\:*?\"<>|]"), "_")
    val dirPath = "${NSHomeDirectory()}/Documents/DSMgr"
    NSFileManager.defaultManager.createDirectoryAtPath(
        path = dirPath,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
    )
    val filePath = "$dirPath/$safeName"
    val data = if (bytes.isEmpty()) {
        NSData()
    } else {
        bytes.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
        }
    }
    data.writeToFile(filePath, atomically = true)
    return filePath
}
