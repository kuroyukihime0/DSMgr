package com.iky.dsmgr.core.data

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.iky.dsmgr.core.security.AndroidSecurityContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicReference

/**
 * Bridges ActivityResult OpenDocument launches from MainActivity into core:data.
 */
object AndroidFilePickerBridge {
    private val launcherRef = AtomicReference<(() -> Unit)?>(null)
    private val pendingRef = AtomicReference<CompletableDeferred<Uri?>?>(null)
    private val multiLauncherRef = AtomicReference<(() -> Unit)?>(null)
    private val pendingMultiRef = AtomicReference<CompletableDeferred<List<Uri>>?>(null)

    fun registerLauncher(launch: () -> Unit) {
        launcherRef.set(launch)
    }

    fun registerMultiLauncher(launch: () -> Unit) {
        multiLauncherRef.set(launch)
    }

    fun unregisterLauncher(launch: () -> Unit) {
        if (launcherRef.compareAndSet(launch, null)) {
            pendingRef.getAndSet(null)?.complete(null)
        }
    }

    fun unregisterMultiLauncher(launch: () -> Unit) {
        if (multiLauncherRef.compareAndSet(launch, null)) {
            pendingMultiRef.getAndSet(null)?.complete(emptyList())
        }
    }

    fun onDocumentPicked(uri: Uri?) {
        pendingRef.getAndSet(null)?.complete(uri)
    }

    fun onDocumentsPicked(uris: List<Uri>) {
        pendingMultiRef.getAndSet(null)?.complete(uris)
    }

    internal suspend fun pickUri(): Uri? {
        val launcher = launcherRef.get() ?: return null
        val deferred = CompletableDeferred<Uri?>()
        val prev = pendingRef.getAndSet(deferred)
        prev?.complete(null)
        withContext(Dispatchers.Main) {
            runCatching { launcher() }.onFailure {
                pendingRef.compareAndSet(deferred, null)
                deferred.complete(null)
            }
        }
        return try {
            deferred.await()
        } finally {
            pendingRef.compareAndSet(deferred, null)
        }
    }

    internal suspend fun pickUris(): List<Uri> {
        val launcher = multiLauncherRef.get() ?: return emptyList()
        val deferred = CompletableDeferred<List<Uri>>()
        val prev = pendingMultiRef.getAndSet(deferred)
        prev?.complete(emptyList())
        withContext(Dispatchers.Main) {
            runCatching { launcher() }.onFailure {
                pendingMultiRef.compareAndSet(deferred, null)
                deferred.complete(emptyList())
            }
        }
        return try {
            deferred.await()
        } finally {
            pendingMultiRef.compareAndSet(deferred, null)
        }
    }
}

private suspend fun readAndroidUriAsPickedFile(
    uri: Uri,
    maxBytes: Long = MAX_PICKED_UPLOAD_BYTES,
): PickedLocalFile? {
    if (maxBytes <= 0L) return null
    val context = AndroidSecurityContext.requireContext()
    return withContext(Dispatchers.IO) {
        runCatching {
            var displayName = "upload.bin"
            var reportedSize = -1L
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        val candidate = cursor.getString(nameIdx)
                        if (!candidate.isNullOrBlank()) displayName = candidate
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        reportedSize = cursor.getLong(sizeIdx)
                    }
                }
            }
            if (reportedSize > maxBytes) {
                return@runCatching null
            }
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) {
                        error("File exceeds $maxBytes byte limit")
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: return@runCatching null
            PickedLocalFile(name = sanitizeDownloadFileName(displayName), bytes = bytes)
        }.getOrNull()
    }
}

actual suspend fun pickLocalFileForUpload(): PickedLocalFile? {
    val uri = AndroidFilePickerBridge.pickUri() ?: return null
    return readAndroidUriAsPickedFile(uri)
}

actual suspend fun pickLocalFilesForUpload(): List<PickedLocalFile> {
    val uris = AndroidFilePickerBridge.pickUris()
    if (uris.isEmpty()) return emptyList()
    val results = mutableListOf<PickedLocalFile>()
    var cumulativeBytes = 0L
    for (uri in uris) {
        val remaining = MAX_BATCH_PICKED_UPLOAD_BYTES - cumulativeBytes
        if (remaining <= 0L) break
        val picked = readAndroidUriAsPickedFile(
            uri = uri,
            maxBytes = minOf(MAX_PICKED_UPLOAD_BYTES, remaining),
        ) ?: continue
        cumulativeBytes += picked.bytes.size.toLong()
        results.add(picked)
    }
    return results
}

actual suspend fun openLocalMediaWithSystemPlayer(filePath: String, mimeType: String): Boolean =
    withContext(Dispatchers.Main) {
        runCatching {
            val context = AndroidSecurityContext.requireContext()
            val file = File(filePath)
            if (!file.exists()) return@runCatching false
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType.ifBlank { "video/*" })
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

actual suspend fun shareOrOpenLocalFile(filePath: String): Boolean =
    withContext(Dispatchers.Main) {
        runCatching {
            val context = AndroidSecurityContext.requireContext()
            val contentUri = resolveAndroidDownloadedUri(filePath) ?: run {
                val file = File(filePath)
                if (!file.exists()) return@runCatching false
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            val mimeType = context.contentResolver.getType(contentUri) ?: "*/*"
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                clipData = ClipData.newRawUri(filePath.substringAfterLast('/'), contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, null).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

actual fun openMediaPreviewCacheSink(fileName: String): DownloadedFileSink {
    val context = AndroidSecurityContext.requireContext()
    val dir = File(context.cacheDir, "media_preview").apply { mkdirs() }
    val safeName = sanitizeDownloadFileName(fileName)
    val target = File(dir, safeName)
    val part = File(dir, "$safeName.${System.nanoTime()}.part")
    val stream = FileOutputStream(part)
    return object : DownloadedFileSink {
        override fun write(bytes: ByteArray, length: Int) {
            stream.write(bytes, 0, length)
        }

        override fun commit(): String {
            stream.flush()
            stream.close()
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            return target.absolutePath
        }

        override fun abort() {
            runCatching { stream.close() }
            runCatching { part.delete() }
        }
    }
}
