package com.iky.dsmgr.core.ui.components

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val LOCAL_EPOCH_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

actual fun formatLocalEpochSeconds(epochSec: Long): String {
    if (epochSec <= 0L) return ""
    return runCatching {
        Instant.ofEpochSecond(epochSec)
            .atZone(ZoneId.systemDefault())
            .format(LOCAL_EPOCH_FORMATTER)
    }.getOrDefault("")
}
