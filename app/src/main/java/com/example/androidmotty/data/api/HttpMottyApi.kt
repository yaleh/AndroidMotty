package com.example.androidmotty.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class HttpMottyApi(
    private val client: OkHttpClient
) : MottyApi {
    override suspend fun getProjects(baseUrl: String): List<ProjectDto> = withContext(Dispatchers.IO) {
        println("HttpMottyApi Fetching projects from $baseUrl/api/projects")
        val request = Request.Builder()
            .url("$baseUrl/api/projects")
            .build()

        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Project request failed: ${response.code}" }
            val body = requireNotNull(response.body?.string()) { "Project response body was empty" }
            MottyApiParser.parseProjects(body).also { projects ->
                println("HttpMottyApi Fetched ${projects.size} projects")
            }
        }
    }

    override suspend fun createTunnel(baseUrl: String): TunnelSessionDto = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$baseUrl/api/tunnels")
            .post("".toRequestBody())
            .build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Create tunnel failed: ${response.code}" }
            val body = requireNotNull(response.body?.string()) { "Create tunnel response body was empty" }
            MottyApiParser.parseTunnelSession(body)
        }
    }

    override suspend fun deleteTunnel(baseUrl: String, tunnelId: String) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$baseUrl/api/tunnels/$tunnelId")
            .delete()
            .build()
        runCatching { client.newCall(request).execute().use { } }
        Unit
    }
}
