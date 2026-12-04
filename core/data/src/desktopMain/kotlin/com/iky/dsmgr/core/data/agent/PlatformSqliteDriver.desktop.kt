package com.iky.dsmgr.core.data.agent

import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

internal actual fun createPlatformSqliteDriver(): SQLiteDriver = BundledSQLiteDriver()
