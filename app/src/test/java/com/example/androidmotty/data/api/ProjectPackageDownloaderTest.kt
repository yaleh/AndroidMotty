package com.example.androidmotty.data.api

import com.example.androidmotty.feature.projects.ProjectFirmwareSummary
import com.example.androidmotty.feature.projects.ProjectPackageSummary
import com.example.androidmotty.feature.projects.ProjectSummary
import kotlinx.coroutines.test.runTest
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ProjectPackageDownloaderTest {
    @Test
    fun `http package api requests package endpoint for selected project`() = runTest {
        val factory = RecordingCallFactory(
            code = 200,
            body = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
        )
        val api = HttpProjectPackageApi(factory)

        val bytes = api.downloadPackage("http://transformer.jx.lrfz.com:8765", "webesp")

        assertEquals(
            "http://transformer.jx.lrfz.com:8765/api/projects/webesp/package",
            factory.lastRequest?.url?.toString()
        )
        assertArrayEquals(byteArrayOf(0x50, 0x4B, 0x03, 0x04), bytes)
    }

    @Test
    fun `http package api maps 404 to not found error`() = runTest {
        val api = HttpProjectPackageApi(
            RecordingCallFactory(
                code = 404,
                body = "404: project missing".encodeToByteArray(),
                contentType = "text/plain"
            )
        )

        val failure = runCatching {
            api.downloadPackage("http://transformer.jx.lrfz.com:8765", "missing")
        }.exceptionOrNull()

        assertTrue(failure is ProjectPackageDownloadException.NotFound)
        assertEquals("Project package not found: missing", failure?.message)
    }

    @Test
    fun `http package api maps 409 to unavailable error`() = runTest {
        val api = HttpProjectPackageApi(
            RecordingCallFactory(
                code = 409,
                body = "409: firmware.json missing".encodeToByteArray(),
                contentType = "text/plain"
            )
        )

        val failure = runCatching {
            api.downloadPackage("http://transformer.jx.lrfz.com:8765", "fallback-demo")
        }.exceptionOrNull()

        assertTrue(failure is ProjectPackageDownloadException.Unavailable)
        assertEquals("Project package unavailable: fallback-demo", failure?.message)
    }

    @Test
    fun `downloader preserves package filename and stores bytes outside firmware cache`() = runTest {
        val root = createTempDir(prefix = "project-packages-")
        try {
            val downloader = ProjectPackageDownloader(
                api = object : ProjectPackageApi {
                    override suspend fun downloadPackage(baseUrl: String, projectId: String): ByteArray {
                        assertEquals("http://transformer.jx.lrfz.com:8765", baseUrl)
                        assertEquals("webesp", projectId)
                        return byteArrayOf(0x50, 0x4B, 0x03, 0x04)
                    }
                },
                store = FileProjectPackageStore(root)
            )

            val downloaded = downloader.download(
                "http://transformer.jx.lrfz.com:8765",
                project = flashableProject()
            )

            assertEquals("webesp-firmware.zip", downloaded.filename)
            assertEquals(root.resolve("webesp-firmware.zip").absolutePath, downloaded.file.absolutePath)
            assertArrayEquals(byteArrayOf(0x50, 0x4B, 0x03, 0x04), downloaded.file.readBytes())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `downloader fails fast when package is marked unavailable in project metadata`() = runTest {
        val downloader = ProjectPackageDownloader(
            api = object : ProjectPackageApi {
                override suspend fun downloadPackage(baseUrl: String, projectId: String): ByteArray {
                    throw IOException("network should not be hit")
                }
            },
            store = InMemoryProjectPackageStore()
        )

        val failure = runCatching {
            downloader.download(
                "http://transformer.jx.lrfz.com:8765",
                project = flashableProject().copy(
                    packageInfo = ProjectPackageSummary(
                        available = false,
                        filename = "webesp-firmware.zip",
                        reason = "firmware.json missing"
                    )
                )
            )
        }.exceptionOrNull()

        assertTrue(failure is ProjectPackageDownloadException.Unavailable)
        assertEquals("Project package unavailable: webesp", failure?.message)
    }
}

private fun flashableProject(): ProjectSummary {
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
        firmware = listOf(
            ProjectFirmwareSummary(
                name = "Application",
                file = "webesp_bl616.bin",
                addr = "0x010000"
            )
        ),
        firmwareCount = 1
    )
}

private class RecordingCallFactory(
    private val code: Int,
    private val body: ByteArray,
    private val contentType: String = "application/zip"
) : Call.Factory {
    var lastRequest: Request? = null

    override fun newCall(request: Request): Call {
        lastRequest = request
        return object : Call {
            override fun request(): Request = request

            override fun execute(): Response {
                return Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("test")
                    .body(body.toResponseBody(contentType.toMediaType()))
                    .build()
            }

            override fun enqueue(responseCallback: okhttp3.Callback) = Unit

            override fun cancel() = Unit

            override fun isExecuted(): Boolean = false

            override fun isCanceled(): Boolean = false

            override fun timeout() = okio.Timeout.NONE

            override fun clone(): Call = newCall(request)
        }
    }
}

private class InMemoryProjectPackageStore : ProjectPackageStore {
    override suspend fun write(filename: String, bytes: ByteArray): java.io.File {
        return createTempFile(prefix = filename.substringBefore('.'), suffix = ".zip").apply {
            writeBytes(bytes)
            deleteOnExit()
        }
    }
}
