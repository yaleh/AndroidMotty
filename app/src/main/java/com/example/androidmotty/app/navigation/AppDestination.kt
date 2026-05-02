package com.example.androidmotty.app.navigation

sealed class AppDestination(val route: String) {
    data object Config : AppDestination("config")
    data object Monitor : AppDestination("monitor")
    data object Tunnel : AppDestination("tunnel")
    data object Flash : AppDestination("flash")

    companion object {
        val taskDestinations = listOf(Monitor, Tunnel, Flash)
    }
}
