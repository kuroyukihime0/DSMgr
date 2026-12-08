package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.FileSortBy
import com.iky.dsmgr.core.model.SharedLink
import com.iky.dsmgr.core.model.SortDirection
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class HostShellManagerTest {

    private class FakeContainerRepository : ContainerRepository {
        val projects = mutableListOf<DockerProject>()
        val containers = mutableListOf<DockerContainer>()
        var createCount = 0
        var buildCount = 0
        var updateCount = 0
        var pullCount = 0
        var startCount = 0
        var stopCount = 0
        var cleanCount = 0
        var deleteProjectCount = 0
        var failProjectsWith: DsmError? = null
        var failStartContainer = false
        var failStartProject = false

        override suspend fun listContainers(): DsmResult<List<DockerContainer>> =
            DsmResult.Success(containers.toList())

        override suspend fun start(name: String): DsmResult<Unit> {
            startCount++
            if (failStartContainer) return DsmResult.Failure(DsmError.ServerError(-1, "no container"))
            val idx = containers.indexOfFirst { it.name == name }
            if (idx >= 0) containers[idx] = containers[idx].copy(isRunning = true, status = "running")
            return DsmResult.Success(Unit)
        }

        override suspend fun stop(name: String): DsmResult<Unit> {
            stopCount++
            val idx = containers.indexOfFirst { it.name == name }
            if (idx >= 0) containers[idx] = containers[idx].copy(isRunning = false, status = "stopped")
            return DsmResult.Success(Unit)
        }

        override suspend fun restart(name: String): DsmResult<Unit> = DsmResult.Success(Unit)
        override suspend fun forceStop(name: String): DsmResult<Unit> = stop(name)
        override suspend fun deleteContainer(name: String): DsmResult<Unit> {
            containers.removeAll { it.name == name }
            return DsmResult.Success(Unit)
        }

        override suspend fun fetchContainerDetail(name: String): DsmResult<String> = DsmResult.Success("{}")
        override suspend fun fetchLogs(name: String, limit: Int): DsmResult<List<DockerLogEntry>> = DsmResult.Success(emptyList())

        override suspend fun listProjects(): DsmResult<List<DockerProject>> {
            failProjectsWith?.let { return DsmResult.Failure(it) }
            return DsmResult.Success(projects.toList())
        }

        override suspend fun getProject(id: String): DsmResult<DockerProject> {
            val found = projects.firstOrNull { it.id == id }
                ?: return DsmResult.Failure(DsmError.ServerError(-1, "not found"))
            return DsmResult.Success(found)
        }

        override suspend fun createProject(name: String, sharePath: String, content: String): DsmResult<Unit> {
            createCount++
            projects.add(
                DockerProject(
                    id = "proj-$createCount",
                    name = name,
                    path = sharePath,
                    status = "stopped",
                    isRunning = false,
                    content = content,
                ),
            )
            return DsmResult.Success(Unit)
        }

        override suspend fun updateProject(id: String, content: String): DsmResult<Unit> {
            updateCount++
            val idx = projects.indexOfFirst { it.id == id }
            if (idx >= 0) projects[idx] = projects[idx].copy(content = content)
            return DsmResult.Success(Unit)
        }

        override suspend fun startProject(id: String): DsmResult<Unit> {
            if (failStartProject) return DsmResult.Failure(DsmError.ServerError(-1, "not built"))
            val idx = projects.indexOfFirst { it.id == id }
            if (idx >= 0) projects[idx] = projects[idx].copy(isRunning = true, status = "running")
            return start(HostShellSpec.CONTAINER_NAME)
        }

        override suspend fun stopProject(id: String): DsmResult<Unit> {
            val idx = projects.indexOfFirst { it.id == id }
            if (idx >= 0) projects[idx] = projects[idx].copy(isRunning = false, status = "stopped")
            return stop(HostShellSpec.CONTAINER_NAME)
        }

        override suspend fun restartProject(id: String): DsmResult<Unit> = DsmResult.Success(Unit)

        override suspend fun buildProject(id: String): DsmResult<Unit> {
            buildCount++
            val idx = projects.indexOfFirst { it.id == id }
            if (idx >= 0) projects[idx] = projects[idx].copy(isRunning = true, status = "running")
            containers.removeAll { it.name == HostShellSpec.CONTAINER_NAME }
            containers.add(
                DockerContainer(
                    name = HostShellSpec.CONTAINER_NAME,
                    image = HostShellSpec.FULL_IMAGE,
                    status = "running",
                    isRunning = true,
                ),
            )
            return DsmResult.Success(Unit)
        }

        override suspend fun cleanProject(id: String): DsmResult<Unit> {
            cleanCount++
            containers.removeAll { it.name == HostShellSpec.CONTAINER_NAME }
            return DsmResult.Success(Unit)
        }

        override suspend fun deleteProject(id: String): DsmResult<Unit> {
            deleteProjectCount++
            projects.removeAll { it.id == id }
            return DsmResult.Success(Unit)
        }

        override suspend fun listImages(): DsmResult<List<DockerImage>> = DsmResult.Success(emptyList())
        override suspend fun deleteImage(repository: String, tag: String): DsmResult<Unit> = DsmResult.Success(Unit)
        override suspend fun pullImage(repository: String, tag: String): DsmResult<Unit> {
            pullCount++
            return DsmResult.Success(Unit)
        }
    }

    private class FakeFileStationRepository : FileStationRepository {
        val createdFolders = mutableListOf<Pair<String, String>>()
        override suspend fun listDirectory(path: String?, sortBy: FileSortBy, sortDirection: SortDirection): DsmResult<List<FileEntry>> = DsmResult.Success(emptyList())
        override suspend fun createFolder(parentPath: String, name: String): DsmResult<Unit> {
            createdFolders.add(parentPath to name)
            return DsmResult.Success(Unit)
        }
        override suspend fun rename(path: String, newName: String): DsmResult<Unit> = DsmResult.Success(Unit)
        override suspend fun delete(path: String): DsmResult<Unit> = DsmResult.Success(Unit)
        override suspend fun listSharingLinks(): DsmResult<List<SharedLink>> = DsmResult.Success(emptyList())
        override suspend fun createSharingLink(path: String, password: String?): DsmResult<SharedLink> = DsmResult.Failure(DsmError.ServerError(-1, "unused"))
        override suspend fun deleteSharingLink(linkId: String): DsmResult<Unit> = DsmResult.Success(Unit)
        override suspend fun readTextPreview(path: String): DsmResult<String> = DsmResult.Success("")
    }

    @Test
    fun installPreventsDuplicatesAndSupportsLifecycle() = runTest {
        val containers = FakeContainerRepository()
        val files = FakeFileStationRepository()
        val manager = DefaultHostShellManager(containers, files)

        assertEquals(HostShellStatus.NotInstalled, assertIs<DsmResult.Success<HostShellStatus>>(manager.inspectStatus()).data)

        val steps = mutableListOf<HostShellInstallStep>()
        val installed = assertIs<DsmResult.Success<HostShellStatus.Installed>>(
            manager.install("/docker/dsmgr-host-shell") { steps.add(it) },
        ).data
        assertTrue(installed.isRunning)
        assertEquals(HostShellSpec.TEMPLATE_VERSION, installed.installedVersion)
        assertEquals(1, containers.createCount)
        assertEquals(1, containers.buildCount)
        assertEquals(listOf("/docker" to "dsmgr-host-shell"), files.createdFolders)
        assertEquals(
            listOf(
                HostShellInstallStep.PREPARE_DIR,
                HostShellInstallStep.CREATE_PROJECT,
                HostShellInstallStep.BUILD_AND_START,
                HostShellInstallStep.VERIFY_READY,
            ),
            steps,
        )

        // Calling install again must NOT create a duplicate project
        assertIs<DsmResult.Success<HostShellStatus.Installed>>(manager.install("/docker/dsmgr-host-shell"))
        assertEquals(1, containers.createCount)

        // Stop & ensureRunning
        assertIs<DsmResult.Success<Unit>>(manager.stop())
        assertFalse((assertIs<DsmResult.Success<HostShellStatus>>(manager.inspectStatus()).data as HostShellStatus.Installed).isRunning)
        assertTrue(assertIs<DsmResult.Success<HostShellStatus.Installed>>(manager.ensureRunning()).data.isRunning)

        // Uninstall cleans up project & container
        assertIs<DsmResult.Success<Unit>>(manager.uninstall())
        assertEquals(1, containers.cleanCount)
        assertEquals(1, containers.deleteProjectCount)
        assertEquals(HostShellStatus.NotInstalled, assertIs<DsmResult.Success<HostShellStatus>>(manager.inspectStatus()).data)
    }

    @Test
    fun detectsOutdatedImageOrVersionAndUpgrades() = runTest {
        val containers = FakeContainerRepository()
        val files = FakeFileStationRepository()
        containers.projects.add(
            DockerProject(
                id = "old-proj",
                name = HostShellSpec.PROJECT_NAME,
                path = HostShellSpec.DEFAULT_SHARE_PATH,
                status = "running",
                isRunning = true,
                content = """
                    services:
                      host-shell:
                        image: alpine:3.19
                        labels:
                          com.iky.dsmgr.version: "0"
                """.trimIndent(),
            ),
        )
        containers.containers.add(
            DockerContainer(
                name = HostShellSpec.CONTAINER_NAME,
                image = "alpine:3.19",
                status = "running",
                isRunning = true,
            ),
        )
        val manager = DefaultHostShellManager(containers, files)

        val st = assertIs<DsmResult.Success<HostShellStatus>>(manager.inspectStatus()).data as HostShellStatus.Installed
        assertTrue(st.hasUpdate)

        val upgraded = assertIs<DsmResult.Success<HostShellStatus.Installed>>(manager.upgrade()).data
        assertEquals(1, containers.pullCount)
        assertEquals(1, containers.updateCount)
        assertEquals(1, containers.buildCount)
        assertFalse(upgraded.hasUpdate)
        assertEquals(HostShellSpec.FULL_IMAGE, upgraded.image)
    }

    @Test
    fun recoversHalfInstalledProjectViaBuildAndRespectsSessionLeases() = runTest {
        val containers = FakeContainerRepository()
        val files = FakeFileStationRepository()
        // Half-installed: project exists, but container has never been built yet
        containers.projects.add(
            DockerProject(
                id = "half-proj",
                name = HostShellSpec.PROJECT_NAME,
                path = HostShellSpec.DEFAULT_SHARE_PATH,
                status = "stopped",
                isRunning = false,
                content = HostShellSpec.composeYaml(),
            ),
        )
        containers.failStartContainer = true
        containers.failStartProject = true

        val manager = DefaultHostShellManager(containers, files)

        // First lease recovers via buildProject
        val leased1 = assertIs<DsmResult.Success<HostShellStatus.Installed>>(manager.acquireSessionLease()).data
        assertTrue(leased1.isRunning)
        assertEquals(1, containers.buildCount)

        // Second overlapping lease (e.g. AI + interactive terminal)
        assertIs<DsmResult.Success<HostShellStatus.Installed>>(manager.acquireSessionLease())

        // Releasing first lease with autoStop=true must NOT stop while second lease is still active
        val stoppedOnFirst = assertIs<DsmResult.Success<Boolean>>(manager.releaseSessionLease(autoStop = true)).data
        assertFalse(stoppedOnFirst)
        assertEquals(0, containers.stopCount)

        // Releasing final lease with autoStop=true stops cleanly
        val stoppedOnFinal = assertIs<DsmResult.Success<Boolean>>(manager.releaseSessionLease(autoStop = true)).data
        assertTrue(stoppedOnFinal)
        assertEquals(1, containers.stopCount)
    }
}
