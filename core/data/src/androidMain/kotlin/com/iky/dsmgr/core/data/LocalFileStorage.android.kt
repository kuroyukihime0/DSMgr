package com.iky.dsmgr.core.data

import android.os.Environment
import java.io.File

actual fun saveDownloadedFile(fileName: String, bytes: ByteArray): String {
    val safeName = fileName.replace(Regex("[/\\\\:*?\"<>|]"), "_")
    val dir = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        "DSMgr",
    )
    if (!dir.exists()) dir.mkdirs()
    val target = File(dir, safeName)
    target.writeBytes(bytes)
    return target.absolutePath
}
