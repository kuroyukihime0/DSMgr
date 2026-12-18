package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.ImageUpdateState
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OciRegistryClientTest {

    @Test
    fun parsesImageRefsAndClassifiesFloatingTags() {
        val hubOfficial = DockerImageRefUtils.parse("nginx", "latest")!!
        assertEquals("registry-1.docker.io", hubOfficial.registry)
        assertEquals("library/nginx", hubOfficial.repositoryPath)
        assertEquals("latest", hubOfficial.tag)

        val ghcr = DockerImageRefUtils.parse("ghcr.io/iky002/ambra", "latest")!!
        assertEquals("ghcr.io", ghcr.registry)
        assertEquals("iky002/ambra", ghcr.repositoryPath)
        assertEquals("latest", ghcr.tag)

        assertTrue(DockerImageRefUtils.sameImageRef("nginx", "docker.io/library/nginx:latest"))
        assertTrue(DockerImageRefUtils.sameImageRef("ghcr.io/iky002/ambra:latest", "ghcr.io/iky002/ambra"))
        assertFalse(DockerImageRefUtils.sameImageRef("ghcr.io/iky002/ambra:latest", "ghcr.io/iky002/ambra:beta"))

        // Floating tags
        assertTrue(DockerImageRefUtils.isFloatingTag("latest"))
        assertTrue(DockerImageRefUtils.isFloatingTag("stable"))
        assertTrue(DockerImageRefUtils.isFloatingTag("main"))
        assertTrue(DockerImageRefUtils.isFloatingTag("v1"))
        assertTrue(DockerImageRefUtils.isFloatingTag("18-alpine"))
        assertTrue(DockerImageRefUtils.isFloatingTag("3.12-slim"))

        // Pinned tags
        assertFalse(DockerImageRefUtils.isFloatingTag("1.2.3"))
        assertFalse(DockerImageRefUtils.isFloatingTag("v2.4.1-alpine"))
        assertFalse(DockerImageRefUtils.isFloatingTag("2026-12-01"))
        assertFalse(DockerImageRefUtils.isFloatingTag("abcdef123456"))
        assertFalse(DockerImageRefUtils.isFloatingTag("<none>"))

        val yaml = """
            services:
              web:
                image: ghcr.io/iky002/ambra:latest
              db:
                image: "postgres:16-alpine" # comment
        """.trimIndent()
        assertEquals(
            listOf("ghcr.io/iky002/ambra:latest", "postgres:16-alpine"),
            DockerImageRefUtils.extractComposeImages(yaml),
        )
    }

    @Test
    fun detectsGhcrMultiArchUpdateViaBearerTokenAndConfigDigest() = runTest {
        val localOldId = "sha256:ef06f16740b9ecc9c868f1f4fc8723b22ab76c20c9b64f7c52adfeeef53ddf26"
        val remoteNewConfig = "sha256:9999999999999999999999999999999999999999999999999999999999999999"
        val amd64ChildDigest = "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val arm64ChildDigest = "sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"

        val mockEngine = MockEngine { request ->
            val url = request.url.toString()
            when {
                url == "https://ghcr.io/v2/iky002/ambra/manifests/latest" && request.headers[HttpHeaders.Authorization] == null -> {
                    respond(
                        content = "{}",
                        status = HttpStatusCode.Unauthorized,
                        headers = headersOf(
                            HttpHeaders.WWWAuthenticate,
                            """Bearer realm="https://ghcr.io/token",service="ghcr.io",scope="repository:iky002/ambra:pull"""",
                        ),
                    )
                }
                url.startsWith("https://ghcr.io/token") -> {
                    respond(
                        content = """{"token":"anon_tok_123"}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
                url == "https://ghcr.io/v2/iky002/ambra/manifests/latest" && request.headers[HttpHeaders.Authorization] == "Bearer anon_tok_123" -> {
                    respond(
                        content = """
                            {
                              "schemaVersion": 2,
                              "manifests": [
                                {"digest": "$amd64ChildDigest", "platform": {"os": "linux", "architecture": "amd64"}},
                                {"digest": "$arm64ChildDigest", "platform": {"os": "linux", "architecture": "arm64"}},
                                {"digest": "sha256:cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc", "platform": {"os": "unknown", "architecture": "unknown"}}
                              ]
                            }
                        """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = headersOf(
                            HttpHeaders.ContentType to listOf("application/vnd.oci.image.index.v1+json"),
                            "Docker-Content-Digest" to listOf("sha256:dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd"),
                        ),
                    )
                }
                url == "https://ghcr.io/v2/iky002/ambra/manifests/$amd64ChildDigest" -> {
                    respond(
                        content = """{"schemaVersion":2,"config":{"digest":"$remoteNewConfig"}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/vnd.oci.image.manifest.v1+json"),
                    )
                }
                url == "https://ghcr.io/v2/iky002/ambra/manifests/$arm64ChildDigest" -> {
                    respond(
                        content = """{"schemaVersion":2,"config":{"digest":"sha256:eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee"}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/vnd.oci.image.manifest.v1+json"),
                    )
                }
                else -> respond("not found", HttpStatusCode.NotFound)
            }
        }

        val client = OciRegistryClient(HttpClient(mockEngine))
        val img = DockerImage(
            id = localOldId,
            repository = "ghcr.io/iky002/ambra",
            tags = listOf("latest"),
            digest = "",
            remoteDigest = "",
            dsmUpgradable = false,
        )

        val update = client.checkImageUpdate(img, "latest", preferredArch = "amd64")
        assertEquals(ImageUpdateState.UPDATE_AVAILABLE, update.state)
        assertEquals("oci", update.source)

        // When local image.id matches remote config.digest -> UP_TO_DATE
        val upToDateImg = img.copy(id = remoteNewConfig)
        val upToDate = client.checkImageUpdate(upToDateImg, "latest", preferredArch = "amd64")
        assertEquals(ImageUpdateState.UP_TO_DATE, upToDate.state)
    }

    @Test
    fun respectsPinnedTagSkipAndDsmNativeUpgradableFastPath() = runTest {
        val mockEngine = MockEngine { error("Should not hit remote network") }
        val client = OciRegistryClient(HttpClient(mockEngine))

        val pinnedImg = DockerImage(
            id = "sha256:1111",
            repository = "nginx",
            tags = listOf("1.27.3"),
        )
        val skipped = client.checkImageUpdate(pinnedImg, "1.27.3", includePinned = false)
        assertEquals(ImageUpdateState.SKIPPED_PINNED, skipped.state)

        val dsmFlagged = DockerImage(
            id = "sha256:2222",
            repository = "nginx",
            tags = listOf("latest"),
            dsmUpgradable = true,
            remoteDigest = "sha256:3333",
        )
        val fast = client.checkImageUpdate(dsmFlagged, "latest")
        assertEquals(ImageUpdateState.UPDATE_AVAILABLE, fast.state)
        assertEquals("dsm", fast.source)
    }

    @Test
    fun handlesDigestPinnedPortRegistryAndInvalidLocalIdSafely() = runTest {
        // Digest-pinned reference must NOT match :latest
        val digestRef = DockerImageRefUtils.parse("nginx@sha256:abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789")!!
        assertTrue(digestRef.isDigestPinned)
        assertFalse(DockerImageRefUtils.sameImageRef("nginx@sha256:abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789", "nginx:latest"))

        // Port-bearing registry without tag must preserve host:port/path
        val privateRef = DockerImageRefUtils.parse("registry.local:5000/team/app")!!
        assertEquals("registry.local:5000", privateRef.registry)
        assertEquals("team/app", privateRef.repositoryPath)
        assertEquals("registry.local:5000/team/app", privateRef.rawRepositoryWithoutTag)
        assertEquals("latest", privateRef.tag)

        // Compose container_name and service name extraction (including first-service comments, anchors, quotes, empty map)
        val yaml = """
            services: # top-level comment
              web: # inline comment on first service must still lock serviceIndent=2
                image: ghcr.io/iky002/ambra:latest
                container_name: my-ambra-web
                ports:
                  - "8080:8080"
              api: &api_anchor
                image: ghcr.io/iky002/ambra:latest
              "db":
                image: postgres:16-alpine
              'cache':
                image: redis:7-alpine
              worker-bg: {}
            volumes:
              data: {}
        """.trimIndent()
        assertEquals(setOf("my-ambra-web"), DockerImageRefUtils.extractComposeContainerNames(yaml))
        assertEquals(setOf("web", "api", "db", "cache", "worker-bg"), DockerImageRefUtils.extractComposeServiceNames(yaml))

        // Tightened Compose default container naming match (must not false-match unrelated suffix)
        assertTrue(DockerImageRefUtils.matchesComposeDefaultName("myapp-web-1", "myapp", "web"))
        assertTrue(DockerImageRefUtils.matchesComposeDefaultName("myapp_web_2", "myapp", "web"))
        assertTrue(DockerImageRefUtils.matchesComposeDefaultName("myapp-web", "myapp", "web"))
        assertFalse(DockerImageRefUtils.matchesComposeDefaultName("myapp-web-test", "myapp", "web"))
        assertFalse(DockerImageRefUtils.matchesComposeDefaultName("myapp-web-staging-1", "myapp", "web"))

        // Invalid/missing local image id must return CHECK_FAILED, never false UPDATE_AVAILABLE
        val mockEngine = MockEngine { error("Should fail fast before network call") }
        val client = OciRegistryClient(HttpClient(mockEngine))
        val badLocal = DockerImage(id = "nginx:latest", repository = "nginx", tags = listOf("latest"))
        val res = client.checkImageUpdate(badLocal, "latest")
        assertEquals(ImageUpdateState.CHECK_FAILED, res.state)
    }
}
