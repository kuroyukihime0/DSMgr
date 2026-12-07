package com.iky.dsmgr.core.data

import kotlinx.cinterop.BooleanVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSData
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUUID
import platform.Foundation.create
import platform.Foundation.fileHandleForWritingAtPath
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

@OptIn(ExperimentalForeignApi::class)
actual fun openDownloadedFileSink(fileName: String): DownloadedFileSink {
    val safeName = sanitizeDownloadFileName(fileName)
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
    val tempPath = "$dirPath/.dsmgr_dl_${NSUUID().UUIDString}.part"
    if (!fileManager.createFileAtPath(tempPath, contents = null, attributes = null)) {
        error("Failed to create temp file: $tempPath")
    }
    val handle = NSFileHandle.fileHandleForWritingAtPath(tempPath)
        ?: run {
            fileManager.removeItemAtPath(tempPath, error = null)
            error("Failed to open file handle: $tempPath")
        }
    return object : DownloadedFileSink {
        override fun write(buffer: ByteArray, length: Int) {
            if (length <= 0) return
            autoreleasepool {
                val data = buffer.usePinned { pinned ->
                    NSData.create(bytes = pinned.addressOf(0), length = length.toULong())
                }
                if (!handle.writeData(data, error = null)) {
                    error("Failed to write chunk to file: $tempPath")
                }
            }
        }

        override fun commit(): String {
            handle.closeAndReturnError(null)
            val finalPath = resolveUniqueIosPath(fileManager, dirPath, safeName)
            if (!fileManager.moveItemAtPath(tempPath, toPath = finalPath, error = null)) {
                fileManager.removeItemAtPath(tempPath, error = null)
                error("Failed to move downloaded file to: $finalPath")
            }
            return finalPath
        }

        override fun abort() {
            runCatching { handle.closeAndReturnError(null) }
            runCatching { fileManager.removeItemAtPath(tempPath, error = null) }
        }
    }
}

private fun resolveUniqueIosPath(fileManager: NSFileManager, dirPath: String, safeName: String): String {
    var candidate = "$dirPath/$safeName"
    if (!fileManager.fileExistsAtPath(candidate)) return candidate
    val dot = safeName.lastIndexOf('.')
    val stem = if (dot > 0) safeName.substring(0, dot) else safeName
    val ext = if (dot > 0) safeName.substring(dot) else ""
    var idx = 1
    while (fileManager.fileExistsAtPath(candidate) && idx < 10_000) {
        candidate = "$dirPath/$stem ($idx)$ext"
        idx++
    }
    return candidate
}

private fun resolveIosPrivatePath(relativePath: String): Pair<String, String> {
    require(!relativePath.contains('\\') && !relativePath.contains('\u0000')) {
        "Invalid private data path: $relativePath"
    }
    val rawSegments = relativePath.trimStart('/').split('/')
    require(rawSegments.isNotEmpty() && rawSegments.all { it.isNotBlank() && it != "." && it != ".." }) {
        "Invalid private data path: $relativePath"
    }
    val baseDir = "${NSHomeDirectory()}/Library/Application Support/DSMgr"
    val fullPath = "$baseDir/${rawSegments.joinToString("/")}"
    val parentDir = fullPath.substringBeforeLast('/')
    return parentDir to fullPath
}

@OptIn(ExperimentalForeignApi::class)
actual fun readPrivateDataFile(relativePath: String): String? = runCatching {
    val (_, fullPath) = resolveIosPrivatePath(relativePath)
    val fm = NSFileManager.defaultManager
    val isRegularFile = memScoped {
        val isDir = alloc<BooleanVar>()
        val exists = fm.fileExistsAtPath(fullPath, isDirectory = isDir.ptr)
        exists && !isDir.value
    }
    if (!isRegularFile) return null
    NSString.stringWithContentsOfFile(fullPath, encoding = NSUTF8StringEncoding, error = null) as? String
}.getOrNull()

@OptIn(ExperimentalForeignApi::class)
actual fun writePrivateDataFile(relativePath: String, content: String) {
    val (parentDir, fullPath) = resolveIosPrivatePath(relativePath)
    val fm = NSFileManager.defaultManager
    if (!fm.fileExistsAtPath(parentDir)) {
        val created = fm.createDirectoryAtPath(
            path = parentDir,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        if (!created && !fm.fileExistsAtPath(parentDir)) {
            error("Failed to create private data directory: $parentDir")
        }
    }
    val bytes = content.encodeToByteArray()
    val data = if (bytes.isEmpty()) {
        NSData()
    } else {
        bytes.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
        }
    }
    val ok = data.writeToFile(fullPath, atomically = true)
    if (!ok) {
        error("Failed to write private data file: $fullPath")
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun deletePrivateDataFile(relativePath: String) {
    runCatching {
        val (_, fullPath) = resolveIosPrivatePath(relativePath)
        val fm = NSFileManager.defaultManager
        val isRegularFile = memScoped {
            val isDir = alloc<BooleanVar>()
            val exists = fm.fileExistsAtPath(fullPath, isDirectory = isDir.ptr)
            exists && !isDir.value
        }
        if (isRegularFile) {
            fm.removeItemAtPath(fullPath, error = null)
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun resolvePrivateDataFilePath(relativePath: String): String {
    val (parentDir, fullPath) = resolveIosPrivatePath(relativePath)
    val fm = NSFileManager.defaultManager
    if (!fm.fileExistsAtPath(parentDir)) {
        val created = fm.createDirectoryAtPath(
            path = parentDir,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        if (!created && !fm.fileExistsAtPath(parentDir)) {
            error("Failed to create private data directory: $parentDir")
        }
    }
    return fullPath
}
