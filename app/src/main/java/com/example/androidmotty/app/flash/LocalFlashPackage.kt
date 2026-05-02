package com.example.androidmotty.app.flash

import com.example.androidmotty.data.api.DownloadedFirmwareAssets
import com.example.androidmotty.feature.projects.ProjectFirmwareSummary

data class LocalFlashPackage(
    val packageName: String,
    val projectName: String,
    val chip: String,
    val family: String? = null,
    val erase: String,
    val baudRate: Int,
    val firmware: List<ProjectFirmwareSummary>,
    val assets: DownloadedFirmwareAssets
)
