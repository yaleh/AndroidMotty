package com.example.androidmotty.data.api

import com.example.androidmotty.feature.projects.ProjectSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request

data class DownloadedProjectPackage(
    val projectId: String,
    val filename: String,
    val bytes: ByteArray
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

class ProjectPackageDownloader(
    private val api: ProjectPackageApi
) {
    suspend fun download(baseUrl: String, project: ProjectSummary): DownloadedProjectPackage {
        if (!project.packageInfo.available) {
            throw ProjectPackageDownloadException.Unavailable(project.id)
        }

        val filename = project.packageInfo.filename.ifBlank { "${project.id}-firmware.zip" }
        val bytes = api.downloadPackage(baseUrl, project.id)
        return DownloadedProjectPackage(
            projectId = project.id,
            filename = filename,
            bytes = bytes
        )
    }
}
