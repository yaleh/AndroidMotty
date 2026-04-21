package com.example.androidmotty.data.api

import com.example.androidmotty.feature.projects.ProjectSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import java.io.File

data class DownloadedProjectPackage(
    val projectId: String,
    val filename: String,
    val file: File
)

sealed class ProjectPackageDownloadException(message: String) : Exception(message) {
    class NotFound(projectId: String) : ProjectPackageDownloadException("Project package not found: $projectId")

    class Unavailable(projectId: String) : ProjectPackageDownloadException("Project package unavailable: $projectId")

    class RequestFailed(code: Int) : ProjectPackageDownloadException("Project package request failed: $code")
}

interface ProjectPackageApi {
    suspend fun downloadPackage(baseUrl: String, projectId: String): ByteArray
}

class HttpProjectPackageApi(
    private val callFactory: Call.Factory
) : ProjectPackageApi {
    override suspend fun downloadPackage(baseUrl: String, projectId: String): ByteArray = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/projects/$projectId/package")
            .build()

        callFactory.newCall(request).execute().use { response ->
            when (response.code) {
                404 -> throw ProjectPackageDownloadException.NotFound(projectId)
                409 -> throw ProjectPackageDownloadException.Unavailable(projectId)
            }
            if (!response.isSuccessful) {
                throw ProjectPackageDownloadException.RequestFailed(response.code)
            }
            requireNotNull(response.body?.bytes()) { "Empty project package response: $projectId" }
        }
    }
}

interface ProjectPackageStore {
    suspend fun write(filename: String, bytes: ByteArray): File
}

class FileProjectPackageStore(
    private val rootDir: File
) : ProjectPackageStore {
    override suspend fun write(filename: String, bytes: ByteArray): File = withContext(Dispatchers.IO) {
        rootDir.mkdirs()
        val file = rootDir.resolve(filename)
        file.parentFile?.mkdirs()
        file.writeBytes(bytes)
        file
    }
}

class ProjectPackageDownloader(
    private val api: ProjectPackageApi,
    private val store: ProjectPackageStore
) {
    suspend fun download(baseUrl: String, project: ProjectSummary): DownloadedProjectPackage {
        if (!project.packageInfo.available) {
            throw ProjectPackageDownloadException.Unavailable(project.id)
        }

        val filename = project.packageInfo.filename.ifBlank { "${project.id}-firmware.zip" }
        val bytes = api.downloadPackage(baseUrl, project.id)
        val file = store.write(filename, bytes)
        return DownloadedProjectPackage(
            projectId = project.id,
            filename = filename,
            file = file
        )
    }
}
