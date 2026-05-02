package com.example.androidmotty.app

import com.example.androidmotty.app.debug.ScreenReviewState
import com.example.androidmotty.app.flash.FlashProjectSelection
import com.example.androidmotty.app.shell.AppShell
import com.example.androidmotty.app.flash.LocalFlashPackage
import com.example.androidmotty.app.flash.LocalFlashPackageUiState
import com.example.androidmotty.feature.projects.ProjectPackageSummary
import com.example.androidmotty.feature.projects.ProjectSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class AppShellFlashSelectionTest {
    @Test
    fun `resolveFlashSelection defaults to first remote project in runtime when nothing selected`() {
        val projects = listOf(testProject(id = "webesp"), testProject(id = "demo"))

        val selected = AppShell.resolveFlashSelection(
            currentSelection = null,
            projects = projects,
            reviewState = ScreenReviewState.Runtime
        )

        assertEquals(FlashProjectSelection.Remote("webesp"), selected)
    }

    @Test
    fun `resolveFlashSelection preserves valid remote selection during runtime refresh`() {
        val projects = listOf(testProject(id = "webesp"), testProject(id = "demo"))

        val selected = AppShell.resolveFlashSelection(
            currentSelection = FlashProjectSelection.Remote("demo"),
            projects = projects,
            reviewState = ScreenReviewState.Runtime
        )

        assertEquals(FlashProjectSelection.Remote("demo"), selected)
    }

    @Test
    fun `resolveFlashSelection falls back to first remote project when previous remote selection disappears`() {
        val projects = listOf(testProject(id = "webesp"), testProject(id = "demo"))

        val selected = AppShell.resolveFlashSelection(
            currentSelection = FlashProjectSelection.Remote("missing"),
            projects = projects,
            reviewState = ScreenReviewState.Runtime
        )

        assertEquals(FlashProjectSelection.Remote("webesp"), selected)
    }

    @Test
    fun `resolveFlashSelection honors requested project id over previous remote selection`() {
        val projects = listOf(testProject(id = "webesp"), testProject(id = "demo"))

        val selected = AppShell.resolveFlashSelection(
            currentSelection = FlashProjectSelection.Remote("demo"),
            projects = projects,
            reviewState = ScreenReviewState.Runtime,
            requestedProjectId = "webesp"
        )

        assertEquals(FlashProjectSelection.Remote("webesp"), selected)
    }

    @Test
    fun `resolveFlashSelection waits for requested project id rather than falling back`() {
        val projects = listOf(testProject(id = "webesp"), testProject(id = "demo"))

        val selected = AppShell.resolveFlashSelection(
            currentSelection = null,
            projects = projects,
            reviewState = ScreenReviewState.Runtime,
            requestedProjectId = "missing"
        )

        assertEquals(null, selected)
    }

    @Test
    fun `resolveFlashSelection returns null when no projects exist and there is no local selection`() {
        val selected = AppShell.resolveFlashSelection(
            currentSelection = FlashProjectSelection.Remote("webesp"),
            projects = emptyList(),
            reviewState = ScreenReviewState.Runtime
        )

        assertEquals(null, selected)
    }

    @Test
    fun `resolveFlashSelection remains deterministic for prototype review`() {
        val projects = listOf(testProject(id = "webesp"), testProject(id = "demo"))

        val selected = AppShell.resolveFlashSelection(
            currentSelection = FlashProjectSelection.Remote("demo"),
            projects = projects,
            reviewState = ScreenReviewState.Prototype
        )

        assertEquals(FlashProjectSelection.Remote("webesp"), selected)
    }

    @Test
    fun `resolveFlashSelection preserves local selection during runtime refresh`() {
        val projects = listOf(testProject(id = "webesp"), testProject(id = "demo"))
        val local = FlashProjectSelection.Local(
            LocalFlashPackageUiState.Ready(testLocalFlashPackage())
        )

        val selected = AppShell.resolveFlashSelection(
            currentSelection = local,
            projects = projects,
            reviewState = ScreenReviewState.Runtime
        )

        assertEquals(local, selected)
    }

    @Test
    fun `resolveFlashSelection preserves local selection even when no remote projects exist`() {
        val local = FlashProjectSelection.Local(
            LocalFlashPackageUiState.Ready(testLocalFlashPackage())
        )

        val selected = AppShell.resolveFlashSelection(
            currentSelection = local,
            projects = emptyList(),
            reviewState = ScreenReviewState.Runtime
        )

        assertEquals(local, selected)
    }
}

private fun testProject(id: String): ProjectSummary {
    return ProjectSummary(
        id = id,
        name = id,
        chip = "bl616",
        erase = "segment",
        baudRate = 2_000_000,
        packageInfo = ProjectPackageSummary(
            available = true,
            filename = "$id-firmware.zip",
            reason = ""
        ),
        isFlashReady = true,
        firmware = emptyList(),
        firmwareCount = 0
    )
}

private fun testLocalFlashPackage(): LocalFlashPackage {
    return LocalFlashPackage(
        packageName = "webesp-firmware.zip",
        projectName = "webesp",
        chip = "bl616",
        erase = "segment",
        baudRate = 2_000_000,
        firmware = emptyList(),
        assets = com.example.androidmotty.data.api.DownloadedFirmwareAssets(
            projectId = "webesp",
            chip = "bl616",
            segments = emptyList(),
            flashPara = byteArrayOf(0x11)
        )
    )
}
