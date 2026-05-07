package com.example.androidmotty.data.api

import org.json.JSONArray
import org.json.JSONObject

object MottyApiParser {
    fun parseTunnelSession(responseBody: String): TunnelSessionDto {
        val root = JSONObject(responseBody)
        return TunnelSessionDto(
            tunnelId = root.getString("tunnel_id"),
            wsUrl = root.getString("ws_url"),
            state = root.getString("state"),
            linkPath = root.optString("link_path", ""),
            slavePath = root.optString("slave_path", ""),
            createdAt = root.optDouble("created_at", 0.0)
        )
    }

    fun parseProjects(responseBody: String): List<ProjectDto> {
        val root = JSONArray(responseBody)
        return buildList(root.length()) {
            for (index in 0 until root.length()) {
                add(root.getJSONObject(index).toProjectDto())
            }
        }
    }

    private fun JSONObject.toProjectDto(): ProjectDto {
        return ProjectDto(
            id = getString("id"),
            name = getString("name"),
            chip = getString("chip"),
            family = optString("family").takeIf { !isNull("family") },
            erase = getString("erase"),
            baudRate = getInt("baud_rate"),
            revision = optString("revision").takeIf { !isNull("revision") },
            flashConfig = FlashConfigDto(
                flashSize = optString("flash_size").takeIf { !isNull("flash_size") },
                flashMode = optString("flash_mode").takeIf { !isNull("flash_mode") },
                flashFreq = optString("flash_freq").takeIf { !isNull("flash_freq") }
            ).takeIf {
                it.flashSize != null || it.flashMode != null || it.flashFreq != null
            },
            packageInfo = getJSONObject("package").toProjectPackageDto(),
            firmware = getJSONArray("firmware").toFirmwareDtos()
        )
    }

    private fun JSONObject.toProjectPackageDto(): ProjectPackageDto {
        return ProjectPackageDto(
            available = getBoolean("available"),
            filename = getString("filename"),
            reason = getString("reason")
        )
    }

    private fun JSONArray.toFirmwareDtos(): List<FirmwareDto> {
        return buildList(length()) {
            for (index in 0 until length()) {
                val item = getJSONObject(index)
                add(
                    FirmwareDto(
                        name = item.getString("name"),
                        file = item.getString("file"),
                        downloadFile = item.optString("download_file").takeIf { !item.isNull("download_file") },
                        addr = item.optString("addr").takeIf { !item.isNull("addr") },
                        sizeBytes = item.optLong("size_bytes").takeIf { !item.isNull("size_bytes") },
                        modifiedAt = item.optString("modified_at").takeIf { !item.isNull("modified_at") },
                        sha256 = item.optString("sha256").takeIf { !item.isNull("sha256") }
                    )
                )
            }
        }
    }
}
