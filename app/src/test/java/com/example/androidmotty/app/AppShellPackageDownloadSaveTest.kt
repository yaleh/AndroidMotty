package com.example.androidmotty.app

import com.example.androidmotty.app.shell.AppShell
import com.example.androidmotty.feature.projects.ProjectPackageSummary
import com.example.androidmotty.feature.projects.ProjectSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppShellPackageDownloadSaveTest {
    @Test
    fun `createPackageDownloadRequest returns filename for selected remote project`() {
        val request = AppShell.createPackageDownloadRequest(testRemoteProject())

        requireNotNull(request)
        assertEquals("webesp", request.project.id)
        assertEquals("webesp-firmware.zip", request.suggestedFilename)
    }

    @Test
    fun `resolvePackageDownloadDocumentSelection treats cancellation as no-op`() {
        val resolved = AppShell.resolvePackageDownloadDocumentSelection(
            request = AppShell.PackageDownloadRequest(
                project = testRemoteProject(),
                suggestedFilename = "webesp-firmware.zip"
            ),
            destinationUri = null
        )

        assertTrue(resolved is AppShell.PackageDocumentSelection.Cancelled)
    }

    @Test
    fun `package download success message uses saved display name instead of private path`() {
        val state = AppShell.packageDownloadSuccessState(savedDisplayName = "webesp-firmware.zip")

        assertEquals("Saved package as webesp-firmware.zip", state.statusMessage)
        assertNull(state.errorMessage)
        assertEquals(false, state.isDownloading)
    }

    @Test
    fun `package download cancelled state stays empty`() {
        val state = AppShell.packageDownloadCancelledState()

        assertNull(state.statusMessage)
        assertNull(state.errorMessage)
        assertEquals(false, state.isDownloading)
    }
}

private fun testRemoteProject(): ProjectSummary {
    return ProjectSummary(
        id = "webesp",
        name = "webesp",
        chip = "bl616",
        erase = "segment",
        baudRate = 2_000_000,
        packageInfo = ProjectPackageSummary(
            available = true,
            filename = "webesp-firmware.zip",
            reason = ""
        ),
        isFlashReady = true,
        firmware = emptyList(),
        firmwareCount = 0
    )
}
