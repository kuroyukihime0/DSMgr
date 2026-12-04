package com.iky.dsmgr.core.data.agent

import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.NativeSQLiteDriver

internal actual fun createPlatformSqliteDriver(): SQLiteDriver = NativeSQLiteDriver()
