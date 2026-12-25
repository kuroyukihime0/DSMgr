package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.ImageUpdateInfo
import com.iky.dsmgr.core.model.ImageUpdateState
import com.iky.dsmgr.core.network.DsmJson
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodeURLQueryComponent
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

data class ParsedImageRef(
    val registry: String,
    val repositoryPath: String,
    val tag: String,
    val rawRepositoryWithoutTag: String = "",
    val isDigestPinned: Boolean = false,
) {
    /** Canonical comparison key (`registry/repoPath:tag` or `registry/repoPath@sha256:...`). */
    val canonicalKey: String
        get() = if (isDigestPinned) {
            "${registry.lowercase()}/${repositoryPath.lowercase()}@${tag.lowercase()}"
        } else {
            "${registry.lowercase()}/${repositoryPath.lowercase()}:$tag"
        }
}

object DockerImageRefUtils {
    private const val DOCKER_HUB_REGISTRY = "registry-1.docker.io"

    private val PINNED_SEMVER_REGEX = Regex("""^v?\d+\.\d+\.\d+(?:[-.+][A-Za-z0-9_.-]+)?$""")
    private val PINNED_DATE_REGEX = Regex("""^v?(?:\d{4}[.-]\d{2}[.-]\d{2}|\d{8})(?:[-.+_][A-Za-z0-9_.-]+)?$""")
    private val PINNED_HEX_SHA_REGEX = Regex("""^[0-9a-fA-F]{7,64}$""")
    private val VALID_SHA256_REGEX = Regex("""^sha256:[0-9a-f]{64}$""")
    private val COMPOSE_IMAGE_LINE_REGEX = Regex("""(?m)^\s*image\s*:\s*["']?([^"'\s#]+)["']?""")
    private val COMPOSE_CONTAINER_NAME_REGEX = Regex("""(?m)^\s*container_name\s*:\s*["']?([^"'\s#]+)["']?""")
    private val COMPOSE_SERVICES_HEADER_REGEX = Regex("""^(?:"services"|'services'|services)\s*:(?:\s*(?:#.*|\{\s*\}))?$""")
    private val COMPOSE_SERVICE_KEY_REGEX = Regex("""^(?:"([^"]+)"|'([^']+)'|([^\s:#]+))\s*:(?:\s*(?:#.*|&.*|\{.*\}))?$""")
    private val COMPOSE_DEFAULT_SUFFIX_REGEX = Regex("""^\d+$""")

    /**
     * Parses a Docker image reference (`repository` + optional `tag`) into canonical
     * OCI Distribution Spec components (`registry`, `repositoryPath`, `tag`).
     * Preserves `@sha256:...` digest-pinned references instead of falling back to `:latest`.
     */
    fun parse(repository: String, tag: String? = null): ParsedImageRef? {
        val rawRepo = repository.trim()
        if (rawRepo.isEmpty() || rawRepo == "<none>") return null

        val atIdx = rawRepo.indexOf('@')
        val embeddedDigest = if (atIdx >= 0) rawRepo.substring(atIdx + 1).trim() else ""
        val withoutDigest = if (atIdx >= 0) rawRepo.substring(0, atIdx) else rawRepo
        val lastColon = withoutDigest.lastIndexOf(':')
        val lastSlash = withoutDigest.lastIndexOf('/')
        val (repoPart, embeddedTag) = if (lastColon > lastSlash) {
            withoutDigest.substring(0, lastColon) to withoutDigest.substring(lastColon + 1)
        } else {
            withoutDigest to ""
        }
        val explicitTag = tag?.trim()?.takeIf { it.isNotEmpty() && it != "<none>" }
            ?: embeddedTag.trim().takeIf { it.isNotEmpty() && it != "<none>" }
        val isDigestPinned = explicitTag == null && embeddedDigest.isNotEmpty()
        val effectiveTag = explicitTag
            ?: embeddedDigest.takeIf { it.isNotEmpty() }
            ?: "latest"

        val slashIdx = repoPart.indexOf('/')
        val (rawRegistry, rawPath) = if (slashIdx > 0) {
            val firstSegment = repoPart.substring(0, slashIdx)
            val rest = repoPart.substring(slashIdx + 1)
            if (firstSegment.contains('.') || firstSegment.contains(':') || firstSegment.equals("localhost", ignoreCase = true)) {
                firstSegment to rest
            } else {
                DOCKER_HUB_REGISTRY to repoPart
            }
        } else {
            DOCKER_HUB_REGISTRY to "library/$repoPart"
        }

        val normalizedRegistry = when (rawRegistry.lowercase()) {
            "docker.io", "index.docker.io", "registry.hub.docker.com" -> DOCKER_HUB_REGISTRY
            else -> rawRegistry
        }
        val normalizedPath = if (normalizedRegistry == DOCKER_HUB_REGISTRY && !rawPath.contains('/')) {
            "library/$rawPath"
        } else {
            rawPath
        }
        if (normalizedPath.isBlank()) return null

        return ParsedImageRef(
            registry = normalizedRegistry,
            repositoryPath = normalizedPath,
            tag = effectiveTag,
            rawRepositoryWithoutTag = repoPart,
            isDigestPinned = isDigestPinned,
        )
    }

