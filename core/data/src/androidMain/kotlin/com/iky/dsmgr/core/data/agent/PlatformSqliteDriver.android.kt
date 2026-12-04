package com.iky.dsmgr.core.data.agent

import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.AndroidSQLiteDriver

internal actual fun createPlatformSqliteDriver(): SQLiteDriver = AndroidSQLiteDriver()
