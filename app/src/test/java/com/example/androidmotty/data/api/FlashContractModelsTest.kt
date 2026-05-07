package com.example.androidmotty.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class FlashContractModelsTest {
    @Test
    fun `inferFlashFamily returns espressif for esp32`() {
        assertEquals("espressif", inferFlashFamily("esp32"))
    }

    @Test
    fun `inferFlashFamily returns espressif for esp8266`() {
        assertEquals("espressif", inferFlashFamily("esp8266"))
    }

    @Test
    fun `inferFlashFamily returns bouffalo for bl616`() {
        assertEquals("bouffalo", inferFlashFamily("bl616"))
    }

    @Test
    fun `inferFlashFamily returns bouffalo for bl618`() {
        assertEquals("bouffalo", inferFlashFamily("bl618"))
    }

    @Test
    fun `inferFlashFamily returns null for unknown chip`() {
        assertNull(inferFlashFamily("unknown"))
    }

    @Test
    fun `inferFlashFamily returns espressif for esp32s3`() {
        assertEquals("espressif", inferFlashFamily("esp32s3"))
    }

    @Test
    fun `isSupportedFlashTarget returns true for espressif esp32`() {
        assertTrue(isSupportedFlashTarget("espressif", "esp32"))
    }

    @Test
    fun `isSupportedFlashTarget returns true for espressif esp8266`() {
        assertTrue(isSupportedFlashTarget("espressif", "esp8266"))
    }

    @Test
    fun `isSupportedFlashTarget returns true for bouffalo bl616`() {
        assertTrue(isSupportedFlashTarget("bouffalo", "bl616"))
    }

    @Test
    fun `isSupportedFlashTarget returns true for bouffalo bl618`() {
        assertTrue(isSupportedFlashTarget("bouffalo", "bl618"))
    }

    @Test
    fun `isSupportedFlashTarget returns false for unknown family`() {
        assertFalse(isSupportedFlashTarget("unknown", "esp32"))
    }

    @Test
    fun `isSupportedFlashTarget returns true for espressif esp32s3`() {
        assertTrue(isSupportedFlashTarget("espressif", "esp32s3"))
    }

    @Test
    fun `isSupportedFlashTarget returns false for espressif esp32c3`() {
        assertFalse(isSupportedFlashTarget("espressif", "esp32c3"))
    }
}
