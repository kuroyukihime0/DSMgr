package com.iky.dsmgr.core.ui.components

/**
 * Formats a Unix epoch timestamp (in seconds) in the device's local timezone as `yyyy-MM-dd HH:mm:ss`.
 */
expect fun formatLocalEpochSeconds(epochSec: Long): String
