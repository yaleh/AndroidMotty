package com.example.androidmotty.data.api

data class TunnelSessionDto(
    val tunnelId: String,
    val wsUrl: String,
    val state: String,
    val linkPath: String,
    val slavePath: String,
    val createdAt: Double
)
