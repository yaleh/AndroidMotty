package com.example.androidmotty.data.api

interface MottyApi {
    suspend fun getProjects(baseUrl: String): List<ProjectDto>
}
