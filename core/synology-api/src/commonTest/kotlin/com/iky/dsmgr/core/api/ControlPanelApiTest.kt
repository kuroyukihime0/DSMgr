package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.DsmUserInfo
import com.iky.dsmgr.core.model.ScheduledTask
import com.iky.dsmgr.core.model.SharedFolderInfo
import com.iky.dsmgr.core.model.SshSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ControlPanelApiTest {

    private val registry = ApiRegistry(
        mapOf(
            "SYNO.Core.TaskScheduler" to ApiDescriptor("SYNO.Core.TaskScheduler", "entry.cgi", 1, 4),
            "SYNO.Core.Share" to ApiDescriptor("SYNO.Core.Share", "entry.cgi", 1, 1),
            "SYNO.Core.User" to ApiDescriptor("SYNO.Core.User", "entry.cgi", 1, 1),
            "SYNO.Core.Terminal" to ApiDescriptor("SYNO.Core.Terminal", "entry.cgi", 1, 3),
        ),
    )

    @Test
    fun queriesTasksSharesUsersAndSshSettings() = runTest {
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            when (form["api"]) {
                "SYNO.Core.TaskScheduler" -> when (form["method"]) {
                    "list" -> respond(
                        """{"success":true,"data":{"tasks":[{"id":7,"name":"Daily Backup","owner":"root","type":"script","enable":true,"next_trigger_time":"2026-12-04 03:00"}]}}""",
                        HttpStatusCode.OK,
                        headers,
                    )
                    else -> respond("""{"success":true,"data":{}}""", HttpStatusCode.OK, headers)
                }

                "SYNO.Core.Share" -> respond(
                    """{"success":true,"data":{"shares":[{"name":"homes","vol_path":"/volume1","desc":"User homes","additional":{"enable_recycle_bin":true,"encryption":1}}]}}""",
                    HttpStatusCode.OK,
                    headers,
                )

                "SYNO.Core.User" -> respond(
                    """{"success":true,"data":{"users":[{"name":"admin","description":"System default","email":"admin@nas.local","expired":"normal"}]}}""",
                    HttpStatusCode.OK,
                    headers,
                )

                "SYNO.Core.Terminal" -> when (form["method"]) {
                    "get" -> respond("""{"success":true,"data":{"enable_ssh":true,"ssh_port":2222}}""", HttpStatusCode.OK, headers)
                    else -> {
                        assertEquals("false", form["enable_telnet"])
                        respond("""{"success":true,"data":{}}""", HttpStatusCode.OK, headers)
                    }
                }

                else -> respond("""{"success":false,"error":{"code":102}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = ControlPanelApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        val tasks = assertIs<DsmResult.Success<List<ScheduledTask>>>(api.listTasks()).data
        assertEquals(1, tasks.size)
        assertEquals("Daily Backup", tasks.first().name)
        assertIs<DsmResult.Success<Unit>>(api.runTask(7))
        assertIs<DsmResult.Success<Unit>>(api.setTaskEnabled(7, false))

        val shares = assertIs<DsmResult.Success<List<SharedFolderInfo>>>(api.listSharedFolders()).data
        assertEquals("homes", shares.first().name)
        assertTrue(shares.first().enableRecycleBin)
        assertTrue(shares.first().isEncrypted)

        val users = assertIs<DsmResult.Success<List<DsmUserInfo>>>(api.listUsers()).data
        assertEquals("admin", users.first().name)

        val ssh = assertIs<DsmResult.Success<SshSettings>>(api.getSshSettings()).data
        assertTrue(ssh.enabled)
        assertEquals(2222, ssh.port)
        assertIs<DsmResult.Success<Unit>>(api.setSshSettings(false, 22))
    }

    @Test
    fun taskSchedulerFallsBackFromV4ToV2OnError104() = runTest {
        val triedVersions = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val ver = form["version"].orEmpty()
            triedVersions.add(ver)
            if (ver == "4") {
                respond("""{"success":false,"error":{"code":104}}""", HttpStatusCode.OK, headers)
            } else {
                respond(
                    """{"success":true,"data":{"tasks":[{"id":9,"name":"SMART Test","owner":"root","type":"script","enable":true,"next_trigger_time":"2026-12-05 00:00"}]}}""",
                    HttpStatusCode.OK,
                    headers,
                )
            }
        }

        val api = ControlPanelApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))
        val tasks = assertIs<DsmResult.Success<List<ScheduledTask>>>(api.listTasks()).data
        assertEquals(1, tasks.size)
        assertEquals("SMART Test", tasks.first().name)
        assertEquals(listOf("4", "2"), triedVersions)
    }

    @Test
    fun parsesTaskAppNameAndActionWithFallbacks() = runTest {
        val longScript = "echo " + "a".repeat(90)
        val engine = MockEngine { _ ->
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            respond(
                """{"success":true,"data":{"tasks":[
                    {"id":1,"name":"备份docker","owner":"root","type":"weekly","enable":true,"next_trigger_time":"2026-12-09 07:00","app_name":"Hyper Backup","action":"将数据备份到本地卷","extra":[]},
                    {"id":2,"name":"备份docker","owner":"root","type":"weekly","enable":true,"next_trigger_time":"2026-12-13 05:00","app":"SYNO.SDS.Backup.Application","action":"备份完整性检查","extra":""},
                    {"id":3,"name":"清理脚本","owner":"root","type":"script","enable":true,"next_trigger_time":"2026-12-10 02:00","app":"SYNO.SDS.TaskScheduler.Application","extra":{"script":"#!/bin/bash\n$longScript"}},
                    {"id":4,"name":"空字段任务","owner":"root","type":"recycle","enable":false,"next_trigger_time":"","app_name":null,"action":null,"app":"SYNO.SDS.CustomTool.Application","extra":{"operation":"Clean recycle bin"}}
                ]}}""",
                HttpStatusCode.OK,
                headers,
            )
        }

        val api = ControlPanelApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))
        val tasks = assertIs<DsmResult.Success<List<ScheduledTask>>>(api.listTasks()).data
        assertEquals(4, tasks.size)
        assertEquals("Hyper Backup", tasks[0].appName)
        assertEquals("将数据备份到本地卷", tasks[0].action)
        assertEquals("Hyper Backup", tasks[1].appName)
        assertEquals("备份完整性检查", tasks[1].action)
        assertEquals("Task Scheduler", tasks[2].appName)
        assertEquals(81, tasks[2].action.length)
        assertTrue(tasks[2].action.endsWith("…"))
        assertEquals("Custom Tool", tasks[3].appName)
        assertEquals("Clean recycle bin", tasks[3].action)
    }
}
