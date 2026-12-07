package com.iky.dsmgr.core.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

actual fun openDownloadedFileSink(fileName: String): DownloadedFileSink {
    val safeName = sanitizeDownloadFileName(fileName)
    val dir = File(File(System.getProperty("user.home"), "Downloads"), "DSMgr")
    if (!dir.exists() && !dir.mkdirs()) {
        error("Failed to create download directory: ${dir.absolutePath}")
    }
    val tempFile = File.createTempFile("dsmgr_dl_", ".part", dir)
    val out = FileOutputStream(tempFile)
    return object : DownloadedFileSink {
        override fun write(buffer: ByteArray, length: Int) {
            out.write(buffer, 0, length)
        }

        override fun commit(): String {
            out.flush()
            out.close()
            val target = resolveUniqueFile(dir, safeName)
            try {
                Files.move(tempFile.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tempFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            return target.absolutePath
        }

        override fun abort() {
            runCatching { out.close() }
            runCatching { tempFile.delete() }
        }
    }
}

private fun resolveUniqueFile(dir: File, safeName: String): File {
    var candidate = File(dir, safeName)
    if (!candidate.exists()) return candidate
    val dot = safeName.lastIndexOf('.')
    val stem = if (dot > 0) safeName.substring(0, dot) else safeName
    val ext = if (dot > 0) safeName.substring(dot) else ""
    var idx = 1
    while (candidate.exists() && idx < 10_000) {
        candidate = File(dir, "$stem ($idx)$ext")
        idx++
    }
    return candidate
}

private fun resolveDesktopPrivateFile(relativePath: String): File {
    val cleanRel = relativePath.trimStart('/')
    require(cleanRel.isNotBlank()) { "Invalid private data path: $relativePath" }
    val baseDir = File(System.getProperty("user.home"), ".dsmgr").canonicalFile
    val target = File(baseDir, cleanRel).canonicalFile
    require(target.path.startsWith(baseDir.path + File.separator)) {
        "Invalid private data path: $relativePath"
    }
    return target
}

actual fun readPrivateDataFile(relativePath: String): String? = runCatching {
    val file = resolveDesktopPrivateFile(relativePath)
    if (file.isFile) file.readText(Charsets.UTF_8) else null
}.getOrNull()

actual fun writePrivateDataFile(relativePath: String, content: String) {
    val file = resolveDesktopPrivateFile(relativePath)
    val parent = file.parentFile ?: error("Missing parent dir for $relativePath")
    if (!parent.exists() && !parent.mkdirs()) {
        error("Failed to create private data directory: ${parent.absolutePath}")
    }
    val tmp = File.createTempFile("${file.name}.", ".tmp", parent)
    try {
        tmp.writeText(content, Charsets.UTF_8)
        try {
            Files.move(
                tmp.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                tmp.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    } catch (t: Throwable) {
        runCatching { tmp.delete() }
        throw t
    }
}

actual fun deletePrivateDataFile(relativePath: String) {
    runCatching {
        val file = resolveDesktopPrivateFile(relativePath)
        if (file.isFile) file.delete()
    }
}

actual fun resolvePrivateDataFilePath(relativePath: String): String {
    val file = resolveDesktopPrivateFile(relativePath)
    val parent = file.parentFile ?: error("Missing parent dir for $relativePath")
    if (!parent.exists() && !parent.mkdirs()) {
        error("Failed to create private data directory: ${parent.absolutePath}")
    }
    return file.absolutePath
}
