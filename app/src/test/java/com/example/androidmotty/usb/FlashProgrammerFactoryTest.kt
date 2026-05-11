package com.example.androidmotty.usb

import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashProgrammerFactoryTest {
    @Test
    fun `family aware factory routes bouffalo and espressif separately`() {
        val bouffalo = Bl61xFlashProgrammer()
        val espressif = EspFlashProgrammer()
        val factory = FamilyAwareFlashProgrammerFactory(
            bouffaloProgrammer = bouffalo,
            espressifProgrammer = espressif
        )

        assertSame(bouffalo, factory.create("bouffalo", "bl616"))
        assertSame(espressif, factory.create("espressif", "esp32"))
    }

    @Test
    fun `family aware factory routes esp32s3 to espressif programmer`() {
        val bouffalo = Bl61xFlashProgrammer()
        val espressif = EspFlashProgrammer()
        val factory = FamilyAwareFlashProgrammerFactory(
            bouffaloProgrammer = bouffalo,
            espressifProgrammer = espressif
        )

        assertSame(espressif, factory.create("espressif", "esp32s3"))
    }

    @Test
    fun `family aware factory throws for unsupported chip esp32c3`() {
        val bouffalo = Bl61xFlashProgrammer()
        val espressif = EspFlashProgrammer()
        val factory = FamilyAwareFlashProgrammerFactory(
            bouffaloProgrammer = bouffalo,
            espressifProgrammer = espressif
        )

        val failure = runCatching { factory.create("espressif", "esp32c3") }.exceptionOrNull()
        assertTrue(failure != null)
    }
}
