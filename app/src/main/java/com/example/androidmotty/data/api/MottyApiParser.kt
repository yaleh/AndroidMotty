package com.example.androidmotty.data.api

import org.json.JSONArray
import org.json.JSONObject

object MottyApiParser {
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
            erase = getString("erase"),
            baudRate = getInt("baud_rate"),
            firmware = getJSONArray("firmware").toFirmwareDtos()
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
                        addr = item.getString("addr")
                    )
                )
            }
        }
    }
}
