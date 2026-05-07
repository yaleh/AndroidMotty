package com.example.androidmotty.data.api

interface MottyApi {
    suspend fun getProjects(baseUrl: String): List<ProjectDto>
    suspend fun createTunnel(baseUrl: String): TunnelSessionDto = error("Not supported")
    suspend fun deleteTunnel(baseUrl: String, tunnelId: String) = Unit
}
