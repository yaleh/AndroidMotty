package com.example.androidmotty.data.api

import org.junit.Assert.assertEquals
import org.junit.Test

class MottyApiParserTest {
    @Test
    fun `parse project fixture from live server`() {
        val fixture = javaClass.classLoader!!
            .getResource("fixtures/projects.json")!!
            .readText()

        val projects = MottyApiParser.parseProjects(fixture)

        assertEquals(1, projects.size)
        assertEquals("webesp", projects.single().id)
        assertEquals("bl616", projects.single().chip)
        assertEquals(3, projects.single().firmware.size)
        assertEquals("webesp_bl616.bin", projects.single().firmware.last().file)
    }
}
