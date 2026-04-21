package com.example.androidmotty.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        assertTrue(projects.single().packageInfo.available)
        assertEquals("webesp-firmware.zip", projects.single().packageInfo.filename)
        assertEquals("", projects.single().packageInfo.reason)
    }

    @Test
    fun `parse fallback project with nullable firmware addresses and unavailable package`() {
        val response = """
            [
              {
                "id": "fallback-demo",
                "name": "fallback-demo",
                "chip": "unknown",
                "erase": "segment",
                "baud_rate": 2000000,
                "package": {
                  "available": false,
                  "filename": "fallback-demo-firmware.zip",
                  "reason": "firmware.json missing"
                },
                "firmware": [
                  {
                    "name": "Application",
                    "file": "fallback.bin",
                    "addr": null
                  }
                ]
              }
            ]
        """.trimIndent()

        val project = MottyApiParser.parseProjects(response).single()

        assertEquals("unknown", project.chip)
        assertFalse(project.packageInfo.available)
        assertEquals("fallback-demo-firmware.zip", project.packageInfo.filename)
        assertEquals("firmware.json missing", project.packageInfo.reason)
        assertEquals(null, project.firmware.single().addr)
    }
}
