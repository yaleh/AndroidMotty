package com.example.androidmotty.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AppShellTest {
    @Test
    fun `start destination is config when base url missing`() {
        assertEquals(AppDestination.Config.route, AppShell.startDestination(baseUrl = null))
    }

    @Test
    fun `start destination is projects when base url exists`() {
        assertEquals(
            AppDestination.Projects.route,
            AppShell.startDestination(baseUrl = "http://transformer.jx.lrfz.com:8765")
        )
    }
}
