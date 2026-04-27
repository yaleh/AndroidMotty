package com.example.androidmotty.feature.monitor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitorConsoleAutoScrollTest {
    @Test
    fun `treats exact bottom as auto scroll safe`() {
        assertTrue(
            shouldAutoScrollMonitorOutput(
                previousScrollValue = 240,
                previousMaxScrollValue = 240
            )
        )
    }

    @Test
    fun `treats near bottom within threshold as auto scroll safe`() {
        assertTrue(
            shouldAutoScrollMonitorOutput(
                previousScrollValue = 212,
                previousMaxScrollValue = 240,
                thresholdPx = 32
            )
        )
    }

    @Test
    fun `does not auto scroll when user is meaningfully above bottom`() {
        assertFalse(
            shouldAutoScrollMonitorOutput(
                previousScrollValue = 120,
                previousMaxScrollValue = 240,
                thresholdPx = 32
            )
        )
    }

    @Test
    fun `empty or unscrollable output is treated as already at bottom`() {
        assertTrue(
            isMonitorOutputNearBottom(
                scrollValue = 0,
                maxScrollValue = 0
            )
        )
    }
}
