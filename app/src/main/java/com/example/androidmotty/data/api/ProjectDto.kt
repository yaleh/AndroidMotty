package com.example.androidmotty.data.api

data class ProjectDto(
    val id: String,
    val name: String,
    val chip: String,
    val erase: String,
    val baudRate: Int,
    val firmware: List<FirmwareDto>
)

data class FirmwareDto(
    val name: String,
    val file: String,
    val addr: String
)
