package com.iky.dsmgr.core.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ControlPanelNotificationParserTest {

    @Test
    fun parsesSecurityScanPackageOutOfDateJsonParams() {
        val rawMsg = """{"%DATE%":"2026-12-05","%HOSTNAME%":"Hush","%NUMBER%":"2","%OSNAME%":"DSM","%TIME%":"01:12"}"""
        val (title, message) = DsmNotificationParser.format("SecurityScanPackageOutOfDate", rawMsg)
        assertEquals("安全顾问：套件有可用更新", title)
        assertTrue(message.contains("Hush"))
        assertTrue(message.contains("2"))
        assertTrue(message.contains("2026-12-05 01:12"))
        assertFalse(message.contains("%HOSTNAME%"))
        assertFalse(message.contains("{"))
    }

    @Test
    fun parsesSecurityScanAlarmAndStripsInternalFlags() {
        val rawMsg = """{"%DATE%":"2026-12-05","%HOSTNAME%":"Hush","%NUMBER%":"2","%OSNAME%":"DSM","%TIME%":"01:12","DESKTOP_NOTIFY_HTML_ENCODE":"false"}"""
        val (title, message) = DsmNotificationParser.format("SecurityScanAlarm", rawMsg)
        assertEquals("安全顾问：发现安全警告", title)
        assertTrue(message.contains("Hush"))
        assertTrue(message.contains("2"))
        assertFalse(message.contains("DESKTOP_NOTIFY_HTML_ENCODE"))
        assertFalse(message.contains("{"))
    }

    @Test
    fun humanizesUnknownKeyAndFormatsGenericJsonParams() {
        val rawMsg = """{"%HOSTNAME%":"NAS01","%VOLUME%":"volume1","%DATE%":"2026-12-07","%TIME%":"16:00","DESKTOP_NOTIFY_HTML_ENCODE":"false"}"""
        val (title, message) = DsmNotificationParser.format("CustomQuotaWarning", rawMsg)
        assertEquals("Custom Quota Warning", title)
        assertTrue(message.contains("主机: NAS01"))
        assertTrue(message.contains("存储空间: volume1"))
        assertTrue(message.contains("时间: 2026-12-07 16:00"))
        assertFalse(message.contains("DESKTOP_NOTIFY_HTML_ENCODE"))
    }

    @Test
    fun preservesAlreadyHumanReadableNotifications() {
        val (title, message) = DsmNotificationParser.format("存储空间健康报告", "所有硬盘状态正常。")
        assertEquals("存储空间健康报告", title)
        assertEquals("所有硬盘状态正常。", message)

        val (colonTitle, colonMsg) = DsmNotificationParser.format("Backup: Daily Job", "Completed successfully.")
        assertEquals("Backup: Daily Job", colonTitle)
        assertEquals("Completed successfully.", colonMsg)
    }
}
