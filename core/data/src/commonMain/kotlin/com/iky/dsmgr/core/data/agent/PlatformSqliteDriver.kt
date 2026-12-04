package com.iky.dsmgr.core.data.agent

import androidx.sqlite.SQLiteDriver

/**
 * Returns the platform-appropriate SQLiteDriver:
 * - Android: [androidx.sqlite.driver.AndroidSQLiteDriver] (system SQLite, zero bundled .so overhead)
 * - iOS: [androidx.sqlite.driver.NativeSQLiteDriver] (system libsqlite3.dylib, zero bundled C lib overhead)
 * - Desktop JVM: [androidx.sqlite.driver.bundled.BundledSQLiteDriver]
 */
internal expect fun createPlatformSqliteDriver(): SQLiteDriver
