package com.example.androidmotty.data.api

data class ProjectDto(
    val id: String,
    val name: String,
    val chip: String,
    val erase: String,
    val baudRate: Int,
    val packageInfo: ProjectPackageDto,
    val firmware: List<FirmwareDto>
)

data class ProjectPackageDto(
    val available: Boolean,
    val filename: String,
    val reason: String
)

data class FirmwareDto(
    val name: String,
    val file: String,
    val addr: String?
)
