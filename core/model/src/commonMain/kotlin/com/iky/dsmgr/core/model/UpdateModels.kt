package com.iky.dsmgr.core.model

data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null,
) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        return when {
            preRelease == null && other.preRelease == null -> 0
            preRelease == null -> 1
            other.preRelease == null -> -1
            else -> preRelease.compareTo(other.preRelease)
        }
    }

    override fun toString(): String =
        if (preRelease.isNullOrBlank()) "$major.$minor.$patch" else "$major.$minor.$patch-$preRelease"

    companion object {
        fun parse(raw: String?): SemVer? {
            val cleaned = raw?.trim()?.removePrefix("v")?.removePrefix("V")?.substringBefore('+') ?: return null
            if (cleaned.isEmpty()) return null
            val parts = cleaned.split('-', limit = 2)
            val nums = parts[0].split('.')
            val major = nums.getOrNull(0)?.toIntOrNull() ?: return null
            val minor = nums.getOrNull(1)?.toIntOrNull() ?: 0
            val patch = nums.getOrNull(2)?.toIntOrNull() ?: 0
            val pre = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
            return SemVer(major, minor, patch, pre)
        }
    }
}

enum class AppPlatform {
    ANDROID,
    IOS,
    MACOS,
    WINDOWS,
    LINUX,
}

fun AppPlatform.inAppInstallerExtension(): String = when (this) {
    AppPlatform.ANDROID -> ".apk"
    AppPlatform.IOS -> ".ipa"
    AppPlatform.MACOS -> ".dmg"
    AppPlatform.WINDOWS -> ".msi"
    AppPlatform.LINUX -> ".deb"
}

data class AppUpdateInfo(
    val versionTag: String,
    val versionName: String,
    val releaseNotes: String,
    val releaseUrl: String,
    val downloadUrl: String,
    val assetName: String?,
    val assetSizeBytes: Long,
) {
    fun supportsInAppAssetFor(platform: AppPlatform): Boolean =
        assetName?.endsWith(platform.inAppInstallerExtension(), ignoreCase = true) == true
}

sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class UpdateAvailable(val currentVersion: String, val info: AppUpdateInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

sealed interface UpdateInstallState {
    data object Idle : UpdateInstallState
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : UpdateInstallState {
        val progressFraction: Float?
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
    }
    data object ReadyToInstall : UpdateInstallState
    data class Error(val message: String) : UpdateInstallState
}
