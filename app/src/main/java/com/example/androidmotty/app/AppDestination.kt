package com.example.androidmotty.app

sealed class AppDestination(val route: String) {
    data object Config : AppDestination("config")
    data object Projects : AppDestination("projects")
    data object Monitor : AppDestination("monitor")
}