    fun isValidSha256Digest(digest: String): Boolean =
        VALID_SHA256_REGEX.matches(digest.trim().lowercase())

    /**
     * Returns true when [tag] is a moving / non-pinned tag (e.g. `latest`, `stable`, `main`,
     * `v1`, `18-alpine`, `3.12-slim`) that may receive new builds in-place.
     * Returns false for pinned patch semver (`1.2.3`), date stamps (`2026-04-01`), or commit SHAs.
     */
    fun isFloatingTag(tag: String): Boolean {
        val trimmed = tag.trim()
        if (trimmed.isEmpty() || trimmed == "<none>" || trimmed.startsWith("sha256:", ignoreCase = true)) {
            return false
        }
        if (PINNED_SEMVER_REGEX.matches(trimmed)) return false
        if (PINNED_DATE_REGEX.matches(trimmed)) return false
        if (PINNED_HEX_SHA_REGEX.matches(trimmed)) return false
        return true
    }

    /** Canonical comparison between two image references (e.g. container `nginx` vs `nginx:latest`). */
    fun sameImageRef(refA: String, refB: String): Boolean {
        val a = parse(refA) ?: return false
        val b = parse(refB) ?: return false
        return a.canonicalKey == b.canonicalKey
    }

    /** Canonical key for `(repository, tag)`. */
    fun imageKey(repository: String, tag: String): String {
        return parse(repository, tag)?.canonicalKey ?: "${repository.trim().lowercase()}:${tag.trim()}"
    }

