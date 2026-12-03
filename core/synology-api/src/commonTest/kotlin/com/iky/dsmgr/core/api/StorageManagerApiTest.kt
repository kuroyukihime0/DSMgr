package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.StorageOverviewSnapshot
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

class StorageManagerApiTest {

    private val registry = ApiRegistry(
        mapOf(
            "SYNO.Storage.CGI.Storage" to ApiDescriptor("SYNO.Storage.CGI.Storage", "entry.cgi", 1, 1),
        ),
    )

    @Test
    fun parsesDisksPoolsAndVolumes() = runTest {
        val engine = MockEngine {
            respond(
                """
                {
                  "success": true,
                  "data": {
                    "volumes": [
                      {"id": "volume_1", "status": "normal", "fs_type": "btrfs", "size": {"total": "8000000000000", "used": "3200000000000"}}
                    ],
                    "storagePools": [
                      {"id": "reuse_1", "status": "normal", "raidType": "shr_1"}
                    ],
                    "disks": [
                      {
                        "id": "sata1",
                        "name": "Drive 1",
                        "vendor": "Seagate",
                        "model": "ST8000VN004",
                        "serial": "WSD12345",
                        "diskType": "SATA",
                        "size_total": "8001563222016",
                        "temp": 36,
                        "status": "normal",
                        "smart_status": "normal"
                      }
                    ]
                  }
                }
                """.trimIndent(),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val api = StorageManagerApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))
        val overview = assertIs<DsmResult.Success<StorageOverviewSnapshot>>(api.loadOverview()).data

        assertEquals(1, overview.volumes.size)
        assertEquals(1, overview.pools.size)
        assertEquals(1, overview.disks.size)
        val disk = overview.disks.first()
        assertEquals("Drive 1", disk.name)
        assertEquals("ST8000VN004", disk.model)
        assertEquals(36, disk.temperature)
        assertEquals("normal", disk.smartStatus)
    }
}
