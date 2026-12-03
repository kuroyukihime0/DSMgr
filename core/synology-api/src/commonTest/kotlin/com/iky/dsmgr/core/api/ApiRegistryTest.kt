package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiRegistryTest {

    @Test
    fun resolvesDsm73And74NegotiatedVersions() {
        val registry = ApiRegistry(
            mapOf(
                "SYNO.API.Auth" to ApiDescriptor(
                    name = "SYNO.API.Auth",
                    path = "entry.cgi",
                    minVersion = 1,
                    maxVersion = 7,
                ),
                "SYNO.Entry.Request" to ApiDescriptor(
                    name = "SYNO.Entry.Request",
                    path = "entry.cgi",
                    minVersion = 1,
                    maxVersion = 3,
                ),
                "SYNO.Docker.Container" to ApiDescriptor(
                    name = "SYNO.Docker.Container",
                    path = "entry.cgi",
                    minVersion = 1,
                    maxVersion = 1,
                ),
                "SYNO.Docker.Project" to ApiDescriptor(
                    name = "SYNO.Docker.Project",
                    path = "entry.cgi",
                    minVersion = 1,
                    maxVersion = 1,
                ),
                "SYNO.FileStation.List" to ApiDescriptor(
                    name = "SYNO.FileStation.List",
                    path = "entry.cgi",
                    minVersion = 1,
                    maxVersion = 2,
                ),
            ),
        )

        val auth = registry.resolve(CoreApiSpecs.Auth)
        assertNotNull(auth)
        assertEquals("entry.cgi", auth.path)
        assertEquals(7, auth.version)

        // Server supports v3 while client supports up to v2 -> negotiates v2 safely
        val entry = registry.resolve(CoreApiSpecs.EntryRequest)
        assertNotNull(entry)
        assertEquals(2, entry.version)

        val caps = registry.detectCapabilities()
        assertTrue(caps.hasFileStation)
        assertTrue(caps.hasContainerManager)
        assertTrue(caps.hasContainerProjects)
        assertFalse(caps.hasVirtualMachineManager)
    }

    @Test
    fun rejectsIncompatibleApiVersion() {
        val legacyRegistry = ApiRegistry(
            mapOf(
                "SYNO.API.Auth" to ApiDescriptor(
                    name = "SYNO.API.Auth",
                    path = "auth.cgi",
                    minVersion = 1,
                    maxVersion = 4,
                ),
            ),
        )

        assertNull(legacyRegistry.resolve(CoreApiSpecs.Auth))
    }
}
