package com.iky.dsmgr.core.ui.components

/**
 * Formats a Unix epoch timestamp (in seconds) in the device's local timezone as `yyyy-MM-dd HH:mm:ss`.
 */
expect fun formatLocalEpochSeconds(epochSec: Long): String

/**
 * Formats a Unix epoch timestamp (in seconds) in the device's local timezone as `yyyy-MM` for timeline grouping.
 */
fun formatLocalYearMonth(epochSec: Long): String {
    if (epochSec <= 0L) return ""
    val formatted = formatLocalEpochSeconds(epochSec)
    return if (formatted.length >= 7) formatted.substring(0, 7) else ""
}
