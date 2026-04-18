package com.example.androidmotty.app

import com.example.androidmotty.usb.SessionOwner

data class TaskNavigationItemState(
    val enabled: Boolean,
    val lockedMessage: String?
)

fun taskNavigationItemState(
    destination: AppDestination,
    currentRoute: String?,
    sessionOwner: SessionOwner
): TaskNavigationItemState {
    val enabled = sessionOwner == SessionOwner.None || currentRoute == destination.route
    return TaskNavigationItemState(
        enabled = enabled,
        lockedMessage = if (enabled) {
            null
        } else {
            "${sessionOwner.displayName} owns the serial session. Disconnect or cancel it before switching tasks."
        }
    )
}

fun taskNavigationLockedMessage(sessionOwner: SessionOwner): String? {
    return if (sessionOwner == SessionOwner.None) {
        null
    } else {
        "${sessionOwner.displayName} owns the serial session. Disconnect or cancel it before switching tasks."
    }
}

fun canOpenSettings(sessionOwner: SessionOwner): Boolean = true

private val SessionOwner.displayName: String
    get() = when (this) {
        SessionOwner.None -> "No task"
        SessionOwner.Monitor -> "Monitor"
        SessionOwner.Tunnel -> "Tunnel"
        SessionOwner.Flash -> "Flash"
    }
