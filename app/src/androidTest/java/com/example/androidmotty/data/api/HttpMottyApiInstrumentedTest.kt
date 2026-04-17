package com.example.androidmotty.data.api

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Ignore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HttpMottyApiInstrumentedTest {
    @Test
    @Ignore("Hostname resolution depends on device DNS environment during manual validation")
    fun fetchesProjectsFromLiveHostname() = runBlocking {
        val api = HttpMottyApi(OkHttpClient())

        val projects = api.getProjects("http://transformer.jx.lrfz.com:8765")

        assertTrue(projects.isNotEmpty())
        assertEquals("webesp", projects.first().id)
    }

    @Test
    fun fetchesProjectsFromReachableServerIp() = runBlocking {
        val api = HttpMottyApi(OkHttpClient())

        val projects = api.getProjects("http://192.168.3.246:8765")

        assertTrue(projects.isNotEmpty())
        assertEquals("webesp", projects.first().id)
    }
}
