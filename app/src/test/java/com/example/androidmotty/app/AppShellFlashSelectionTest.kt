package com.example.androidmotty.app

import com.example.androidmotty.feature.projects.ProjectPackageSummary
import com.example.androidmotty.feature.projects.ProjectSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class AppShellFlashSelectionTest {
    @Test
    fun `resolveFlashSelectedProjectId defaults to first project in runtime when nothing selected`() {
        val projects = listOf(testProject(id = "webesp"), testProject(id = "demo"))

        val selected = AppShell.resolveFlashSelectedProjectId(
            currentSelectedProjectId = null,
            projects = projects,
            reviewState = ScreenReviewState.Runtime
        )

        assertEquals("webesp", selected)
    }

    @Test
    fun `resolveFlashSelectedProjectId preserves valid selection during runtime refresh`() {
        val projects = listOf(testProject(id = "webesp"), testProject(id = "demo"))

        val selected = AppShell.resolveFlashSelectedProjectId(
            currentSelectedProjectId = "demo",
            projects = projects,
            reviewState = ScreenReviewState.Runtime
        )

        assertEquals("demo", selected)
    }

    @Test
    fun `resolveFlashSelectedProjectId falls back to first project when previous selection disappears`() {
        val projects = listOf(testProject(id = "webesp"), testProject(id = "demo"))

        val selected = AppShell.resolveFlashSelectedProjectId(
            currentSelectedProjectId = "missing",
            projects = projects,
            reviewState = ScreenReviewState.Runtime
        )

        assertEquals("webesp", selected)
    }

    @Test
    fun `resolveFlashSelectedProjectId returns null when no projects exist`() {
        val selected = AppShell.resolveFlashSelectedProjectId(
            currentSelectedProjectId = "webesp",
            projects = emptyList(),
            reviewState = ScreenReviewState.Runtime
        )

        assertEquals(null, selected)
    }

    @Test
    fun `resolveFlashSelectedProjectId remains deterministic for prototype review`() {
        val projects = listOf(testProject(id = "webesp"), testProject(id = "demo"))

        val selected = AppShell.resolveFlashSelectedProjectId(
            currentSelectedProjectId = "demo",
            projects = projects,
            reviewState = ScreenReviewState.Prototype
        )

        assertEquals("webesp", selected)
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
