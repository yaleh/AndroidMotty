package com.example.androidmotty.data.api

data class ProjectDto(
    val id: String,
    val name: String,
    val chip: String,
    val family: String? = null,
    val erase: String,
    val baudRate: Int,
    val revision: String? = null,
    val flashConfig: FlashConfigDto? = null,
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
    val downloadFile: String? = null,
    val addr: String?,
    val sizeBytes: Long? = null,
    val modifiedAt: String? = null,
    val sha256: String? = null
)