    /** Extracts all `image:` references declared in a Docker Compose YAML file. */
    fun extractComposeImages(yamlContent: String): List<String> {
        if (yamlContent.isBlank()) return emptyList()
        return COMPOSE_IMAGE_LINE_REGEX.findAll(yamlContent)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() && !it.contains("\${") }
            .distinct()
            .toList()
    }

    /** Extracts all explicit `container_name:` declarations from a Docker Compose YAML file. */
    fun extractComposeContainerNames(yamlContent: String): Set<String> {
        if (yamlContent.isBlank()) return emptySet()
        return COMPOSE_CONTAINER_NAME_REGEX.findAll(yamlContent)
            .map { it.groupValues[1].trim().lowercase() }
            .filter { it.isNotEmpty() && !it.contains("\${") }
            .toSet()
    }

    /** Extracts top-level service names under `services:` in a Docker Compose YAML file. */
    fun extractComposeServiceNames(yamlContent: String): Set<String> {
        if (yamlContent.isBlank()) return emptySet()
        val result = mutableSetOf<String>()
        var inServices = false
        var serviceIndent: Int? = null
        for (rawLine in yamlContent.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val indent = rawLine.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
            if (indent == 0) {
                inServices = COMPOSE_SERVICES_HEADER_REGEX.matches(trimmed)
                serviceIndent = null
                continue
            }
            if (!inServices) continue
            // Lock serviceIndent on the very first non-empty, non-comment line under `services:`
            // so an inline comment or anchor on the first service can never sink into child keys.
            if (serviceIndent == null) {
                serviceIndent = indent
            }
            if (indent == serviceIndent) {
                val match = COMPOSE_SERVICE_KEY_REGEX.matchEntire(trimmed) ?: continue
                val key = (match.groupValues[1].ifBlank { match.groupValues[2] }.ifBlank { match.groupValues[3] })
                    .trim()
                    .lowercase()
                if (key.isNotEmpty() && !key.startsWith("x-")) {
                    result.add(key)
                }
            }
        }
        return result
    }

    /**
     * Checks whether [containerName] matches Docker Compose's default auto-generated naming
     * (`<project>-<service>-<replica>` / `<project>_<service>_<replica>` or exact `<project>[-_]<service>`),
     * avoiding false positives on unrelated standalone containers like `<project>-<service>-test`.
     */
    fun matchesComposeDefaultName(containerName: String, projectName: String, serviceName: String): Boolean {
        val c = containerName.trim().lowercase()
        val p = projectName.trim().lowercase()
        val s = serviceName.trim().lowercase()
        if (c.isEmpty() || p.isEmpty() || s.isEmpty()) return false
        for (sep in charArrayOf('-', '_')) {
            val base = "$p$sep$s"
            if (c == base) return true
            val prefix = "$base$sep"
            if (c.startsWith(prefix)) {
                val suffix = c.removePrefix(prefix)
                if (COMPOSE_DEFAULT_SUFFIX_REGEX.matches(suffix)) return true
            }
        }
        return false
    }

    fun normalizeDigest(digest: String): String {
        val trimmed = digest.trim().lowercase()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("sha256:")) trimmed else "sha256:$trimmed"
    }
}

internal data class BearerChallenge(
    val realm: String,
    val service: String?,
    val scope: String?,
)

/**
 * Pure-KMP OCI Distribution Spec / Docker Registry HTTP API v2 client.
 *
 * Works across Docker Hub (`docker.io`), GitHub Container Registry (`ghcr.io`),
 * LinuxServer (`lscr.io`), Quay (`quay.io`), GCR (`gcr.io`), and custom registries:
 * 1. Handles anonymous `WWW-Authenticate: Bearer` token negotiation automatically.
 * 2. Downloads only the tiny (~2-5 KB) manifest JSON (never image layers).
 * 3. Compares remote `config.digest` directly against DSM's local `DockerImage.id`
 *    (`sha256:...`), resolving multi-arch OCI Indexes / Manifest Lists cleanly without
 *    needing DSM's `digest`/`upgradable` fields or SSH access.
 */
