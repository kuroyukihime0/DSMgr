package com.iky.dsmgr.core.data

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.iky.dsmgr.core.security.AndroidSecurityContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap

private val downloadedAndroidUrisLock = Any()
private val downloadedAndroidUris = LinkedHashMap<String, Uri>(64, 0.75f, true)

internal fun rememberAndroidDownloadedUri(displayPath: String, uri: Uri) {
    synchronized(downloadedAndroidUrisLock) {
        downloadedAndroidUris[displayPath] = uri
        while (downloadedAndroidUris.size > 100) {
            val eldestKey = downloadedAndroidUris.keys.firstOrNull() ?: break
            downloadedAndroidUris.remove(eldestKey)
        }
    }
}

internal fun resolveAndroidDownloadedUri(displayPath: String): Uri? =
    synchronized(downloadedAndroidUrisLock) {
        downloadedAndroidUris[displayPath]
    }

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

actual fun openDownloadedFileSink(fileName: String): DownloadedFileSink {
    val safeName = sanitizeDownloadFileName(fileName)
    val context = AndroidSecurityContext.requireContext()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/DSMgr"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safeName)
            put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Failed to create MediaStore entry for $safeName")
        val out = try {
            resolver.openOutputStream(uri) ?: error("Failed to open output stream for $safeName")
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
        return MediaStoreFileSink(resolver, uri, out, relativePath, safeName)
    }

    val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
    val dir = File(baseDir, "DSMgr")
    if (!dir.exists() && !dir.mkdirs()) {
        error("Failed to create download directory: ${dir.absolutePath}")
    }
    val tempFile = File.createTempFile("dsmgr_dl_", ".part", dir)
    return DirectFileSink(dir, safeName, tempFile, FileOutputStream(tempFile))
}

private class MediaStoreFileSink(
    private val resolver: ContentResolver,
    private val uri: Uri,
    private val out: OutputStream,
    private val relativePath: String,
    private val fallbackName: String,
) : DownloadedFileSink {
    override fun write(buffer: ByteArray, length: Int) {
        out.write(buffer, 0, length)
    }

    override fun commit(): String {
        out.flush()
        out.close()
        val completed = ContentValues().apply {
            put(MediaStore.Downloads.IS_PENDING, 0)
        }
        resolver.update(uri, completed, null, null)
        val actualName = runCatching {
            resolver.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallbackName
        val displayPath = "$relativePath/$actualName"
        rememberAndroidDownloadedUri(displayPath, uri)
        return displayPath
    }

    override fun abort() {
        runCatching { out.close() }
        runCatching { resolver.delete(uri, null, null) }
    }
}

private class DirectFileSink(
    private val dir: File,
    private val safeName: String,
    private val tempFile: File,
    private val out: OutputStream,
) : DownloadedFileSink {
    override fun write(buffer: ByteArray, length: Int) {
        out.write(buffer, 0, length)
    }

    override fun commit(): String {
        out.flush()
        out.close()
        var target = File(dir, safeName)
        if (target.exists()) {
            val dot = safeName.lastIndexOf('.')
            val stem = if (dot > 0) safeName.substring(0, dot) else safeName
            val ext = if (dot > 0) safeName.substring(dot) else ""
            var idx = 1
            while (target.exists() && idx < 10_000) {
                target = File(dir, "$stem ($idx)$ext")
                idx++
            }
        }
        if (!tempFile.renameTo(target)) {
            tempFile.copyTo(target, overwrite = true)
            tempFile.delete()
        }
        return target.absolutePath
    }

    override fun abort() {
        runCatching { out.close() }
        runCatching { tempFile.delete() }
    }
}

private fun resolveAndroidPrivateFile(relativePath: String): File {
    val context = AndroidSecurityContext.requireContext()
    val cleanRel = relativePath.trimStart('/')
    require(cleanRel.isNotBlank()) { "Invalid private data path: $relativePath" }
    val baseDir = File(context.filesDir, "dsmgr_data").canonicalFile
    val target = File(baseDir, cleanRel).canonicalFile
    require(target.path.startsWith(baseDir.path + File.separator)) {
        "Invalid private data path: $relativePath"
    }
    return target
}

actual fun readPrivateDataFile(relativePath: String): String? = runCatching {
    val file = resolveAndroidPrivateFile(relativePath)
    if (file.isFile) file.readText(Charsets.UTF_8) else null
}.getOrNull()

actual fun writePrivateDataFile(relativePath: String, content: String) {
    val file = resolveAndroidPrivateFile(relativePath)
    val parent = file.parentFile ?: error("Missing parent dir for $relativePath")
    if (!parent.exists() && !parent.mkdirs()) {
        error("Failed to create private data directory: ${parent.absolutePath}")
    }
    val tmp = File.createTempFile("${file.name}.", ".tmp", parent)
    try {
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    } catch (t: Throwable) {
        runCatching { tmp.delete() }
        throw t
    }
}

actual fun deletePrivateDataFile(relativePath: String) {
    runCatching {
        val file = resolveAndroidPrivateFile(relativePath)
        if (file.isFile) file.delete()
    }
}

actual fun resolvePrivateDataFilePath(relativePath: String): String {
    val file = resolveAndroidPrivateFile(relativePath)
    val parent = file.parentFile ?: error("Missing parent dir for $relativePath")
    if (!parent.exists() && !parent.mkdirs()) {
        error("Failed to create private data directory: ${parent.absolutePath}")
    }
    return file.absolutePath
}
