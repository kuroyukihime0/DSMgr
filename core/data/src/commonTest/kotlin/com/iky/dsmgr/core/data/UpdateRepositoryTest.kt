package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.model.AppPlatform
import com.iky.dsmgr.core.model.SemVer
import com.iky.dsmgr.core.model.UpdateCheckResult
import com.iky.dsmgr.core.security.KeyValueStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateRepositoryTest {

    private class InMemoryStore : KeyValueStore {
        private val map = mutableMapOf<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putString(key: String, value: String) {
            map[key] = value
        }
        override fun remove(key: String) {
            map.remove(key)
        }
    }

    @Test
    fun semVerParsesAndComparesCorrectly() {
        val v033 = assertNotNull(SemVer.parse("v0.3.3"))
        val v0310 = assertNotNull(SemVer.parse("0.3.10"))
        val v040Beta = assertNotNull(SemVer.parse("v0.4.0-beta.1"))
        val v040 = assertNotNull(SemVer.parse("v0.4.0"))

        assertTrue(v0310 > v033)
        assertTrue(v040 > v040Beta)
        assertTrue(v040Beta > v0310)
        assertNull(SemVer.parse("invalid"))
    }

    @Test
    fun checksUpdateMatchesPlatformAssetAndRespectsIgnoreAndThrottle() = runTest {
        val prefs = DefaultPreferencesRepository(InMemoryStore())
        var nowMs = 1_000_000_000L
        var requestCount = 0

        val releaseJson = """
            {
              "tag_name": "v0.4.0",
              "name": "v0.4.0",
              "body": "### What's New\n- App updater",
              "html_url": "https://github.com/kuroyukihime0/DSMgr/releases/tag/v0.4.0",
              "draft": false,
              "assets": [
                {"name": "composeApp-release.apk", "browser_download_url": "https://example.com/dsmgr.apk", "size": 12345},
                {"name": "DSMgr-1.4.0.dmg", "browser_download_url": "https://example.com/dsmgr.dmg", "size": 54321},
                {"name": "DSMgr-unsigned.ipa", "browser_download_url": "https://example.com/dsmgr.ipa", "size": 22222}
              ]
            }
        """.trimIndent()

        val repo = DefaultUpdateRepository(
            preferencesRepository = prefs,
            httpClientFactory = {
                HttpClient(
                    MockEngine {
                        requestCount++
                        respond(
                            releaseJson,
                            HttpStatusCode.OK,
                            headersOf(
                                HttpHeaders.ContentType to listOf("application/json"),
                                HttpHeaders.ETag to listOf("\"etag-040\""),
                            ),
                        )
                    },
                )
            },
            platformProvider = { AppPlatform.ANDROID },
            versionProvider = { "0.3.3" },
            clockProvider = { nowMs },
        )

        // 1. Auto check finds v0.4.0 and picks APK asset
        val first = assertIs<UpdateCheckResult.UpdateAvailable>(repo.checkForUpdates(manual = false))
        assertEquals("v0.4.0", first.info.versionTag)
        assertEquals("composeApp-release.apk", first.info.assetName)
        assertEquals("https://example.com/dsmgr.apk", first.info.downloadUrl)
        assertEquals(1, requestCount)

        // 2. Auto check within 24h is throttled (no network call)
        val throttled = assertIs<UpdateCheckResult.UpToDate>(repo.checkForUpdates(manual = false))
        assertEquals("0.3.3", throttled.currentVersion)
        assertEquals(1, requestCount)

        // 3. Ignore v0.4.0 -> after 25h auto check stays silent, manual check still surfaces update
        repo.ignoreVersion("v0.4.0")
        assertNull(repo.availableUpdate.value)
        nowMs += 25L * 60L * 60L * 1000L
        assertIs<UpdateCheckResult.UpToDate>(repo.checkForUpdates(manual = false))
        assertNull(repo.availableUpdate.value)

        val manual = assertIs<UpdateCheckResult.UpdateAvailable>(repo.checkForUpdates(manual = true))
        assertEquals("v0.4.0", manual.info.versionTag)
        assertEquals("v0.4.0", repo.availableUpdate.value?.versionTag)
    }
}
