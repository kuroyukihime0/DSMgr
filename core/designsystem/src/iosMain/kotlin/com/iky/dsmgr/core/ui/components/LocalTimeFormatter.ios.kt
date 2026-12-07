package com.iky.dsmgr.core.ui.components

import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSLock
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone

private val formatterLock = NSLock()
private val sharedFormatter = NSDateFormatter().apply {
    dateFormat = "yyyy-MM-dd HH:mm:ss"
    locale = NSLocale(localeIdentifier = "en_US_POSIX")
}

actual fun formatLocalEpochSeconds(epochSec: Long): String {
    if (epochSec <= 0L) return ""
    formatterLock.lock()
    return try {
        sharedFormatter.timeZone = NSTimeZone.localTimeZone
        sharedFormatter.stringFromDate(NSDate.dateWithTimeIntervalSince1970(epochSec.toDouble()))
    } finally {
        formatterLock.unlock()
    }
}