class OciRegistryClient(
    private val httpClient: HttpClient,
) {
    suspend fun checkImageUpdate(
        image: DockerImage,
        tag: String,
        preferredArch: String = "amd64",
        includePinned: Boolean = false,
        checkedAtEpochMs: Long = 0L,
    ): ImageUpdateInfo {
        val key = DockerImageRefUtils.imageKey(image.repository, tag)

        if (!includePinned && !DockerImageRefUtils.isFloatingTag(tag)) {
            return ImageUpdateInfo(
                imageKey = key,
                repository = image.repository,
                tag = tag,
                localImageId = image.id,
                state = ImageUpdateState.SKIPPED_PINNED,
                checkedAtEpochMs = checkedAtEpochMs,
            )
        }

        // Fast-path: if DSM Container Manager already flagged this image as upgradable, trust it
        // without consuming remote registry quota.
        if (image.dsmUpgradable) {
            return ImageUpdateInfo(
                imageKey = key,
                repository = image.repository,
                tag = tag,
                localImageId = image.id,
                state = ImageUpdateState.UPDATE_AVAILABLE,
                remoteDigest = image.remoteDigest,
                source = "dsm",
                checkedAtEpochMs = checkedAtEpochMs,
            )
        }

        val parsed = DockerImageRefUtils.parse(image.repository, tag)
            ?: return ImageUpdateInfo(
                imageKey = key,
                repository = image.repository,
                tag = tag,
                localImageId = image.id,
                state = ImageUpdateState.CHECK_FAILED,
                errorMessage = "Invalid image reference",
                checkedAtEpochMs = checkedAtEpochMs,
            )

        val localId = DockerImageRefUtils.normalizeDigest(image.id)
            .takeIf(DockerImageRefUtils::isValidSha256Digest)
            .orEmpty()
        val localManifestDigest = DockerImageRefUtils.normalizeDigest(image.digest)
            .takeIf(DockerImageRefUtils::isValidSha256Digest)
            .orEmpty()
        if (localId.isEmpty() && localManifestDigest.isEmpty()) {
            return ImageUpdateInfo(
                imageKey = key,
                repository = image.repository,
                tag = tag,
                localImageId = image.id,
                state = ImageUpdateState.CHECK_FAILED,
                source = "oci",
                errorMessage = "Missing local image digest",
                checkedAtEpochMs = checkedAtEpochMs,
            )
        }

        return try {
            val scheme = if (isLocalRegistry(parsed.registry)) "http" else "https"
            val manifestUrl = "$scheme://${parsed.registry}/v2/${parsed.repositoryPath}/manifests/${parsed.tag}"

            var bearerToken: String? = null
            var response = fetchManifest(manifestUrl, bearerToken)
            if (response.status == HttpStatusCode.Unauthorized) {
                val challenge = response.headers[HttpHeaders.WWWAuthenticate]?.let(::parseWwwAuthenticate)
                if (challenge != null) {
                    bearerToken = fetchBearerToken(challenge)
                    if (!bearerToken.isNullOrBlank()) {
                        response = fetchManifest(manifestUrl, bearerToken)
                    }
                }
            }

            if (!response.status.isSuccess()) {
                return ImageUpdateInfo(
                    imageKey = key,
                    repository = image.repository,
                    tag = tag,
                    localImageId = image.id,
                    state = ImageUpdateState.CHECK_FAILED,
                    source = "oci",
                    errorMessage = "HTTP ${response.status.value}",
                    checkedAtEpochMs = checkedAtEpochMs,
                )
            }

            // Fast exact match when DSM provided a local manifest digest
            val headerDigest = response.headers["Docker-Content-Digest"]
                ?.let(DockerImageRefUtils::normalizeDigest)
                .orEmpty()
            if (localManifestDigest.isNotEmpty() && headerDigest.isNotEmpty() && headerDigest == localManifestDigest) {
                return ImageUpdateInfo(
                    imageKey = key,
                    repository = image.repository,
                    tag = tag,
                    localImageId = image.id,
                    state = ImageUpdateState.UP_TO_DATE,
                    remoteDigest = headerDigest,
                    source = "oci",
                    checkedAtEpochMs = checkedAtEpochMs,
                )
            }

            val bodyText = response.bodyAsText()
            val root = DsmJson.decodeFromString(JsonElement.serializer(), bodyText) as? JsonObject
                ?: return ImageUpdateInfo(
                    imageKey = key,
                    repository = image.repository,
                    tag = tag,
                    localImageId = image.id,
                    state = ImageUpdateState.CHECK_FAILED,
                    source = "oci",
                    errorMessage = "Unexpected manifest payload",
                    checkedAtEpochMs = checkedAtEpochMs,
                )

            // Case 1: Single-arch image manifest -> compare config.digest directly against local image.id
            val directConfigDigest = ((root["config"] as? JsonObject)?.get("digest") as? JsonPrimitive)
                ?.contentOrNull
                ?.let(DockerImageRefUtils::normalizeDigest)
                .orEmpty()
            if (directConfigDigest.isNotEmpty()) {
                if (localId.isEmpty()) {
                    return ImageUpdateInfo(
                        imageKey = key,
                        repository = image.repository,
                        tag = tag,
                        localImageId = image.id,
                        state = ImageUpdateState.CHECK_FAILED,
                        source = "oci",
                        errorMessage = "Missing local image config id",
                        checkedAtEpochMs = checkedAtEpochMs,
                    )
                }
                val upToDate = directConfigDigest == localId
                return ImageUpdateInfo(
                    imageKey = key,
                    repository = image.repository,
                    tag = tag,
                    localImageId = image.id,
                    state = if (upToDate) ImageUpdateState.UP_TO_DATE else ImageUpdateState.UPDATE_AVAILABLE,
                    remoteDigest = headerDigest.ifEmpty { directConfigDigest },
                    source = "oci",
                    checkedAtEpochMs = checkedAtEpochMs,
                )
            }

            // Case 2: Multi-arch OCI Image Index / Docker Manifest List
            val manifests = root["manifests"] as? JsonArray
            if (manifests != null && manifests.isNotEmpty()) {
                val linuxCandidates = manifests.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val digest = (obj["digest"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    if (digest.isBlank()) return@mapNotNull null
                    val annotations = obj["annotations"] as? JsonObject
                    val refType = (annotations?.get("vnd.docker.reference.type") as? JsonPrimitive)?.contentOrNull.orEmpty()
                    if (refType.equals("attestation-manifest", ignoreCase = true)) {
                        return@mapNotNull null
                    }
                    val platform = obj["platform"] as? JsonObject
                    val os = (platform?.get("os") as? JsonPrimitive)?.contentOrNull.orEmpty()
                    val arch = (platform?.get("architecture") as? JsonPrimitive)?.contentOrNull.orEmpty()
                    // Skip attestation / provenance manifests (`os == unknown` / `architecture == unknown`)
                    if (os.equals("unknown", ignoreCase = true) || arch.equals("unknown", ignoreCase = true)) {
                        return@mapNotNull null
                    }
                    if (os.isNotEmpty() && !os.equals("linux", ignoreCase = true)) {
                        return@mapNotNull null
                    }
                    arch.lowercase() to digest
                }

                // Prioritize preferred NAS arch first, then secondary common arch (at most 2 fetches)
                val normalizedPref = normalizeArch(preferredArch)
                val orderedCandidates = linuxCandidates.sortedWith(
                    compareBy<Pair<String, String>>(
                        { (arch, _) ->
                            when (arch) {
                                normalizedPref -> 0
                                "amd64" -> 1
                                "arm64" -> 2
                                else -> 3
                            }
                        },
                    ),
                ).distinctBy { it.second }.take(2)

                var firstRemoteConfig = ""
                for ((_, childDigest) in orderedCandidates) {
                    val normChildDigest = DockerImageRefUtils.normalizeDigest(childDigest)
                    if (localManifestDigest.isNotEmpty() && normChildDigest == localManifestDigest) {
                        return ImageUpdateInfo(
                            imageKey = key,
                            repository = image.repository,
                            tag = tag,
                            localImageId = image.id,
                            state = ImageUpdateState.UP_TO_DATE,
                            remoteDigest = normChildDigest,
                            source = "oci",
                            checkedAtEpochMs = checkedAtEpochMs,
                        )
                    }
                    val childUrl = "$scheme://${parsed.registry}/v2/${parsed.repositoryPath}/manifests/$childDigest"
                    val childResp = fetchManifest(childUrl, bearerToken)
                    if (!childResp.status.isSuccess()) continue
                    val childRoot = runCatching {
                        DsmJson.decodeFromString(JsonElement.serializer(), childResp.bodyAsText()) as? JsonObject
                    }.getOrNull() ?: continue
                    val childConfigDigest = ((childRoot["config"] as? JsonObject)?.get("digest") as? JsonPrimitive)
                        ?.contentOrNull
                        ?.let(DockerImageRefUtils::normalizeDigest)
                        .orEmpty()
                    if (childConfigDigest.isEmpty()) continue
                    if (firstRemoteConfig.isEmpty()) firstRemoteConfig = childConfigDigest
                    if (localId.isNotEmpty() && childConfigDigest == localId) {
                        return ImageUpdateInfo(
                            imageKey = key,
                            repository = image.repository,
                            tag = tag,
                            localImageId = image.id,
                            state = ImageUpdateState.UP_TO_DATE,
                            remoteDigest = headerDigest.ifEmpty { childConfigDigest },
                            source = "oci",
                            checkedAtEpochMs = checkedAtEpochMs,
                        )
                    }
                }

                if (firstRemoteConfig.isNotEmpty() && localId.isNotEmpty()) {
                    return ImageUpdateInfo(
                        imageKey = key,
                        repository = image.repository,
                        tag = tag,
                        localImageId = image.id,
                        state = ImageUpdateState.UPDATE_AVAILABLE,
                        remoteDigest = headerDigest.ifEmpty { firstRemoteConfig },
                        source = "oci",
                        checkedAtEpochMs = checkedAtEpochMs,
                    )
                }
            }

            ImageUpdateInfo(
                imageKey = key,
                repository = image.repository,
                tag = tag,
                localImageId = image.id,
                state = ImageUpdateState.CHECK_FAILED,
                source = "oci",
                errorMessage = "Manifest config digest unavailable",
                checkedAtEpochMs = checkedAtEpochMs,
            )
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            ImageUpdateInfo(
                imageKey = key,
                repository = image.repository,
                tag = tag,
                localImageId = image.id,
                state = ImageUpdateState.CHECK_FAILED,
                source = "oci",
                errorMessage = t.message ?: "Registry check failed",
                checkedAtEpochMs = checkedAtEpochMs,
            )
        }
    }

    private suspend fun fetchManifest(url: String, bearerToken: String?) = httpClient.get(url) {
        header(HttpHeaders.Accept, MANIFEST_ACCEPT_HEADER)
        if (!bearerToken.isNullOrBlank()) {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
    }

    private suspend fun fetchBearerToken(challenge: BearerChallenge): String? {
        val queryParts = buildList {
            if (!challenge.service.isNullOrBlank()) {
                add("service=${challenge.service.encodeURLQueryComponent()}")
            }
            if (!challenge.scope.isNullOrBlank()) {
                add("scope=${challenge.scope.encodeURLQueryComponent()}")
            }
        }
        val tokenUrl = if (queryParts.isEmpty()) {
            challenge.realm
        } else {
            val sep = if (challenge.realm.contains('?')) "&" else "?"
            "${challenge.realm}$sep${queryParts.joinToString("&")}"
        }
        val resp = httpClient.get(tokenUrl)
        if (!resp.status.isSuccess()) return null
        val obj = runCatching {
            DsmJson.decodeFromString(JsonElement.serializer(), resp.bodyAsText()) as? JsonObject
        }.getOrNull() ?: return null
        return (obj["token"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: (obj["access_token"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    internal companion object {
        private const val MANIFEST_ACCEPT_HEADER =
            "application/vnd.oci.image.index.v1+json, " +
                "application/vnd.docker.distribution.manifest.list.v2+json, " +
                "application/vnd.oci.image.manifest.v1+json, " +
                "application/vnd.docker.distribution.manifest.v2+json"

        private val AUTH_PARAM_REGEX = Regex("""([a-zA-Z0-9_-]+)=("([^"]*)"|([^,\s]*))""")

        internal fun parseWwwAuthenticate(header: String): BearerChallenge? {
            val bearerIdx = header.indexOf("Bearer ", ignoreCase = true)
            if (bearerIdx < 0) return null
            val paramsPart = header.substring(bearerIdx + 7).trim()
            val params = LinkedHashMap<String, String>()
            AUTH_PARAM_REGEX.findAll(paramsPart).forEach { m ->
                val key = m.groupValues[1].lowercase()
                val value = m.groupValues[3].ifEmpty { m.groupValues[4] }
                params[key] = value
            }
            val realm = params["realm"]?.takeIf { it.isNotBlank() } ?: return null
            return BearerChallenge(
                realm = realm,
                service = params["service"]?.takeIf { it.isNotBlank() },
                scope = params["scope"]?.takeIf { it.isNotBlank() },
            )
        }

        internal fun normalizeArch(raw: String): String {
            val lower = raw.lowercase()
            return when {
                lower.contains("arm64") || lower.contains("aarch64") -> "arm64"
                lower.contains("armv7") || lower.contains("armhf") -> "arm"
                else -> "amd64"
            }
        }

        private fun isLocalRegistry(registry: String): Boolean {
            val host = registry.substringBefore(':').lowercase()
            return host == "localhost" || host == "127.0.0.1"
        }
    }
}
