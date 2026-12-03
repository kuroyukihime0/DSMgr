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
    val cleaned = fileName
        .replace(Regex("[/\\\\:*?\"<>|\\u0000-\\u001F]"), "_")
        .trim()
    val safeName = if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") "download.bin" else cleaned
    val dirPath = "${NSHomeDirectory()}/Documents/DSMgr"
    val fileManager = NSFileManager.defaultManager
    val created = fileManager.createDirectoryAtPath(
        path = dirPath,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
    )
    if (!created && !fileManager.fileExistsAtPath(dirPath)) {
        error("Failed to create download directory: $dirPath")
    }
    val filePath = "$dirPath/$safeName"
    val data = if (bytes.isEmpty()) {
        NSData()
    } else {
        bytes.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
        }
    }
    if (!data.writeToFile(filePath, atomically = true)) {
        error("Failed to write downloaded file: $filePath")
    }
    return filePath
}
