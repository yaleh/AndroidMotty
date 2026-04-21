package com.example.androidmotty.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServiceConfigTest {
    @Test
    fun `default base url uses localhost product default`() {
        assertEquals("http://localhost", ServiceConfig.DEFAULT_BASE_URL)
    }

    @Test
    fun `normalize returns canonical base url`() {
        val normalized = ServiceConfig.normalizeBaseUrl(" http://transformer.jx.lrfz.com:8765/ ")

        assertEquals("http://transformer.jx.lrfz.com:8765", normalized)
    }

    @Test
    fun `normalize rejects invalid url`() {
        assertNull(ServiceConfig.normalizeBaseUrl("motty.local"))
    }
}
