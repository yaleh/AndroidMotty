package com.example.androidmotty.feature.monitor

import com.example.androidmotty.usb.MonitorLineEnding
import org.junit.Assert.assertEquals
import org.junit.Test

class MonitorInputChromeTest {
    @Test
    fun `line ending cycles through compact footer states`() {
        assertEquals(MonitorLineEnding.CRLF, nextMonitorLineEnding(MonitorLineEnding.CR))
        assertEquals(MonitorLineEnding.None, nextMonitorLineEnding(MonitorLineEnding.CRLF))
        assertEquals(MonitorLineEnding.LF, nextMonitorLineEnding(MonitorLineEnding.None))
        assertEquals(MonitorLineEnding.CR, nextMonitorLineEnding(MonitorLineEnding.LF))
    }
}
