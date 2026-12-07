package com.iky.dsmgr.core.ui.components

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val threadLocalFormatter = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
}

actual fun formatLocalEpochSeconds(epochSec: Long): String {
    if (epochSec <= 0L) return ""
    return runCatching {
        val formatter = threadLocalFormatter.get() ?: SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        formatter.timeZone = TimeZone.getDefault()
        formatter.format(Date(epochSec * 1000L))
    }.getOrDefault("")
}
