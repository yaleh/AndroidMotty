package com.example.androidmotty.usb

import org.junit.Assert.assertSame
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
}
