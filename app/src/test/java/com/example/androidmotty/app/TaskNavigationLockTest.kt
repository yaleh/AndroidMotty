package com.example.androidmotty.app

import com.example.androidmotty.app.navigation.*
import com.example.androidmotty.usb.SessionOwner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskNavigationLockTest {
    @Test
    fun `peer task navigation stays unlocked when no owner holds session`() {
        val monitorState = taskNavigationItemState(
            destination = AppDestination.Monitor,
            currentRoute = AppDestination.Tunnel.route,
            sessionOwner = SessionOwner.None
        )

        assertTrue(monitorState.enabled)
        assertEquals(null, monitorState.lockedMessage)
    }

    @Test
    fun `current task stays enabled while other tasks lock during active ownership`() {
        val currentTask = taskNavigationItemState(
            destination = AppDestination.Tunnel,
            currentRoute = AppDestination.Tunnel.route,
            sessionOwner = SessionOwner.Tunnel
        )
        val blockedTask = taskNavigationItemState(
            destination = AppDestination.Flash,
            currentRoute = AppDestination.Tunnel.route,
            sessionOwner = SessionOwner.Tunnel
        )

        assertTrue(currentTask.enabled)
        assertEquals(null, currentTask.lockedMessage)
        assertFalse(blockedTask.enabled)
        assertEquals(
            "Tunnel owns the serial session. Disconnect or cancel it before switching tasks.",
            blockedTask.lockedMessage
        )
    }

    @Test
    fun `settings stays available during active ownership`() {
        assertTrue(canOpenSettings(SessionOwner.Monitor))
        assertTrue(canOpenSettings(SessionOwner.Tunnel))
        assertTrue(canOpenSettings(SessionOwner.Flash))
    }

    @Test
    fun `active task route does not render a redundant top-level lock message`() {
        assertEquals(
            null,
            taskNavigationLockedMessageForRoute(
                currentRoute = AppDestination.Flash.route,
                sessionOwner = SessionOwner.Flash
            )
        )
        assertEquals(
            "Flash owns the serial session. Disconnect or cancel it before switching tasks.",
            taskNavigationLockedMessageForRoute(
                currentRoute = AppDestination.Monitor.route,
                sessionOwner = SessionOwner.Flash
            )
        )
    }
}
