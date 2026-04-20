package com.example.androidmotty.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskShellSpecTest {
    @Test
    fun `task shell uses fixed dark palette without dynamic colors`() {
        assertTrue(TaskShellSpec.useDarkTheme)
        assertFalse(TaskShellSpec.allowDynamicColor)
        assertEquals("390x844", TaskShellSpec.reviewViewport)
    }

    @Test
    fun `task shell preview includes every canonical mobile screen`() {
        assertEquals(
            listOf("monitor", "tunnel", "flash", "settings"),
            TaskShellSpec.previewScreens
        )
    }
}
