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
        assertEquals("8d497f0fd95b6d7d14f5d0ee62f8ff0f8d8f0a1f6d9bfe8d7fa7a5c5f9ab1234", projects.single().revision)
        assertEquals(3, projects.single().firmware.size)
        assertEquals("webesp_bl616.bin", projects.single().firmware.last().file)
        assertEquals(65536L, projects.single().firmware.last().sizeBytes)
        assertEquals("2026-04-24T03:04:07Z", projects.single().firmware.last().modifiedAt)
        assertEquals("5feceb66ffc86f38d952786c6d696c79c2dbc239dd4e91b46729d73a27fb57e9", projects.single().firmware.last().sha256)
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
                "revision": "fallback-revision",
                "package": {
                  "available": false,
                  "filename": "fallback-demo-firmware.zip",
                  "reason": "firmware.json missing"
                },
                "firmware": [
                  {
                    "name": "Application",
                    "file": "fallback.bin",
                    "addr": null,
                    "size_bytes": null,
                    "modified_at": null,
                    "sha256": null
                  }
                ]
              }
            ]
        """.trimIndent()

        val project = MottyApiParser.parseProjects(response).single()

        assertEquals("unknown", project.chip)
        assertEquals("fallback-revision", project.revision)
        assertFalse(project.packageInfo.available)
        assertEquals("fallback-demo-firmware.zip", project.packageInfo.filename)
        assertEquals("firmware.json missing", project.packageInfo.reason)
        assertEquals(null, project.firmware.single().addr)
        assertEquals(null, project.firmware.single().sizeBytes)
        assertEquals(null, project.firmware.single().modifiedAt)
        assertEquals(null, project.firmware.single().sha256)
    }

    @Test
    fun `parse esp project with family and flash config`() {
        val response = """
            [
              {
                "id": "esp-demo",
                "name": "esp-demo",
                "chip": "esp32",
                "family": "espressif",
                "erase": "segment",
                "baud_rate": 115200,
                "flash_size": "4MB",
                "flash_mode": "dio",
                "flash_freq": "40m",
                "package": {
                  "available": true,
                  "filename": "esp-demo-firmware.zip",
                  "reason": ""
                },
                "firmware": [
                  {
                    "name": "Bootloader",
                    "file": "bootloader.bin",
                    "addr": "0x1000"
                  },
                  {
                    "name": "Application",
                    "file": "app.bin",
                    "addr": "0x10000"
                  }
                ]
              }
            ]
        """.trimIndent()

        val project = MottyApiParser.parseProjects(response).single()

        assertEquals("esp32", project.chip)
        assertEquals("espressif", project.family)
        assertEquals("4MB", project.flashConfig?.flashSize)
        assertEquals("dio", project.flashConfig?.flashMode)
        assertEquals("40m", project.flashConfig?.flashFreq)
    }

    @Test
    fun `parseTunnelSession parses tunnel_id, ws_url and state from server response`() {
        val response = """
            {
              "tunnel_id": "a1b2c3d4e5f6",
              "link_path": "tunnels/a1b2c3d4e5f6/tty",
              "slave_path": "/dev/pts/13",
              "created_at": 1700000000.0,
              "state": "created",
              "ws_url": "/tunnel/a1b2c3d4e5f6"
            }
        """.trimIndent()

        val session = MottyApiParser.parseTunnelSession(response)

        assertEquals("a1b2c3d4e5f6", session.tunnelId)
        assertEquals("/tunnel/a1b2c3d4e5f6", session.wsUrl)
        assertEquals("created", session.state)
        assertEquals("tunnels/a1b2c3d4e5f6/tty", session.linkPath)
        assertEquals("/dev/pts/13", session.slavePath)
        assertEquals(1700000000.0, session.createdAt, 0.001)
    }

    @Test
    fun `parseTunnelSession falls back to defaults when optional fields are absent`() {
        val response = """
            {
              "tunnel_id": "abc",
              "ws_url": "/tunnel/abc",
              "state": "created"
            }
        """.trimIndent()

        val session = MottyApiParser.parseTunnelSession(response)

        assertEquals("", session.linkPath)
        assertEquals("", session.slavePath)
        assertEquals(0.0, session.createdAt, 0.001)
    }

    @Test
    fun `parse firmware download_file when present`() {
        val response = """
            [
              {
                "id": "webesp",
                "name": "webesp",
                "chip": "esp32",
                "family": "espressif",
                "erase": "segment",
                "baud_rate": 115200,
                "package": {
                  "available": true,
                  "filename": "webesp-firmware.zip",
                  "reason": ""
                },
                "firmware": [
                  {
                    "name": "Application",
                    "file": "webesp.ino.bin",
                    "download_file": "esp32-generic/webesp.ino.bin",
                    "addr": "0x10000"
                  }
                ]
              }
            ]
        """.trimIndent()

        val firmware = MottyApiParser.parseProjects(response).single().firmware.single()

        assertEquals("webesp.ino.bin", firmware.file)
        assertEquals("esp32-generic/webesp.ino.bin", firmware.downloadFile)
    }
}
